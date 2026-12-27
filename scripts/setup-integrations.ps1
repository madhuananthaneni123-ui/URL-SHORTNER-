# Interactive setup helper for Google Safe Browsing and MaxMind GeoLite2.
# Writes values to a gitignored .env file in the project root.

$ErrorActionPreference = "Stop"
$projectRoot = Split-Path -Parent $PSScriptRoot
$envFile = Join-Path $projectRoot ".env"
$geoipDir = Join-Path $projectRoot "geoip"

Write-Host "=== LinkPulse Integration Setup ===" -ForegroundColor Cyan

if (-not (Test-Path $geoipDir)) {
    New-Item -ItemType Directory -Path $geoipDir | Out-Null
}

$dbPassword = Read-Host "MySQL password (default: root)"
if ([string]::IsNullOrWhiteSpace($dbPassword)) { $dbPassword = "root" }

$safeBrowsingSecure = Read-Host "Google Safe Browsing API key (leave blank to skip)" -AsSecureString
$bstr = [System.Runtime.InteropServices.Marshal]::SecureStringToBSTR($safeBrowsingSecure)
try {
    $safeBrowsingKey = [System.Runtime.InteropServices.Marshal]::PtrToStringAuto($bstr)
} finally {
    [System.Runtime.InteropServices.Marshal]::ZeroFreeBSTR($bstr)
}

$defaultMmdb = Join-Path $geoipDir "GeoLite2-Country.mmdb"
$geoipPath = Read-Host "Path to GeoLite2-Country.mmdb (leave blank for $defaultMmdb)"
if ([string]::IsNullOrWhiteSpace($geoipPath)) {
    if (Test-Path $defaultMmdb) {
        $geoipPath = $defaultMmdb
    } else {
        $geoipPath = ""
    }
} elseif (-not (Test-Path $geoipPath)) {
    Write-Warning "File not found at '$geoipPath'. Saving anyway — update once downloaded."
}

$lines = @(
    "SERVER_PORT=8089",
    "DB_USERNAME=root",
    "DB_PASSWORD=$dbPassword",
    "APP_BASE_URL=",
    "SAFE_BROWSING_ENABLED=true",
    "SAFE_BROWSING_API_KEY=$safeBrowsingKey",
    "SAFE_BROWSING_FAIL_CLOSED=false",
    "GEOIP_DB_PATH=$geoipPath",
    "QR_CODE_SIZE=300"
)

Set-Content -Path $envFile -Value $lines -Encoding UTF8

Write-Host ""
Write-Host "Saved configuration to .env (gitignored)." -ForegroundColor Green
Write-Host ("  Safe Browsing API key configured: " + (-not [string]::IsNullOrWhiteSpace($safeBrowsingKey)))
Write-Host ("  GeoLite2 database configured:     " + (-not [string]::IsNullOrWhiteSpace($geoipPath) -and (Test-Path $geoipPath)))
Write-Host ""
Write-Host "To run with Docker Compose:  docker compose up --build"
Write-Host "See SETUP_INTEGRATIONS.md for step-by-step instructions."
