package com.workora.sites.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "site_assignments")
public class SiteAssignment {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(name = "site_id", nullable = false)
    private UUID siteId;

    @Column(name = "membership_id", nullable = false)
    private UUID membershipId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private SiteAssignmentRole assignment;

    @Column(name = "starts_at", nullable = false)
    private Instant startsAt;

    @Column(name = "ends_at")
    private Instant endsAt;

    @Column(name = "assigned_by_membership_id", nullable = false)
    private UUID assignedByMembershipId;

    @Column(name = "ended_by_membership_id")
    private UUID endedByMembershipId;

    @Enumerated(EnumType.STRING)
    @Column(name = "end_reason", length = 32)
    private SiteAssignmentEndReason endReason;

    @Column(length = 500)
    private String note;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    protected SiteAssignment() {
    }

    public SiteAssignment(UUID id, UUID tenantId, UUID siteId, UUID membershipId, SiteAssignmentRole assignment,
                          UUID assignedByMembershipId, String note, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.siteId = siteId;
        this.membershipId = membershipId;
        this.assignment = assignment;
        this.startsAt = now;
        this.assignedByMembershipId = assignedByMembershipId;
        this.note = note;
        this.createdAt = now;
    }

    public void end(UUID endedByMembershipId, SiteAssignmentEndReason reason, Instant now) {
        this.endsAt = now;
        this.endedByMembershipId = endedByMembershipId;
        this.endReason = reason;
    }

    public boolean isCurrent() {
        return endsAt == null;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public UUID getSiteId() {
        return siteId;
    }

    public UUID getMembershipId() {
        return membershipId;
    }

    public SiteAssignmentRole getAssignment() {
        return assignment;
    }

    public Instant getStartsAt() {
        return startsAt;
    }

    public Instant getEndsAt() {
        return endsAt;
    }

    public UUID getAssignedByMembershipId() {
        return assignedByMembershipId;
    }

    public UUID getEndedByMembershipId() {
        return endedByMembershipId;
    }

    public SiteAssignmentEndReason getEndReason() {
        return endReason;
    }

    public String getNote() {
        return note;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }
}
