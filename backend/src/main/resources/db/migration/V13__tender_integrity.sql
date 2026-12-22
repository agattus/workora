-- Integrity hardening for the tender module (added after V12, before merge).
-- V12 is left untouched so databases that already applied it keep a valid
-- Flyway checksum; these constraints can also be validated against V12 data
-- because the application enforced the same rules at write time.

drop index idx_tenders_tenant_updated;

alter table tenders
    add constraint ck_tenders_currency
        check (currency ~ '^[A-Z]{3}$'),
    add constraint ck_tenders_title_nonblank
        check (btrim(title) <> ''),
    add constraint ck_tenders_download_after_publication
        check (publication_date is null or document_download_deadline is null
            or document_download_deadline >= publication_date),
    add constraint ck_tenders_clarification_after_publication
        check (publication_date is null or clarification_deadline is null
            or clarification_deadline >= publication_date),
    add constraint ck_tenders_submission_after_publication
        check (publication_date is null or submission_deadline is null
            or submission_deadline >= publication_date),
    add constraint ck_tenders_submission_after_download
        check (document_download_deadline is null or submission_deadline is null
            or submission_deadline >= document_download_deadline),
    add constraint ck_tenders_submission_after_clarification
        check (clarification_deadline is null or submission_deadline is null
            or submission_deadline >= clarification_deadline),
    add constraint ck_tenders_opening_after_publication
        check (publication_date is null or opening_date is null
            or opening_date >= publication_date),
    add constraint ck_tenders_opening_after_submission
        check (submission_deadline is null or opening_date is null
            or opening_date >= submission_deadline);

alter table tender_status_history
    add constraint ck_tender_status_history_from
        check (from_status is null or from_status in (
            'DRAFT', 'UNDER_REVIEW', 'READY_TO_SUBMIT', 'SUBMITTED', 'AWARDED', 'NOT_AWARDED', 'CANCELLED'
        )),
    add constraint ck_tender_status_history_from_to
        check (from_status is null or from_status <> to_status),
    add constraint ck_tender_status_history_reopen
        check (reopen = false or (
            reason is not null and btrim(reason) <> ''
            and from_status in ('AWARDED', 'NOT_AWARDED', 'CANCELLED')
            and to_status = 'UNDER_REVIEW'
        ));

alter table tender_requirements
    add constraint ck_tender_requirements_title_nonblank
        check (btrim(title) <> '');

-- tender_status_history is append-only at the database level: the trigger
-- rejects UPDATE and DELETE for every role using normal DML (TRUNCATE in
-- test isolation is not affected by row-level triggers).
create function prevent_tender_status_history_mutation()
    returns trigger
    language plpgsql
as $$
begin
    raise exception 'tender_status_history is append-only';
end;
$$;

create trigger trg_tender_status_history_append_only
    before update or delete on tender_status_history
    for each row execute function prevent_tender_status_history_mutation();
