package com.workora.identity.service;

import com.workora.audit.AuditService;
import com.workora.common.config.WorkoraProperties;
import com.workora.common.exception.ApiException;
import com.workora.company.repo.CompanyRepository;
import com.workora.identity.domain.Invitation;
import com.workora.identity.domain.InvitationStatus;
import com.workora.identity.domain.Membership;
import com.workora.identity.domain.Role;
import com.workora.identity.domain.RoleCode;
import com.workora.identity.domain.UserAccount;
import com.workora.identity.dto.AuthDtos;
import com.workora.identity.dto.MemberDtos;
import com.workora.identity.repo.InvitationRepository;
import com.workora.identity.repo.MembershipRepository;
import com.workora.identity.repo.RoleRepository;
import com.workora.identity.repo.UserAccountRepository;
import com.workora.security.TokenHasher;
import com.workora.tenant.TenantContext;
import com.workora.tenant.TenantRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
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
public class InvitationService {

    private final InvitationRepository invitationRepository;
    private final MembershipRepository membershipRepository;
    private final UserAccountRepository userAccountRepository;
    private final RoleRepository roleRepository;
    private final CompanyRepository companyRepository;
    private final TenantRepository tenantRepository;
    private final TokenHasher tokenHasher;
    private final PasswordEncoder passwordEncoder;
    private final WorkoraProperties properties;
    private final MailOutboxService mailOutboxService;
    private final AuditService auditService;
    private final AuthService authService;
    private final Clock clock;

