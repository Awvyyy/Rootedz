[CmdletBinding()]
param(
    [string]$EnvFile = "deploy/production.env"
)

$ErrorActionPreference = "Stop"
$queueNames = @(
    "rooted.email.verification",
    "rooted.email.greeting",
    "rooted.leaf.stats"
)
$composeArgs = @(
    "compose",
    "-f", "compose.production.yml",
    "--env-file", $EnvFile
)

function Invoke-Compose {
    param([string[]]$Arguments)

    & docker @composeArgs @Arguments
    if ($LASTEXITCODE -ne 0) {
        throw "Docker Compose command failed: $($Arguments -join ' ')"
    }
}

if (-not (Test-Path -LiteralPath $EnvFile -PathType Leaf)) {
    throw "Environment file not found: $EnvFile"
}

Write-Host "Starting RabbitMQ for the queue preflight..."
Invoke-Compose @("up", "-d", "rabbitmq")

$queueOutput = & docker @composeArgs exec -T rabbitmq rabbitmqctl -q list_queues name messages_ready messages_unacknowledged
if ($LASTEXITCODE -ne 0) {
    throw "Could not inspect RabbitMQ queues."
}

$existing = @{}
foreach ($line in $queueOutput) {
    $parts = $line.Trim() -split "\s+"
    if ($parts.Count -ge 3 -and $queueNames -contains $parts[0]) {
        $existing[$parts[0]] = @([int]$parts[1], [int]$parts[2])
    }
}

$busyQueues = $existing.GetEnumerator() | Where-Object {
    $_.Value[0] -gt 0 -or $_.Value[1] -gt 0
}
if ($busyQueues) {
    $names = ($busyQueues | ForEach-Object { $_.Key }) -join ", "
    throw "Queue migration stopped because messages are still pending: $names"
}

Write-Host "Stopping backend consumers..."
Invoke-Compose @("stop", "backend")

foreach ($queueName in $queueNames) {
    if ($existing.ContainsKey($queueName)) {
        Write-Host "Deleting empty queue $queueName..."
        & docker @composeArgs exec -T rabbitmq rabbitmqctl delete_queue $queueName
        if ($LASTEXITCODE -ne 0) {
            throw "Could not delete queue $queueName."
        }
    }
}

Write-Host "Starting backend so queues are declared with DLX arguments..."
Invoke-Compose @("up", "-d", "backend")

$deadline = (Get-Date).AddSeconds(60)
do {
    Start-Sleep -Seconds 3
    $argumentsOutput = & docker @composeArgs exec -T rabbitmq rabbitmqctl -q list_queues name arguments
    $declared = @($argumentsOutput | Where-Object {
        $_ -match "rooted\.(email\.(verification|greeting)|leaf\.stats)" -and
        $_ -match "x-dead-letter-exchange"
    }).Count
} while ($declared -lt $queueNames.Count -and (Get-Date) -lt $deadline)

if ($declared -lt $queueNames.Count) {
    throw "Backend did not declare all queues with dead-letter arguments within 60 seconds."
}

Write-Host "RabbitMQ queue migration completed. All three queues have DLX arguments."
