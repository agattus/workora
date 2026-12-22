package com.workora.documents.service;

import com.workora.audit.AuditService;
import com.workora.common.api.PageMeta;
import com.workora.common.config.WorkoraProperties;
import com.workora.common.exception.ApiException;
import com.workora.contracts.domain.Contract;
import com.workora.contracts.repo.ContractRepository;
import com.workora.documents.domain.Document;
import com.workora.documents.domain.DocumentCategory;
import com.workora.documents.domain.DocumentEntityType;
import com.workora.documents.domain.DocumentPurgeStatus;
import com.workora.documents.domain.DocumentScanStatus;
import com.workora.documents.domain.DocumentStatus;
import com.workora.documents.dto.DocumentDtos;
import com.workora.documents.repo.DocumentRepository;
import com.workora.documents.validation.DocumentFileValidator;
import com.workora.identity.domain.Membership;
import com.workora.identity.repo.MembershipRepository;
import com.workora.projects.domain.Project;
import com.workora.projects.repo.ProjectRepository;
import com.workora.projects.service.ProjectAccess;
import com.workora.reports.domain.DailySiteReport;
import com.workora.reports.repo.DailySiteReportRepository;
import com.workora.sites.domain.Site;
import com.workora.sites.repo.SiteRepository;
import com.workora.storage.ObjectStorage;
import com.workora.tenant.TenantContext;
import com.workora.tenders.domain.Tender;
import com.workora.tenders.repo.TenderRepository;
import com.workora.tenders.repo.TenderRequirementRepository;
import com.workora.tenders.service.TenderRowLockGate;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
public class DocumentService {

    private final DocumentRepository documentRepository;
    private final DocumentParentAccess parentAccess;
    private final DocumentFileValidator validator;
    private final DocumentUploadLimiter uploadLimiter;
    private final ObjectStorage objectStorage;
    private final MembershipRepository membershipRepository;
    private final ProjectAccess projectAccess;
    private final ProjectRepository projectRepository;
    private final ContractRepository contractRepository;
    private final SiteRepository siteRepository;
    private final DailySiteReportRepository reportRepository;
    private final TenderRepository tenderRepository;
    private final TenderRequirementRepository tenderRequirementRepository;
    private final TenderRowLockGate tenderRowLockGate;
    private final AuditService auditService;
    private final WorkoraProperties properties;
    private final Clock clock;
    private final TransactionTemplate requiresNew;

