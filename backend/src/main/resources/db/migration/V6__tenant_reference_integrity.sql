ALTER TABLE memberships
    ADD CONSTRAINT uq_memberships_tenant_id UNIQUE (tenant_id, id);

ALTER TABLE clients
    ADD CONSTRAINT uq_clients_tenant_id UNIQUE (tenant_id, id);

ALTER TABLE projects
    ADD CONSTRAINT uq_projects_tenant_id UNIQUE (tenant_id, id);

ALTER TABLE contracts
    ADD CONSTRAINT uq_contracts_tenant_project_id UNIQUE (tenant_id, project_id, id);

ALTER TABLE projects
    ADD CONSTRAINT fk_projects_client_tenant
        FOREIGN KEY (tenant_id, client_id) REFERENCES clients (tenant_id, id);

ALTER TABLE projects
    ADD CONSTRAINT fk_projects_manager_tenant
        FOREIGN KEY (tenant_id, manager_membership_id) REFERENCES memberships (tenant_id, id);

ALTER TABLE project_members
    ADD CONSTRAINT fk_project_members_project_tenant
        FOREIGN KEY (tenant_id, project_id) REFERENCES projects (tenant_id, id);

ALTER TABLE project_members
    ADD CONSTRAINT fk_project_members_membership_tenant
        FOREIGN KEY (tenant_id, membership_id) REFERENCES memberships (tenant_id, id);

ALTER TABLE contracts
    ADD CONSTRAINT fk_contracts_project_tenant
        FOREIGN KEY (tenant_id, project_id) REFERENCES projects (tenant_id, id);

ALTER TABLE contracts
    ADD CONSTRAINT fk_contracts_supersedes_same_project
        FOREIGN KEY (tenant_id, project_id, supersedes_contract_id)
        REFERENCES contracts (tenant_id, project_id, id);
