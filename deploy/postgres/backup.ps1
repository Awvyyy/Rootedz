[CmdletBinding()]
param(
    [string]$EnvFile = "deploy/production.env",
    [string]$OutputDirectory = "deploy/backups"
)

$ErrorActionPreference = "Stop"

function Read-EnvValue {
    param([string]$Path, [string]$Name)

    $line = Get-Content -LiteralPath $Path -Encoding utf8 | Where-Object {
        $_ -match "^$([regex]::Escape($Name))="
    } | Select-Object -Last 1
    if (-not $line) {
        throw "Missing $Name in $Path"
    }
    return ($line -split "=", 2)[1].Trim()
}

if (-not (Test-Path -LiteralPath $EnvFile -PathType Leaf)) {
    throw "Environment file not found: $EnvFile"
}

$caPath = Read-EnvValue -Path $EnvFile -Name "DB_CA_CERT_FILE"
$resolvedCa = (Resolve-Path -LiteralPath $caPath).Path
$resolvedEnv = (Resolve-Path -LiteralPath $EnvFile).Path
New-Item -ItemType Directory -Force -Path $OutputDirectory | Out-Null
$resolvedOutput = (Resolve-Path -LiteralPath $OutputDirectory).Path
$backupName = "rootedz-$((Get-Date).ToUniversalTime().ToString('yyyyMMdd-HHmmss'))-utc.dump"

& docker run --rm `
    --env-file $resolvedEnv `
    --env "BACKUP_FILE=$backupName" `
    --volume "${resolvedOutput}:/backups" `
    --volume "${resolvedCa}:/run/secrets/postgres-ca.pem:ro" `
    postgres:17-alpine `
    sh -ec 'export PGPASSWORD="$DB_PASSWORD" PGSSLMODE=verify-full PGSSLROOTCERT=/run/secrets/postgres-ca.pem; exec pg_dump --host="$DB_HOST" --port="$DB_PORT" --username="$DB_USERNAME" --dbname="$DB_NAME" --format=custom --compress=9 --no-owner --no-privileges --file="/backups/$BACKUP_FILE"'

if ($LASTEXITCODE -ne 0) {
    throw "PostgreSQL backup failed."
}

$backupPath = Join-Path $resolvedOutput $backupName
if (-not (Test-Path -LiteralPath $backupPath -PathType Leaf)) {
    throw "Backup container completed but no backup file was created."
}

Write-Host "Backup created: $backupPath"
