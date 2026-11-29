#!/usr/bin/env sh
# Copyright (c) 2026 IANEL Technologies. All rights reserved.
#
# Moviq database: inspect, back up, restore, or revert the latest migration - by hand, never at start-up.
# Same as db-tool.ps1, for Linux/macOS/Git Bash. See db/backup/README.md.
#
#   db/backup/db-tool.sh inspect
#   db/backup/db-tool.sh backup
#   db/backup/db-tool.sh restore ../db-backups/backup-2026-11-29_101500 [flyway|exact|data-only]
#   db/backup/db-tool.sh revert 8
#
# Settings: DB_URL, DB_USERNAME, DB_SCHEMA (default logistics), BACKUP_DIR (default ../db-backups); the password from
# secrets.properties or DB_PASSWORD.
set -eu
cd "$(dirname "$0")/../.."

ACTION="${1:-}"
ARG2="${2:-}"
ARG3="${3:-}"
SCHEMA="${DB_SCHEMA:-logistics}"
URL="${DB_URL:-jdbc:postgresql://aws-1-ap-southeast-1.pooler.supabase.com:5432/postgres?sslmode=require}"
DBUSER="${DB_USERNAME:-postgres.fayrtuaqdbjzyapdshlg}"
BACKUP_DIR="${BACKUP_DIR:-../db-backups}"

ask() { printf '%s ' "$1"; read -r answer; [ "$answer" = "$2" ] || { echo "Stopped: nothing was changed"; exit 1; }; }

case "$ACTION" in
  inspect) set -- -Dtest=DbBackupTool -Ddb.inspect=true ;;
  backup)  mkdir -p "$BACKUP_DIR"; set -- -Dtest=DbBackupTool "-Ddb.backup=$BACKUP_DIR" ;;
  restore)
    [ -n "$ARG2" ] || { echo "restore needs the backup folder"; exit 2; }
    MODE="${ARG3:-flyway}"
    [ -f "$ARG2/manifest.tsv" ] || { echo "$ARG2 is not a backup folder (no manifest.tsv)"; exit 1; }
    echo "Restoring $ARG2 into schema '$SCHEMA' ($MODE). The schema must have no tables yet."
    ask "Type the schema name to go on:" "$SCHEMA"
    set -- -Dtest=DbBackupTool "-Ddb.restore=$ARG2" "-Ddb.restore.mode=$MODE" ;;
  revert)
    [ -n "$ARG2" ] || { echo "revert needs the version (the latest migration applied)"; exit 2; }
    echo "Reverting V$ARG2 in schema '$SCHEMA' with db/revert/V${ARG2}__*__revert.sql."
    echo "Deploy a backend WITHOUT that migration first, and remove its V script afterwards."
    ask "Type V$ARG2 to go on:" "V$ARG2"
    set -- -Dtest=FlywayRevertTool "-Ddb.revert=$ARG2" "-Ddb.backup=$BACKUP_DIR"
    [ "${NO_BACKUP:-}" = "true" ] && set -- "$@" -Ddb.revert.no-backup=true ;;
  *) echo "usage: $0 inspect | backup | restore <folder> [flyway|exact|data-only] | revert <version>"; exit 2 ;;
esac

set -- "$@" "-Ddb.url=$URL" "-Ddb.user=$DBUSER" "-Ddb.schema=$SCHEMA"
[ -n "${DB_PASSWORD:-}" ] && set -- "$@" "-Ddb.password=$DB_PASSWORD"

./mvnw -q test -Dsurefire.failIfNoSpecifiedTests=false "$@"