    public DocumentService(
            DocumentRepository documentRepository,
            DocumentParentAccess parentAccess,
            DocumentFileValidator validator,
            DocumentUploadLimiter uploadLimiter,
            ObjectStorage objectStorage,
            MembershipRepository membershipRepository,
            ProjectAccess projectAccess,
            ProjectRepository projectRepository,
            ContractRepository contractRepository,
            SiteRepository siteRepository,
            DailySiteReportRepository reportRepository,
            TenderRepository tenderRepository,
            TenderRequirementRepository tenderRequirementRepository,
            TenderRowLockGate tenderRowLockGate,
            AuditService auditService,
            WorkoraProperties properties,
            Clock clock,
            PlatformTransactionManager transactionManager
    ) {
        this.documentRepository = documentRepository;
        this.parentAccess = parentAccess;
        this.validator = validator;
        this.uploadLimiter = uploadLimiter;
        this.objectStorage = objectStorage;
        this.membershipRepository = membershipRepository;
        this.projectAccess = projectAccess;
        this.projectRepository = projectRepository;
        this.contractRepository = contractRepository;
        this.siteRepository = siteRepository;
        this.reportRepository = reportRepository;
        this.tenderRepository = tenderRepository;
        this.tenderRequirementRepository = tenderRequirementRepository;
        this.tenderRowLockGate = tenderRowLockGate;
        this.auditService = auditService;
        this.properties = properties;
        this.clock = clock;
        this.requiresNew = new TransactionTemplate(transactionManager);
        this.requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public DocumentDtos.DocumentConfig config() {
        return new DocumentDtos.DocumentConfig(
                properties.getDocuments().getMaxBytes(),
                validator.allowedExtensions(),
                "Files are not scanned for malware yet. scanStatus stays NOT_SCANNED until a scanner is integrated."
        );
    }

    public DocumentDtos.DocumentResponse upload(MultipartFile file, String entityTypeValue, UUID entityId, String categoryValue) {
        TenantContext.Snapshot snapshot = TenantContext.require();
        DocumentEntityType entityType = parseEntityType(entityTypeValue);
        DocumentCategory category = parseCategory(categoryValue);
        parentAccess.requireWritable(entityType, entityId);
        byte[] body = readLimited(file);
        DocumentFileValidator.DetectedFile detected = validator.validate(
                file.getOriginalFilename(), file.getContentType(), body);
        try (AutoCloseable ignored = uploadLimiter.acquire(snapshot.membershipId())) {
            String objectKey = objectStorage.allocateKey(snapshot.tenantId(), "documents", detected.displayName());
            Document row = requiresNew.execute(status -> {
                if (entityType == DocumentEntityType.TENDER) {
                    Tender tender = tenderRepository.lockByIdAndTenantId(entityId, snapshot.tenantId())
                            .orElseThrow(() -> ApiException.notFound("Tender not found"));
                    tenderRowLockGate.afterAcquired(tender.getId());
                    if (!tender.getStatus().allowsChecklistAndDocuments()) {
                        throw ApiException.conflict("TENDER_NOT_EDITABLE",
                                "Documents cannot be changed after this tender is awarded, not awarded, or cancelled");
                    }
                }
                Instant now = clock.instant();
                Document document = new Document(
                        UUID.randomUUID(), snapshot.tenantId(), entityType, entityId, detected.displayName(),
                        objectKey, detected.contentType(), body.length, sha256(body), category,
                        snapshot.membershipId(), now);
                return documentRepository.save(document);
            });
            try {
                objectStorage.put(snapshot.tenantId(), objectKey, new ByteArrayInputStream(body), body.length, detected.contentType());
            } catch (RuntimeException ex) {
                requiresNew.execute(status -> {
                    Document current = documentRepository.findById(row.getId()).orElseThrow();
                    current.markFailed("Storage provider failed", clock.instant());
                    return documentRepository.save(current);
                });
                throw new IllegalStateException("Unable to store file", ex);
            }
            Document saved = requiresNew.execute(status -> {
                Document current = documentRepository.findById(row.getId()).orElseThrow();
                current.markActive(clock.instant());
                return documentRepository.save(current);
            });
            auditService.record("DOCUMENT_UPLOADED", "document", saved.getId(),
                    Map.of("entityType", entityType.name(), "entityId", entityId.toString(),
                            "filename", detected.displayName(), "sizeBytes", body.length));
            return toResponse(saved);
        } catch (ApiException ex) {
            throw ex;
        } catch (Exception ex) {
            throw new IllegalStateException("Unable to upload document", ex);
        }
    }

    @Transactional(readOnly = true)
    public Page<DocumentDtos.DocumentResponse> list(int page, int size, String entityTypeValue, UUID entityId) {
        DocumentEntityType entityType = parseEntityType(entityTypeValue);
        parentAccess.requireAccessible(entityType, entityId);
        PageRequest pageable = PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt")));
        return documentRepository.findByTenantIdAndEntityTypeAndEntityIdAndStatusAndScanStatusNot(
                        TenantContext.requireTenantId(), entityType, entityId, DocumentStatus.ACTIVE,
                        DocumentScanStatus.QUARANTINED, pageable)
                .map(this::toResponse);
    }

    @Transactional(readOnly = true)
    public Page<DocumentDtos.DocumentResponse> listLibrary(int page, int size, String query, String entityTypeValue,
                                                          UUID projectId, LocalDate uploadedFrom, LocalDate uploadedTo,
                                                          String sort) {
        if (projectId != null) {
            projectAccess.requireProject(projectId);
        }
        if (uploadedFrom != null && uploadedTo != null && uploadedFrom.isAfter(uploadedTo)) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Choose an upload date range that starts before it ends");
        }
        Set<DocumentEntityType> types = libraryTypes(entityTypeValue);
        Instant from = uploadedFrom == null ? Instant.EPOCH : uploadedFrom.atStartOfDay(ZoneOffset.UTC).toInstant();
        Instant toExclusive = uploadedTo == null
                ? Instant.parse("9999-12-31T00:00:00Z")
                : uploadedTo.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant();
        String q = query == null ? "" : query.trim();
        PageRequest pageable = PageRequest.of(page, size, librarySort(sort));
        TenantContext.Snapshot snapshot = TenantContext.require();
        Page<Document> result = documentRepository.searchLibrary(
                snapshot.tenantId(), snapshot.membershipId(), projectAccess.seesAllProjects(),
                snapshot.hasPermission("tenders:read"),
                types, projectId, q, from, toExclusive, pageable);
        Map<UUID, DocumentDtos.DocumentResponse> enriched = enrichLibrary(result.getContent());
        return result.map(document -> enriched.getOrDefault(document.getId(), toResponse(document)));
    }

