[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)]
    [string]$BackupFile
)

$ErrorActionPreference = "Stop"
$resolvedBackup = (Resolve-Path -LiteralPath $BackupFile).Path
$containerName = "rootedz-restore-check-$([guid]::NewGuid().ToString('N').Substring(0, 10))"
$databaseName = "rootedz_restore"
$password = [guid]::NewGuid().ToString("N")

try {
    & docker run -d --name $containerName `
        -e "POSTGRES_PASSWORD=$password" `
        -e "POSTGRES_DB=$databaseName" `
        postgres:17-alpine | Out-Null
    if ($LASTEXITCODE -ne 0) {
        throw "Could not start the restore-check PostgreSQL container."
    }

    $ready = $false
    $consecutiveReadyChecks = 0
    for ($attempt = 0; $attempt -lt 45; $attempt++) {
        & docker exec $containerName pg_isready -U postgres -d $databaseName | Out-Null
        if ($LASTEXITCODE -eq 0) {
            $consecutiveReadyChecks++
            if ($consecutiveReadyChecks -ge 3) {
                $ready = $true
                break
            }
        }
        else {
            $consecutiveReadyChecks = 0
        }
        Start-Sleep -Seconds 2
    }
    if (-not $ready) {
        throw "Restore-check PostgreSQL did not become ready."
    }

    & docker cp $resolvedBackup "${containerName}:/tmp/rootedz.dump"
    if ($LASTEXITCODE -ne 0) {
        throw "Could not copy the backup into the restore-check container."
    }

    & docker exec $containerName pg_restore `
        --username=postgres `
        --dbname=$databaseName `
        --clean `
        --if-exists `
        --no-owner `
        --no-privileges `
        /tmp/rootedz.dump
    if ($LASTEXITCODE -ne 0) {
        throw "pg_restore failed."
    }

    $requiredTables = @(
        "users", "roots", "branches", "leaves", "branch_likes",
        "leaf_likes", "outbox_events", "consumer_events"
    )
    $tableList = $requiredTables -join "','"
    $sql = "SELECT COUNT(*) FROM information_schema.tables WHERE table_schema='public' AND table_name IN ('$tableList');"
    $count = (& docker exec $containerName psql -U postgres -d $databaseName -Atc $sql).Trim()
    if ($LASTEXITCODE -ne 0 -or [int]$count -ne $requiredTables.Count) {
        throw "Restore completed but one or more required tables are missing."
    }

    Write-Host "Restore check passed for $resolvedBackup."
}
finally {
    & docker rm -f $containerName 2>$null | Out-Null
}
