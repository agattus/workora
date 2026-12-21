INSERT INTO permissions (id, code, description) VALUES
    ('33333333-3333-3333-3333-333333333006', 'documents:read', 'View and download documents on accessible records'),
    ('33333333-3333-3333-3333-333333333007', 'documents:write', 'Upload and delete documents on accessible records');

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN ('documents:read', 'documents:write')
WHERE r.code IN ('OWNER', 'ADMIN', 'PROJECT_MANAGER');

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN ('documents:read')
WHERE r.code IN ('ACCOUNTANT', 'SITE_SUPERVISOR');

CREATE TABLE documents (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    entity_type VARCHAR(40) NOT NULL,
    entity_id UUID NOT NULL,
    original_filename VARCHAR(255) NOT NULL,
    object_key VARCHAR(512) NOT NULL,
    content_type VARCHAR(127) NOT NULL,
    size_bytes BIGINT NOT NULL,
    checksum_sha256 VARCHAR(64) NOT NULL,
    category VARCHAR(40) NOT NULL,
    uploaded_by_membership_id UUID NOT NULL,
    status VARCHAR(32) NOT NULL,
    scan_status VARCHAR(32) NOT NULL,
    purge_status VARCHAR(32) NOT NULL,
    version_number INTEGER NOT NULL DEFAULT 1,
    document_family_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    deleted_at TIMESTAMPTZ,
    deleted_by_membership_id UUID,
    failure_reason VARCHAR(200),
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_documents_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_documents_uploaded_by FOREIGN KEY (uploaded_by_membership_id) REFERENCES memberships (id),
    CONSTRAINT fk_documents_deleted_by FOREIGN KEY (deleted_by_membership_id) REFERENCES memberships (id),
    CONSTRAINT ck_documents_entity_type CHECK (entity_type IN (
        'PROJECT', 'CONTRACT', 'TENDER', 'SITE', 'SITE_REPORT', 'INSPECTION',
        'BILL', 'INVOICE', 'PAYMENT', 'BOQ', 'CLIENT'
    )),
    CONSTRAINT ck_documents_category CHECK (category IN (
        'GENERAL', 'CONTRACT', 'DRAWING', 'SPECIFICATION', 'PHOTO', 'CERTIFICATE', 'BOQ', 'INVOICE', 'OTHER'
    )),
    CONSTRAINT ck_documents_status CHECK (status IN ('UPLOADING', 'ACTIVE', 'FAILED', 'DELETED', 'QUARANTINED')),
    CONSTRAINT ck_documents_scan_status CHECK (scan_status IN ('NOT_SCANNED', 'PENDING', 'CLEAN', 'QUARANTINED')),
    CONSTRAINT ck_documents_purge_status CHECK (purge_status IN ('NOT_REQUIRED', 'PENDING', 'PURGED', 'FAILED')),
    CONSTRAINT ck_documents_size CHECK (size_bytes >= 0),
    CONSTRAINT uq_documents_object_key UNIQUE (object_key)
);

CREATE INDEX idx_documents_parent_list ON documents (tenant_id, entity_type, entity_id, status, created_at DESC);
CREATE INDEX idx_documents_tenant_id ON documents (tenant_id, id);
CREATE INDEX idx_documents_purge ON documents (tenant_id, purge_status, status);
CREATE INDEX idx_documents_uploading ON documents (status, updated_at);
