-- REVERT of V9__audit_trail.sql: removes the audit trail (triggers, functions, table) and its Flyway row. NOT run by
-- Flyway (this folder is outside db/migration). Run it by hand, with the API stopped, with
--   .\db\backup\db-tool.ps1 revert -Version 9      (backs up first)
-- or in the Supabase SQL editor after "set search_path to logistics;". Deploy a backend without V9 first.
-- The recorded history of changes is lost (it is in the safety backup). The "Audit trail" menu row is removed at the
-- next start of a backend without it in Menus.java.

begin;

do $$
declare
    t record;
begin
    for t in
        select c.relname from pg_trigger g join pg_class c on c.oid = g.tgrelid
        join pg_namespace s on s.oid = c.relnamespace
        where g.tgname = 'audit_trail' and s.nspname = current_schema()
    loop
        execute format('drop trigger if exists audit_trail on %I', t.relname);
    end loop;
end $$;

drop function if exists audit_trail_attach();
drop function if exists audit_trail_capture();
drop table if exists audit_trail;

delete from flyway_schema_history where version = '9';

commit;
