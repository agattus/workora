package com.workora.documents.service;

import com.workora.audit.AuditService;
import com.workora.common.api.PageMeta;
import com.workora.common.config.WorkoraProperties;
import com.workora.common.exception.ApiException;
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
import com.workora.storage.ObjectStorage;
import com.workora.tenant.TenantContext;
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
import java.util.HexFormat;
import java.util.Map;
import java.util.UUID;

@Service
public class DocumentService {

    private final DocumentRepository documentRepository;
    private final DocumentParentAccess parentAccess;
    private final DocumentFileValidator validator;
    private final DocumentUploadLimiter uploadLimiter;
    private final ObjectStorage objectStorage;
    private final MembershipRepository membershipRepository;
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
        String uploader = membershipRepository.findWithUserAndRole(document.getUploadedByMembershipId())
                .map(Membership::getUser)
                .map(user -> user.getFullName())
                .orElse("Unknown");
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
                document.getVersionNumber()
        );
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
