-- REVERT of V2__packaging.sql: removes the route legs, the package history and the columns V2 added, and its Flyway row.
-- NOT run by Flyway (this folder is outside db/migration). Run it by hand, only when V2 failed or must be undone, and
-- with the API stopped (the API of this version needs V2; start the previous version afterwards):
--
--   psql "<connection string>" -v ON_ERROR_STOP=1 -c "set search_path to logistics" -f db/revert/V2__packaging__revert.sql
--   (or paste it into the Supabase SQL editor after "set search_path to logistics;")
--
-- Route legs, package history, providers on rate cards and packages, and the weight / volume split of charges are lost.

begin;

drop table if exists package_history cascade;
drop table if exists package_leg cascade;

drop index if exists ix_package_customer;
alter table package drop column if exists min_charge_applied;
alter table package drop column if exists volume_charge;
alter table package drop column if exists weight_charge;
alter table package drop column if exists pricing_rule_name;
alter table package drop column if exists pricing_mode;
alter table package drop column if exists carrier_id;
alter table package drop column if exists unit_kind;

alter table pricing_rule drop column if exists carrier_id;

delete from flyway_schema_history where version = '2';

commit;
