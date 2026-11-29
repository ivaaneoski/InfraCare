$ErrorActionPreference = 'Stop'

function New-RandomSecret {
    param([int]$Bytes = 24)
    $buf = New-Object byte[] $Bytes
    [System.Security.Cryptography.RandomNumberGenerator]::Create().GetBytes($buf)
    return ([Convert]::ToBase64String($buf) -replace '[+/=]', '').Substring(0, 24)
}

if (-not (Test-Path ".env.example")) {
    throw ".env.example not found in repository root."
}

if (Test-Path ".env") {
    Write-Host ".env already exists. Keeping existing secrets (delete .env to regenerate)." -ForegroundColor Yellow
    exit 0
}

$content = Get-Content ".env.example" -Raw
$generated = [ordered]@{}

$placeholders = @(
    "__GENERATE_LAB_TOKEN__",
    "__GENERATE_APP_DB_ADMIN_PASSWORD__",
    "__GENERATE_APP_DB_MIGRATOR_PASSWORD__",
    "__GENERATE_APP_DB_API_PASSWORD__",
    "__GENERATE_APP_DB_WORKER_PASSWORD__",
    "__GENERATE_DEMO_DB_PASSWORD__",
    "__GENERATE_WEBHOOK_PASSWORD__",
    "__GENERATE_GRAFANA_PASSWORD__",
    "__GENERATE_ADMIN_PASSWORD__",
    "__GENERATE_LEAD_PASSWORD__",
    "__GENERATE_ENGINEER_PASSWORD__",
    "__GENERATE_VIEWER_PASSWORD__"
)

foreach ($p in $placeholders) {
    $secret = New-RandomSecret
    $generated[$p] = $secret
    $content = $content.Replace($p, $secret)
}

# Write UTF-8 without BOM and LF line endings so Docker Compose / Linux tools read cleanly
$utf8NoBom = New-Object System.Text.UTF8Encoding($false)
[System.IO.File]::WriteAllText((Join-Path (Get-Location) ".env"), ($content -replace "`r`n", "`n"), $utf8NoBom)

# Write Alertmanager webhook password secret file (consumed by alertmanager container)
New-Item -ItemType Directory -Force -Path "deploy\alertmanager\secrets" | Out-Null
[System.IO.File]::WriteAllText(
    (Join-Path (Get-Location) "deploy\alertmanager\secrets\webhook_password"),
    $generated["__GENERATE_WEBHOOK_PASSWORD__"],
    $utf8NoBom
)

Write-Host "Generated .env with random local credentials." -ForegroundColor Green
Write-Host ""
Write-Host "Seeded user credentials (printed once; stored in .env):" -ForegroundColor Cyan
Write-Host ("  admin     (ADMIN)    : {0}" -f $generated["__GENERATE_ADMIN_PASSWORD__"])
Write-Host ("  e.lead    (LEAD)     : {0}" -f $generated["__GENERATE_LEAD_PASSWORD__"])
Write-Host ("  e.eng     (ENGINEER) : {0}" -f $generated["__GENERATE_ENGINEER_PASSWORD__"])
Write-Host ("  viewer    (VIEWER)   : {0}" -f $generated["__GENERATE_VIEWER_PASSWORD__"])
Write-Host ("  Grafana   (admin)    : {0}" -f $generated["__GENERATE_GRAFANA_PASSWORD__"])
