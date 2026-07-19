[CmdletBinding()]
param(
    [string]$EnvFile = "deploy/production.env"
)

$ErrorActionPreference = "Stop"

if (-not (Test-Path -LiteralPath $EnvFile -PathType Leaf)) {
    throw "Environment file not found: $EnvFile"
}

$values = @{}
foreach ($line in Get-Content -LiteralPath $EnvFile -Encoding utf8) {
    if ($line -match "^\s*#" -or $line -notmatch "=") { continue }
    $key, $value = $line -split "=", 2
    $values[$key.Trim()] = $value.Trim()
}

$required = @(
    "DB_HOST", "DB_PORT", "DB_NAME", "DB_USERNAME", "DB_PASSWORD",
    "DB_CA_CERT_FILE", "JWT_SECRET", "APP_FRONTEND_BASE_URL",
    "CORS_ALLOWED_ORIGINS", "MAIL_HOST", "MAIL_USERNAME", "MAIL_PASSWORD",
    "RABBITMQ_USERNAME", "RABBITMQ_PASSWORD", "CLOUDFLARE_TUNNEL_TOKEN",
    "GRAFANA_ADMIN_PASSWORD"
)

$errors = [System.Collections.Generic.List[string]]::new()
foreach ($key in $required) {
    if (-not $values.ContainsKey($key) -or [string]::IsNullOrWhiteSpace($values[$key])) {
        $errors.Add("Missing required value: $key")
        continue
    }
    if ($values[$key] -match "(?i)(replace|example\.com|change-me|changeme)") {
        $errors.Add("Placeholder value remains: $key")
    }
}

if ($values["APP_FRONTEND_BASE_URL"] -ne "https://rootedz.eu") {
    $errors.Add("APP_FRONTEND_BASE_URL must be https://rootedz.eu")
}
if ($values["CORS_ALLOWED_ORIGINS"] -ne "https://rootedz.eu") {
    $errors.Add("CORS_ALLOWED_ORIGINS must be https://rootedz.eu")
}
if ($values["TRUST_COUNTRY_HEADERS"] -ne "true") {
    $errors.Add("TRUST_COUNTRY_HEADERS must be true behind the private Cloudflare Tunnel")
}
if ($values["COUNTRY_HEADER_NAME"] -ne "CF-IPCountry") {
    $errors.Add("COUNTRY_HEADER_NAME must be CF-IPCountry")
}
if ($values["JWT_SECRET"].Length -lt 44) {
    $errors.Add("JWT_SECRET is too short")
}
if ($values["RABBITMQ_USERNAME"] -eq $values["RABBITMQ_PASSWORD"]) {
    $errors.Add("RabbitMQ username and password must differ")
}
if ($values["GRAFANA_ADMIN_PASSWORD"].Length -lt 16) {
    $errors.Add("GRAFANA_ADMIN_PASSWORD must contain at least 16 characters")
}

$caPath = $values["DB_CA_CERT_FILE"]
if (-not [string]::IsNullOrWhiteSpace($caPath) -and -not (Test-Path -LiteralPath $caPath -PathType Leaf)) {
    $errors.Add("PostgreSQL CA certificate not found: $caPath")
}

if ($errors.Count -gt 0) {
    $errors | ForEach-Object { Write-Error $_ }
    throw "Production preflight failed with $($errors.Count) error(s)."
}

& docker compose `
    -f compose.production.yml `
    -f compose.cloudflare.yml `
    -f compose.monitoring.yml `
    --env-file $EnvFile `
    config --quiet
if ($LASTEXITCODE -ne 0) {
    throw "Docker Compose validation failed."
}

Write-Host "Production preflight passed. No secret values were printed."
