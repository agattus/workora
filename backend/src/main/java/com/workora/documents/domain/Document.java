package com.workora.documents.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "documents")
public class Document {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Enumerated(EnumType.STRING)
    @Column(name = "entity_type", nullable = false, length = 40)
    private DocumentEntityType entityType;

    @Column(name = "entity_id", nullable = false)
    private UUID entityId;

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "object_key", nullable = false, length = 512)
    private String objectKey;

    @Column(name = "content_type", nullable = false, length = 127)
    private String contentType;

    @Column(name = "size_bytes", nullable = false)
    private long sizeBytes;

    @Column(name = "checksum_sha256", nullable = false, length = 64)
    private String checksumSha256;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private DocumentCategory category;

    @Column(name = "uploaded_by_membership_id", nullable = false)
    private UUID uploadedByMembershipId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private DocumentStatus status;

    @Enumerated(EnumType.STRING)
    @Column(name = "scan_status", nullable = false, length = 32)
    private DocumentScanStatus scanStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "purge_status", nullable = false, length = 32)
    private DocumentPurgeStatus purgeStatus;

    @Column(name = "version_number", nullable = false)
    private int versionNumber;

    @Column(name = "document_family_id", nullable = false)
    private UUID documentFamilyId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Column(name = "deleted_at")
    private Instant deletedAt;

    @Column(name = "deleted_by_membership_id")
    private UUID deletedByMembershipId;

    @Column(name = "failure_reason", length = 200)
    private String failureReason;

    @Version
    private long version;

    protected Document() {
    }

    public Document(UUID id, UUID tenantId, DocumentEntityType entityType, UUID entityId, String originalFilename,
                    String objectKey, String contentType, long sizeBytes, String checksumSha256,
                    DocumentCategory category, UUID uploadedByMembershipId, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.entityType = entityType;
        this.entityId = entityId;
        this.originalFilename = originalFilename;
        this.objectKey = objectKey;
        this.contentType = contentType;
        this.sizeBytes = sizeBytes;
        this.checksumSha256 = checksumSha256;
        this.category = category;
        this.uploadedByMembershipId = uploadedByMembershipId;
        this.status = DocumentStatus.UPLOADING;
        this.scanStatus = DocumentScanStatus.NOT_SCANNED;
        this.purgeStatus = DocumentPurgeStatus.NOT_REQUIRED;
        this.versionNumber = 1;
        this.documentFamilyId = id;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public DocumentEntityType getEntityType() {
        return entityType;
    }

    public UUID getEntityId() {
        return entityId;
    }

    public String getOriginalFilename() {
        return originalFilename;
    }

    public String getObjectKey() {
        return objectKey;
    }

    public String getContentType() {
        return contentType;
    }

    public long getSizeBytes() {
        return sizeBytes;
    }

    public String getChecksumSha256() {
        return checksumSha256;
    }

    public DocumentCategory getCategory() {
        return category;
    }

    public UUID getUploadedByMembershipId() {
        return uploadedByMembershipId;
    }

    public DocumentStatus getStatus() {
        return status;
    }

    public DocumentScanStatus getScanStatus() {
        return scanStatus;
    }

    public DocumentPurgeStatus getPurgeStatus() {
        return purgeStatus;
    }

    public int getVersionNumber() {
        return versionNumber;
    }

    public UUID getDocumentFamilyId() {
        return documentFamilyId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public Instant getDeletedAt() {
        return deletedAt;
    }

    public UUID getDeletedByMembershipId() {
        return deletedByMembershipId;
    }

    public String getFailureReason() {
        return failureReason;
    }

    public long getVersion() {
        return version;
    }

    public boolean isDownloadable() {
        return status == DocumentStatus.ACTIVE && scanStatus != DocumentScanStatus.QUARANTINED;
    }

    public void markActive(Instant now) {
        this.status = DocumentStatus.ACTIVE;
        this.purgeStatus = DocumentPurgeStatus.NOT_REQUIRED;
        this.failureReason = null;
        this.updatedAt = now;
    }

    public void markFailed(String reason, Instant now) {
        this.status = DocumentStatus.FAILED;
        this.failureReason = trimReason(reason);
        this.purgeStatus = DocumentPurgeStatus.PENDING;
        this.updatedAt = now;
    }

    public void softDelete(UUID membershipId, Instant now) {
        this.status = DocumentStatus.DELETED;
        this.deletedAt = now;
        this.deletedByMembershipId = membershipId;
        this.purgeStatus = DocumentPurgeStatus.PENDING;
        this.updatedAt = now;
    }

    public void markPurged(Instant now) {
        this.purgeStatus = DocumentPurgeStatus.PURGED;
        this.updatedAt = now;
    }

    public void markPurgeFailed(Instant now) {
        this.purgeStatus = DocumentPurgeStatus.FAILED;
        this.updatedAt = now;
    }

    private String trimReason(String reason) {
        if (reason == null) {
            return "Upload failed";
        }
        return reason.length() > 200 ? reason.substring(0, 200) : reason;
    }
}