    public InvitationService(
            InvitationRepository invitationRepository,
            MembershipRepository membershipRepository,
            UserAccountRepository userAccountRepository,
            RoleRepository roleRepository,
            CompanyRepository companyRepository,
            TenantRepository tenantRepository,
            TokenHasher tokenHasher,
            PasswordEncoder passwordEncoder,
            WorkoraProperties properties,
            MailOutboxService mailOutboxService,
            AuditService auditService,
            AuthService authService,
            Clock clock
    ) {
        this.invitationRepository = invitationRepository;
        this.membershipRepository = membershipRepository;
        this.userAccountRepository = userAccountRepository;
        this.roleRepository = roleRepository;
        this.companyRepository = companyRepository;
        this.tenantRepository = tenantRepository;
        this.tokenHasher = tokenHasher;
        this.passwordEncoder = passwordEncoder;
        this.properties = properties;
        this.mailOutboxService = mailOutboxService;
        this.auditService = auditService;
        this.authService = authService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<MemberDtos.InvitationResponse> list() {
        UUID tenantId = TenantContext.requireTenantId();
        return invitationRepository.findByTenantIdOrderByCreatedAtDesc(tenantId).stream()
                .map(invitation -> toResponse(invitation, null))
                .toList();
    }

    @Transactional
    public MemberDtos.InvitationResponse invite(MemberDtos.InviteRequest request) {
        TenantContext.Snapshot actor = TenantContext.require();
        if (request.role() == RoleCode.OWNER && actor.role() != RoleCode.OWNER) {
            throw ApiException.forbidden("Only an owner can invite another owner");
        }
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        membershipRepository.findByTenantIdAndUserId(actor.tenantId(),
                        userAccountRepository.findByEmailIgnoreCase(email).map(UserAccount::getId).orElse(UUID.randomUUID()))
                .ifPresent(existing -> {
                    throw ApiException.conflict("ALREADY_MEMBER", "That person is already a member of this company");
                });
        invitationRepository.findByTenantIdAndEmailIgnoreCaseAndStatus(actor.tenantId(), email, InvitationStatus.PENDING)
                .ifPresent(existing -> {
                    throw ApiException.conflict("INVITE_PENDING", "A pending invitation already exists for that email");
                });
        Role role = roleRepository.findByCode(request.role())
                .orElseThrow(() -> ApiException.badRequest("UNKNOWN_ROLE", "Unknown role"));
        String raw = tokenHasher.newToken();
        Instant now = clock.instant();
        Invitation invitation = invitationRepository.save(new Invitation(
                UUID.randomUUID(),
                actor.tenantId(),
                email,
                role,
                tokenHasher.hash(raw),
                actor.userId(),
                now.plus(Duration.ofHours(properties.getInvitations().getTtlHours())),
                now
        ));
        String link = properties.getPublicAppUrl() + "/invite/" + raw;
        mailOutboxService.write(email, "You are invited to Workora",
                "You have been invited to join a company on Workora.\n\n" + link);
        auditService.record("MEMBER_INVITED", "invitation", invitation.getId(), Map.of("email", email, "role", role.getCode().name()));
        String developmentLink = properties.getInvitations().isExposeLink() ? link : null;
        return toResponse(invitation, developmentLink);
    }

    @Transactional
    public void revoke(UUID invitationId) {
        UUID tenantId = TenantContext.requireTenantId();
        Invitation invitation = invitationRepository.findByIdAndTenantId(invitationId, tenantId)
                .orElseThrow(() -> ApiException.notFound("Invitation not found"));
        if (invitation.getStatus() != InvitationStatus.PENDING) {
            throw ApiException.badRequest("INVITE_NOT_PENDING", "Only pending invitations can be revoked");
        }
        invitation.revoke(clock.instant());
        auditService.record("INVITATION_REVOKED", "invitation", invitation.getId(), Map.of());
    }

    @Transactional(readOnly = true)
    public MemberDtos.InvitationPreview preview(String token) {
        Invitation invitation = requirePending(token);
        String companyName = companyRepository.findByTenantId(invitation.getTenantId())
                .map(company -> company.getDisplayName())
                .orElseGet(() -> tenantRepository.findById(invitation.getTenantId()).map(t -> t.getName()).orElse("Company"));
        boolean accountExists = userAccountRepository.existsByEmailIgnoreCase(invitation.getEmail());
        return new MemberDtos.InvitationPreview(
                invitation.getEmail(),
                companyName,
                invitation.getRole().getCode(),
                accountExists,
                invitation.getExpiresAt()
        );
    }

    @Transactional
    public AuthDtos.TokenResponse accept(MemberDtos.AcceptInvitationRequest request, HttpServletRequest httpRequest,
                                         HttpServletResponse response) {
        Invitation invitation = requirePending(request.token());
        Instant now = clock.instant();
        UserAccount user = userAccountRepository.findByEmailIgnoreCase(invitation.getEmail()).orElse(null);
        if (user == null) {
            if (request.fullName() == null || request.fullName().isBlank()
                    || request.password() == null || request.password().length() < 10) {
                throw ApiException.badRequest("ACCOUNT_REQUIRED", "Name and a password of at least 10 characters are required");
            }
            user = userAccountRepository.save(new UserAccount(
                    UUID.randomUUID(),
                    invitation.getEmail(),
                    passwordEncoder.encode(request.password()),
                    request.fullName().trim(),
                    null,
                    now
            ));
        } else if (!user.isActive()) {
            throw ApiException.forbidden("This account is disabled");
        }
        Membership existing = membershipRepository.findByTenantIdAndUserId(invitation.getTenantId(), user.getId()).orElse(null);
        Membership membership;
        if (existing != null) {
            if (existing.isActive()) {
                throw ApiException.conflict("ALREADY_MEMBER", "You are already a member of this company");
            }
            existing.activate(now);
            existing.changeRole(invitation.getRole(), now);
            membership = existing;
        } else {
            membership = membershipRepository.save(new Membership(
                    UUID.randomUUID(), invitation.getTenantId(), user, invitation.getRole(), now));
        }
        invitation.markAccepted(now);
        auditService.record(invitation.getTenantId(), user.getId(), "INVITATION_ACCEPTED", "invitation",
                invitation.getId(), Map.of());
        membership = membershipRepository.findWithUserAndRole(membership.getId()).orElseThrow();
        return authService.issueSession(user, membership, httpRequest, response);
    }

    private Invitation requirePending(String token) {
        Invitation invitation = invitationRepository.findByTokenHash(tokenHasher.hash(token))
                .orElseThrow(() -> ApiException.badRequest("INVALID_TOKEN", "Invitation is invalid or expired"));
        Instant now = clock.instant();
        if (invitation.getStatus() == InvitationStatus.PENDING && !invitation.getExpiresAt().isAfter(now)) {
            invitation.markExpired(now);
        }
        if (!invitation.isPending(now)) {
            throw ApiException.badRequest("INVALID_TOKEN", "Invitation is invalid or expired");
        }
        return invitation;
    }

    private MemberDtos.InvitationResponse toResponse(Invitation invitation, String developmentLink) {
        return new MemberDtos.InvitationResponse(
                invitation.getId(),
                invitation.getEmail(),
                invitation.getRole().getCode(),
                invitation.getStatus(),
                invitation.getExpiresAt(),
                invitation.getCreatedAt(),
                developmentLink
        );
    }
}
