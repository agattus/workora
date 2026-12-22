package com.workora.projects.service;

import com.workora.common.exception.ApiException;
import com.workora.identity.domain.Membership;
import com.workora.identity.domain.RoleCode;
import com.workora.identity.repo.MembershipRepository;
import com.workora.projects.domain.Project;
import com.workora.projects.repo.ProjectMemberRepository;
import com.workora.projects.repo.ProjectRepository;
import com.workora.tenant.TenantContext;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class ProjectAccess {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final MembershipRepository membershipRepository;
    private final ProjectRowLockGate projectRowLockGate;

    public ProjectAccess(ProjectRepository projectRepository, ProjectMemberRepository projectMemberRepository,
                         MembershipRepository membershipRepository, ProjectRowLockGate projectRowLockGate) {
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.membershipRepository = membershipRepository;
        this.projectRowLockGate = projectRowLockGate;
    }

    public boolean seesAllProjects() {
        RoleCode role = TenantContext.require().role();
        return role == RoleCode.OWNER || role == RoleCode.ADMIN;
    }

    public boolean seesAllClients() {
        TenantContext.Snapshot snapshot = TenantContext.require();
        return seesAllProjects() || snapshot.hasPermission("projects:write");
    }

    public Project requireProject(UUID projectId) {
        UUID tenantId = TenantContext.requireTenantId();
        Project project = projectRepository.findByIdAndTenantId(projectId, tenantId)
                .orElseThrow(() -> ApiException.notFound("Project not found"));
        if (!canAccess(project)) {
            throw ApiException.notFound("Project not found");
        }
        return project;
    }

    /**
     * Authorize the caller, then lock the project row.
     * Callers that later lock sites must take this lock first so the global order
     * stays project → site (by id) → current assignment.
     */
    public Project requireLockedProject(UUID projectId) {
        Project project = requireProject(projectId);
        Project locked = projectRepository.lockByIdAndTenantId(project.getId(), project.getTenantId())
                .orElseThrow(() -> ApiException.notFound("Project not found"));
        projectRowLockGate.afterAcquired(locked.getId());
        return locked;
    }

    public boolean canAccess(Project project) {
        TenantContext.Snapshot snapshot = TenantContext.require();
        if (!project.getTenantId().equals(snapshot.tenantId())) {
            return false;
        }
        if (seesAllProjects()) {
            return true;
        }
        return projectMemberRepository.existsByTenantIdAndProjectIdAndMembershipId(
                snapshot.tenantId(), project.getId(), snapshot.membershipId());
    }

    public Membership requireActiveMembership(UUID membershipId) {
        Membership membership = requireMembership(membershipId);
        if (!membership.isActive()) {
            throw ApiException.notFound("Member not found");
        }
        return membership;
    }

    public Membership requireMembership(UUID membershipId) {
        UUID tenantId = TenantContext.requireTenantId();
        return membershipRepository.findWithUserAndRole(membershipId)
                .filter(item -> item.getTenantId().equals(tenantId))
                .orElseThrow(() -> ApiException.notFound("Member not found"));
    }
}
