INSERT INTO permissions (id, code, description) VALUES
    ('33333333-3333-3333-3333-333333333014', 'workforce:read', 'View the company worker register'),
    ('33333333-3333-3333-3333-333333333015', 'workforce:write', 'Create and update workers');

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN ('workforce:read', 'workforce:write')
WHERE r.code IN ('OWNER', 'ADMIN', 'PROJECT_MANAGER');

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'workforce:read'
WHERE r.code IN ('SITE_SUPERVISOR', 'ACCOUNTANT');

CREATE TABLE workers (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    worker_code VARCHAR(64) NOT NULL,
    full_name VARCHAR(200) NOT NULL,
    phone VARCHAR(50),
    email VARCHAR(320),
    designation VARCHAR(120),
    employment_type VARCHAR(32) NOT NULL,
    status VARCHAR(32) NOT NULL,
    joining_date DATE,
    membership_id UUID,
    notes VARCHAR(2000),
    created_by_membership_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_workers_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT ck_workers_employment_type CHECK (
        employment_type IN ('EMPLOYEE', 'CONTRACTOR', 'TEMPORARY')
    ),
    CONSTRAINT ck_workers_status CHECK (status IN ('ACTIVE', 'INACTIVE')),
    CONSTRAINT ck_workers_email CHECK (
        email IS NULL OR email ~* '^[^@]+@[^@]+[.][^@]+$'
    )
);

CREATE UNIQUE INDEX uq_workers_tenant_id ON workers (tenant_id, id);
CREATE UNIQUE INDEX uq_workers_tenant_code_ci ON workers (tenant_id, lower(worker_code));
CREATE UNIQUE INDEX uq_workers_tenant_membership
    ON workers (tenant_id, membership_id)
    WHERE membership_id IS NOT NULL;
CREATE INDEX idx_workers_tenant_status ON workers (tenant_id, status, full_name);

ALTER TABLE workers
    ADD CONSTRAINT fk_workers_created_by_tenant
        FOREIGN KEY (tenant_id, created_by_membership_id) REFERENCES memberships (tenant_id, id);

ALTER TABLE workers
    ADD CONSTRAINT fk_workers_membership_tenant
        FOREIGN KEY (tenant_id, membership_id) REFERENCES memberships (tenant_id, id);