    public PageMeta meta(Page<?> page) {
        return new PageMeta(page.getNumber(), page.getSize(), page.getTotalElements(), page.getTotalPages());
    }

    @Transactional(readOnly = true)
    public DocumentDtos.DocumentResponse get(UUID id) {
        return toResponse(requireVisible(id));
    }

    @Transactional(readOnly = true)
    public DocumentDtos.DocumentDownload download(UUID id) {
        Document document = requireVisible(id);
        if (!document.isDownloadable()) {
            throw ApiException.notFound("Document not found");
        }
        auditService.record("DOCUMENT_DOWNLOADED", "document", document.getId(),
                Map.of("filename", document.getOriginalFilename(), "sizeBytes", document.getSizeBytes()));
        InputStream stream = objectStorage.open(document.getTenantId(), document.getObjectKey());
        return new DocumentDtos.DocumentDownload(
                document.getOriginalFilename(), document.getContentType(), document.getSizeBytes(), stream);
    }

    @Transactional
    public void delete(UUID id) {
        Document document = requireVisible(id);
        parentAccess.requireWritable(document.getEntityType(), document.getEntityId());
        if (document.getEntityType() == DocumentEntityType.TENDER) {
            Tender tender = tenderRepository.lockByIdAndTenantId(
                    document.getEntityId(), TenantContext.requireTenantId())
                    .orElseThrow(() -> ApiException.notFound("Tender not found"));
            tenderRowLockGate.afterAcquired(tender.getId());
            if (!tender.getStatus().allowsChecklistAndDocuments()) {
                throw ApiException.conflict("TENDER_NOT_EDITABLE",
                        "Documents cannot be changed after this tender is awarded, not awarded, or cancelled");
            }
            if (tenderRequirementRepository.existsByTenantIdAndSupportingDocumentId(
                    document.getTenantId(), document.getId())) {
                throw ApiException.conflict("TENDER_DOCUMENT_LINKED",
                        "This document is linked to a tender eligibility item. Unlink it before deleting.");
            }
        }
        Instant now = clock.instant();
        document.softDelete(TenantContext.require().membershipId(), now);
        documentRepository.save(document);
        try {
            objectStorage.delete(document.getTenantId(), document.getObjectKey());
            document.markPurged(now);
        } catch (RuntimeException ex) {
            document.markPurgeFailed(now);
        }
        documentRepository.save(document);
        auditService.record("DOCUMENT_DELETED", "document", document.getId(),
                Map.of("filename", document.getOriginalFilename(), "sizeBytes", document.getSizeBytes()));
    }

    @Transactional
    public void sweep() {
        Instant cutoff = clock.instant().minusSeconds(properties.getDocuments().getStaleUploadMinutes() * 60L);
        for (Document document : documentRepository.findByStatusAndUpdatedAtBefore(DocumentStatus.UPLOADING, cutoff)) {
            boolean present = objectStorage.exists(document.getTenantId(), document.getObjectKey());
            if (present) {
                document.markActive(clock.instant());
            } else {
                document.markFailed("Upload did not complete", clock.instant());
            }
            documentRepository.save(document);
        }
        for (Document document : documentRepository.findByPurgeStatus(DocumentPurgeStatus.PENDING)) {
            try {
                objectStorage.delete(document.getTenantId(), document.getObjectKey());
                document.markPurged(clock.instant());
            } catch (RuntimeException ex) {
                document.markPurgeFailed(clock.instant());
            }
            documentRepository.save(document);
        }
    }

    private Document requireVisible(UUID id) {
        Document document = documentRepository.findByIdAndTenantId(id, TenantContext.requireTenantId())
                .orElseThrow(() -> ApiException.notFound("Document not found"));
        parentAccess.requireAccessible(document.getEntityType(), document.getEntityId());
        if (document.getStatus() != DocumentStatus.ACTIVE
                || document.getScanStatus() == DocumentScanStatus.QUARANTINED
                || document.getStatus() == DocumentStatus.QUARANTINED) {
            throw ApiException.notFound("Document not found");
        }
        return document;
    }

