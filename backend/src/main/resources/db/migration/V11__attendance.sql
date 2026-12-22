insert into permissions (id, code, description)
values
    ('33333333-3333-3333-3333-333333333016', 'attendance:read', 'Read named worker attendance'),
    ('33333333-3333-3333-3333-333333333017', 'attendance:submit', 'Create and submit named worker attendance'),
    ('33333333-3333-3333-3333-333333333018', 'attendance:review', 'Review named worker attendance')
on conflict (id) do nothing;

insert into role_permissions (role_id, permission_id)
select r.id, p.id
from roles r
         join permissions p on p.code in ('attendance:read', 'attendance:submit', 'attendance:review')
where r.code in ('OWNER', 'ADMIN', 'PROJECT_MANAGER')
on conflict do nothing;

insert into role_permissions (role_id, permission_id)
select r.id, p.id
from roles r
         join permissions p on p.code in ('attendance:read', 'attendance:submit')
where r.code = 'SITE_SUPERVISOR'
on conflict do nothing;

insert into role_permissions (role_id, permission_id)
select r.id, p.id
from roles r
         join permissions p on p.code = 'attendance:read'
where r.code = 'ACCOUNTANT'
on conflict do nothing;

create table attendance_sheets (
    id uuid primary key,
    tenant_id uuid not null,
    site_id uuid not null,
    attendance_date date not null,
    status varchar(32) not null,
    submitted_at timestamptz,
    submitted_by_membership_id uuid,
    reviewed_at timestamptz,
    reviewed_by_membership_id uuid,
    review_note varchar(2000),
    last_returned_at timestamptz,
    last_returned_by_membership_id uuid,
    last_return_note varchar(2000),
    return_history jsonb not null default '[]'::jsonb,
    created_by_membership_id uuid not null,
    created_at timestamptz not null,
    updated_at timestamptz not null,
    version bigint not null default 0,
    constraint fk_attendance_sheets_tenant
        foreign key (tenant_id) references tenants (id),
    constraint fk_attendance_sheets_site
        foreign key (tenant_id, site_id) references sites (tenant_id, id),
    constraint fk_attendance_sheets_submitted_by
        foreign key (tenant_id, submitted_by_membership_id) references memberships (tenant_id, id),
    constraint fk_attendance_sheets_reviewed_by
        foreign key (tenant_id, reviewed_by_membership_id) references memberships (tenant_id, id),
    constraint fk_attendance_sheets_returned_by
        foreign key (tenant_id, last_returned_by_membership_id) references memberships (tenant_id, id),
    constraint fk_attendance_sheets_created_by
        foreign key (tenant_id, created_by_membership_id) references memberships (tenant_id, id),
    constraint ck_attendance_sheets_status
        check (status in ('DRAFT', 'SUBMITTED', 'REVIEWED', 'RETURNED'))
);

alter table attendance_sheets
    add constraint uq_attendance_sheets_tenant_id unique (tenant_id, id);

create unique index uq_attendance_sheets_site_date
    on attendance_sheets (site_id, attendance_date);

create index idx_attendance_sheets_tenant_date
    on attendance_sheets (tenant_id, attendance_date desc);

create index idx_attendance_sheets_tenant_site
    on attendance_sheets (tenant_id, site_id, attendance_date desc);

create table worker_attendance (
    id uuid primary key,
    tenant_id uuid not null,
    attendance_sheet_id uuid not null,
    worker_id uuid not null,
    attendance_status varchar(32) not null,
    remarks varchar(500),
    created_at timestamptz not null,
    updated_at timestamptz not null,
    constraint fk_worker_attendance_tenant
        foreign key (tenant_id) references tenants (id),
    constraint fk_worker_attendance_sheet
        foreign key (tenant_id, attendance_sheet_id) references attendance_sheets (tenant_id, id),
    constraint fk_worker_attendance_worker
        foreign key (tenant_id, worker_id) references workers (tenant_id, id),
    constraint ck_worker_attendance_status
        check (attendance_status in ('PRESENT', 'ABSENT', 'HALF_DAY', 'LEAVE'))
);

create unique index uq_worker_attendance_sheet_worker
    on worker_attendance (attendance_sheet_id, worker_id);

create index idx_worker_attendance_tenant_sheet
    on worker_attendance (tenant_id, attendance_sheet_id);

create index idx_worker_attendance_tenant_worker
    on worker_attendance (tenant_id, worker_id);
