$ErrorActionPreference = 'Stop'

Write-Host "Resetting all lab containers (non-lab data untouched)..." -ForegroundColor Cyan
$labContainers = @(
    "infracare-nw-orders-db",
    "infracare-nw-orders-api",
    "infracare-nw-storefront",
    "infracare-gx-tracking-api",
    "infracare-gx-gateway"
)

$native = Get-Command docker -ErrorAction SilentlyContinue
foreach ($c in $labContainers) {
    if ($native) {
        & docker start $c | Out-Null
    } else {
        wsl -d Ubuntu -- docker start $c | Out-Null
    }
}

$envMap = @{}
if (Test-Path ".env") {
    Get-Content ".env" | ForEach-Object {
        if ($_ -match "^([^#=]+)=(.*)$") { $envMap[$matches[1].Trim()] = $matches[2].Trim() }
    }
}
$token = $envMap["LAB_TOKEN"]
if ($token) {
    try {
        wsl -d Ubuntu -- docker exec infracare-nw-orders-api curl -fsS -X POST http://localhost:8080/lab/reset -H "X-Lab-Token: $token" | Out-Null
        wsl -d Ubuntu -- docker exec infracare-gx-tracking-api curl -fsS -X POST http://localhost:8080/lab/reset -H "X-Lab-Token: $token" | Out-Null
    } catch {}
}

Write-Host "Lab containers restored." -ForegroundColor Green
