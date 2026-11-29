-- Audit trail: every insert, change and delete of every record, captured by the database itself (triggers), so nothing
-- can change unseen - not the app, not a script, not someone in the SQL editor. One row per changed record:
--   who      username / user id / client IP / request, set by the backend for each transaction (AuditContext);
--            a change made outside the app shows as "database (<login>)"
--   what     the table, the record's id, INSERT / UPDATE / DELETE; for a change only the fields that changed, before
--            and after; a new record its values; a deleted record its last values
--   when     the moment of the change, and the transaction it was part of (changes made together share tx_id)
-- Never copied: password hashes, Razorpay secrets, token hashes, uploaded file contents (their change is noted as
-- "(changed)"). Not audited, being noise or covered elsewhere: the audit tables themselves, Flyway's history, sign-in
-- tokens (sign-ins are in audit_log), number counters and GPS positions.
-- Tables added by later migrations get the trigger too: afterMigrate.sql calls audit_trail_attach() on every start.
-- Revert by hand: db/revert/V9__audit_trail__revert.sql

create table audit_trail (
    id              bigint generated always as identity primary key,
    company_id      uuid,
    occurred_at     timestamptz   not null default clock_timestamp(),
    table_name      varchar(60)   not null,
    record_id       varchar(80),
    operation       varchar(6)    not null check (operation in ('INSERT', 'UPDATE', 'DELETE')),
    username        varchar(120)  not null,
    user_id         uuid,
    client_ip       varchar(60),
    request         varchar(300),
    tx_id           bigint        not null default txid_current(),
    changed_columns varchar(2000),
    old_data        jsonb,
    new_data        jsonb
);
create index ix_audit_trail_company_time on audit_trail (company_id, occurred_at desc);
create index ix_audit_trail_record on audit_trail (table_name, record_id, occurred_at desc);
create index ix_audit_trail_user on audit_trail (username, occurred_at desc);
create index ix_audit_trail_tx on audit_trail (tx_id);

create or replace function audit_trail_capture() returns trigger
    language plpgsql as
$$
declare
    hidden  constant text[] := array ['password_hash', 'razorpay_key_secret', 'token_hash', 'content'];
    noise   constant text[] := array ['updated_at', 'updated_by', 'version', 'last_login_at'];
    full_o  jsonb;
    full_n  jsonb;
    o       jsonb;
    n       jsonb;
    changed text[];
    k       text;
    who     text := nullif(current_setting('moviq.username', true), '');
begin
    -- a restore of a backup loads rows that already happened: not new changes
    if current_setting('moviq.audit_off', true) = 'on' then
        return null;
    end if;
    if tg_op <> 'INSERT' then full_o := to_jsonb(old); end if;
    if tg_op <> 'DELETE' then full_n := to_jsonb(new); end if;

    if tg_op = 'UPDATE' then
        select coalesce(array_agg(e.key order by e.key), '{}') into changed
        from jsonb_each(full_n) e
        where e.value is distinct from full_o -> e.key and not e.key = any (noise);
        if cardinality(changed) = 0 then
            return null; -- only the version / last-changed stamp moved
        end if;
        select jsonb_object_agg(key, value) into o from jsonb_each(full_o) where key = any (changed) and not key = any (hidden);
        select jsonb_object_agg(key, value) into n from jsonb_each(full_n) where key = any (changed) and not key = any (hidden);
        foreach k in array changed loop
            if k = any (hidden) then
                o := coalesce(o, '{}') || jsonb_build_object(k, '(hidden)');
                n := coalesce(n, '{}') || jsonb_build_object(k, '(changed)');
            end if;
        end loop;
    elsif tg_op = 'INSERT' then
        n := full_n - hidden;
    else
        o := full_o - hidden;
    end if;

    insert into ${flyway:defaultSchema}.audit_trail
        (company_id, table_name, record_id, operation, username, user_id, client_ip, request, changed_columns, old_data, new_data)
    values (
        case when tg_table_name = 'company' then coalesce(full_n ->> 'id', full_o ->> 'id')::uuid
             else coalesce(full_n ->> 'company_id', full_o ->> 'company_id',
                           nullif(current_setting('moviq.company_id', true), ''))::uuid end,
        tg_table_name,
        coalesce(full_n ->> 'id', full_o ->> 'id'),
        tg_op,
        coalesce(who, 'database (' || session_user || ')'),
        nullif(current_setting('moviq.user_id', true), '')::uuid,
        left(nullif(current_setting('moviq.client_ip', true), ''), 60),
        left(nullif(current_setting('moviq.request', true), ''), 300),
        left(array_to_string(changed, ','), 2000),
        o,
        n);
    return null;
end;
$$;

-- Puts the trigger on every table of the schema that does not have it yet (also run by afterMigrate.sql)
create or replace function audit_trail_attach() returns integer
    language plpgsql as
$$
declare
    t     record;
    added integer := 0;
begin
    for t in
        select c.relname
        from pg_class c
        join pg_namespace s on s.oid = c.relnamespace
        where s.nspname = '${flyway:defaultSchema}'
          and c.relkind in ('r', 'p')
          and c.relname not in ('audit_trail', 'audit_log', 'flyway_schema_history', 'refresh_token', 'number_sequence', 'gps_location')
          and not exists (select 1 from pg_trigger g where g.tgrelid = c.oid and g.tgname = 'audit_trail')
    loop
        execute format('create trigger audit_trail after insert or update or delete on %I.%I for each row execute function %I.audit_trail_capture()',
                       '${flyway:defaultSchema}', t.relname, '${flyway:defaultSchema}');
        added := added + 1;
    end loop;
    return added;
end;
$$;

select audit_trail_attach();
