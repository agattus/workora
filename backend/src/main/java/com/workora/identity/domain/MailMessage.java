package com.workora.identity.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "mail_messages")
public class MailMessage {

    @Id
    private UUID id;

    @Column(name = "tenant_id")
    private UUID tenantId;

    @Column(name = "invitation_id")
    private UUID invitationId;

    @Column(nullable = false, length = 320)
    private String recipient;

    @Column(nullable = false, length = 200)
    private String subject;

    @Column(nullable = false, columnDefinition = "TEXT")
    private String body;

    @Column(nullable = false, length = 32)
    private String status;

    @Column(nullable = false)
    private int attempts;

    @Column(name = "last_error", length = 500)
    private String lastError;

    @Column(name = "created_at", nullable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected MailMessage() {
    }

    public MailMessage(UUID id, UUID tenantId, UUID invitationId, String recipient, String subject, String body, Instant now) {
        this.id = id;
        this.tenantId = tenantId;
        this.invitationId = invitationId;
        this.recipient = recipient;
        this.subject = subject;
        this.body = body;
        this.status = "PENDING";
        this.attempts = 0;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public UUID getId() {
        return id;
    }

    public UUID getInvitationId() {
        return invitationId;
    }

    public String getRecipient() {
        return recipient;
    }

    public String getSubject() {
        return subject;
    }

    public String getBody() {
        return body;
    }

    public String getStatus() {
        return status;
    }

    public int getAttempts() {
        return attempts;
    }

    public String getLastError() {
        return lastError;
    }

    public void mark(String status, String error, Instant now) {
        this.status = status;
        this.lastError = error;
        this.attempts = this.attempts + 1;
        this.updatedAt = now;
    }
}
