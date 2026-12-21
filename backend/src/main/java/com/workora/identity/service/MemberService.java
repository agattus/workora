package com.workora.identity.service;

import com.workora.audit.AuditService;
import com.workora.common.api.PageMeta;
import com.workora.common.exception.ApiException;
import com.workora.identity.domain.Membership;
import com.workora.identity.domain.MembershipStatus;
import com.workora.identity.domain.Role;
import com.workora.identity.domain.RoleCode;
import com.workora.identity.dto.MemberDtos;
import com.workora.identity.repo.MembershipRepository;
import com.workora.identity.repo.RefreshTokenRepository;
import com.workora.identity.repo.RoleRepository;
import com.workora.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class MemberService {

    private final MembershipRepository membershipRepository;
    private final RoleRepository roleRepository;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AuditService auditService;
    private final Clock clock;

    public MemberService(
            MembershipRepository membershipRepository,
            RoleRepository roleRepository,
            RefreshTokenRepository refreshTokenRepository,
            AuditService auditService,
            Clock clock
    ) {
        this.membershipRepository = membershipRepository;
        this.roleRepository = roleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<MemberDtos.MemberResponse> list(int page, int size) {
        return list(page, size, null);
    }

    @Transactional(readOnly = true)
    public Page<MemberDtos.MemberResponse> list(int page, int size, String query) {
        UUID tenantId = TenantContext.requireTenantId();
        PageRequest pageable = PageRequest.of(page, size, Sort.by("createdAt").ascending());
        Page<Membership> result = query == null || query.isBlank()
                ? membershipRepository.findByTenantId(tenantId, pageable)
                : membershipRepository.searchByTenantId(tenantId, query.trim(), pageable);
        long activeOwners = membershipRepository.countActiveByTenantAndRole(tenantId, RoleCode.OWNER);
        return result.map(membership -> toResponse(membership, activeOwners));
    }

    public PageMeta meta(Page<?> page) {
        return new PageMeta(page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public List<MemberDtos.RoleResponse> roles() {
        return roleRepository.findAll().stream()
                .map(role -> new MemberDtos.RoleResponse(role.getCode(), role.getName()))
                .toList();
    }

    @Transactional
    public MemberDtos.MemberResponse update(UUID membershipId, MemberDtos.UpdateMemberRequest request) {
        TenantContext.Snapshot actor = TenantContext.require();
        Membership membership = membershipRepository.findByIdAndTenantId(membershipId, actor.tenantId())
                .orElseThrow(() -> ApiException.notFound("Member not found"));
        membership = membershipRepository.findWithUserAndRole(membership.getId()).orElseThrow();

        if (request.role() != null && request.role() != membership.getRole().getCode()) {
            changeRole(actor, membership, request.role());
        }
        if (request.status() != null && request.status() != membership.getStatus()) {
            changeStatus(actor, membership, request.status());
        }
        long activeOwners = membershipRepository.countActiveByTenantAndRole(actor.tenantId(), RoleCode.OWNER);
        return toResponse(membership, activeOwners);
    }

    private void changeRole(TenantContext.Snapshot actor, Membership membership, RoleCode newRole) {
        if (membership.getRole().getCode() == RoleCode.OWNER && actor.role() != RoleCode.OWNER) {
            throw ApiException.forbidden("Only an owner can change another owner's role");
        }
        if (newRole == RoleCode.OWNER && actor.role() != RoleCode.OWNER) {
            throw ApiException.forbidden("Only an owner can assign the owner role");
        }
        if (membership.getRole().getCode() == RoleCode.OWNER && newRole != RoleCode.OWNER
                && membershipRepository.countActiveByTenantAndRole(actor.tenantId(), RoleCode.OWNER) <= 1) {
            throw ApiException.badRequest("LAST_OWNER", "The company must keep at least one owner");
        }
        Role role = roleRepository.findByCode(newRole)
                .orElseThrow(() -> ApiException.badRequest("UNKNOWN_ROLE", "Unknown role"));
        membership.changeRole(role, clock.instant());
        auditService.record("MEMBER_ROLE_CHANGED", "membership", membership.getId(),
                Map.of("role", newRole.name()));
    }

    private void changeStatus(TenantContext.Snapshot actor, Membership membership, MembershipStatus status) {
        if (membership.getId().equals(actor.membershipId())) {
            throw ApiException.badRequest("SELF_STATUS", "You cannot change your own membership status");
        }
        if (membership.getRole().getCode() == RoleCode.OWNER && actor.role() != RoleCode.OWNER) {
            throw ApiException.forbidden("Only an owner can deactivate another owner");
        }
        if (status == MembershipStatus.DEACTIVATED
                && membership.getRole().getCode() == RoleCode.OWNER
                && membershipRepository.countActiveByTenantAndRole(actor.tenantId(), RoleCode.OWNER) <= 1) {
            throw ApiException.badRequest("LAST_OWNER", "The company must keep at least one owner");
        }
        if (status == MembershipStatus.DEACTIVATED) {
            membership.deactivate(clock.instant());
            refreshTokenRepository.revokeAllForMembership(membership.getId(), clock.instant());
            auditService.record("MEMBER_DEACTIVATED", "membership", membership.getId(), Map.of());
        } else {
            membership.activate(clock.instant());
            auditService.record("MEMBER_ACTIVATED", "membership", membership.getId(), Map.of());
        }
    }

    private MemberDtos.MemberResponse toResponse(Membership membership, long activeOwners) {
        boolean lastActiveOwner = membership.getRole().getCode() == RoleCode.OWNER
                && membership.getStatus() == MembershipStatus.ACTIVE
                && activeOwners <= 1;
        return new MemberDtos.MemberResponse(
                membership.getId(),
                membership.getUser().getId(),
                membership.getUser().getEmail(),
                membership.getUser().getFullName(),
                membership.getUser().getPhone(),
                membership.getRole().getCode(),
                membership.getStatus(),
                membership.getCreatedAt(),
                lastActiveOwner
        );
    }
}
