package com.workora.contracts.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;

@Entity
@Table(name = "contracts")
public class Contract {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "project_id", nullable = false)
    private UUID projectId;

    @Column(name = "contract_number", nullable = false, length = 64)
    private String contractNumber;

    @Column(name = "revision_number", nullable = false)
    private int revisionNumber;

    @Column(name = "supersedes_contract_id")
    private UUID supersedesContractId;

    @Column(name = "contract_type", nullable = false, length = 80)
    private String contractType;

    @Column(nullable = false, length = 3)
    private String currency;

    @Column(name = "original_value", nullable = false, precision = 18, scale = 2)
    private BigDecimal originalValue;

    @Column(name = "revised_value", nullable = false, precision = 18, scale = 2)
    private BigDecimal revisedValue;

    @Column(name = "award_date")
    private LocalDate awardDate;

    @Column(name = "commencement_date")
    private LocalDate commencementDate;

    @Column(name = "completion_date")
    private LocalDate completionDate;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private ContractStatus status;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected Contract() {
    }

    public Contract(UUID id, UUID tenantId, UUID projectId, String contractNumber, int revisionNumber, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.projectId = projectId;
        this.contractNumber = contractNumber;
        this.revisionNumber = revisionNumber;
        this.status = ContractStatus.DRAFT;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getProjectId() {
        return projectId;
    }

    public String getContractNumber() {
        return contractNumber;
    }

    public void setContractNumber(String contractNumber) {
        this.contractNumber = contractNumber;
    }

    public int getRevisionNumber() {
        return revisionNumber;
    }

    public UUID getSupersedesContractId() {
        return supersedesContractId;
    }

    public void setSupersedesContractId(UUID supersedesContractId) {
        this.supersedesContractId = supersedesContractId;
    }

    public String getContractType() {
        return contractType;
    }

    public void setContractType(String contractType) {
        this.contractType = contractType;
    }

    public String getCurrency() {
        return currency;
    }

    public void setCurrency(String currency) {
        this.currency = currency;
    }

    public BigDecimal getOriginalValue() {
        return originalValue;
    }

    public void setOriginalValue(BigDecimal originalValue) {
        this.originalValue = originalValue;
    }

    public BigDecimal getRevisedValue() {
        return revisedValue;
    }

    public void setRevisedValue(BigDecimal revisedValue) {
        this.revisedValue = revisedValue;
    }

    public LocalDate getAwardDate() {
        return awardDate;
    }

    public void setAwardDate(LocalDate awardDate) {
        this.awardDate = awardDate;
    }

    public LocalDate getCommencementDate() {
        return commencementDate;
    }

    public void setCommencementDate(LocalDate commencementDate) {
        this.commencementDate = commencementDate;
    }

    public LocalDate getCompletionDate() {
        return completionDate;
    }

    public void setCompletionDate(LocalDate completionDate) {
        this.completionDate = completionDate;
    }

    public ContractStatus getStatus() {
        return status;
    }

    public void setStatus(ContractStatus status) {
        this.status = status;
    }

    public Instant getUpdatedAt() {
        return updatedAt;
    }

    public void touch(Instant now) {
        this.updatedAt = now;
    }

    public long getVersion() {
        return version;
    }

    public boolean commercialFieldsLocked() {
        return status != ContractStatus.DRAFT;
    }
}
