package com.workora.documents.service;

import com.workora.common.exception.ApiException;
import com.workora.contracts.domain.Contract;
import com.workora.contracts.repo.ContractRepository;
import com.workora.documents.domain.DocumentEntityType;
import com.workora.projects.service.ProjectAccess;
import com.workora.reports.domain.DailySiteReport;
import com.workora.reports.repo.DailySiteReportRepository;
import com.workora.reports.service.DailySiteReportAccess;
import com.workora.sites.domain.Site;
import com.workora.sites.repo.SiteRepository;
import com.workora.sites.service.SiteAccess;
import com.workora.tenant.TenantContext;
import com.workora.tenders.domain.Tender;
import com.workora.tenders.service.TenderAccess;
import org.springframework.stereotype.Component;

import java.util.Collections;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;

@Component
public class DocumentParentAccess {

    public static final Set<DocumentEntityType> IMPLEMENTED = Collections.unmodifiableSet(EnumSet.of(
            DocumentEntityType.PROJECT, DocumentEntityType.CONTRACT, DocumentEntityType.SITE,
            DocumentEntityType.SITE_REPORT, DocumentEntityType.TENDER));

    private final ProjectAccess projectAccess;
    private final ContractRepository contractRepository;
    private final SiteRepository siteRepository;
    private final SiteAccess siteAccess;
    private final DailySiteReportRepository reportRepository;
    private final DailySiteReportAccess reportAccess;
    private final TenderAccess tenderAccess;

    public DocumentParentAccess(ProjectAccess projectAccess, ContractRepository contractRepository,
                                SiteRepository siteRepository, SiteAccess siteAccess,
                                DailySiteReportRepository reportRepository, DailySiteReportAccess reportAccess,
                                TenderAccess tenderAccess) {
        this.projectAccess = projectAccess;
        this.contractRepository = contractRepository;
        this.siteRepository = siteRepository;
        this.siteAccess = siteAccess;
        this.reportRepository = reportRepository;
        this.reportAccess = reportAccess;
        this.tenderAccess = tenderAccess;
    }

    public void requireAccessible(DocumentEntityType entityType, UUID entityId) {
        requireParent(entityType, entityId);
    }

    public void requireWritable(DocumentEntityType entityType, UUID entityId) {
        Parent parent = requireParent(entityType, entityId);
        if (entityType == DocumentEntityType.SITE_REPORT) {
            if (!parent.report().getStatus().allowsAttachments()) {
                throw ApiException.conflict("REPORT_NOT_EDITABLE",
                        "Photos cannot be changed after this report is submitted or reviewed");
            }
            reportAccess.requireCanSubmit(parent.site());
            return;
        }
        if (entityType == DocumentEntityType.TENDER) {
            if (!parent.tender().getStatus().allowsChecklistAndDocuments()) {
                throw ApiException.conflict("TENDER_NOT_EDITABLE",
                        "Documents cannot be changed after this tender is awarded, not awarded, or cancelled");
            }
            if (!TenantContext.require().hasPermission("tenders:write")
                    || !TenantContext.require().hasPermission("documents:write")) {
                throw ApiException.forbidden("DOCUMENT_WRITE_NOT_ALLOWED",
                        "You do not have permission to change documents on that record");
            }
            return;
        }
        if (!TenantContext.require().hasPermission("documents:write")) {
            throw ApiException.forbidden("DOCUMENT_WRITE_NOT_ALLOWED",
                    "You do not have permission to change documents on that record");
        }
    }

    private Parent requireParent(DocumentEntityType entityType, UUID entityId) {
        if (entityType == null || entityId == null) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Choose the record this document belongs to");
        }
        if (!IMPLEMENTED.contains(entityType)) {
            throw ApiException.badRequest("ENTITY_TYPE_UNAVAILABLE", "Documents cannot be attached to that record yet");
        }
        if (entityType == DocumentEntityType.PROJECT) {
            projectAccess.requireProject(entityId);
            return new Parent(null, null, null);
        }
        if (entityType == DocumentEntityType.SITE) {
            Site site = siteRepository.findByIdAndTenantId(entityId, TenantContext.requireTenantId())
                    .orElseThrow(() -> ApiException.notFound("Document not found"));
            projectAccess.requireProject(site.getProjectId());
            return new Parent(site, null, null);
        }
        if (entityType == DocumentEntityType.SITE_REPORT) {
            DailySiteReport report = reportRepository.findByIdAndTenantId(entityId, TenantContext.requireTenantId())
                    .orElseThrow(() -> ApiException.notFound("Document not found"));
            Site site = siteAccess.requireSite(report.getSiteId());
            return new Parent(site, report, null);
        }
        if (entityType == DocumentEntityType.TENDER) {
            if (!TenantContext.require().hasPermission("tenders:read")) {
                throw ApiException.notFound("Document not found");
            }
            Tender tender = tenderAccess.requireTender(entityId);
            return new Parent(null, null, tender);
        }
        Contract contract = contractRepository.findByIdAndTenantId(entityId, TenantContext.requireTenantId())
                .orElseThrow(() -> ApiException.notFound("Document not found"));
        projectAccess.requireProject(contract.getProjectId());
        return new Parent(null, null, null);
    }

    private record Parent(Site site, DailySiteReport report, Tender tender) {
    }
}
