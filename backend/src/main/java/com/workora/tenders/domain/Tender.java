package com.workora.tenders.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

@Entity
@Table(name = "tenders")
public class Tender {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "tender_reference", length = 80)
    private String tenderReference;

    @Column(nullable = false, length = 300)
    private String title;

    @Column(length = 8000)
    private String description;

    @Column(name = "issuing_organization", length = 200)
    private String issuingOrganization;

    @Column(length = 200)
    private String department;

    @Column(length = 200)
    private String location;

    @Column(length = 80)
    private String industry;

    @Enumerated(EnumType.STRING)
    @Column(name = "tender_type", nullable = false, length = 32)
    private TenderType tenderType;

    @Column(name = "estimated_value", precision = 18, scale = 2)
    private BigDecimal estimatedValue;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "emd_amount", precision = 18, scale = 2)
    private BigDecimal emdAmount;

    @Column(name = "tender_fee", precision = 18, scale = 2)
    private BigDecimal tenderFee;

    @Column(name = "publication_date")
    private LocalDate publicationDate;

    @Column(name = "document_download_deadline")
    private LocalDate documentDownloadDeadline;

    @Column(name = "clarification_deadline")
    private LocalDate clarificationDeadline;

    @Column(name = "submission_deadline")
    private LocalDate submissionDeadline;

    @Column(name = "opening_date")
    private LocalDate openingDate;

    @Column(name = "expected_completion_period", length = 120)
    private String expectedCompletionPeriod;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private TenderStatus status;

    @Column(name = "internal_notes", length = 4000)
    private String internalNotes;

    @JdbcTypeCode(SqlTypes.JSON)
    @Column(name = "industry_details", nullable = false, columnDefinition = "jsonb")
    private Map<String, Object> industryDetails = new HashMap<>();

    @Column(name = "created_by_membership_id", nullable = false)
    private UUID createdByMembershipId;

    @Column(name = "updated_by_membership_id", nullable = false)
    private UUID updatedByMembershipId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected Tender() {
    }

    public Tender(UUID id, UUID tenantId, String title, TenderType tenderType, String currency,
                  UUID createdByMembershipId, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.title = title;
        this.tenderType = tenderType;
        this.currency = currency;
        this.status = TenderStatus.DRAFT;
        this.industryDetails = new HashMap<>();
        this.createdByMembershipId = createdByMembershipId;
        this.updatedByMembershipId = createdByMembershipId;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public String getTenderReference() {
        return tenderReference;
    }

    public void setTenderReference(String tenderReference) {
        this.tenderReference = tenderReference;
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

    public String getIssuingOrganization() {
        return issuingOrganization;
    }

    public void setIssuingOrganization(String issuingOrganization) {
        this.issuingOrganization = issuingOrganization;
    }

    public String getDepartment() {
        return department;
    }

    public void setDepartment(String department) {
        this.department = department;
    }

    public String getLocation() {
        return location;
    }

    public void setLocation(String location) {
        this.location = location;
    }

    public String getIndustry() {
        return industry;
    }

    public void setIndustry(String industry) {
        this.industry = industry;
    }

    public TenderType getTenderType() {
        return tenderType;
    }

    public void setTenderType(TenderType tenderType) {
        this.tenderType = tenderType;
    }

    public BigDecimal getEstimatedValue() {
        return estimatedValue;
    }

    public void setEstimatedValue(BigDecimal estimatedValue) {
        this.estimatedValue = estimatedValue;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public BigDecimal getEmdAmount() {
        return emdAmount;
    }

    public void setEmdAmount(BigDecimal emdAmount) {
        this.emdAmount = emdAmount;
    }

    public BigDecimal getTenderFee() {
        return tenderFee;
    }

    public void setTenderFee(BigDecimal tenderFee) {
        this.tenderFee = tenderFee;
    }

    public LocalDate getPublicationDate() {
        return publicationDate;
    }

    public void setPublicationDate(LocalDate publicationDate) {
        this.publicationDate = publicationDate;
    }

    public LocalDate getDocumentDownloadDeadline() {
        return documentDownloadDeadline;
    }

    public void setDocumentDownloadDeadline(LocalDate documentDownloadDeadline) {
        this.documentDownloadDeadline = documentDownloadDeadline;
    }

    public LocalDate getClarificationDeadline() {
        return clarificationDeadline;
    }

    public void setClarificationDeadline(LocalDate clarificationDeadline) {
        this.clarificationDeadline = clarificationDeadline;
    }

    public LocalDate getSubmissionDeadline() {
        return submissionDeadline;
    }

    public void setSubmissionDeadline(LocalDate submissionDeadline) {
        this.submissionDeadline = submissionDeadline;
    }

    public LocalDate getOpeningDate() {
        return openingDate;
    }

    public void setOpeningDate(LocalDate openingDate) {
        this.openingDate = openingDate;
    }

    public String getExpectedCompletionPeriod() {
        return expectedCompletionPeriod;
    }

    public void setExpectedCompletionPeriod(String expectedCompletionPeriod) {
        this.expectedCompletionPeriod = expectedCompletionPeriod;
    }

    public TenderStatus getStatus() {
        return status;
    }

    public void setStatus(TenderStatus status) {
        this.status = status;
    }

    public String getInternalNotes() {
        return internalNotes;
    }

    public void setInternalNotes(String internalNotes) {
        this.internalNotes = internalNotes;
    }

    public Map<String, Object> getIndustryDetails() {
        return industryDetails;
    }

    public void setIndustryDetails(Map<String, Object> industryDetails) {
        this.industryDetails = industryDetails == null ? new HashMap<>() : industryDetails;
    }

    public UUID getCreatedByMembershipId() {
        return createdByMembershipId;
    }

    public UUID getUpdatedByMembershipId() {
        return updatedByMembershipId;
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

    public void touch(UUID membershipId, Instant now) {
        this.updatedByMembershipId = membershipId;
        this.updatedAt = now;
    }
}
