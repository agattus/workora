package com.workora.attendance.service;

import com.workora.attendance.domain.AttendanceSheet;
import com.workora.attendance.repo.AttendanceSheetRepository;
import com.workora.common.exception.ApiException;
import com.workora.identity.domain.RoleCode;
import com.workora.sites.domain.Site;
import com.workora.sites.repo.SiteAssignmentRepository;
import com.workora.sites.service.SiteAccess;
import com.workora.tenant.TenantContext;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class AttendanceAccess {

    private final AttendanceSheetRepository sheetRepository;
    private final SiteAccess siteAccess;
    private final SiteAssignmentRepository assignmentRepository;

    public AttendanceAccess(AttendanceSheetRepository sheetRepository, SiteAccess siteAccess,
                            SiteAssignmentRepository assignmentRepository) {
        this.sheetRepository = sheetRepository;
        this.siteAccess = siteAccess;
        this.assignmentRepository = assignmentRepository;
    }

    public Site requireSite(UUID siteId) {
        return siteAccess.requireSite(siteId);
    }

    public Site requireLockedSite(UUID siteId) {
        return siteAccess.requireLockedSite(siteId);
    }

    public AttendanceSheet requireSheet(UUID sheetId) {
        AttendanceSheet sheet = sheetRepository.findByIdAndTenantId(sheetId, TenantContext.requireTenantId())
                .orElseThrow(() -> ApiException.notFound("Attendance sheet not found"));
        siteAccess.requireSite(sheet.getSiteId());
        return sheet;
    }

    public AttendanceSheet requireLockedSheet(UUID sheetId) {
        UUID tenantId = TenantContext.requireTenantId();
        AttendanceSheet sheet = sheetRepository.findByIdAndTenantId(sheetId, tenantId)
                .orElseThrow(() -> ApiException.notFound("Attendance sheet not found"));
        siteAccess.requireLockedSite(sheet.getSiteId());
        return sheetRepository.findByIdAndTenantId(sheetId, tenantId)
                .orElseThrow(() -> ApiException.notFound("Attendance sheet not found"));
    }

    public void requireCanSubmit(Site site) {
        TenantContext.Snapshot snapshot = TenantContext.require();
        if (!snapshot.hasPermission("attendance:submit")) {
            throw ApiException.forbidden("You do not have permission to submit attendance");
        }
        if (snapshot.role() == RoleCode.SITE_SUPERVISOR
                && !assignmentRepository.existsByTenantIdAndSiteIdAndMembershipIdAndEndsAtIsNull(
                site.getTenantId(), site.getId(), snapshot.membershipId())) {
            throw ApiException.forbidden("ATTENDANCE_SUBMIT_NOT_ALLOWED",
                    "You can only submit attendance for a site you are currently assigned to");
        }
    }

    public boolean seesAllProjects() {
        return siteAccess.seesAllProjects();
    }
}
