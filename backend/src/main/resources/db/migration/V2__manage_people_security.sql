ALTER TABLE invitations
    ADD COLUMN invited_by_name VARCHAR(200),
    ADD COLUMN delivery_status VARCHAR(32) NOT NULL DEFAULT 'PENDING',
    ADD COLUMN delivery_error VARCHAR(500),
    ADD COLUMN delivery_attempts INTEGER NOT NULL DEFAULT 0,
    ADD COLUMN last_delivery_at TIMESTAMPTZ,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

UPDATE invitations i
SET invited_by_name = u.full_name
FROM users u
WHERE u.id = i.invited_by;

UPDATE invitations
SET invited_by_name = 'Unknown'
WHERE invited_by_name IS NULL;

ALTER TABLE invitations
    ALTER COLUMN invited_by_name SET NOT NULL;

ALTER TABLE invitations
    ADD CONSTRAINT ck_invitations_delivery_status
    CHECK (delivery_status IN ('PENDING', 'SENT', 'FAILED', 'OUTBOX', 'NOT_CONFIGURED'));

CREATE TABLE mail_messages (
    id UUID PRIMARY KEY,
    tenant_id UUID,
    invitation_id UUID,
    recipient VARCHAR(320) NOT NULL,
    subject VARCHAR(200) NOT NULL,
    body TEXT NOT NULL,
    status VARCHAR(32) NOT NULL,
    attempts INTEGER NOT NULL DEFAULT 0,
    last_error VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_mail_messages_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_mail_messages_invitation FOREIGN KEY (invitation_id) REFERENCES invitations (id),
    CONSTRAINT ck_mail_messages_status CHECK (status IN ('PENDING', 'SENT', 'FAILED', 'OUTBOX', 'NOT_CONFIGURED'))
);

CREATE INDEX idx_invitations_pending_expires ON invitations (status, expires_at);
CREATE INDEX idx_mail_messages_status ON mail_messages (status, attempts);
