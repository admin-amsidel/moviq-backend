-- Copyright (c) 2026 IANEL Technologies. All rights reserved.
--
-- Runs before every Flyway migrate (each backend start). Not versioned: Flyway keeps no checksum of it, so it may change.
--
-- The Supabase project is shared: the company portal keeps its tables in "portal", this application in its own schema
-- (DB_SCHEMA, default "logistics"). A wrong DB_SCHEMA must never make Moviq's tables inside another app's schema or in
-- public, so the start stops here instead.
do $$
begin
    if '${flyway:defaultSchema}' in ('public', 'portal') then
        raise exception 'DB_SCHEMA is "%": that schema belongs to another application (or to Supabase). Moviq keeps its tables in its own schema - set DB_SCHEMA=logistics.', '${flyway:defaultSchema}';
    end if;
    -- the portal's own tables in this schema mean DB_SCHEMA points at the wrong place
    if exists (select 1 from pg_tables where schemaname = '${flyway:defaultSchema}' and tablename = 'employees')
       and not exists (select 1 from pg_tables where schemaname = '${flyway:defaultSchema}' and tablename = 'shipment') then
        raise exception 'The schema "%" holds the company portal''s tables, not Moviq''s: check DB_SCHEMA.', '${flyway:defaultSchema}';
    end if;
end $$;
