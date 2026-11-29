-- Copyright (c) 2026 IANEL Technologies. All rights reserved.
--
-- ONE-OFF FLYWAY REPAIR (never run by Flyway). V1__baseline.sql was edited on 2026-11-28, after it had run (2026-11-12),
-- so the backend refused to start: "Migration checksum mismatch for migration version 1" (applied 1560621168,
-- local 939069149). The original text was not kept anywhere. The edit changed no structure: every table, column and
-- index the edited V1 describes is in the database as V1..V8 made it (checked against backup-2026-11-29_133633).
-- So the history takes the edited file's checksum, as "flyway repair" would, for V1 only.
--
-- Rule from here on: never edit a migration that has run; make a new V<n> instead (db/backup/README.md).

update flyway_schema_history
set checksum = 939069149
where version = '1' and script = 'V1__baseline.sql' and checksum = 1560621168 and success;

do $$ begin
    if (select checksum from flyway_schema_history where version = '1') <> 939069149 then
        raise exception 'V1 checksum not repaired (already changed, or not the expected history); nothing was changed';
    end if;
    if (select count(*) from flyway_schema_history where version is not null and success) <> 8 then
        raise exception 'Unexpected migration history; nothing was changed';
    end if;
end $$;
