-- REVERT of V5__shipments.sql: removes shipments, their station updates' new columns, and its Flyway row.
-- NOT run by Flyway (this folder is outside db/migration). Run it by hand, only when V5 failed or must be undone, with
-- the API stopped (start the previous version afterwards):
--
--   psql "<connection string>" -v ON_ERROR_STOP=1 -c "set search_path to logistics" -f db/revert/V5__shipments__revert.sql
--   (or paste it into the Supabase SQL editor after "set search_path to logistics;")
--
-- Shipments, every station update and every scanned item are lost.

begin;

delete from shipment_item where shipment_id is not null;
delete from shipment_event where shipment_id is not null;
drop index if exists ix_shipment_item_shipment;
alter table shipment_item drop column if exists shipment_id;
drop index if exists ix_shipment_event_station;
drop index if exists ix_shipment_event_shipment;
alter table shipment_event alter column event_type type varchar(20);
alter table shipment_event drop column if exists departure_at;
alter table shipment_event drop column if exists arrival_at;
alter table shipment_event drop column if exists shipment_id;
drop table if exists shipment cascade;

delete from flyway_schema_history where version = '5';

commit;
