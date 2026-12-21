package com.workora.identity.service;

import com.workora.audit.AuditService;
import com.workora.common.config.WorkoraProperties;
import com.workora.common.exception.ApiException;
import com.workora.company.domain.Company;
import com.workora.company.repo.CompanyRepository;
import com.workora.identity.domain.Membership;
import com.workora.identity.domain.MembershipStatus;
import com.workora.identity.domain.PasswordResetToken;
import com.workora.identity.domain.RefreshToken;
import com.workora.identity.domain.Role;
import com.workora.identity.domain.RoleCode;
import com.workora.identity.domain.UserAccount;
import com.workora.identity.dto.AuthDtos;
import com.workora.identity.repo.MembershipRepository;
import com.workora.identity.repo.PasswordResetTokenRepository;
import com.workora.identity.repo.RefreshTokenRepository;
import com.workora.identity.repo.RoleRepository;
import com.workora.identity.repo.UserAccountRepository;
import com.workora.security.JwtService;
import com.workora.security.TokenHasher;
import com.workora.tenant.Tenant;
import com.workora.tenant.TenantContext;
import com.workora.tenant.TenantRepository;
import com.workora.tenant.TenantStatus;
import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

@Service
public class AuthService {

    private final WorkoraProperties properties;
    private final UserAccountRepository userAccountRepository;
    private final MembershipRepository membershipRepository;
    private final RoleRepository roleRepository;
    private final TenantRepository tenantRepository;
    private final CompanyRepository companyRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final PasswordResetTokenRepository passwordResetTokenRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final TokenHasher tokenHasher;
    private final AuditService auditService;
    private final MailDeliveryService mailDeliveryService;
    private final RefreshTokenFamilyService refreshTokenFamilyService;
    private final Clock clock;

    public AuthService(
            WorkoraProperties properties,
            UserAccountRepository userAccountRepository,
            MembershipRepository membershipRepository,
            RoleRepository roleRepository,
            TenantRepository tenantRepository,
            CompanyRepository companyRepository,
            RefreshTokenRepository refreshTokenRepository,
            PasswordResetTokenRepository passwordResetTokenRepository,
            PasswordEncoder passwordEncoder,
            JwtService jwtService,
            TokenHasher tokenHasher,
            AuditService auditService,
            MailDeliveryService mailDeliveryService,
            RefreshTokenFamilyService refreshTokenFamilyService,
            Clock clock
    ) {
        this.properties = properties;
        this.userAccountRepository = userAccountRepository;
        this.membershipRepository = membershipRepository;
        this.roleRepository = roleRepository;
        this.tenantRepository = tenantRepository;
        this.companyRepository = companyRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.passwordResetTokenRepository = passwordResetTokenRepository;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
        this.tokenHasher = tokenHasher;
        this.auditService = auditService;
        this.mailDeliveryService = mailDeliveryService;
        this.refreshTokenFamilyService = refreshTokenFamilyService;
        this.clock = clock;
    }

    public AuthDtos.BootstrapStatus bootstrapStatus() {
        boolean enabled = properties.getBootstrap().isEnabled();
        boolean available = enabled && tenantRepository.count() == 0;
        return new AuthDtos.BootstrapStatus(enabled, available);
    }

    @Transactional
    public AuthDtos.TokenResponse bootstrap(AuthDtos.BootstrapRequest request, HttpServletRequest httpRequest,
                                            HttpServletResponse response) {
        if (!properties.getBootstrap().isEnabled()) {
            throw ApiException.forbidden("Company bootstrap is disabled");
        }
        if (tenantRepository.count() > 0) {
            throw ApiException.conflict("BOOTSTRAP_COMPLETE", "A company already exists. Sign in instead.");
        }
        String email = normalizeEmail(request.email());
        if (userAccountRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("EMAIL_IN_USE", "An account with this email already exists");
        }
        Instant now = clock.instant();
        String slug = uniqueSlug(request.companyName());
        Tenant tenant = tenantRepository.save(new Tenant(UUID.randomUUID(), request.companyName().trim(), slug,
                TenantStatus.ACTIVE, now));
        companyRepository.save(new Company(UUID.randomUUID(), tenant.getId(), request.companyName().trim(),
                request.companyName().trim(), now));
        UserAccount user = userAccountRepository.save(new UserAccount(
                UUID.randomUUID(),
                email,
                passwordEncoder.encode(request.password()),
                request.ownerName().trim(),
                null,
                now
        ));
        Role owner = roleRepository.findByCode(RoleCode.OWNER)
                .orElseThrow(() -> new IllegalStateException("OWNER role is missing"));
        Membership membership = membershipRepository.save(new Membership(UUID.randomUUID(), tenant.getId(), user, owner, now));
        auditService.record(tenant.getId(), user.getId(), "COMPANY_BOOTSTRAPPED", "tenant", tenant.getId(),
                Map.of("slug", slug));
        return issueSession(user, membership, httpRequest, response);
    }

