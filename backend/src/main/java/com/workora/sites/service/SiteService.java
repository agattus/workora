package com.workora.sites.service;

import com.workora.audit.AuditService;
import com.workora.common.api.PageMeta;
import com.workora.common.exception.ApiException;
import com.workora.identity.domain.Membership;
import com.workora.projects.domain.Project;
import com.workora.projects.domain.ProjectMember;
import com.workora.projects.repo.ProjectMemberRepository;
import com.workora.projects.service.ProjectAccess;
import com.workora.sites.domain.Site;
import com.workora.sites.domain.SiteAssignment;
import com.workora.sites.domain.SiteAssignmentEndReason;
import com.workora.sites.domain.SiteAssignmentRole;
import com.workora.sites.domain.SiteStatus;
import com.workora.sites.dto.SiteDtos;
import com.workora.sites.repo.SiteAssignmentRepository;
import com.workora.sites.repo.SiteRepository;
import com.workora.tenant.TenantContext;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class SiteService {

    private final SiteRepository siteRepository;
    private final SiteAssignmentRepository assignmentRepository;
    private final ProjectMemberRepository projectMemberRepository;
    private final SiteAccess siteAccess;
    private final ProjectAccess projectAccess;
    private final AuditService auditService;
    private final Clock clock;

    public SiteService(SiteRepository siteRepository, SiteAssignmentRepository assignmentRepository,
                       ProjectMemberRepository projectMemberRepository, SiteAccess siteAccess,
                       ProjectAccess projectAccess, AuditService auditService, Clock clock) {
        this.siteRepository = siteRepository;
        this.assignmentRepository = assignmentRepository;
        this.projectMemberRepository = projectMemberRepository;
        this.siteAccess = siteAccess;
        this.projectAccess = projectAccess;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<SiteDtos.SiteResponse> list(int page, int size, String query, String status, UUID projectId,
                                            Boolean assignedToMe) {
        if (projectId != null) {
            siteAccess.requireAccessibleProject(projectId);
        }
        UUID tenantId = TenantContext.requireTenantId();
        UUID membershipId = TenantContext.require().membershipId();
        boolean seesAll = siteAccess.seesAllProjects();
        boolean mine = Boolean.TRUE.equals(assignedToMe);
        SiteStatus parsed = blank(status) ? null : parseStatus(status);
        String q = query == null ? "" : query.trim();
        PageRequest pageable = PageRequest.of(page, size, Sort.by("siteCode").ascending());
        return siteRepository.search(tenantId, membershipId, seesAll, projectId, parsed, mine, q, pageable)
                .map(this::toResponse);
    }

    public PageMeta meta(Page<?> page) {
        return new PageMeta(page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public SiteDtos.SiteResponse get(UUID id) {
        return toResponse(siteAccess.requireSite(id));
    }

    @Transactional
    public SiteDtos.SiteResponse create(UUID projectId, SiteDtos.SaveSiteRequest request) {
        Project project = siteAccess.requireLockedOpenProject(projectId);
        Instant now = clock.instant();
        UUID actor = TenantContext.require().membershipId();
        String code = request.siteCode().trim();
        ensureDates(request.startDate(), request.expectedCompletionDate());
        ensureCoordinates(request.latitude(), request.longitude());
        if (siteRepository.existsByProjectIdAndSiteCodeIgnoreCase(project.getId(), code)) {
            throw ApiException.conflict("DUPLICATE_SITE_CODE", "A site with this code already exists on the project");
        }
        Site site = new Site(UUID.randomUUID(), project.getTenantId(), project.getId(), request.name().trim(), code,
                actor, now);
        apply(site, request, now, false);
        try {
            siteRepository.saveAndFlush(site);
        } catch (DataIntegrityViolationException ex) {
            throw ApiException.conflict("DUPLICATE_SITE_CODE", "A site with this code already exists on the project");
        }
        auditService.record("SITE_CREATED", "site", site.getId(), details(site, Map.of(
                "projectId", project.getId().toString(),
                "siteCode", site.getSiteCode(),
                "status", site.getStatus().name()
        )));
        return toResponse(site);
    }

    @Transactional
    public SiteDtos.SiteResponse update(UUID id, SiteDtos.SaveSiteRequest request) {
        Site site = siteAccess.requireLockedSite(id);
        if (request.version() == null || request.version() != site.getVersion()) {
            throw ApiException.conflict("STALE_VERSION", "This site was changed by someone else. Reload and try again.");
        }
        ensureDates(request.startDate(), request.expectedCompletionDate());
        ensureCoordinates(request.latitude(), request.longitude());
        String code = request.siteCode().trim();
        if (siteRepository.existsByProjectIdAndIdNotAndSiteCodeIgnoreCase(site.getProjectId(), site.getId(), code)) {
            throw ApiException.conflict("DUPLICATE_SITE_CODE", "A site with this code already exists on the project");
        }
        SiteStatus previous = site.getStatus();
        Instant now = clock.instant();
        apply(site, request, now, true);
        try {
            siteRepository.saveAndFlush(site);
        } catch (DataIntegrityViolationException ex) {
            throw ApiException.conflict("DUPLICATE_SITE_CODE", "A site with this code already exists on the project");
        }
        if (!previous.isClosed() && site.getStatus().isClosed()) {
            endCurrentAssignments(site, SiteAssignmentEndReason.SITE_CLOSED, now);
        }
        auditService.record("SITE_UPDATED", "site", site.getId(), details(site, Map.of(
                "projectId", site.getProjectId().toString(),
                "siteCode", site.getSiteCode(),
                "status", site.getStatus().name(),
                "previousStatus", previous.name()
        )));
        return toResponse(site);
    }

    @Transactional(readOnly = true)
    public List<SiteDtos.SiteAssignmentResponse> assignments(UUID siteId, boolean currentOnly) {
        Site site = siteAccess.requireSite(siteId);
        List<SiteAssignment> rows = currentOnly
                ? assignmentRepository.findByTenantIdAndSiteIdAndEndsAtIsNullOrderByStartsAtDesc(
                site.getTenantId(), site.getId())
                : assignmentRepository.findByTenantIdAndSiteIdOrderByStartsAtDesc(site.getTenantId(), site.getId());
        return rows.stream().map(this::toAssignment).toList();
    }

    @Transactional
    public SiteDtos.SiteAssignmentResponse assign(UUID siteId, SiteDtos.AssignSiteRequest request) {
        // Lock order: site row, then the current assignment for this membership.
        // Membership removal locks project → sites by id → assignments, so it waits
        // here on the site row and cannot deadlock with this path.
        Site site = siteAccess.requireLockedSite(siteId);
        if (!site.getStatus().allowsNewAssignments()) {
            throw ApiException.conflict("SITE_CLOSED", "This site is closed and cannot take new assignments");
        }
        Membership member = projectAccess.requireActiveMembership(request.membershipId());
        if (!member.getTenantId().equals(site.getTenantId())) {
            throw ApiException.notFound("Member not found");
        }
        SiteAssignmentRole role = parseRole(request.assignment());
        Instant now = clock.instant();
        UUID actor = TenantContext.require().membershipId();
        SiteAssignment current = assignmentRepository.lockCurrent(site.getTenantId(), site.getId(), member.getId())
                .orElse(null);
        SiteAssignmentEndReason endReason = null;
        String previousRole = null;
        if (current != null) {
            if (current.getAssignment() == role) {
                throw ApiException.conflict("ASSIGNMENT_EXISTS", "This person already has that assignment on the site");
            }
            previousRole = current.getAssignment().name();
            endReason = SiteAssignmentEndReason.ROLE_CHANGED;
            current.end(actor, endReason, now);
            assignmentRepository.saveAndFlush(current);
            auditService.record("SITE_ASSIGNMENT_ENDED", "site_assignment", current.getId(), details(site, Map.of(
                    "membershipId", member.getId().toString(),
                    "assignment", previousRole,
                    "endReason", endReason.name(),
                    "actorMembershipId", actor.toString(),
                    "endedAt", now.toString()
            )));
        }
        boolean grantedProjectMembership = ensureProjectMembership(site, member, role, now);
        SiteAssignment created = new SiteAssignment(
                UUID.randomUUID(), site.getTenantId(), site.getId(), member.getId(), role, actor,
                blank(request.note()) ? null : request.note().trim(), now);
        try {
            assignmentRepository.saveAndFlush(created);
        } catch (DataIntegrityViolationException ex) {
            throw ApiException.conflict("ASSIGNMENT_CONFLICT",
                    "This assignment was changed by someone else. Reload and try again.");
        }
        Map<String, Object> assigned = details(site, Map.of(
                "membershipId", member.getId().toString(),
                "assignment", role.name(),
                "actorMembershipId", actor.toString(),
                "grantedProjectMembership", grantedProjectMembership,
                "projectAssignment", role.projectAssignment().name()
        ));
        if (previousRole != null) {
            assigned.put("previousAssignment", previousRole);
            assigned.put("endReason", endReason.name());
        }
        auditService.record("SITE_ASSIGNED", "site_assignment", created.getId(), assigned);
        return toAssignment(created);
    }

    @Transactional
    public void endAssignment(UUID siteId, UUID assignmentId, SiteDtos.EndAssignmentRequest request) {
        Site site = siteAccess.requireLockedSite(siteId);
        SiteAssignment assignment = assignmentRepository.findByIdAndTenantIdAndSiteId(
                        assignmentId, site.getTenantId(), site.getId())
                .orElseThrow(() -> ApiException.notFound("Site assignment not found"));
        SiteAssignment locked = assignmentRepository.lockCurrent(
                        site.getTenantId(), site.getId(), assignment.getMembershipId())
                .filter(item -> item.getId().equals(assignmentId))
                .orElseThrow(() -> ApiException.conflict("ASSIGNMENT_NOT_CURRENT", "This assignment is no longer current"));
        Instant now = clock.instant();
        UUID actor = TenantContext.require().membershipId();
        locked.end(actor, SiteAssignmentEndReason.REMOVED, now);
        assignmentRepository.saveAndFlush(locked);
        Map<String, Object> details = details(site, Map.of(
                "membershipId", locked.getMembershipId().toString(),
                "assignment", locked.getAssignment().name(),
                "endReason", SiteAssignmentEndReason.REMOVED.name(),
                "actorMembershipId", actor.toString(),
                "endedAt", now.toString()
        ));
        if (request != null && !blank(request.note())) {
            details.put("note", request.note().trim());
        }
        auditService.record("SITE_ASSIGNMENT_ENDED", "site_assignment", locked.getId(), details);
    }

    /**
     * Ends current site assignments for a project member being removed.
     * The caller must already hold the project row lock.
     * Lock order continues: sites on this project by id, then those current assignment rows.
     */
    @Transactional
    public List<UUID> endCurrentAssignmentsForProjectMember(Project project, UUID membershipId) {
        List<UUID> siteIds = siteRepository.findIdsByTenantIdAndProjectIdOrderById(
                project.getTenantId(), project.getId());
        if (siteIds.isEmpty()) {
            return List.of();
        }
        Map<UUID, Site> sites = new LinkedHashMap<>();
        for (UUID siteId : siteIds) {
            Site site = siteAccess.requireLockedSite(siteId);
            if (!site.getProjectId().equals(project.getId()) || !site.getTenantId().equals(project.getTenantId())) {
                throw ApiException.notFound("Site not found");
            }
            sites.put(site.getId(), site);
        }
        Instant now = clock.instant();
        UUID actor = TenantContext.require().membershipId();
        List<UUID> ended = new ArrayList<>();
        for (SiteAssignment assignment : assignmentRepository.lockCurrentForMembershipOnSites(
                project.getTenantId(), membershipId, siteIds)) {
            assignment.end(actor, SiteAssignmentEndReason.REMOVED, now);
            assignmentRepository.save(assignment);
            Site site = sites.get(assignment.getSiteId());
            auditService.record("SITE_ASSIGNMENT_ENDED", "site_assignment", assignment.getId(), details(site, Map.of(
                    "membershipId", membershipId.toString(),
                    "assignment", assignment.getAssignment().name(),
                    "endReason", SiteAssignmentEndReason.REMOVED.name(),
                    "endedBecause", "PROJECT_MEMBER_REMOVED",
                    "actorMembershipId", actor.toString(),
                    "endedAt", now.toString()
            )));
            ended.add(assignment.getId());
        }
        assignmentRepository.flush();
        return ended;
    }

    private boolean ensureProjectMembership(Site site, Membership member, SiteAssignmentRole role, Instant now) {
        if (projectMemberRepository.existsByTenantIdAndProjectIdAndMembershipId(
                site.getTenantId(), site.getProjectId(), member.getId())) {
            return false;
        }
        projectMemberRepository.save(new ProjectMember(
                UUID.randomUUID(), site.getTenantId(), site.getProjectId(), member.getId(),
                role.projectAssignment(), now));
        auditService.record("PROJECT_MEMBER_ASSIGNED", "project", site.getProjectId(), Map.of(
                "membershipId", member.getId().toString(),
                "assignment", role.projectAssignment().name(),
                "grantedBecause", "SITE_ASSIGNMENT",
                "siteId", site.getId().toString(),
                "grantsProjectAccess", true,
                "actorMembershipId", TenantContext.require().membershipId().toString()
        ));
        return true;
    }

    private void endCurrentAssignments(Site site, SiteAssignmentEndReason reason, Instant now) {
        UUID actor = TenantContext.require().membershipId();
        List<SiteAssignment> current = assignmentRepository.lockCurrentForSite(site.getTenantId(), site.getId());
        for (SiteAssignment assignment : current) {
            assignment.end(actor, reason, now);
            assignmentRepository.save(assignment);
            auditService.record("SITE_ASSIGNMENT_ENDED", "site_assignment", assignment.getId(), details(site, Map.of(
                    "membershipId", assignment.getMembershipId().toString(),
                    "assignment", assignment.getAssignment().name(),
                    "endReason", reason.name(),
                    "actorMembershipId", actor.toString(),
                    "endedAt", now.toString()
            )));
        }
        assignmentRepository.flush();
    }

    private void apply(Site site, SiteDtos.SaveSiteRequest request, Instant now, boolean requireStatus) {
        site.setName(request.name().trim());
        site.setSiteCode(request.siteCode().trim());
        site.setDescription(blank(request.description()) ? null : request.description().trim());
        site.setAddressLine1(trimToNull(request.addressLine1()));
        site.setAddressLine2(trimToNull(request.addressLine2()));
        site.setCity(trimToNull(request.city()));
        site.setState(trimToNull(request.state()));
        site.setPostalCode(trimToNull(request.postalCode()));
        site.setCountry(trimToNull(request.country()));
        site.setLocationLabel(trimToNull(request.locationLabel()));
        site.setLatitude(request.latitude());
        site.setLongitude(request.longitude());
        if (!blank(request.status())) {
            site.setStatus(parseStatus(request.status()));
        } else if (requireStatus) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Site status is required");
        }
        site.setStartDate(request.startDate());
        site.setExpectedCompletionDate(request.expectedCompletionDate());
        site.touch(now);
    }

    private SiteDtos.SiteResponse toResponse(Site site) {
        Project project = siteAccess.requireAccessibleProject(site.getProjectId());
        List<SiteDtos.CurrentAssignment> current = assignmentRepository
                .findByTenantIdAndSiteIdAndEndsAtIsNullOrderByStartsAtDesc(site.getTenantId(), site.getId())
                .stream()
                .map(item -> {
                    Membership membership = projectAccess.requireMembership(item.getMembershipId());
                    return new SiteDtos.CurrentAssignment(
                            item.getId(), membership.getId(), membership.getUser().getFullName(),
                            item.getAssignment().name());
                })
                .toList();
        return new SiteDtos.SiteResponse(
                site.getId(), project.getId(), project.getProjectNumber(), project.getName(), site.getName(),
                site.getSiteCode(), site.getDescription(), site.getAddressLine1(), site.getAddressLine2(),
                site.getCity(), site.getState(), site.getPostalCode(), site.getCountry(), site.getLocationLabel(),
                site.getLatitude(), site.getLongitude(), site.getStatus().name(), site.getStartDate(),
                site.getExpectedCompletionDate(), current, site.getUpdatedAt(), site.getVersion());
    }

    private SiteDtos.SiteAssignmentResponse toAssignment(SiteAssignment assignment) {
        Membership member = projectAccess.requireMembership(assignment.getMembershipId());
        Membership assignedBy = projectAccess.requireMembership(assignment.getAssignedByMembershipId());
        Membership endedBy = assignment.getEndedByMembershipId() == null
                ? null
                : projectAccess.requireMembership(assignment.getEndedByMembershipId());
        return new SiteDtos.SiteAssignmentResponse(
                assignment.getId(), assignment.getSiteId(), member.getId(), member.getUser().getFullName(),
                member.getUser().getEmail(), assignment.getAssignment().name(), assignment.getStartsAt(),
                assignment.getEndsAt(), assignedBy.getId(), assignedBy.getUser().getFullName(),
                endedBy == null ? null : endedBy.getId(),
                endedBy == null ? null : endedBy.getUser().getFullName(),
                assignment.getEndReason() == null ? null : assignment.getEndReason().name(),
                assignment.getNote(), assignment.isCurrent());
    }

    private Map<String, Object> details(Site site, Map<String, Object> extra) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("siteId", site.getId().toString());
        details.put("projectId", site.getProjectId().toString());
        details.putAll(extra);
        return details;
    }

    private void ensureDates(LocalDate start, LocalDate end) {
        if (start != null && end != null && end.isBefore(start)) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Expected completion cannot be before the start date");
        }
    }

    private void ensureCoordinates(BigDecimal latitude, BigDecimal longitude) {
        if ((latitude == null) != (longitude == null)) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Latitude and longitude must both be set or both empty");
        }
    }

    private SiteStatus parseStatus(String status) {
        try {
            return SiteStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Site status is invalid");
        }
    }

    private SiteAssignmentRole parseRole(String assignment) {
        try {
            return SiteAssignmentRole.valueOf(assignment.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Site assignment is invalid");
        }
    }

    private String trimToNull(String value) {
        return blank(value) ? null : value.trim();
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
