-- REVERT of V7__tracking.sql: removes proof-of-delivery files, the "received by" column of station updates, and its
-- Flyway row. NOT run by Flyway (this folder is outside db/migration). Run it by hand, only when V7 failed or must be
-- undone, with the API stopped (start the previous version afterwards):
--
--   psql "<connection string>" -v ON_ERROR_STOP=1 -c "set search_path to logistics" -f db/revert/V7__tracking__revert.sql
--   (or paste it into the Supabase SQL editor after "set search_path to logistics;")
--
-- Uploaded proofs of delivery and the receivers' names are lost.

begin;

drop table if exists shipment_proof cascade;
alter table shipment_event drop column if exists received_by;

delete from flyway_schema_history where version = '7';

commit;