    @Transactional
    public AuthDtos.TokenResponse login(AuthDtos.LoginRequest request, HttpServletRequest httpRequest,
                                        HttpServletResponse response) {
        String email = normalizeEmail(request.email());
        UserAccount user = userAccountRepository.findByEmailIgnoreCase(email).orElse(null);
        if (user == null || !user.isActive() || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            auditService.record(null, user == null ? null : user.getId(), "LOGIN_FAILED", "user",
                    user == null ? null : user.getId(), Map.of("email", email));
            throw ApiException.unauthorized("Invalid email or password");
        }
        List<Membership> memberships = membershipRepository.findByUserIdAndStatus(user.getId(), MembershipStatus.ACTIVE);
        if (memberships.isEmpty()) {
            throw ApiException.forbidden("No active company membership is available");
        }
        Membership membership = selectMembership(memberships, request.tenantId());
        user.markLogin(clock.instant());
        auditService.record(membership.getTenantId(), user.getId(), "LOGIN_SUCCEEDED", "user", user.getId(), Map.of());
        return issueSession(user, membership, httpRequest, response);
    }

    @Transactional
    public AuthDtos.TokenResponse refresh(HttpServletRequest request, HttpServletResponse response) {
        String raw = readRefreshCookie(request);
        if (raw == null) {
            throw ApiException.unauthorized("Refresh token is missing");
        }
        String tokenHash = tokenHasher.hash(raw);
        RefreshToken unlocked = refreshTokenRepository.findByTokenHashSkipLocked(tokenHash).orElse(null);
        boolean waitedForInFlightRotation = unlocked == null;
        RefreshToken stored = unlocked != null
                ? unlocked
                : refreshTokenRepository.findByTokenHashForUpdate(tokenHash)
                .orElseThrow(() -> ApiException.unauthorized("Refresh token is invalid"));
        Instant now = clock.instant();
        if (stored.wasConsumed()) {
            if (!waitedForInFlightRotation) {
                refreshTokenFamilyService.revokeFamily(stored.getFamilyId(), now);
                auditService.record(null, stored.getUserId(), "REFRESH_TOKEN_REUSE", "user", stored.getUserId(), Map.of());
            }
            throw ApiException.unauthorized("Refresh token is invalid");
        }
        if (!stored.isActive(now)) {
            throw ApiException.unauthorized("Refresh token is invalid");
        }
        Membership membership = membershipRepository.findWithUserAndRole(stored.getMembershipId())
                .orElseThrow(() -> ApiException.unauthorized("Membership is no longer valid"));
        if (!membership.isActive() || !membership.getUser().isActive()) {
            stored.revoke(now, null);
            throw ApiException.unauthorized("Account or membership is inactive");
        }
        IssuedRefresh replacement = persistRefreshToken(
                membership.getUser(), membership, request, stored.getFamilyId(), now);
        stored.revoke(now, replacement.id());
        writeRefreshCookie(response, replacement.raw());
        return toTokenResponse(membership.getUser(), membership);
    }

    @Transactional
    public void logout(HttpServletRequest request, HttpServletResponse response) {
        String raw = readRefreshCookie(request);
        if (raw != null) {
            refreshTokenRepository.findByTokenHashForUpdate(tokenHasher.hash(raw)).ifPresent(token -> {
                Instant now = clock.instant();
                refreshTokenRepository.revokeFamily(token.getFamilyId(), now);
                if (token.wasConsumed()) {
                    auditService.record(null, token.getUserId(), "REFRESH_TOKEN_REUSE", "user", token.getUserId(), Map.of());
                } else {
                    auditService.record(null, token.getUserId(), "LOGOUT", "user", token.getUserId(), Map.of());
                }
            });
        }
        clearRefreshCookie(response);
    }

