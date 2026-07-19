[CmdletBinding()]
param(
    [string]$Domain = "rootedz.eu",
    [Parameter(Mandatory = $true)]
    [string]$DkimSelector,
    [Parameter(Mandatory = $true)]
    [string]$ExpectedSpfInclude
)

$ErrorActionPreference = "Stop"

function Get-TxtValues {
    param([string]$Name)

    return Resolve-DnsName -Name $Name -Type TXT -DnsOnly | ForEach-Object {
        if ($_.Strings) { $_.Strings -join "" }
    }
}

$spfRecords = @(Get-TxtValues -Name $Domain | Where-Object { $_ -like "v=spf1*" })
if ($spfRecords.Count -ne 1) {
    throw "Expected exactly one SPF record for $Domain, found $($spfRecords.Count)."
}
if ($spfRecords[0] -notmatch [regex]::Escape("include:$ExpectedSpfInclude")) {
    throw "SPF does not include the expected provider domain."
}

$dkimName = "$DkimSelector._domainkey.$Domain"
$dkimRecords = @(Get-TxtValues -Name $dkimName | Where-Object { $_ -like "v=DKIM1*" })
if ($dkimRecords.Count -lt 1 -or $dkimRecords[0] -notmatch ";\s*p=[A-Za-z0-9+/]+") {
    throw "A usable DKIM public key was not found at $dkimName."
}

$dmarcName = "_dmarc.$Domain"
$dmarcRecords = @(Get-TxtValues -Name $dmarcName | Where-Object { $_ -like "v=DMARC1*" })
if ($dmarcRecords.Count -ne 1) {
    throw "Expected exactly one DMARC record for $Domain, found $($dmarcRecords.Count)."
}
if ($dmarcRecords[0] -notmatch "p=(quarantine|reject)") {
    throw "DMARC is present but does not enforce quarantine or reject."
}

Write-Host "SPF, DKIM, and DMARC checks passed for $Domain."
