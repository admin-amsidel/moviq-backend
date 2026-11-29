-- REVERT of V4__bookings.sql: removes booking lines, booking history and the columns V4 added, and its Flyway row.
-- NOT run by Flyway (this folder is outside db/migration). Run it by hand, only when V4 failed or must be undone, with
-- the API stopped (start the previous version afterwards):
--
--   psql "<connection string>" -v ON_ERROR_STOP=1 -c "set search_path to logistics" -f db/revert/V4__bookings__revert.sql
--   (or paste it into the Supabase SQL editor after "set search_path to logistics;")
--
-- What each booking carried (its lines) and its history are lost; packages and bundles keep their booking_id.

begin;

drop table if exists booking_history cascade;
drop table if exists booking_line cascade;

update booking set invoice_status = 'NOT_INVOICED' where invoice_status = 'PENDING';
alter table booking alter column invoice_status set default 'NOT_INVOICED';
alter table booking drop column if exists confirmed_at;
alter table booking drop column if exists payment_status;
alter table booking drop column if exists total_volume_cbm;
alter table booking drop column if exists total_weight_kg;
alter table booking drop column if exists package_count;
alter table booking drop column if exists supplier_address;
alter table booking drop column if exists supplier_phone;

delete from flyway_schema_history where version = '4';

commit;