    @Transactional(readOnly = true)
    public AuthDtos.SessionUser me() {
        TenantContext.Snapshot snapshot = TenantContext.require();
        UserAccount user = userAccountRepository.findById(snapshot.userId())
                .orElseThrow(() -> ApiException.unauthorized("User not found"));
        Tenant tenant = tenantRepository.findById(snapshot.tenantId())
                .orElseThrow(() -> ApiException.notFound("Tenant not found"));
        return toSessionUser(user, snapshot, tenant);
    }

    @Transactional
    public AuthDtos.TokenResponse switchTenant(UUID tenantId, HttpServletRequest request, HttpServletResponse response) {
        TenantContext.Snapshot snapshot = TenantContext.require();
        Membership membership = membershipRepository.findByTenantIdAndUserId(tenantId, snapshot.userId())
                .orElseThrow(() -> ApiException.forbidden("You are not a member of that company"));
        if (!membership.isActive()) {
            throw ApiException.forbidden("That membership is inactive");
        }
        membership = membershipRepository.findWithUserAndRole(membership.getId()).orElseThrow();
        return issueSession(membership.getUser(), membership, request, response);
    }

    @Transactional
    public AuthDtos.LinkResponse requestPasswordReset(AuthDtos.PasswordResetRequest request) {
        String email = normalizeEmail(request.email());
        String developmentLink = null;
        UserAccount user = userAccountRepository.findByEmailIgnoreCase(email).orElse(null);
        if (user != null && user.isActive()) {
            String raw = tokenHasher.newToken();
            Instant now = clock.instant();
            passwordResetTokenRepository.save(new PasswordResetToken(
                    UUID.randomUUID(),
                    user.getId(),
                    tokenHasher.hash(raw),
                    now.plus(Duration.ofMinutes(properties.getPasswordReset().getTtlMinutes())),
                    now
            ));
            String link = properties.getPublicAppUrl() + "/reset-password/" + raw;
            mailDeliveryService.deliver(null, null, email, "Reset your Workora password",
                    "Use this link to reset your password. It expires in "
                            + properties.getPasswordReset().getTtlMinutes() + " minutes.\n\n" + link);
            auditService.record(null, user.getId(), "PASSWORD_RESET_REQUESTED", "user", user.getId(), Map.of());
            if (properties.getPasswordReset().isExposeLink()) {
                developmentLink = link;
            }
        }
        return new AuthDtos.LinkResponse(
                "If an account exists for that email, a reset link has been created.",
                developmentLink
        );
    }

    @Transactional
    public void confirmPasswordReset(AuthDtos.PasswordResetConfirmRequest request) {
        Instant now = clock.instant();
        PasswordResetToken token = passwordResetTokenRepository.findByTokenHash(tokenHasher.hash(request.token()))
                .orElseThrow(() -> ApiException.badRequest("INVALID_TOKEN", "Reset token is invalid or expired"));
        if (!token.isUsable(now)) {
            throw ApiException.badRequest("INVALID_TOKEN", "Reset token is invalid or expired");
        }
        UserAccount user = userAccountRepository.findById(token.getUserId())
                .orElseThrow(() -> ApiException.badRequest("INVALID_TOKEN", "Reset token is invalid or expired"));
        user.updatePassword(passwordEncoder.encode(request.password()), now);
        token.markUsed(now);
        refreshTokenRepository.revokeAllForUser(user.getId(), now);
        auditService.record(null, user.getId(), "PASSWORD_RESET_COMPLETED", "user", user.getId(), Map.of());
    }

    public AuthDtos.TokenResponse issueSession(UserAccount user, Membership membership, HttpServletRequest request,
                                               HttpServletResponse response) {
        Instant now = clock.instant();
        IssuedRefresh issued = persistRefreshToken(user, membership, request, UUID.randomUUID(), now);
        writeRefreshCookie(response, issued.raw());
        return toTokenResponse(user, membership);
    }

    private IssuedRefresh persistRefreshToken(
            UserAccount user,
            Membership membership,
            HttpServletRequest request,
            UUID familyId,
            Instant now
    ) {
        String rawRefresh = tokenHasher.newToken();
        RefreshToken refreshToken = refreshTokenRepository.save(new RefreshToken(
                UUID.randomUUID(),
                user.getId(),
                membership.getId(),
                familyId,
                tokenHasher.hash(rawRefresh),
                now.plus(Duration.ofDays(properties.getJwt().getRefreshTokenDays())),
                truncate(request.getHeader(HttpHeaders.USER_AGENT), 500),
                request.getRemoteAddr(),
                now
        ));
        return new IssuedRefresh(refreshToken.getId(), rawRefresh);
    }

