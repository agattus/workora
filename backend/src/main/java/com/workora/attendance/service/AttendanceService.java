package com.workora.attendance.service;

import com.workora.attendance.AttendanceTotals;
import com.workora.attendance.domain.AttendanceSheet;
import com.workora.attendance.domain.AttendanceSheetStatus;
import com.workora.attendance.domain.AttendanceStatus;
import com.workora.attendance.domain.WorkerAttendance;
import com.workora.attendance.dto.AttendanceDtos;
import com.workora.attendance.repo.AttendanceSheetRepository;
import com.workora.attendance.repo.WorkerAttendanceRepository;
import com.workora.audit.AuditService;
import com.workora.common.api.PageMeta;
import com.workora.common.exception.ApiException;
import com.workora.company.domain.Company;
import com.workora.company.repo.CompanyRepository;
import com.workora.identity.domain.Membership;
import com.workora.projects.domain.Project;
import com.workora.projects.service.ProjectAccess;
import com.workora.sites.domain.Site;
import com.workora.tenant.TenantContext;
import com.workora.workforce.domain.Worker;
import com.workora.workforce.domain.WorkerStatus;
import com.workora.workforce.repo.WorkerRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.DateTimeException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class AttendanceService {

    private final AttendanceSheetRepository sheetRepository;
    private final WorkerAttendanceRepository entryRepository;
    private final WorkerRepository workerRepository;
    private final AttendanceAccess attendanceAccess;
    private final ProjectAccess projectAccess;
    private final CompanyRepository companyRepository;
    private final AuditService auditService;
    private final Clock clock;

    public AttendanceService(AttendanceSheetRepository sheetRepository, WorkerAttendanceRepository entryRepository,
                             WorkerRepository workerRepository, AttendanceAccess attendanceAccess,
                             ProjectAccess projectAccess, CompanyRepository companyRepository,
                             AuditService auditService, Clock clock) {
        this.sheetRepository = sheetRepository;
        this.entryRepository = entryRepository;
        this.workerRepository = workerRepository;
        this.attendanceAccess = attendanceAccess;
        this.projectAccess = projectAccess;
        this.companyRepository = companyRepository;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<AttendanceDtos.AttendanceSheetResponse> list(int page, int size, String query, String status,
                                                             UUID siteId, UUID projectId, LocalDate from,
                                                             LocalDate to, Boolean assignedToMe) {
        if (siteId != null) {
            attendanceAccess.requireSite(siteId);
        }
        if (projectId != null) {
            projectAccess.requireProject(projectId);
        }
        UUID tenantId = TenantContext.requireTenantId();
        UUID membershipId = TenantContext.require().membershipId();
        boolean seesAll = attendanceAccess.seesAllProjects();
        boolean mine = Boolean.TRUE.equals(assignedToMe);
        AttendanceSheetStatus parsed = blank(status) ? null : parseSheetStatus(status);
        String q = query == null ? "" : query.trim();
        PageRequest pageable = PageRequest.of(page, size, Sort.by("attendanceDate").descending().and(Sort.by("id")));
        return sheetRepository.search(tenantId, membershipId, seesAll, siteId, projectId, parsed, from, to, mine, q,
                        pageable)
                .map(sheet -> toResponse(sheet, false));
    }

    public PageMeta meta(Page<?> page) {
        return new PageMeta(page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public AttendanceDtos.AttendanceSheetResponse get(UUID id) {
        return toResponse(attendanceAccess.requireSheet(id), true);
    }

    @Transactional
    public AttendanceDtos.AttendanceSheetResponse create(UUID siteId, AttendanceDtos.CreateAttendanceRequest request) {
        Site site = attendanceAccess.requireLockedSite(siteId);
        attendanceAccess.requireCanSubmit(site);
        ensureSiteOpen(site);
        LocalDate attendanceDate = requireDate(request.attendanceDate());
        ensureNotFuture(attendanceDate);
        ensureUniqueDate(site.getId(), attendanceDate);
        Instant now = clock.instant();
        UUID tenantId = TenantContext.requireTenantId();
        AttendanceSheet sheet = new AttendanceSheet(
                UUID.randomUUID(), tenantId, site.getId(), attendanceDate,
                TenantContext.require().membershipId(), now);
        try {
            sheetRepository.saveAndFlush(sheet);
        } catch (DataIntegrityViolationException ex) {
            throw duplicateDate();
        }
        replaceEntries(sheet, request.entries() == null ? List.of() : request.entries(), Set.of());
        auditService.record("ATTENDANCE_CREATED", "attendance_sheet", sheet.getId(), details(sheet, site, Map.of(
                "attendanceDate", attendanceDate.toString(),
                "status", sheet.getStatus().name()
        )));
        sheetRepository.saveAndFlush(sheet);
        return toResponse(sheet, true);
    }

    @Transactional
    public AttendanceDtos.AttendanceSheetResponse update(UUID id, AttendanceDtos.SaveAttendanceRequest request) {
        AttendanceSheet sheet = attendanceAccess.requireLockedSheet(id);
        Site site = attendanceAccess.requireSite(sheet.getSiteId());
        attendanceAccess.requireCanSubmit(site);
        ensureEditable(sheet);
        ensureVersion(request.version(), sheet.getVersion());
        Set<UUID> existingWorkerIds = currentWorkerIds(sheet);
        replaceEntries(sheet, request.entries(), existingWorkerIds);
        sheet.setUpdatedAt(clock.instant());
        auditService.record("ATTENDANCE_UPDATED", "attendance_sheet", sheet.getId(), details(sheet, site, Map.of(
                "status", sheet.getStatus().name()
        )));
        sheetRepository.saveAndFlush(sheet);
        return toResponse(sheet, true);
    }

    @Transactional
    public AttendanceDtos.AttendanceSheetResponse submit(UUID id, AttendanceDtos.VersionedRequest request) {
        AttendanceSheet sheet = attendanceAccess.requireLockedSheet(id);
        Site site = attendanceAccess.requireSite(sheet.getSiteId());
        attendanceAccess.requireCanSubmit(site);
        ensureSiteOpen(site);
        ensureVersion(request.version(), sheet.getVersion());
        if (!sheet.getStatus().canSubmit()) {
            throw ApiException.conflict("ATTENDANCE_NOT_EDITABLE",
                    "This attendance sheet cannot be submitted in its current status");
        }
        List<WorkerAttendance> entries = entriesFor(sheet);
        if (entries.isEmpty()) {
            throw ApiException.badRequest("ATTENDANCE_EMPTY", "Add at least one worker before submitting attendance");
        }
        AttendanceSheetStatus previous = sheet.getStatus();
        Instant now = clock.instant();
        sheet.setStatus(AttendanceSheetStatus.SUBMITTED);
        sheet.setSubmittedAt(now);
        sheet.setSubmittedByMembershipId(TenantContext.require().membershipId());
        sheet.setUpdatedAt(now);
        String action = previous == AttendanceSheetStatus.RETURNED ? "ATTENDANCE_RESUBMITTED" : "ATTENDANCE_SUBMITTED";
        auditService.record(action, "attendance_sheet", sheet.getId(), details(sheet, site, Map.of(
                "status", sheet.getStatus().name(),
                "previousStatus", previous.name()
        )));
        sheetRepository.saveAndFlush(sheet);
        return toResponse(sheet, true);
    }

    @Transactional
    public AttendanceDtos.AttendanceSheetResponse review(UUID id, AttendanceDtos.ReviewRequest request) {
        AttendanceSheet sheet = attendanceAccess.requireLockedSheet(id);
        Site site = attendanceAccess.requireSite(sheet.getSiteId());
        ensureVersion(request.version(), sheet.getVersion());
        if (!sheet.getStatus().canReview()) {
            throw ApiException.conflict("ATTENDANCE_NOT_REVIEWABLE", "Only a submitted attendance sheet can be reviewed");
        }
        Instant now = clock.instant();
        sheet.setStatus(AttendanceSheetStatus.REVIEWED);
        sheet.setReviewedAt(now);
        sheet.setReviewedByMembershipId(TenantContext.require().membershipId());
        sheet.setReviewNote(trimToNull(request.note()));
        sheet.setUpdatedAt(now);
        auditService.record("ATTENDANCE_REVIEWED", "attendance_sheet", sheet.getId(), details(sheet, site, Map.of(
                "status", sheet.getStatus().name()
        )));
        sheetRepository.saveAndFlush(sheet);
        return toResponse(sheet, true);
    }

    @Transactional
    public AttendanceDtos.AttendanceSheetResponse returnSheet(UUID id, AttendanceDtos.ReturnRequest request) {
        AttendanceSheet sheet = attendanceAccess.requireLockedSheet(id);
        Site site = attendanceAccess.requireSite(sheet.getSiteId());
        ensureVersion(request.version(), sheet.getVersion());
        if (!sheet.getStatus().canReview()) {
            throw ApiException.conflict("ATTENDANCE_NOT_REVIEWABLE", "Only a submitted attendance sheet can be returned");
        }
        Instant now = clock.instant();
        UUID actor = TenantContext.require().membershipId();
        String note = request.note().trim();
        Map<String, Object> historyItem = new LinkedHashMap<>();
        historyItem.put("returnedAt", now.toString());
        historyItem.put("returnedByMembershipId", actor.toString());
        historyItem.put("note", note);
        List<Map<String, Object>> history = new ArrayList<>(
                sheet.getReturnHistory() == null ? List.of() : sheet.getReturnHistory());
        history.add(historyItem);
        sheet.setStatus(AttendanceSheetStatus.RETURNED);
        sheet.setLastReturnedAt(now);
        sheet.setLastReturnedByMembershipId(actor);
        sheet.setLastReturnNote(note);
        sheet.setReturnHistory(history);
        sheet.setUpdatedAt(now);
        auditService.record("ATTENDANCE_RETURNED", "attendance_sheet", sheet.getId(), details(sheet, site, Map.of(
                "status", sheet.getStatus().name(),
                "note", note
        )));
        sheetRepository.saveAndFlush(sheet);
        return toResponse(sheet, true);
    }

    private void replaceEntries(AttendanceSheet sheet, List<AttendanceDtos.AttendanceEntryRequest> requested,
                                Set<UUID> existingWorkerIds) {
        List<AttendanceDtos.AttendanceEntryRequest> entries = requested == null ? List.of() : requested;
        Set<UUID> seen = new HashSet<>();
        List<UUID> workerIds = new ArrayList<>();
        for (AttendanceDtos.AttendanceEntryRequest entry : entries) {
            if (entry.workerId() == null) {
                throw ApiException.badRequest("VALIDATION_ERROR", "Worker is required");
            }
            if (!seen.add(entry.workerId())) {
                throw ApiException.badRequest("DUPLICATE_WORKER_ATTENDANCE",
                        "A worker can appear only once on an attendance sheet");
            }
            workerIds.add(entry.workerId());
        }
        UUID tenantId = sheet.getTenantId();
        Map<UUID, Worker> workers = workerIds.isEmpty()
                ? Map.of()
                : workerRepository.findByTenantIdAndIdIn(tenantId, workerIds).stream()
                .collect(Collectors.toMap(Worker::getId, Function.identity()));
        Instant now = clock.instant();
        List<WorkerAttendance> next = new ArrayList<>();
        for (AttendanceDtos.AttendanceEntryRequest entry : entries) {
            Worker worker = workers.get(entry.workerId());
            if (worker == null) {
                throw ApiException.notFound("Worker not found");
            }
            boolean newlyAdded = !existingWorkerIds.contains(worker.getId());
            if (newlyAdded && worker.getStatus() != WorkerStatus.ACTIVE) {
                throw ApiException.conflict("WORKER_INACTIVE",
                        "Only active workers can be newly added to an attendance sheet");
            }
            next.add(new WorkerAttendance(
                    UUID.randomUUID(), tenantId, sheet.getId(), worker.getId(),
                    entry.status(), trimToNull(entry.remarks()), now));
        }
        entryRepository.deleteByTenantIdAndAttendanceSheetId(tenantId, sheet.getId());
        entryRepository.flush();
        if (!next.isEmpty()) {
            entryRepository.saveAll(next);
        }
    }

    private Set<UUID> currentWorkerIds(AttendanceSheet sheet) {
        return entriesFor(sheet).stream().map(WorkerAttendance::getWorkerId).collect(Collectors.toSet());
    }

    private List<WorkerAttendance> entriesFor(AttendanceSheet sheet) {
        return entryRepository.findByTenantIdAndAttendanceSheetIdOrderByCreatedAtAsc(
                sheet.getTenantId(), sheet.getId());
    }

    private AttendanceDtos.AttendanceSheetResponse toResponse(AttendanceSheet sheet, boolean includeEntries) {
        Site site = attendanceAccess.requireSite(sheet.getSiteId());
        Project project = projectAccess.requireProject(site.getProjectId());
        List<WorkerAttendance> entries = entriesFor(sheet);
        AttendanceDtos.AttendanceHeadcountSummary summary = AttendanceTotals.summarize(
                sheet.getId(), sheet.getStatus().name(), entries);
        List<AttendanceDtos.WorkerAttendanceResponse> entryResponses = List.of();
        if (includeEntries && !entries.isEmpty()) {
            Map<UUID, Worker> workers = workerRepository.findByTenantIdAndIdIn(
                            sheet.getTenantId(),
                            entries.stream().map(WorkerAttendance::getWorkerId).toList())
                    .stream()
                    .collect(Collectors.toMap(Worker::getId, Function.identity()));
            entryResponses = entries.stream()
                    .map(entry -> toEntryResponse(entry, workers.get(entry.getWorkerId())))
                    .toList();
        }
        return new AttendanceDtos.AttendanceSheetResponse(
                sheet.getId(),
                site.getId(),
                site.getSiteCode(),
                site.getName(),
                project.getId(),
                project.getProjectNumber(),
                project.getName(),
                sheet.getAttendanceDate(),
                sheet.getStatus().name(),
                summary,
                entryResponses,
                sheet.getSubmittedAt(),
                sheet.getSubmittedByMembershipId(),
                memberName(sheet.getSubmittedByMembershipId()),
                sheet.getReviewedAt(),
                sheet.getReviewedByMembershipId(),
                memberName(sheet.getReviewedByMembershipId()),
                sheet.getReviewNote(),
                sheet.getLastReturnedAt(),
                sheet.getLastReturnedByMembershipId(),
                memberName(sheet.getLastReturnedByMembershipId()),
                sheet.getLastReturnNote(),
                sheet.getReturnHistory() == null ? List.of() : List.copyOf(sheet.getReturnHistory()),
                sheet.getCreatedByMembershipId(),
                memberName(sheet.getCreatedByMembershipId()),
                sheet.getUpdatedAt(),
                sheet.getVersion()
        );
    }

    private AttendanceDtos.WorkerAttendanceResponse toEntryResponse(WorkerAttendance entry, Worker worker) {
        if (worker == null) {
            throw ApiException.notFound("Worker not found");
        }
        return new AttendanceDtos.WorkerAttendanceResponse(
                worker.getId(),
                worker.getWorkerCode(),
                worker.getFullName(),
                worker.getEmploymentType().name(),
                worker.getStatus().name(),
                entry.getAttendanceStatus().name(),
                entry.getRemarks()
        );
    }

    private String memberName(UUID membershipId) {
        if (membershipId == null) {
            return null;
        }
        Membership membership = projectAccess.requireMembership(membershipId);
        return membership.getUser().getFullName();
    }

    private Map<String, Object> details(AttendanceSheet sheet, Site site, Map<String, Object> extra) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("attendanceId", sheet.getId().toString());
        details.put("siteId", site.getId().toString());
        details.put("projectId", site.getProjectId().toString());
        details.putAll(extra);
        return details;
    }

    private void ensureSiteOpen(Site site) {
        if (!site.getStatus().allowsNewAssignments()) {
            throw ApiException.conflict("SITE_CLOSED", "This site is closed and cannot take attendance");
        }
    }

    private void ensureEditable(AttendanceSheet sheet) {
        if (!sheet.getStatus().allowsEdits()) {
            throw ApiException.conflict("ATTENDANCE_NOT_EDITABLE", "This attendance sheet can no longer be edited");
        }
    }

    private void ensureVersion(Long provided, long current) {
        if (provided == null || provided != current) {
            throw ApiException.conflict("STALE_VERSION",
                    "This attendance sheet was changed by someone else. Reload and try again.");
        }
    }

    private void ensureUniqueDate(UUID siteId, LocalDate attendanceDate) {
        if (sheetRepository.existsBySiteIdAndAttendanceDate(siteId, attendanceDate)) {
            throw duplicateDate();
        }
    }

    private void ensureNotFuture(LocalDate attendanceDate) {
        if (attendanceDate.isAfter(companyToday())) {
            throw ApiException.badRequest("FUTURE_ATTENDANCE_DATE",
                    "Attendance date cannot be after today in the company timezone");
        }
    }

    private LocalDate companyToday() {
        Company company = companyRepository.findByTenantId(TenantContext.requireTenantId())
                .orElseThrow(() -> ApiException.notFound("Company not found"));
        ZoneId zone;
        try {
            zone = ZoneId.of(company.getTimezone());
        } catch (DateTimeException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Company timezone is invalid");
        }
        return LocalDate.now(clock.withZone(zone));
    }

    private LocalDate requireDate(LocalDate attendanceDate) {
        if (attendanceDate == null) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Attendance date is required");
        }
        return attendanceDate;
    }

    private AttendanceSheetStatus parseSheetStatus(String status) {
        try {
            return AttendanceSheetStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Attendance status is invalid");
        }
    }

    private ApiException duplicateDate() {
        return ApiException.conflict("DUPLICATE_ATTENDANCE_DATE",
                "An attendance sheet already exists for this site on that date");
    }

    private String trimToNull(String value) {
        return blank(value) ? null : value.trim();
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
