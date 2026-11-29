# Moviq database: backup, restore and manual revert

Everything here is run **by hand, on purpose**. The backend never runs any of it: Flyway reads only
`src/main/resources/db/migration`, and `db/` (this folder and `db/revert`) is outside the classpath.
`RevertScriptsTest` (normal build) fails if a migration has no revert script, or if a revert script could ever reach Flyway.

```
moviq-backend/
  src/main/resources/db/migration/   V<n>__what.sql            applied by Flyway at start-up (+ before/afterMigrate.sql)
  db/revert/                         V<n>__what__revert.sql    hand-run: takes V<n> back, deletes its history row
  db/backup/                         db-tool.ps1 / db-tool.sh  this folder: inspect, backup, restore, revert
../db-backups/                       backup-<time>/            where backups are written (git-ignored, keep private)
```

The tables live in the `logistics` schema of the shared Supabase project (the company portal is in `portal`). The tools
refuse to restore into `portal`, `public` or Supabase's own schemas. The password comes from `secrets.properties`
(`spring.datasource.password`) or `DB_PASSWORD`; it is never typed on the command line. Connection settings default to
the Supabase session pooler (override with `DB_URL`, `DB_USERNAME`, `DB_SCHEMA`). Needs JDK 21+.

## Commands (PowerShell; `db-tool.sh` takes the same actions)

| What | Command | Changes the database? |
|---|---|---|
| See tables, row counts, sizes | `.\db\backup\db-tool.ps1 inspect` | no |
| Back up the schema | `.\db\backup\db-tool.ps1 backup` | no (read-only, one consistent snapshot) |
| Restore a backup | `.\db\backup\db-tool.ps1 restore -From ..\db-backups\backup-<time> -Schema <empty schema>` | yes, into an **empty** schema |
| Revert the latest migration | `.\db\backup\db-tool.ps1 revert -Version <n>` | yes (backs up first) |

A backup folder holds `schema.sql`, `data/<table>.copy` (COPY format, exact, logos included), `sequences.sql`,
`manifest.tsv` (load order, row counts) and a `README.txt`. It names no schema, so it can go into any schema.

Restore modes (`-Mode`): `flyway` (default: tables made by the app's migrations, then the data, foreign keys and every
row count checked, all or nothing), `exact` (the backup's own tables and Flyway history), `data-only` (into existing,
empty tables).

## Reverting a migration (one at a time, latest first)

1. **Back up** — `revert` does it for you into `../db-backups` (skip with `-NoBackup` only if you just took one).
2. **Deploy a backend without the change** (its start-up check refuses a database missing what its entities expect).
3. **Revert** — `.\db\backup\db-tool.ps1 revert -Version 8`. The tool refuses unless V8 is the latest applied, runs
   `db/revert/V8__brand_logo__revert.sql` in one transaction and keeps it only if the history then ends below V8.
4. **Remove** `V8__brand_logo.sql` from `db/migration` (or the next start applies it again).

Data held only in reverted tables/columns is lost from the live schema — it is still in the safety backup.

**Undo a revert / roll the whole schema back to a backup:** restore the backup into a fresh schema (e.g.
`-Schema logistics_restore`), check it, then point `DB_SCHEMA` at it — or drop `logistics` and restore into it.

**By hand in the Supabase SQL editor** (no tools): run `set search_path to logistics;`, then paste the revert script.

## Audit trail (V9)

Every insert, change and delete in `logistics` is recorded by database triggers in `audit_trail`: who (the backend
tags each transaction with the signed-in user, request and IP; anything done outside the app shows as
`database (<login>)`), when, and the fields before and after. Password hashes, Razorpay secrets and file contents are
never copied. New tables get the trigger automatically (`afterMigrate.sql`). Read it in **Administration > Audit trail**.
A restore does not log the restored rows again (`moviq.audit_off`); scripts run with `DbScriptTool` are recorded.

## One-off data scripts (`db/cleanup`)

Data clean-ups that are not schema changes (e.g. `2026-11-29__keep_two_sample_bookings.sql`) live in `db/cleanup` and
run with `DbScriptTool`: one transaction, row counts before and after, and a dry run that rolls back. Back up first.

```bash
./mvnw test -Dtest=DbScriptTool -Ddb.script=db/cleanup/<file>.sql -Ddb.script.dry-run=true "-Ddb.url=..." -Ddb.user=...   # rehearse
./mvnw test -Dtest=DbScriptTool -Ddb.script=db/cleanup/<file>.sql "-Ddb.url=..." -Ddb.user=...                            # for real
```

## Writing a new migration

Add `src/main/resources/db/migration/V9__what.sql` **and** `db/revert/V9__what__revert.sql` in the same change. The revert
must undo V9 and end with `delete from flyway_schema_history where version = '9';`. Never edit a migration that has run.
