-- REVERT of V8__brand_logo.sql: removes the brands' uploaded logos and its Flyway row. NOT run by Flyway (this folder is
-- outside db/migration). Run it by hand, only when V8 failed or must be undone, with the API stopped (start the previous
-- version afterwards):
--
--   psql "<connection string>" -v ON_ERROR_STOP=1 -c "set search_path to logistics" -f db/revert/V8__brand_logo__revert.sql
--   (or paste it into the Supabase SQL editor after "set search_path to logistics;")
--
-- Uploaded logos are lost (invoice PDFs already issued keep the logo they were made with).

begin;

drop table if exists brand_logo cascade;
alter table brand drop column if exists logo_updated_at;

delete from flyway_schema_history where version = '8';

commit;
