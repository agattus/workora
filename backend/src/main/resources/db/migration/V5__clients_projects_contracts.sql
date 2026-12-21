CREATE TABLE clients (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    display_name VARCHAR(200) NOT NULL,
    contact_name VARCHAR(200),
    email VARCHAR(320),
    phone VARCHAR(50),
    billing_line1 VARCHAR(200),
    billing_line2 VARCHAR(200),
    billing_city VARCHAR(100),
    billing_state VARCHAR(100),
    billing_postal_code VARCHAR(32),
    billing_country VARCHAR(100),
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_clients_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT ck_clients_status CHECK (status IN ('ACTIVE', 'INACTIVE'))
);

CREATE INDEX idx_clients_tenant_status ON clients (tenant_id, status);
CREATE INDEX idx_clients_tenant_name ON clients (tenant_id, display_name);

CREATE TABLE projects (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    client_id UUID NOT NULL,
    project_number VARCHAR(64) NOT NULL,
    name VARCHAR(200) NOT NULL,
    description VARCHAR(4000),
    status VARCHAR(32) NOT NULL,
    manager_membership_id UUID NOT NULL,
    planned_start_date DATE,
    planned_completion_date DATE,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_projects_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_projects_client FOREIGN KEY (client_id) REFERENCES clients (id),
    CONSTRAINT fk_projects_manager FOREIGN KEY (manager_membership_id) REFERENCES memberships (id),
    CONSTRAINT uq_projects_tenant_number UNIQUE (tenant_id, project_number),
    CONSTRAINT ck_projects_status CHECK (status IN ('DRAFT', 'ACTIVE', 'ON_HOLD', 'COMPLETED', 'CLOSED', 'CANCELLED')),
    CONSTRAINT ck_projects_dates CHECK (
        planned_start_date IS NULL
        OR planned_completion_date IS NULL
        OR planned_completion_date >= planned_start_date
    )
);

CREATE INDEX idx_projects_tenant_status ON projects (tenant_id, status);
CREATE INDEX idx_projects_client ON projects (tenant_id, client_id);

CREATE TABLE project_members (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    project_id UUID NOT NULL,
    membership_id UUID NOT NULL,
    assignment VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    CONSTRAINT fk_project_members_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_project_members_project FOREIGN KEY (project_id) REFERENCES projects (id),
    CONSTRAINT fk_project_members_membership FOREIGN KEY (membership_id) REFERENCES memberships (id),
    CONSTRAINT uq_project_members_project_membership UNIQUE (project_id, membership_id),
    CONSTRAINT ck_project_members_assignment CHECK (assignment IN ('MANAGER', 'SUPERVISOR', 'MEMBER', 'VIEWER'))
);

CREATE INDEX idx_project_members_access ON project_members (tenant_id, membership_id, project_id);

CREATE TABLE contracts (
    id UUID PRIMARY KEY,
    tenant_id UUID NOT NULL,
    project_id UUID NOT NULL,
    contract_number VARCHAR(64) NOT NULL,
    revision_number INTEGER NOT NULL,
    supersedes_contract_id UUID,
    contract_type VARCHAR(80) NOT NULL,
    currency VARCHAR(3) NOT NULL,
    original_value NUMERIC(18, 2) NOT NULL,
    revised_value NUMERIC(18, 2) NOT NULL,
    award_date DATE,
    commencement_date DATE,
    completion_date DATE,
    status VARCHAR(32) NOT NULL,
    created_at TIMESTAMPTZ NOT NULL,
    updated_at TIMESTAMPTZ NOT NULL,
    version BIGINT NOT NULL DEFAULT 0,
    CONSTRAINT fk_contracts_tenant FOREIGN KEY (tenant_id) REFERENCES tenants (id),
    CONSTRAINT fk_contracts_project FOREIGN KEY (project_id) REFERENCES projects (id),
    CONSTRAINT fk_contracts_supersedes FOREIGN KEY (supersedes_contract_id) REFERENCES contracts (id),
    CONSTRAINT uq_contracts_revision UNIQUE (project_id, contract_number, revision_number),
    CONSTRAINT ck_contracts_revision CHECK (revision_number >= 1),
    CONSTRAINT ck_contracts_status CHECK (status IN ('DRAFT', 'ACTIVE', 'SUPERSEDED', 'CLOSED', 'CANCELLED')),
    CONSTRAINT ck_contracts_currency CHECK (currency ~ '^[A-Z]{3}$'),
    CONSTRAINT ck_contracts_values CHECK (original_value >= 0 AND revised_value >= 0),
    CONSTRAINT ck_contracts_dates CHECK (
        commencement_date IS NULL
        OR completion_date IS NULL
        OR completion_date >= commencement_date
    )
);

-- revised_value is the billing total. This slice keeps it equal to original_value.
-- Later variations may increase revised_value without rewriting original_value or older revisions.
CREATE UNIQUE INDEX uq_contracts_one_active_revision
    ON contracts (project_id, contract_number)
    WHERE status = 'ACTIVE';

CREATE INDEX idx_contracts_project ON contracts (tenant_id, project_id, status);
