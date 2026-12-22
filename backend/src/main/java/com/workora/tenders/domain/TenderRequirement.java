package com.workora.tenders.domain;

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
@Table(name = "tender_requirements")
public class TenderRequirement {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "tender_id", nullable = false)
    private UUID tenderId;

    @Column(nullable = false, length = 300)
    private String title;

    @Column(length = 4000)
    private String description;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private TenderRequirementCategory category;

    @Column(nullable = false)
    private boolean mandatory;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private TenderRequirementStatus status;

    @Column(length = 2000)
    private String notes;

    @Column(name = "supporting_document_id")
    private UUID supportingDocumentId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected TenderRequirement() {
    }

    public TenderRequirement(UUID id, UUID tenantId, UUID tenderId, String title,
                             TenderRequirementCategory category, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.tenderId = tenderId;
        this.title = title;
        this.category = category;
        this.mandatory = true;
        this.status = TenderRequirementStatus.NOT_STARTED;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getTenderId() {
        return tenderId;
    }

    public String getTitle() {
        return title;
    }

    public void setTitle(String title) {
        this.title = title;
    }

    public String getDescription() {
        return description;
    }

    public void setDescription(String description) {
        this.description = description;
    }

    public TenderRequirementCategory getCategory() {
        return category;
    }

    public void setCategory(TenderRequirementCategory category) {
        this.category = category;
    }

    public boolean isMandatory() {
        return mandatory;
    }

    public void setMandatory(boolean mandatory) {
        this.mandatory = mandatory;
    }

    public TenderRequirementStatus getStatus() {
        return status;
    }

    public void setStatus(TenderRequirementStatus status) {
        this.status = status;
    }

    public String getNotes() {
        return notes;
    }

    public void setNotes(String notes) {
        this.notes = notes;
    }

    public UUID getSupportingDocumentId() {
        return supportingDocumentId;
    }

    public void setSupportingDocumentId(UUID supportingDocumentId) {
        this.supportingDocumentId = supportingDocumentId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public long getVersion() {
        return version;
    }

    public void touch(Instant now) {
        this.updatedAt = now;
    }
}