    private DocumentDtos.DocumentResponse toResponse(Document document) {
        return toResponse(document, uploaderName(document.getUploadedByMembershipId()), null, null, null, null);
    }

    private DocumentDtos.DocumentResponse toResponse(Document document, String uploader, UUID projectId,
                                                     String projectName, String projectNumber, String relatedName) {
        return new DocumentDtos.DocumentResponse(
                document.getId(),
                document.getOriginalFilename(),
                document.getContentType(),
                document.getSizeBytes(),
                document.getCategory(),
                document.getEntityType(),
                document.getEntityId(),
                uploader,
                document.getCreatedAt(),
                document.getStatus(),
                document.getScanStatus(),
                document.getVersionNumber(),
                projectId,
                projectName,
                projectNumber,
                relatedName
        );
    }

    private Map<UUID, DocumentDtos.DocumentResponse> enrichLibrary(List<Document> documents) {
        Map<UUID, DocumentDtos.DocumentResponse> mapped = new HashMap<>();
        if (documents.isEmpty()) {
            return mapped;
        }
        UUID tenantId = TenantContext.requireTenantId();
        Set<UUID> projectIds = new HashSet<>();
        Set<UUID> contractIds = new HashSet<>();
        Set<UUID> siteIds = new HashSet<>();
        Set<UUID> reportIds = new HashSet<>();
        Set<UUID> tenderIds = new HashSet<>();
        Set<UUID> uploaderIds = new HashSet<>();
        for (Document document : documents) {
            uploaderIds.add(document.getUploadedByMembershipId());
            switch (document.getEntityType()) {
                case PROJECT -> projectIds.add(document.getEntityId());
                case CONTRACT -> contractIds.add(document.getEntityId());
                case SITE -> siteIds.add(document.getEntityId());
                case SITE_REPORT -> reportIds.add(document.getEntityId());
                case TENDER -> tenderIds.add(document.getEntityId());
                default -> {
                }
            }
        }
        Map<UUID, Contract> contracts = byId(load(contractIds, ids -> contractRepository.findByTenantIdAndIdIn(tenantId, ids)), Contract::getId);
        Map<UUID, DailySiteReport> reports = byId(load(reportIds, ids -> reportRepository.findByTenantIdAndIdIn(tenantId, ids)), DailySiteReport::getId);
        Map<UUID, Tender> tenders = byId(load(tenderIds, ids -> tenderRepository.findByTenantIdAndIdIn(tenantId, ids)), Tender::getId);
        for (Contract contract : contracts.values()) {
            projectIds.add(contract.getProjectId());
        }
        for (DailySiteReport report : reports.values()) {
            siteIds.add(report.getSiteId());
        }
        Map<UUID, Site> sites = byId(load(siteIds, ids -> siteRepository.findByTenantIdAndIdIn(tenantId, ids)), Site::getId);
        for (Site site : sites.values()) {
            projectIds.add(site.getProjectId());
        }
        Map<UUID, Project> projects = byId(load(projectIds, ids -> projectRepository.findByTenantIdAndIdIn(tenantId, ids)), Project::getId);
        Map<UUID, String> uploaders = new HashMap<>();
        if (!uploaderIds.isEmpty()) {
            for (Membership membership : membershipRepository.findWithUserByIdIn(uploaderIds)) {
                uploaders.put(membership.getId(), membership.getUser() == null ? "Unknown" : membership.getUser().getFullName());
            }
        }
        for (Document document : documents) {
            Project project = null;
            String relatedName = null;
            switch (document.getEntityType()) {
                case PROJECT -> {
                    project = projects.get(document.getEntityId());
                    relatedName = project == null ? null : project.getName();
                }
                case CONTRACT -> {
                    Contract contract = contracts.get(document.getEntityId());
                    if (contract != null) {
                        project = projects.get(contract.getProjectId());
                        relatedName = contract.getContractNumber();
                    }
                }
                case SITE -> {
                    Site site = sites.get(document.getEntityId());
                    if (site != null) {
                        project = projects.get(site.getProjectId());
                        relatedName = siteLabel(site);
                    }
                }
                case SITE_REPORT -> {
                    DailySiteReport report = reports.get(document.getEntityId());
                    Site site = report == null ? null : sites.get(report.getSiteId());
                    if (site != null) {
                        project = projects.get(site.getProjectId());
                    }
                    if (report != null) {
                        relatedName = site == null
                                ? report.getReportDate().toString()
                                : site.getSiteCode() + " · " + report.getReportDate();
                    }
                }
                case TENDER -> {
                    Tender tender = tenders.get(document.getEntityId());
                    if (tender != null) {
                        relatedName = tender.getTenderReference() == null
                                ? tender.getTitle()
                                : tender.getTenderReference() + " · " + tender.getTitle();
                    }
                }
                default -> {
                }
            }
            mapped.put(document.getId(), toResponse(
                    document,
                    uploaders.getOrDefault(document.getUploadedByMembershipId(), "Unknown"),
                    project == null ? null : project.getId(),
                    project == null ? null : project.getName(),
                    project == null ? null : project.getProjectNumber(),
                    relatedName
            ));
        }
        return mapped;
    }

