package com.workora.reports.service;

import com.workora.attendance.dto.AttendanceDtos;
import com.workora.attendance.service.AttendanceSummaryReader;
import com.workora.audit.AuditService;
import com.workora.common.api.PageMeta;
import com.workora.common.exception.ApiException;
import com.workora.company.domain.Company;
import com.workora.company.repo.CompanyRepository;
import com.workora.identity.domain.Membership;
import com.workora.projects.domain.Project;
import com.workora.projects.service.ProjectAccess;
import com.workora.reports.domain.DailySiteReport;
import com.workora.reports.domain.DailySiteReportStatus;
import com.workora.reports.dto.DailySiteReportDtos;
import com.workora.reports.repo.DailySiteReportRepository;
import com.workora.sites.domain.Site;
import com.workora.tenant.TenantContext;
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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class DailySiteReportService {

    private final DailySiteReportRepository reportRepository;
    private final DailySiteReportAccess reportAccess;
    private final ProjectAccess projectAccess;
    private final CompanyRepository companyRepository;
    private final AttendanceSummaryReader attendanceSummaryReader;
    private final AuditService auditService;
    private final Clock clock;

    public DailySiteReportService(DailySiteReportRepository reportRepository, DailySiteReportAccess reportAccess,
                                  ProjectAccess projectAccess, CompanyRepository companyRepository,
                                  AttendanceSummaryReader attendanceSummaryReader, AuditService auditService,
                                  Clock clock) {
        this.reportRepository = reportRepository;
        this.reportAccess = reportAccess;
        this.projectAccess = projectAccess;
        this.companyRepository = companyRepository;
        this.attendanceSummaryReader = attendanceSummaryReader;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<DailySiteReportDtos.DailySiteReportResponse> list(int page, int size, String query, String status,
                                                                  UUID siteId, UUID projectId, LocalDate from,
                                                                  LocalDate to, Boolean assignedToMe) {
        if (siteId != null) {
            reportAccess.requireSite(siteId);
        }
        if (projectId != null) {
            projectAccess.requireProject(projectId);
        }
        UUID tenantId = TenantContext.requireTenantId();
        UUID membershipId = TenantContext.require().membershipId();
        boolean seesAll = reportAccess.seesAllProjects();
        boolean mine = Boolean.TRUE.equals(assignedToMe);
        DailySiteReportStatus parsed = blank(status) ? null : parseStatus(status);
        String q = query == null ? "" : query.trim();
        PageRequest pageable = PageRequest.of(page, size, Sort.by("reportDate").descending().and(Sort.by("id")));
        return reportRepository.search(tenantId, membershipId, seesAll, siteId, projectId, parsed, from, to, mine, q,
                        pageable)
                .map(this::toResponse);
    }

    public PageMeta meta(Page<?> page) {
        return new PageMeta(page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public DailySiteReportDtos.DailySiteReportResponse get(UUID id) {
        return toResponse(reportAccess.requireReport(id));
    }

    @Transactional
    public DailySiteReportDtos.DailySiteReportResponse create(UUID siteId, DailySiteReportDtos.SaveDailySiteReportRequest request) {
        Site site = reportAccess.requireLockedSite(siteId);
        reportAccess.requireCanSubmit(site);
        ensureSiteOpen(site);
        LocalDate reportDate = requireDate(request.reportDate());
        ensureNotFuture(reportDate);
        ensureUniqueDate(site.getId(), reportDate, null);
        Instant now = clock.instant();
        UUID actor = TenantContext.require().membershipId();
        DailySiteReport report = new DailySiteReport(
                UUID.randomUUID(), site.getTenantId(), site.getId(), reportDate, actor, now);
        applyDiary(report, request);
        try {
            reportRepository.saveAndFlush(report);
        } catch (DataIntegrityViolationException ex) {
            throw duplicateDate();
        }
        auditService.record("DAILY_REPORT_CREATED", "daily_site_report", report.getId(), details(report, site, Map.of(
                "status", report.getStatus().name(),
                "reportDate", report.getReportDate().toString()
        )));
        return toResponse(report);
    }

    @Transactional
    public DailySiteReportDtos.DailySiteReportResponse update(UUID id, DailySiteReportDtos.SaveDailySiteReportRequest request) {
        DailySiteReport report = reportAccess.requireReport(id);
        Site site = reportAccess.requireSite(report.getSiteId());
        reportAccess.requireCanSubmit(site);
        ensureVersion(request.version(), report.getVersion());
        ensureEditable(report);
        ensureSiteOpen(site);
        LocalDate reportDate = requireDate(request.reportDate());
        ensureNotFuture(reportDate);
        ensureUniqueDate(site.getId(), reportDate, report.getId());
        applyDiary(report, request);
        report.setReportDate(reportDate);
        report.touch(clock.instant());
        try {
            reportRepository.saveAndFlush(report);
        } catch (DataIntegrityViolationException ex) {
            throw duplicateDate();
        }
        auditService.record("DAILY_REPORT_UPDATED", "daily_site_report", report.getId(), details(report, site, Map.of(
                "status", report.getStatus().name(),
                "reportDate", report.getReportDate().toString()
        )));
        return toResponse(report);
    }

    @Transactional
    public DailySiteReportDtos.DailySiteReportResponse submit(UUID id, DailySiteReportDtos.VersionedRequest request) {
        DailySiteReport report = reportAccess.requireLockedReport(id);
        Site site = reportAccess.requireSite(report.getSiteId());
        reportAccess.requireCanSubmit(site);
        ensureVersion(request.version(), report.getVersion());
        if (!report.getStatus().canSubmit()) {
            throw ApiException.conflict("REPORT_NOT_EDITABLE", "This report cannot be submitted in its current status");
        }
        ensureSiteOpen(site);
        if (blank(report.getWorkDone())) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Work done is required before submitting");
        }
        DailySiteReportStatus previous = report.getStatus();
        Instant now = clock.instant();
        UUID actor = TenantContext.require().membershipId();
        report.submit(actor, now);
        reportRepository.saveAndFlush(report);
        String action = previous == DailySiteReportStatus.RETURNED ? "DAILY_REPORT_RESUBMITTED" : "DAILY_REPORT_SUBMITTED";
        auditService.record(action, "daily_site_report", report.getId(), details(report, site, Map.of(
                "status", report.getStatus().name(),
                "previousStatus", previous.name(),
                "reportDate", report.getReportDate().toString()
        )));
        return toResponse(report);
    }

    @Transactional
    public DailySiteReportDtos.DailySiteReportResponse review(UUID id, DailySiteReportDtos.ReviewRequest request) {
        DailySiteReport report = reportAccess.requireReport(id);
        Site site = reportAccess.requireSite(report.getSiteId());
        ensureVersion(request.version(), report.getVersion());
        if (!report.getStatus().canReview()) {
            throw ApiException.conflict("REPORT_NOT_REVIEWABLE", "Only a submitted report can be reviewed");
        }
        Instant now = clock.instant();
        UUID actor = TenantContext.require().membershipId();
        report.review(actor, trimToNull(request.note()), now);
        reportRepository.saveAndFlush(report);
        auditService.record("DAILY_REPORT_REVIEWED", "daily_site_report", report.getId(), details(report, site, Map.of(
                "status", report.getStatus().name(),
                "previousStatus", DailySiteReportStatus.SUBMITTED.name(),
                "reportDate", report.getReportDate().toString()
        )));
        return toResponse(report);
    }

    @Transactional
    public DailySiteReportDtos.DailySiteReportResponse returnReport(UUID id, DailySiteReportDtos.ReturnRequest request) {
        DailySiteReport report = reportAccess.requireReport(id);
        Site site = reportAccess.requireSite(report.getSiteId());
        ensureVersion(request.version(), report.getVersion());
        if (!report.getStatus().canReview()) {
            throw ApiException.conflict("REPORT_NOT_REVIEWABLE", "Only a submitted report can be returned");
        }
        String note = request.note() == null ? "" : request.note().trim();
        if (note.isBlank()) {
            throw ApiException.badRequest("VALIDATION_ERROR", "A return reason is required");
        }
        Instant now = clock.instant();
        UUID actor = TenantContext.require().membershipId();
        report.returnForRevision(actor, note, now);
        reportRepository.saveAndFlush(report);
        auditService.record("DAILY_REPORT_RETURNED", "daily_site_report", report.getId(), details(report, site, Map.of(
                "status", report.getStatus().name(),
                "previousStatus", DailySiteReportStatus.SUBMITTED.name(),
                "reportDate", report.getReportDate().toString()
        )));
        return toResponse(report);
    }

    private void applyDiary(DailySiteReport report, DailySiteReportDtos.SaveDailySiteReportRequest request) {
        report.setWeather(trimToNull(request.weather()));
        report.setWorkDone(trimToNull(request.workDone()));
        report.setPlannedNextDay(trimToNull(request.plannedNextDay()));
        report.setIssues(trimToNull(request.issues()));
        report.setSafetyNotes(trimToNull(request.safetyNotes()));
        report.setLabourCount(request.labourCount());
        report.setStaffCount(request.staffCount());
        report.setVisitorCount(request.visitorCount());
    }

    private DailySiteReportDtos.DailySiteReportResponse toResponse(DailySiteReport report) {
        Site site = reportAccess.requireSite(report.getSiteId());
        Project project = projectAccess.requireProject(site.getProjectId());
        return new DailySiteReportDtos.DailySiteReportResponse(
                report.getId(),
                site.getId(),
                site.getSiteCode(),
                site.getName(),
                project.getId(),
                project.getProjectNumber(),
                project.getName(),
                report.getReportDate(),
                report.getStatus().name(),
                report.getWeather(),
                report.getWorkDone(),
                report.getPlannedNextDay(),
                report.getIssues(),
                report.getSafetyNotes(),
                report.getLabourCount(),
                report.getStaffCount(),
                report.getVisitorCount(),
                report.getSubmittedAt(),
                report.getSubmittedByMembershipId(),
                memberName(report.getSubmittedByMembershipId()),
                report.getReviewedAt(),
                report.getReviewedByMembershipId(),
                memberName(report.getReviewedByMembershipId()),
                report.getReviewNote(),
                report.getLastReturnedAt(),
                report.getLastReturnedByMembershipId(),
                memberName(report.getLastReturnedByMembershipId()),
                report.getLastReturnNote(),
                report.getReturnHistory() == null ? List.of() : List.copyOf(report.getReturnHistory()),
                report.getCreatedByMembershipId(),
                memberName(report.getCreatedByMembershipId()),
                report.getUpdatedAt(),
                report.getVersion(),
                attendanceSummary(report)
        );
    }

    private AttendanceDtos.AttendanceHeadcountSummary attendanceSummary(DailySiteReport report) {
        return attendanceSummaryReader.summaryFor(report.getTenantId(), report.getSiteId(), report.getReportDate())
                .orElse(null);
    }

    private String memberName(UUID membershipId) {
        if (membershipId == null) {
            return null;
        }
        Membership membership = projectAccess.requireMembership(membershipId);
        return membership.getUser().getFullName();
    }

    private Map<String, Object> details(DailySiteReport report, Site site, Map<String, Object> extra) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("reportId", report.getId().toString());
        details.put("siteId", site.getId().toString());
        details.put("projectId", site.getProjectId().toString());
        details.putAll(extra);
        return details;
    }

    private void ensureSiteOpen(Site site) {
        if (!site.getStatus().allowsNewAssignments()) {
            throw ApiException.conflict("SITE_CLOSED", "This site is closed and cannot take daily reports");
        }
    }

    private void ensureEditable(DailySiteReport report) {
        if (!report.getStatus().allowsEdits()) {
            throw ApiException.conflict("REPORT_NOT_EDITABLE", "This report can no longer be edited");
        }
    }

    private void ensureVersion(Long provided, long current) {
        if (provided == null || provided != current) {
            throw ApiException.conflict("STALE_VERSION", "This report was changed by someone else. Reload and try again.");
        }
    }

    private void ensureUniqueDate(UUID siteId, LocalDate reportDate, UUID excludeId) {
        boolean duplicate = excludeId == null
                ? reportRepository.existsBySiteIdAndReportDate(siteId, reportDate)
                : reportRepository.existsBySiteIdAndReportDateAndIdNot(siteId, reportDate, excludeId);
        if (duplicate) {
            throw duplicateDate();
        }
    }

    private void ensureNotFuture(LocalDate reportDate) {
        if (reportDate.isAfter(companyToday())) {
            throw ApiException.badRequest("FUTURE_REPORT_DATE",
                    "Report date cannot be after today in the company timezone");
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

    private LocalDate requireDate(LocalDate reportDate) {
        if (reportDate == null) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Report date is required");
        }
        return reportDate;
    }

    private DailySiteReportStatus parseStatus(String status) {
        try {
            return DailySiteReportStatus.valueOf(status.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Report status is invalid");
        }
    }

    private ApiException duplicateDate() {
        return ApiException.conflict("DUPLICATE_REPORT_DATE", "A report already exists for this site on that date");
    }

    private String trimToNull(String value) {
        return blank(value) ? null : value.trim();
    }

    private boolean blank(String value) {
        return value == null || value.isBlank();
    }
}
