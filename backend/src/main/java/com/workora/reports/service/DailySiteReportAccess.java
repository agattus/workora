package com.workora.reports.service;

import com.workora.common.exception.ApiException;
import com.workora.identity.domain.RoleCode;
import com.workora.reports.domain.DailySiteReport;
import com.workora.reports.repo.DailySiteReportRepository;
import com.workora.sites.domain.Site;
import com.workora.sites.repo.SiteAssignmentRepository;
import com.workora.sites.service.SiteAccess;
import com.workora.tenant.TenantContext;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class DailySiteReportAccess {

    private final DailySiteReportRepository reportRepository;
    private final SiteAccess siteAccess;
    private final SiteAssignmentRepository assignmentRepository;

    public DailySiteReportAccess(DailySiteReportRepository reportRepository, SiteAccess siteAccess,
                                 SiteAssignmentRepository assignmentRepository) {
        this.reportRepository = reportRepository;
        this.siteAccess = siteAccess;
        this.assignmentRepository = assignmentRepository;
    }

    public Site requireSite(UUID siteId) {
        return siteAccess.requireSite(siteId);
    }

    public Site requireLockedSite(UUID siteId) {
        return siteAccess.requireLockedSite(siteId);
    }

    public DailySiteReport requireReport(UUID reportId) {
        DailySiteReport report = reportRepository.findByIdAndTenantId(reportId, TenantContext.requireTenantId())
                .orElseThrow(() -> ApiException.notFound("Daily site report not found"));
        siteAccess.requireSite(report.getSiteId());
        return report;
    }

    public DailySiteReport requireLockedReport(UUID reportId) {
        UUID tenantId = TenantContext.requireTenantId();
        DailySiteReport report = reportRepository.findByIdAndTenantId(reportId, tenantId)
                .orElseThrow(() -> ApiException.notFound("Daily site report not found"));
        siteAccess.requireLockedSite(report.getSiteId());
        return reportRepository.findByIdAndTenantId(reportId, tenantId)
                .orElseThrow(() -> ApiException.notFound("Daily site report not found"));
    }

    public void requireCanSubmit(Site site) {
        TenantContext.Snapshot snapshot = TenantContext.require();
        if (!snapshot.hasPermission("reports:submit")) {
            throw ApiException.forbidden("You do not have permission to submit daily site reports");
        }
        if (snapshot.role() == RoleCode.SITE_SUPERVISOR
                && !assignmentRepository.existsByTenantIdAndSiteIdAndMembershipIdAndEndsAtIsNull(
                site.getTenantId(), site.getId(), snapshot.membershipId())) {
            throw ApiException.forbidden("REPORT_SUBMIT_NOT_ALLOWED",
                    "You can only submit a report for a site you are currently assigned to");
        }
    }

    public boolean seesAllProjects() {
        return siteAccess.seesAllProjects();
    }
}