    private Set<DocumentEntityType> libraryTypes(String entityTypeValue) {
        boolean canReadTenders = TenantContext.require().hasPermission("tenders:read");
        if (entityTypeValue == null || entityTypeValue.isBlank()) {
            EnumSet<DocumentEntityType> types = EnumSet.copyOf(DocumentParentAccess.IMPLEMENTED);
            if (!canReadTenders) {
                types.remove(DocumentEntityType.TENDER);
            }
            return types;
        }
        DocumentEntityType entityType = parseEntityType(entityTypeValue);
        if (!DocumentParentAccess.IMPLEMENTED.contains(entityType)
                || (entityType == DocumentEntityType.TENDER && !canReadTenders)) {
            throw ApiException.badRequest("ENTITY_TYPE_UNAVAILABLE", "Documents cannot be attached to that record yet");
        }
        return EnumSet.of(entityType);
    }

    private Sort librarySort(String sort) {
        String value = sort == null || sort.isBlank() ? "newest" : sort.trim().toLowerCase();
        if ("oldest".equals(value)) {
            return Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("id"));
        }
        if ("newest".equals(value)) {
            return Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"));
        }
        throw ApiException.badRequest("VALIDATION_ERROR", "Choose newest or oldest sort order");
    }

    private String uploaderName(UUID membershipId) {
        return membershipRepository.findWithUserAndRole(membershipId)
                .map(Membership::getUser)
                .map(user -> user.getFullName())
                .orElse("Unknown");
    }

    private String siteLabel(Site site) {
        return site.getSiteCode() + " · " + site.getName();
    }

    private <T> List<T> load(Set<UUID> ids, Function<Collection<UUID>, List<T>> loader) {
        if (ids.isEmpty()) {
            return List.of();
        }
        return loader.apply(ids);
    }

    private <T> Map<UUID, T> byId(List<T> items, Function<T, UUID> id) {
        return items.stream().collect(Collectors.toMap(id, Function.identity()));
    }

    private byte[] readLimited(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.badRequest("FILE_REQUIRED", "Choose a file to upload");
        }
        long max = properties.getDocuments().getMaxBytes();
        try (InputStream stream = file.getInputStream()) {
            byte[] data = stream.readNBytes((int) Math.min(max + 1, Integer.MAX_VALUE));
            if (data.length == 0) {
                throw ApiException.badRequest("FILE_REQUIRED", "Choose a file to upload");
            }
            if (data.length > max) {
                throw ApiException.badRequest("FILE_TOO_LARGE", "This file is larger than the allowed upload size");
            }
            return data;
        } catch (ApiException ex) {
            throw ex;
        } catch (IOException ex) {
            throw ApiException.badRequest("FILE_REQUIRED", "The file could not be read");
        }
    }

    private String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is required", ex);
        }
    }

    private DocumentEntityType parseEntityType(String value) {
        try {
            return DocumentEntityType.valueOf(value == null ? "" : value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Choose the record this document belongs to");
        }
    }

    private DocumentCategory parseCategory(String value) {
        if (value == null || value.isBlank()) {
            return DocumentCategory.GENERAL;
        }
        try {
            return DocumentCategory.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw ApiException.badRequest("VALIDATION_ERROR", "Choose a valid document category");
        }
    }
}
