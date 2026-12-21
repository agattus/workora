INSERT INTO permissions (id, code, description) VALUES
    ('33333333-3333-3333-3333-333333333008', 'sites:create', 'Create project sites'),
    ('33333333-3333-3333-3333-333333333009', 'sites:write', 'Update site details and status'),
    ('33333333-3333-3333-3333-333333333010', 'sites:assign', 'Assign and end site supervisors and team members');

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN ('sites:create', 'sites:write', 'sites:assign')
WHERE r.code IN ('OWNER', 'ADMIN', 'PROJECT_MANAGER');

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'sites:read'
WHERE r.code = 'PROJECT_MANAGER'
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp
      WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'sites:read'
WHERE r.code IN ('ACCOUNTANT', 'INVENTORY_MANAGER')
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp
      WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );

CREATE TABLE sites (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    project_id UUID NOT NULL,
    name VARCHAR(200) NOT NULL,
    site_code VARCHAR(64) NOT NULL,
    description VARCHAR(4000),
    address_line1 VARCHAR(200),
    address_line2 VARCHAR(200),
    city VARCHAR(100),
    state VARCHAR(100),
    postal_code VARCHAR(32),
    country VARCHAR(100),
    location_label VARCHAR(200),
    latitude NUMERIC(9, 6),
    longitude NUMERIC(9, 6),
    status VARCHAR(32) NOT NULL,
    start_date DATE,
    expected_completion_date DATE,
    created_by_membership_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_sites_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_sites_created_by FOREIGN KEY (created_by_membership_id) REFERENCES memberships (id),
    CONSTRAINT ck_sites_status CHECK (status IN ('PLANNED', 'ACTIVE', 'ON_HOLD', 'COMPLETED', 'CANCELLED')),
    CONSTRAINT ck_sites_dates CHECK (
        start_date IS NULL
        OR expected_completion_date IS NULL
        OR expected_completion_date >= start_date
    ),
    CONSTRAINT ck_sites_latitude CHECK (latitude IS NULL OR (latitude >= -90 AND latitude <= 90)),
    CONSTRAINT ck_sites_longitude CHECK (longitude IS NULL OR (longitude >= -180 AND longitude <= 180)),
    CONSTRAINT ck_sites_coordinates CHECK (
        (latitude IS NULL AND longitude IS NULL)
        OR (latitude IS NOT NULL AND longitude IS NOT NULL)
    )
);

CREATE UNIQUE INDEX uq_sites_tenant_id ON sites (tenant_id, id);
CREATE UNIQUE INDEX uq_sites_project_code_ci ON sites (project_id, lower(site_code));
CREATE INDEX idx_sites_tenant_project ON sites (tenant_id, project_id, status);
CREATE INDEX idx_sites_tenant_status ON sites (tenant_id, status);

ALTER TABLE sites
    ADD CONSTRAINT fk_sites_project_tenant
        FOREIGN KEY (tenant_id, project_id) REFERENCES projects (tenant_id, id);

ALTER TABLE sites
    ADD CONSTRAINT fk_sites_created_by_tenant
        FOREIGN KEY (tenant_id, created_by_membership_id) REFERENCES memberships (tenant_id, id);

CREATE TABLE site_assignments (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    site_id UUID NOT NULL,
    membership_id UUID NOT NULL,
    assignment VARCHAR(32) NOT NULL,
    starts_at TIMESTAMPTZ NOT NULL,
    ends_at TIMESTAMPTZ,
    assigned_by_membership_id UUID NOT NULL,
    ended_by_membership_id UUID,
    end_reason VARCHAR(32),
    note VARCHAR(500),
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_site_assignments_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT ck_site_assignments_role CHECK (assignment IN ('SUPERVISOR', 'MEMBER', 'VIEWER')),
    CONSTRAINT ck_site_assignments_window CHECK (ends_at IS NULL OR ends_at >= starts_at),
    CONSTRAINT ck_site_assignments_end CHECK (
        (ends_at IS NULL AND ended_by_membership_id IS NULL AND end_reason IS NULL)
        OR (ends_at IS NOT NULL AND ended_by_membership_id IS NOT NULL AND end_reason IS NOT NULL)
    ),
    CONSTRAINT ck_site_assignments_reason CHECK (
        end_reason IS NULL
        OR end_reason IN ('REMOVED', 'REASSIGNED', 'ROLE_CHANGED', 'SITE_CLOSED')
    )
);

CREATE UNIQUE INDEX uq_site_assignments_current
    ON site_assignments (site_id, membership_id)
    WHERE ends_at IS NULL;

CREATE INDEX idx_site_assignments_site_current
    ON site_assignments (tenant_id, site_id, ends_at);
CREATE INDEX idx_site_assignments_member
    ON site_assignments (tenant_id, membership_id, ends_at);

ALTER TABLE site_assignments
    ADD CONSTRAINT fk_site_assignments_site_tenant
        FOREIGN KEY (tenant_id, site_id) REFERENCES sites (tenant_id, id);

ALTER TABLE site_assignments
    ADD CONSTRAINT fk_site_assignments_membership_tenant
        FOREIGN KEY (tenant_id, membership_id) REFERENCES memberships (tenant_id, id);

ALTER TABLE site_assignments
    ADD CONSTRAINT fk_site_assignments_assigned_by_tenant
        FOREIGN KEY (tenant_id, assigned_by_membership_id) REFERENCES memberships (tenant_id, id);

ALTER TABLE site_assignments
    ADD CONSTRAINT fk_site_assignments_ended_by_tenant
        FOREIGN KEY (tenant_id, ended_by_membership_id) REFERENCES memberships (tenant_id, id);
