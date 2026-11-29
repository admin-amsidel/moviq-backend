# Copyright (c) 2026 IANEL Technologies. All rights reserved.
#
# Moviq database: inspect, back up, restore, or revert the latest migration - by hand, never at start-up.
# Wraps DbBackupTool / FlywayRevertTool (src/test/java/com/moviq/backend/tools). See db/backup/README.md.
#
#   .\db\backup\db-tool.ps1 inspect
#   .\db\backup\db-tool.ps1 backup
#   .\db\backup\db-tool.ps1 restore -From ..\db-backups\backup-2026-11-29_101500 -Schema logistics_restore
#   .\db\backup\db-tool.ps1 revert  -Version 8
#
# Run from moviq-backend (or anywhere: it moves there). The password comes from secrets.properties
# (spring.datasource.password) or $env:DB_PASSWORD - it is never typed on the command line.
param(
    [Parameter(Mandatory = $true, Position = 0)]
    [ValidateSet('inspect', 'backup', 'restore', 'revert')]
    [string]$Action,
    [string]$Schema = $(if ($env:DB_SCHEMA) { $env:DB_SCHEMA } else { 'logistics' }),
    [string]$Url = $(if ($env:DB_URL) { $env:DB_URL } else { 'jdbc:postgresql://aws-1-ap-southeast-1.pooler.supabase.com:5432/postgres?sslmode=require' }),
    [string]$User = $(if ($env:DB_USERNAME) { $env:DB_USERNAME } else { 'postgres.fayrtuaqdbjzyapdshlg' }),
    # backup: parent folder for backup-<time>; revert: where its safety backup goes
    [string]$BackupDir = '..\db-backups',
    # restore: the backup-<time> folder
    [string]$From,
    # restore: flyway (default: tables from the migrations, then the data), exact (the backup's own tables), data-only
    [ValidateSet('flyway', 'exact', 'data-only')]
    [string]$Mode = 'flyway',
    # revert: the version to take back (must be the latest applied)
    [int]$Version,
    # revert: skip the automatic safety backup
    [switch]$NoBackup
)
$ErrorActionPreference = 'Stop'
Set-Location (Resolve-Path (Join-Path $PSScriptRoot '..\..'))

$props = @("-Ddb.url=$Url", "-Ddb.user=$User", "-Ddb.schema=$Schema")
if ($env:DB_PASSWORD) { $props += "-Ddb.password=$($env:DB_PASSWORD)" }

switch ($Action) {
    'inspect' { $props = @('-Dtest=DbBackupTool', '-Ddb.inspect=true') + $props }
    'backup'  {
        New-Item -ItemType Directory -Force $BackupDir | Out-Null
        $props = @('-Dtest=DbBackupTool', "-Ddb.backup=$BackupDir") + $props
    }
    'restore' {
        if (-not $From) { throw 'restore needs -From <backup folder>' }
        if (-not (Test-Path (Join-Path $From 'manifest.tsv'))) { throw "$From is not a backup folder (no manifest.tsv)" }
        Write-Host "Restoring $From into schema '$Schema' ($Mode). The schema must have no tables yet." -ForegroundColor Yellow
        if ((Read-Host 'Type the schema name to go on') -ne $Schema) { throw 'Stopped: nothing was changed' }
        $props = @('-Dtest=DbBackupTool', "-Ddb.restore=$From", "-Ddb.restore.mode=$Mode") + $props
    }
    'revert'  {
        if (-not $Version) { throw 'revert needs -Version <n> (the latest migration applied)' }
        Write-Host "Reverting V$Version in schema '$Schema' with db\revert\V${Version}__*__revert.sql." -ForegroundColor Yellow
        Write-Host 'Deploy a backend WITHOUT that migration first, and remove its V script afterwards.' -ForegroundColor Yellow
        if ((Read-Host "Type V$Version to go on") -ne "V$Version") { throw 'Stopped: nothing was changed' }
        $props = @('-Dtest=FlywayRevertTool', "-Ddb.revert=$Version", "-Ddb.backup=$BackupDir") + $props
        if ($NoBackup) { $props += '-Ddb.revert.no-backup=true' }
    }
}

& .\mvnw.cmd -q test '-Dsurefire.failIfNoSpecifiedTests=false' @props
if ($LASTEXITCODE -ne 0) { throw "db-tool $Action failed (exit $LASTEXITCODE): see the output above" }
