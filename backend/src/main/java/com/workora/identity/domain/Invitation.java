package com.workora.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "invitations")
public class Invitation {

    @Id
    private UUID id;

    @Column(name = "tenant_id", nullable = false)
    private UUID tenantId;

    @Column(nullable = false, length = 320)
    private String email;

    @ManyToOne(fetch = FetchType.EAGER, optional = false)
    @JoinColumn(name = "role_id", nullable = false)
    private Role role;

    @Column(name = "token_hash", nullable = false, length = 64)
    private String tokenHash;

    @Column(name = "invited_by", nullable = false)
    private UUID invitedBy;

    @Column(name = "invited_by_name", nullable = false, length = 200)
    private String invitedByName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 32)
    private InvitationStatus status;

    @Column(name = "expires_at", nullable = false)
    private Instant expiresAt;

    @Column(name = "accepted_at")
    private Instant acceptedAt;

    @Column(name = "delivery_status", nullable = false, length = 32)
    private String deliveryStatus;

    @Column(name = "delivery_error", length = 500)
    private String deliveryError;

    @Column(name = "delivery_attempts", nullable = false)
    private int deliveryAttempts;

    @Column(name = "last_delivery_at")
    private Instant lastDeliveryAt;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    protected Invitation() {
    }

    public Invitation(UUID id, UUID tenantId, String email, Role role, String tokenHash, UUID invitedBy,
                      String invitedByName, Instant expiresAt, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.email = email;
        this.role = role;
        this.tokenHash = tokenHash;
        this.invitedBy = invitedBy;
        this.invitedByName = invitedByName;
        this.status = InvitationStatus.PENDING;
        this.expiresAt = expiresAt;
        this.deliveryStatus = "PENDING";
        this.deliveryAttempts = 0;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getTenantId() {
        return tenantId;
    }

    public String getEmail() {
        return email;
    }

    public Role getRole() {
        return role;
    }

    public String getTokenHash() {
        return tokenHash;
    }

    public UUID getInvitedBy() {
        return invitedBy;
    }

    public String getInvitedByName() {
        return invitedByName;
    }

    public InvitationStatus getStatus() {
        return status;
    }

    public Instant getExpiresAt() {
        return expiresAt;
    }

    public Instant getCreatedAt() {
        return createdAt;
    }

    public String getDeliveryStatus() {
        return deliveryStatus;
    }

    public String getDeliveryError() {
        return deliveryError;
    }

    public int getDeliveryAttempts() {
        return deliveryAttempts;
    }

    public boolean isPending(Instant now) {
        return status == InvitationStatus.PENDING && expiresAt.isAfter(now);
    }

    public void markAccepted(Instant now) {
        this.status = InvitationStatus.ACCEPTED;
        this.acceptedAt = now;
        this.updatedAt = now;
    }

    public void revoke(Instant now) {
        this.status = InvitationStatus.REVOKED;
        this.updatedAt = now;
    }

    public void markExpired(Instant now) {
        this.status = InvitationStatus.EXPIRED;
        this.updatedAt = now;
    }

    public void rotateToken(String tokenHash, Instant expiresAt, Instant now) {
        this.tokenHash = tokenHash;
        this.expiresAt = expiresAt;
        this.status = InvitationStatus.PENDING;
        this.updatedAt = now;
    }

    public void recordDelivery(String status, String error, Instant now) {
        this.deliveryStatus = status;
        this.deliveryError = error;
        this.deliveryAttempts = this.deliveryAttempts + 1;
        this.lastDeliveryAt = now;
        this.updatedAt = now;
    }
}
