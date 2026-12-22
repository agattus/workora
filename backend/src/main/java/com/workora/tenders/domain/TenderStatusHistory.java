package com.workora.tenders.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "tender_status_history")
public class TenderStatusHistory {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "tender_id", nullable = false)
    private UUID tenderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "from_status", length = 32)
    private TenderStatus fromStatus;

    @Enumerated(EnumType.STRING)
    @Column(name = "to_status", nullable = false, length = 32)
    private TenderStatus toStatus;

    @Column(nullable = false)
    private boolean reopen;

    @Column(length = 2000)
    private String reason;

    @Column(name = "actor_membership_id", nullable = false)
    private UUID actorMembershipId;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected TenderStatusHistory() {
    }

    public TenderStatusHistory(UUID id, UUID tenantId, UUID tenderId, TenderStatus fromStatus, TenderStatus toStatus,
                               boolean reopen, String reason, UUID actorMembershipId, Instant createdAt) {
        this.id = id;
        this.tenantId = tenantId;
        this.tenderId = tenderId;
        this.fromStatus = fromStatus;
        this.toStatus = toStatus;
        this.reopen = reopen;
        this.reason = reason;
        this.actorMembershipId = actorMembershipId;
        this.createdAt = createdAt;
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

    public TenderStatus getFromStatus() {
        return fromStatus;
    }

    public TenderStatus getToStatus() {
        return toStatus;
    }

    public boolean isReopen() {
        return reopen;
    }

    public String getReason() {
        return reason;
    }

    public UUID getActorMembershipId() {
        return actorMembershipId;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