    private AuthDtos.TokenResponse toTokenResponse(UserAccount user, Membership membership) {
        String access = jwtService.createAccessToken(
                user.getId(),
                membership.getId(),
                membership.getTenantId(),
                membership.getRole().getCode(),
                user.getTokenVersion()
        );
        Tenant tenant = tenantRepository.findById(membership.getTenantId()).orElseThrow();
        TenantContext.Snapshot snapshot = new TenantContext.Snapshot(
                user.getId(),
                membership.getId(),
                membership.getTenantId(),
                membership.getRole().getCode(),
                membership.getRole().getPermissions().stream().map(p -> p.getCode()).collect(java.util.stream.Collectors.toSet()),
                user.getEmail(),
                user.getFullName()
        );
        return new AuthDtos.TokenResponse(
                access,
                "Bearer",
                properties.getJwt().getAccessTokenMinutes() * 60L,
                toSessionUser(user, snapshot, tenant)
        );
    }

    private record IssuedRefresh(UUID id, String raw) {
    }

    private AuthDtos.SessionUser toSessionUser(UserAccount user, TenantContext.Snapshot snapshot, Tenant tenant) {
        List<AuthDtos.MembershipSummary> memberships = membershipRepository
                .findByUserIdAndStatus(user.getId(), MembershipStatus.ACTIVE)
                .stream()
                .map(m -> {
                    Tenant t = tenantRepository.findById(m.getTenantId()).orElse(null);
                    return new AuthDtos.MembershipSummary(
                            m.getTenantId(),
                            t == null ? "Company" : t.getName(),
                            m.getRole().getCode(),
                            m.getStatus().name()
                    );
                })
                .toList();
        return new AuthDtos.SessionUser(
                user.getId(),
                user.getEmail(),
                user.getFullName(),
                snapshot.tenantId(),
                tenant.getName(),
                snapshot.membershipId(),
                snapshot.role(),
                snapshot.permissions().stream().sorted().toList(),
                memberships
        );
    }

    private Membership selectMembership(List<Membership> memberships, UUID tenantId) {
        if (tenantId == null) {
            return membershipRepository.findWithUserAndRole(memberships.getFirst().getId()).orElseThrow();
        }
        return memberships.stream()
                .filter(m -> m.getTenantId().equals(tenantId))
                .findFirst()
                .flatMap(m -> membershipRepository.findWithUserAndRole(m.getId()))
                .orElseThrow(() -> ApiException.forbidden("You are not a member of that company"));
    }

    private String uniqueSlug(String name) {
        String base = name.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]+", "-").replaceAll("(^-|-$)", "");
        if (base.isBlank()) {
            base = "company";
        }
        String slug = base;
        int i = 2;
        while (tenantRepository.existsBySlug(slug)) {
            slug = base + "-" + i++;
        }
        return slug;
    }

    private void writeRefreshCookie(HttpServletResponse response, String raw) {
        ResponseCookie cookie = ResponseCookie.from(properties.getCookie().getRefreshName(), raw)
                .httpOnly(true)
                .secure(properties.getCookie().isSecure())
                .sameSite("Lax")
                .path("/api/v1/auth")
                .maxAge(Duration.ofDays(properties.getJwt().getRefreshTokenDays()))
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private void clearRefreshCookie(HttpServletResponse response) {
        ResponseCookie cookie = ResponseCookie.from(properties.getCookie().getRefreshName(), "")
                .httpOnly(true)
                .secure(properties.getCookie().isSecure())
                .sameSite("Lax")
                .path("/api/v1/auth")
                .maxAge(Duration.ZERO)
                .build();
        response.addHeader(HttpHeaders.SET_COOKIE, cookie.toString());
    }

    private String readRefreshCookie(HttpServletRequest request) {
        Cookie[] cookies = request.getCookies();
        if (cookies == null) {
            return null;
        }
        for (Cookie cookie : cookies) {
            if (properties.getCookie().getRefreshName().equals(cookie.getName())) {
                return cookie.getValue();
            }
        }
        return null;
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String truncate(String value, int max) {
        if (value == null) {
            return null;
        }
        return value.length() <= max ? value : value.substring(0, max);
    }
}
