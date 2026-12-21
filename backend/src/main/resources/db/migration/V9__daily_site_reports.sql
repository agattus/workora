INSERT INTO permissions (id, code, description) VALUES
    ('33333333-3333-3333-3333-333333333011', 'reports:read', 'View daily site reports on accessible sites'),
    ('33333333-3333-3333-3333-333333333012', 'reports:submit', 'Create, edit, and submit daily site reports'),
    ('33333333-3333-3333-3333-333333333013', 'reports:review', 'Review or return submitted daily site reports');

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN ('reports:read', 'reports:submit', 'reports:review')
WHERE r.code IN ('OWNER', 'ADMIN', 'PROJECT_MANAGER');

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code IN ('reports:read', 'reports:submit')
WHERE r.code = 'SITE_SUPERVISOR';

INSERT INTO role_permissions (role_id, permission_id)
SELECT r.id, p.id
FROM roles r
JOIN permissions p ON p.code = 'reports:read'
WHERE r.code IN ('ACCOUNTANT', 'INVENTORY_MANAGER')
  AND NOT EXISTS (
      SELECT 1 FROM role_permissions rp
      WHERE rp.role_id = r.id AND rp.permission_id = p.id
  );

CREATE TABLE daily_site_reports (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    site_id UUID NOT NULL,
    report_date DATE NOT NULL,
    status VARCHAR(32) NOT NULL,
    weather VARCHAR(80),
    work_done VARCHAR(8000),
    planned_next_day VARCHAR(4000),
    issues VARCHAR(4000),
    safety_notes VARCHAR(4000),
    labour_count INTEGER,
    staff_count INTEGER,
    visitor_count INTEGER,
    submitted_at TIMESTAMPTZ,
    submitted_by_membership_id UUID,
    reviewed_at TIMESTAMPTZ,
    reviewed_by_membership_id UUID,
    review_note VARCHAR(2000),
    last_returned_at TIMESTAMPTZ,
    last_returned_by_membership_id UUID,
    last_return_note VARCHAR(2000),
    return_history JSONB NOT NULL DEFAULT '[]'::jsonb,
    created_by_membership_id UUID NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_daily_site_reports_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT ck_daily_site_reports_status CHECK (
        status IN ('DRAFT', 'SUBMITTED', 'REVIEWED', 'RETURNED')
    ),
    CONSTRAINT ck_daily_site_reports_counts CHECK (
        (labour_count IS NULL OR labour_count >= 0)
        AND (staff_count IS NULL OR staff_count >= 0)
        AND (visitor_count IS NULL OR visitor_count >= 0)
    ),
    CONSTRAINT ck_daily_site_reports_submit CHECK (
        (status = 'DRAFT' AND submitted_at IS NULL AND submitted_by_membership_id IS NULL)
        OR (status IN ('SUBMITTED', 'REVIEWED', 'RETURNED')
            AND submitted_at IS NOT NULL AND submitted_by_membership_id IS NOT NULL)
    ),
    CONSTRAINT ck_daily_site_reports_review CHECK (
        (status IN ('DRAFT', 'SUBMITTED', 'RETURNED')
            AND reviewed_at IS NULL AND reviewed_by_membership_id IS NULL)
        OR (status = 'REVIEWED'
            AND reviewed_at IS NOT NULL AND reviewed_by_membership_id IS NOT NULL)
    ),
    CONSTRAINT ck_daily_site_reports_return CHECK (
        (status = 'DRAFT'
            AND last_returned_at IS NULL
            AND last_returned_by_membership_id IS NULL
            AND last_return_note IS NULL)
        OR (status IN ('SUBMITTED', 'REVIEWED'))
        OR (status = 'RETURNED'
            AND last_returned_at IS NOT NULL
            AND last_returned_by_membership_id IS NOT NULL
            AND last_return_note IS NOT NULL)
    )
);

CREATE UNIQUE INDEX uq_daily_site_reports_tenant_id ON daily_site_reports (tenant_id, id);
CREATE UNIQUE INDEX uq_daily_site_reports_site_date ON daily_site_reports (site_id, report_date);
CREATE INDEX idx_daily_site_reports_tenant_status ON daily_site_reports (tenant_id, status, report_date DESC);
CREATE INDEX idx_daily_site_reports_tenant_site ON daily_site_reports (tenant_id, site_id, report_date DESC);

ALTER TABLE daily_site_reports
    ADD CONSTRAINT fk_daily_site_reports_site_tenant
        FOREIGN KEY (tenant_id, site_id) REFERENCES sites (tenant_id, id);

ALTER TABLE daily_site_reports
    ADD CONSTRAINT fk_daily_site_reports_created_by_tenant
        FOREIGN KEY (tenant_id, created_by_membership_id) REFERENCES memberships (tenant_id, id);

ALTER TABLE daily_site_reports
    ADD CONSTRAINT fk_daily_site_reports_submitted_by_tenant
        FOREIGN KEY (tenant_id, submitted_by_membership_id) REFERENCES memberships (tenant_id, id);

ALTER TABLE daily_site_reports
    ADD CONSTRAINT fk_daily_site_reports_reviewed_by_tenant
        FOREIGN KEY (tenant_id, reviewed_by_membership_id) REFERENCES memberships (tenant_id, id);

ALTER TABLE daily_site_reports
    ADD CONSTRAINT fk_daily_site_reports_returned_by_tenant
        FOREIGN KEY (tenant_id, last_returned_by_membership_id) REFERENCES memberships (tenant_id, id);
