-- REVERT of V1__baseline.sql: removes every table it created and its Flyway history row.
-- NOT run by Flyway (this folder is outside db/migration). Run it by hand, only when V1 failed or must be undone:
--
--   psql "<connection string>" -v ON_ERROR_STOP=1 -c "set search_path to logistics" -f db/revert/V1__baseline__revert.sql
--   (or paste it into the Supabase SQL editor after "set search_path to logistics;")
--
-- All data in these tables is lost. Take a backup first (Supabase > Database > Backups, or pg_dump of the schema).
-- To start completely clean instead:  drop schema logistics cascade;  (Flyway recreates it on the next start.)

begin;

-- tables of later migrations (V2 and on), in case their own revert was not run first
drop table if exists brand_logo cascade;
drop table if exists shipment_proof cascade;
drop table if exists payment_receipt cascade;
drop table if exists invoice_file cascade;
drop table if exists invoice_history cascade;
drop table if exists shipment cascade;
drop table if exists booking_history cascade;
drop table if exists booking_line cascade;
drop table if exists bundle_history cascade;
drop table if exists bundle_package cascade;
drop table if exists package_history cascade;
drop table if exists package_leg cascade;

drop table if exists payment cascade;
drop table if exists invoice_item cascade;
drop table if exists invoice cascade;
drop table if exists shipment_item cascade;
drop table if exists shipment_event cascade;
drop table if exists package cascade;
drop table if exists bundle cascade;
drop table if exists booking cascade;
drop table if exists pricing_rule cascade;
drop table if exists inventory_movement cascade;
drop table if exists inventory_item cascade;
drop table if exists product cascade;
drop table if exists warehouse cascade;
drop table if exists gps_location cascade;
drop table if exists crew cascade;
drop table if exists fleet cascade;
drop table if exists station cascade;
drop table if exists partner cascade;
drop table if exists config_item cascade;
drop table if exists menu_access cascade;
drop table if exists menu_item cascade;
drop table if exists notification cascade;
drop table if exists number_sequence cascade;
drop table if exists audit_log cascade;
drop table if exists refresh_token cascade;
drop table if exists app_user cascade;
drop table if exists brand cascade;
drop table if exists company cascade;

-- Flyway's record of V1, so the next start applies it again
-- every migration's row: with all tables gone, the next start runs V1, V2... again
delete from flyway_schema_history where version in ('1', '2', '3', '4', '5', '6', '7', '8');

commit;
