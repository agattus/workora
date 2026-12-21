package com.workora.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.workora.common.api.ApiError;
import com.workora.common.api.ApiResponse;
import com.workora.common.exception.ApiException;
import com.workora.identity.domain.Membership;
import com.workora.identity.repo.MembershipRepository;
import com.workora.tenant.TenantContext;
import com.workora.tenant.TenantRepository;
import com.workora.tenant.TenantStatus;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.Set;
import java.util.stream.Collectors;

@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final MembershipRepository membershipRepository;
    private final TenantRepository tenantRepository;
    private final ObjectMapper objectMapper;

    public JwtAuthenticationFilter(
            JwtService jwtService,
            MembershipRepository membershipRepository,
            TenantRepository tenantRepository,
            ObjectMapper objectMapper
    ) {
        this.jwtService = jwtService;
        this.membershipRepository = membershipRepository;
        this.tenantRepository = tenantRepository;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        try {
            String header = request.getHeader(HttpHeaders.AUTHORIZATION);
            if (header != null && header.startsWith("Bearer ")) {
                try {
                    authenticate(header.substring(7));
                } catch (ApiException ex) {
                    if (isPublic(request)) {
                        SecurityContextHolder.clearContext();
                    } else {
                        response.setStatus(ex.getStatus().value());
                        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
                        objectMapper.writeValue(response.getWriter(),
                                ApiResponse.fail(ApiError.of(ex.getCode(), ex.getMessage())));
                        return;
                    }
                }
            }
            filterChain.doFilter(request, response);
        } finally {
            TenantContext.clear();
            SecurityContextHolder.clearContext();
        }
    }

    private boolean isPublic(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path.startsWith("/api/v1/auth/")
                || path.equals("/api/v1/invitations/accept")
                || path.equals("/api/v1/invitations/preview")
                || path.startsWith("/actuator/")
                || path.startsWith("/v3/api-docs")
                || path.startsWith("/swagger-ui");
    }

    private void authenticate(String token) {
        JwtService.AccessClaims claims = jwtService.parse(token);
        Membership membership = membershipRepository.findWithUserAndRole(claims.membershipId())
                .orElseThrow(() -> ApiException.unauthorized("Membership is no longer valid"));
        if (!membership.getUser().getId().equals(claims.userId())
                || !membership.getTenantId().equals(claims.tenantId())) {
            throw ApiException.unauthorized("Token membership does not match");
        }
        if (!membership.isActive() || !membership.getUser().isActive()) {
            throw ApiException.unauthorized("Account or membership is inactive");
        }
        if (membership.getUser().getTokenVersion() != claims.tokenVersion()) {
            throw ApiException.unauthorized("Invalid or expired access token");
        }
        tenantRepository.findById(membership.getTenantId())
                .filter(tenant -> tenant.getStatus() == TenantStatus.ACTIVE)
                .orElseThrow(() -> ApiException.unauthorized("Tenant is not active"));

        Set<String> permissions = membership.getRole().getPermissions().stream()
                .map(permission -> permission.getCode())
                .collect(Collectors.toSet());
        WorkoraPrincipal principal = new WorkoraPrincipal(
                membership.getUser().getId(),
                membership.getId(),
                membership.getTenantId(),
                membership.getRole().getCode(),
                permissions,
                membership.getUser().getEmail(),
                membership.getUser().getFullName()
        );
        UsernamePasswordAuthenticationToken authentication =
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities());
        SecurityContextHolder.getContext().setAuthentication(authentication);
        TenantContext.set(new TenantContext.Snapshot(
                principal.getUserId(),
                principal.getMembershipId(),
                principal.getTenantId(),
                principal.getRole(),
                permissions,
                principal.getUsername(),
                principal.getFullName()
        ));
    }
}
