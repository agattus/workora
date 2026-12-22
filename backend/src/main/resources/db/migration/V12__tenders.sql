insert into permissions (id, code, description)
values
    ('33333333-3333-3333-3333-333333333019', 'tenders:read', 'View tenders, eligibility checklists, and tender documents'),
    ('33333333-3333-3333-3333-333333333020', 'tenders:write', 'Create and update tenders and eligibility checklists'),
    ('33333333-3333-3333-3333-333333333021', 'tenders:manage_status', 'Change tender lifecycle status, including explicit reopen')
on conflict (id) do nothing;

insert into role_permissions (role_id, permission_id)
select r.id, p.id
from roles r
         join permissions p on p.code in ('tenders:read', 'tenders:write', 'tenders:manage_status')
where r.code in ('OWNER', 'ADMIN', 'PROJECT_MANAGER')
on conflict do nothing;

insert into role_permissions (role_id, permission_id)
select r.id, p.id
from roles r
         join permissions p on p.code = 'tenders:read'
where r.code = 'ACCOUNTANT'
on conflict do nothing;

alter table documents
    add constraint uq_documents_tenant_id unique (tenant_id, id);

alter table documents drop constraint ck_documents_category;
alter table documents
    add constraint ck_documents_category check (category in (
        'GENERAL', 'CONTRACT', 'DRAWING', 'SPECIFICATION', 'PHOTO', 'CERTIFICATE', 'BOQ', 'INVOICE', 'OTHER',
        'TENDER', 'CORRIGENDUM', 'ELIGIBILITY', 'SUPPORTING'
    ));

create table tenders (
    id uuid primary key,
    tenant_id uuid not null,
    tender_reference varchar(80),
    title varchar(300) not null,
    description varchar(8000),
    issuing_organization varchar(200),
    department varchar(200),
    location varchar(200),
    industry varchar(80),
    tender_type varchar(32) not null,
    estimated_value numeric(18, 2),
    currency varchar(3) not null,
    emd_amount numeric(18, 2),
    tender_fee numeric(18, 2),
    publication_date date,
    document_download_deadline date,
    clarification_deadline date,
    submission_deadline date,
    opening_date date,
    expected_completion_period varchar(120),
    status varchar(32) not null,
    internal_notes varchar(4000),
    industry_details jsonb not null default '{}'::jsonb,
    created_by_membership_id uuid not null,
    updated_by_membership_id uuid not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    version bigint not null default 0,
    constraint fk_tenders_tenant
        foreign key (tenant_id) references tenants (id),
    constraint fk_tenders_created_by
        foreign key (tenant_id, created_by_membership_id) references memberships (tenant_id, id),
    constraint fk_tenders_updated_by
        foreign key (tenant_id, updated_by_membership_id) references memberships (tenant_id, id),
    constraint ck_tenders_type
        check (tender_type in ('OPEN', 'LIMITED', 'SINGLE', 'EOI', 'RFP', 'RFQ', 'OTHER')),
    constraint ck_tenders_status
        check (status in (
            'DRAFT', 'UNDER_REVIEW', 'READY_TO_SUBMIT', 'SUBMITTED', 'AWARDED', 'NOT_AWARDED', 'CANCELLED'
        )),
    constraint ck_tenders_estimated_value check (estimated_value is null or estimated_value >= 0),
    constraint ck_tenders_emd_amount check (emd_amount is null or emd_amount >= 0),
    constraint ck_tenders_tender_fee check (tender_fee is null or tender_fee >= 0)
);

alter table tenders
    add constraint uq_tenders_tenant_id unique (tenant_id, id);

create unique index uq_tenders_tenant_reference_ci
    on tenders (tenant_id, lower(tender_reference))
    where tender_reference is not null;

create index idx_tenders_tenant_status
    on tenders (tenant_id, status, submission_deadline);

create index idx_tenders_tenant_deadline
    on tenders (tenant_id, submission_deadline);

create index idx_tenders_tenant_updated
    on tenders (tenant_id, updated_at desc);

create table tender_status_history (
    id uuid primary key,
    tenant_id uuid not null,
    tender_id uuid not null,
    from_status varchar(32),
    to_status varchar(32) not null,
    reopen boolean not null default false,
    reason varchar(2000),
    actor_membership_id uuid not null,
    created_at timestamptz not null,
    constraint fk_tender_status_history_tenant
        foreign key (tenant_id) references tenants (id),
    constraint fk_tender_status_history_tender
        foreign key (tenant_id, tender_id) references tenders (tenant_id, id),
    constraint fk_tender_status_history_actor
        foreign key (tenant_id, actor_membership_id) references memberships (tenant_id, id),
    constraint ck_tender_status_history_to
        check (to_status in (
            'DRAFT', 'UNDER_REVIEW', 'READY_TO_SUBMIT', 'SUBMITTED', 'AWARDED', 'NOT_AWARDED', 'CANCELLED'
        ))
);

create index idx_tender_status_history_tender
    on tender_status_history (tenant_id, tender_id, created_at);

create table tender_requirements (
    id uuid primary key,
    tenant_id uuid not null,
    tender_id uuid not null,
    title varchar(300) not null,
    description varchar(4000),
    category varchar(40) not null,
    mandatory boolean not null default true,
    status varchar(32) not null,
    notes varchar(2000),
    supporting_document_id uuid,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    version bigint not null default 0,
    constraint fk_tender_requirements_tenant
        foreign key (tenant_id) references tenants (id),
    constraint fk_tender_requirements_tender
        foreign key (tenant_id, tender_id) references tenders (tenant_id, id),
    constraint fk_tender_requirements_document
        foreign key (tenant_id, supporting_document_id) references documents (tenant_id, id),
    constraint ck_tender_requirements_category
        check (category in (
            'TECHNICAL', 'SIMILAR_WORK', 'FINANCIAL_TURNOVER', 'EMD', 'CERTIFICATES',
            'STATUTORY', 'DECLARATIONS', 'OTHER'
        )),
    constraint ck_tender_requirements_status
        check (status in ('NOT_STARTED', 'IN_PROGRESS', 'SATISFIED', 'NOT_APPLICABLE'))
);

create index idx_tender_requirements_tender
    on tender_requirements (tenant_id, tender_id, created_at);
