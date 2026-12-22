package com.workora.projects.service;

import com.workora.audit.AuditService;
import com.workora.clients.domain.Client;
import com.workora.clients.repo.ClientRepository;
import com.workora.common.api.PageMeta;
import com.workora.common.exception.ApiException;
import com.workora.identity.domain.Membership;
import com.workora.projects.domain.Project;
import com.workora.projects.domain.ProjectAssignment;
import com.workora.projects.domain.ProjectMember;
import com.workora.projects.domain.ProjectStatus;
import com.workora.projects.dto.ProjectDtos;
import com.workora.projects.repo.ProjectMemberRepository;
import com.workora.projects.repo.ProjectRepository;
import com.workora.sites.service.SiteService;
import com.workora.tenant.TenantContext;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class ProjectService {

    private final ProjectRepository projectRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final ClientRepository clientRepository;
    private final ProjectAccess projectAccess;
    private final SiteService siteService;
    private final AuditService auditService;
    private final Clock clock;

    public ProjectService(ProjectRepository projectRepository, ProjectMemberRepository projectMemberRepository,
                          ClientRepository clientRepository, ProjectAccess projectAccess, SiteService siteService,
                          AuditService auditService, Clock clock) {
        this.projectRepository = projectRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.clientRepository = clientRepository;
        this.projectAccess = projectAccess;
        this.siteService = siteService;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<ProjectDtos.ProjectResponse> list(int page, int size, String query, String status, UUID clientId) {
        UUID tenantId = TenantContext.requireTenantId();
        ProjectStatus parsed = blank(status) ? null : parseStatus(status);
        PageRequest pageable = PageRequest.of(page, size, Sort.by("projectNumber").ascending());
        String q = query == null ? "" : query.trim();
        Page<Project> result;
        if (projectAccess.seesAllProjects()) {
            result = q.isBlank()
                    ? projectRepository.findForTenant(tenantId, parsed, clientId, pageable)
                    : projectRepository.searchForTenant(tenantId, parsed, clientId, q, pageable);
        } else {
            UUID membershipId = TenantContext.require().membershipId();
            result = q.isBlank()
                    ? projectRepository.findAssigned(tenantId, membershipId, parsed, clientId, pageable)
                    : projectRepository.searchAssigned(tenantId, membershipId, parsed, clientId, q, pageable);
        }
        return result.map(this::toResponse);
    }

    public PageMeta meta(Page<?> page) {
        return new PageMeta(page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public ProjectDtos.ProjectResponse get(UUID id) {
        return toResponse(projectAccess.requireProject(id));
    }

    @Transactional
    public ProjectDtos.ProjectResponse create(ProjectDtos.SaveProjectRequest request) {
        Instant now = clock.instant();
        UUID tenantId = TenantContext.requireTenantId();
        Client client = requireClient(request.clientId(), tenantId);
        UUID managerId = request.managerMembershipId() == null
                ? TenantContext.require().membershipId()
                : request.managerMembershipId();
        Membership manager = projectAccess.requireActiveMembership(managerId);
        ensureDates(request.plannedStartDate(), request.plannedCompletionDate());
        String number = request.projectNumber().trim();
        if (projectRepository.existsByTenantIdAndProjectNumber(tenantId, number)) {
            throw ApiException.conflict("DUPLICATE_PROJECT_NUMBER", "A project with this number already exists");
        }
        Project project = new Project(UUID.randomUUID(), tenantId, client.getId(), number, request.name().trim(),
                manager.getId(), now);
        apply(project, request, now);
        project.setManagerMembershipId(manager.getId());
        projectRepository.save(project);
        assign(project, manager.getId(), ProjectAssignment.MANAGER, now);
        UUID creatorId = TenantContext.require().membershipId();
        if (!creatorId.equals(manager.getId())) {
            assign(project, creatorId, ProjectAssignment.MEMBER, now);
        }
        auditService.record("PROJECT_CREATED", "project", project.getId(), Map.of("number", project.getProjectNumber()));
        return toResponse(project);
    }

    @Transactional
    public ProjectDtos.ProjectResponse update(UUID id, ProjectDtos.SaveProjectRequest request) {
        Project project = projectAccess.requireProject(id);
        if (request.version() == null || request.version() != project.getVersion()) {
            throw ApiException.conflict("STALE_VERSION", "This project was changed by someone else. Reload and try again.");
        }
        requireClient(request.clientId(), project.getTenantId());
        ensureDates(request.plannedStartDate(), request.plannedCompletionDate());
        String number = request.projectNumber().trim();
        if (projectRepository.existsByTenantIdAndProjectNumberAndIdNot(project.getTenantId(), number, project.getId())) {
            throw ApiException.conflict("DUPLICATE_PROJECT_NUMBER", "A project with this number already exists");
        }
        if (request.managerMembershipId() != null && !request.managerMembershipId().equals(project.getManagerMembershipId())) {
            projectAccess.requireActiveMembership(request.managerMembershipId());
            project.setManagerMembershipId(request.managerMembershipId());
            assign(project, request.managerMembershipId(), ProjectAssignment.MANAGER, clock.instant());
        }
        apply(project, request, clock.instant());
        auditService.record("PROJECT_UPDATED", "project", project.getId(), Map.of("number", project.getProjectNumber()));
        return toResponse(project);
    }

    @Transactional(readOnly = true)
    public List<ProjectDtos.ProjectMemberResponse> members(UUID projectId) {
        Project project = projectAccess.requireProject(projectId);
        return projectMemberRepository.findByTenantIdAndProjectId(project.getTenantId(), project.getId()).stream()
                .map(member -> toMember(project, member))
                .toList();
    }

    @Transactional
    public ProjectDtos.ProjectMemberResponse assign(UUID projectId, ProjectDtos.AssignMemberRequest request) {
        Project project = projectAccess.requireProject(projectId);
        Membership membership = projectAccess.requireActiveMembership(request.membershipId());
        ProjectAssignment assignment = parseAssignment(request.assignment());
        if (request.primary() && assignment != ProjectAssignment.MANAGER) {
            throw ApiException.badRequest("VALIDATION_ERROR", "The primary project manager assignment must be MANAGER");
        }
        Instant now = clock.instant();
        ProjectMember member = assign(project, membership.getId(), assignment, now);
        if (request.primary()) {
            project.setManagerMembershipId(membership.getId());
            project.touch(now);
        }
        auditService.record("PROJECT_MEMBER_ASSIGNED", "project", project.getId(),
                Map.of("membershipId", membership.getId().toString(), "assignment", assignment.name()));
        return toMember(project, member);
    }

    /**
     * Lock order for membership removal:
     * 1. the tenant-scoped project row
     * 2. every site on that project, by site id
     * 3. current site_assignment rows for this membership on those sites
     *
     * Site assign, assignment end, site close, and daily-report submit lock the
     * site row first and never lock a project after a site, so they wait here
     * without deadlock. The membership delete and assignment ends share this
     * transaction so a removed member cannot keep a current assignment.
     */
    @Transactional
    public void removeMember(UUID projectId, UUID membershipId) {
        Project project = projectAccess.requireLockedProject(projectId);
        ProjectMember member = projectMemberRepository
                .findByTenantIdAndProjectIdAndMembershipId(project.getTenantId(), project.getId(), membershipId)
                .orElseThrow(() -> ApiException.notFound("Project assignment not found"));
        Instant now = clock.instant();
        if (project.getManagerMembershipId().equals(membershipId)) {
            ProjectMember replacement = projectMemberRepository
                    .findFirstByTenantIdAndProjectIdAndAssignmentAndMembershipIdNot(
                            project.getTenantId(), project.getId(), ProjectAssignment.MANAGER, membershipId)
                    .orElseThrow(() -> ApiException.conflict(
                            "MANAGER_REQUIRED", "Assign another project manager before removing the current one"));
            project.setManagerMembershipId(replacement.getMembershipId());
            project.touch(now);
        }
        List<UUID> endedAssignmentIds = siteService.endCurrentAssignmentsForProjectMember(project, membershipId);
        projectMemberRepository.delete(member);
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("membershipId", membershipId.toString());
        details.put("endedAssignmentIds", endedAssignmentIds.stream().map(UUID::toString).toList());
        details.put("endedAssignmentCount", endedAssignmentIds.size());
        details.put("actorMembershipId", TenantContext.require().membershipId().toString());
        details.put("endedAt", now.toString());
        auditService.record("PROJECT_MEMBER_REMOVED", "project", project.getId(), details);
    }

    private ProjectMember assign(Project project, UUID membershipId, ProjectAssignment assignment, Instant now) {
        return projectMemberRepository.findByTenantIdAndProjectIdAndMembershipId(
                        project.getTenantId(), project.getId(), membershipId)
                .map(existing -> {
                    existing.setAssignment(assignment);
                    return existing;
                })
                .orElseGet(() -> projectMemberRepository.save(new ProjectMember(
                        UUID.randomUUID(), project.getTenantId(), project.getId(), membershipId, assignment, now)));
    }

    private void apply(Project project, ProjectDtos.SaveProjectRequest request, Instant now) {
        project.setProjectNumber(request.projectNumber().trim());
        project.setName(request.name().trim());
        project.setDescription(blank(request.description()) ? null : request.description().trim());
        project.setClientId(request.clientId());
        if (!blank(request.status())) {
            project.setStatus(parseStatus(request.status()));
        }
        project.setPlannedStartDate(request.plannedStartDate());
        project.setPlannedCompletionDate(request.plannedCompletionDate());
        project.touch(now);
    }

    private Client requireClient(UUID clientId, UUID tenantId) {
        return clientRepository.findByIdAndTenantId(clientId, tenantId)
                .orElseThrow(() -> ApiException.notFound("Client not found"));
    }

    private void ensureDates(java.time.LocalDate start, java.time.LocalDate end) {
        if (start != null && end != null && end.isBefore(start)) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Completion date cannot be before the start date");
        }
    }

    private ProjectDtos.ProjectResponse toResponse(Project project) {
        Client client = clientRepository.findByIdAndTenantId(project.getClientId(), project.getTenantId()).orElseThrow();
        Membership manager = projectAccess.requireMembership(project.getManagerMembershipId());
        return new ProjectDtos.ProjectResponse(
                project.getId(), project.getProjectNumber(), project.getName(), project.getDescription(),
                client.getId(), client.getDisplayName(), project.getStatus().name(), manager.getId(),
                manager.getUser().getFullName(), project.getPlannedStartDate(), project.getPlannedCompletionDate(),
                project.getUpdatedAt(), project.getVersion());
    }

    private ProjectDtos.ProjectMemberResponse toMember(Project project, ProjectMember member) {
        Membership membership = projectAccess.requireMembership(member.getMembershipId());
        return new ProjectDtos.ProjectMemberResponse(
                member.getId(), membership.getId(), membership.getUser().getFullName(), membership.getUser().getEmail(),
                member.getAssignment().name(), project.getManagerMembershipId().equals(membership.getId()));
    }

    private ProjectStatus parseStatus(String status) {
        try {
            return ProjectStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Project status is invalid");
        }
    }

    private ProjectAssignment parseAssignment(String assignment) {
        try {
            return ProjectAssignment.valueOf(assignment.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Project assignment is invalid");
        }
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
