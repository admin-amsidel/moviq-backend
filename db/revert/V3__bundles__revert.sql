-- REVERT of V3__bundles.sql: removes bundle contents, bundle history and the columns V3 added, and its Flyway row.
-- NOT run by Flyway (this folder is outside db/migration). Run it by hand, only when V3 failed or must be undone, with
-- the API stopped (start the previous version afterwards):
--
--   psql "<connection string>" -v ON_ERROR_STOP=1 -c "set search_path to logistics" -f db/revert/V3__bundles__revert.sql
--   (or paste it into the Supabase SQL editor after "set search_path to logistics;")
--
-- Which packages are in which bundle (beyond package.bundle_id) and the bundle history are lost.

begin;

drop table if exists bundle_history cascade;
drop table if exists bundle_package cascade;

drop index if exists ix_bundle_brand;
alter table bundle drop column if exists total_volume_cbm;
alter table bundle drop column if exists unit_kind;
alter table bundle drop column if exists supplier_id;
alter table bundle drop column if exists customer_id;
alter table bundle drop column if exists description;

delete from flyway_schema_history where version = '3';

commit;
