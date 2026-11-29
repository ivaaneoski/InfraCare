param(
    [Parameter(Mandatory = $true)]
    [ValidateSet("A", "B", "C", "D", "E", "F", "G")]
    [string]$Scenario
)
$ErrorActionPreference = 'Stop'

function Invoke-Docker {
    param([string[]]$ArgsList)
    $native = Get-Command docker -ErrorAction SilentlyContinue
    if ($native) {
        & docker @ArgsList
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    } else {
        $joined = ($ArgsList | ForEach-Object { "'$_'" }) -join " "
        wsl -d Ubuntu -- bash -lc "docker $joined"
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    }
}

$envMap = @{}
if (Test-Path ".env") {
    Get-Content ".env" | ForEach-Object {
        if ($_ -match "^([^#=]+)=(.*)$") { $envMap[$matches[1].Trim()] = $matches[2].Trim() }
    }
}

switch ($Scenario) {
    "A" {
        Write-Host "Injecting Scenario A: Stopping Northwind storefront (infracare-nw-storefront)..." -ForegroundColor Yellow
        Invoke-Docker @("stop", "infracare-nw-storefront")
    }
    "B" {
        Write-Host "Injecting Scenario B: Stopping Globex tracking API (infracare-gx-tracking-api)..." -ForegroundColor Yellow
        Invoke-Docker @("stop", "infracare-gx-tracking-api")
    }
    "C" {
        Write-Host "Injecting Scenario C: Triggering bounded 90s CPU burn on nw-orders-api..." -ForegroundColor Yellow
        $token = $envMap["LAB_TOKEN"]
        '{"durationSeconds":90,"threads":2}' | wsl -d Ubuntu -- docker exec -i infracare-nw-orders-api curl -fsS -X POST http://localhost:8080/lab/cpu-burn -H "X-Lab-Token: $token" -H "Content-Type: application/json" --data-binary "@-"
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    }
    "D" {
        Write-Host "Injecting Scenario D: Stopping Northwind database (infracare-nw-orders-db)..." -ForegroundColor Yellow
        Invoke-Docker @("stop", "infracare-nw-orders-db")
    }
    "E" {
        Write-Host "Injecting Scenario E: Stopping Northwind DB TCP listener (infracare-nw-orders-db)..." -ForegroundColor Yellow
        Invoke-Docker @("stop", "infracare-nw-orders-db")
    }
    "F" {
        Write-Host "Injecting Scenario F: Triggering bounded 1500ms latency on nw-orders-api..." -ForegroundColor Yellow
        $token = $envMap["LAB_TOKEN"]
        '{"delayMs":1500,"durationSeconds":90}' | wsl -d Ubuntu -- docker exec -i infracare-nw-orders-api curl -fsS -X POST http://localhost:8080/lab/latency -H "X-Lab-Token: $token" -H "Content-Type: application/json" --data-binary "@-"
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    }
    "G" {
        Write-Host "Injecting Scenario G: Triggering 100% 503 error rate on gx-tracking-api..." -ForegroundColor Yellow
        $token = $envMap["LAB_TOKEN"]
        '{"percent":100,"durationSeconds":90}' | wsl -d Ubuntu -- docker exec -i infracare-gx-tracking-api curl -fsS -X POST http://localhost:8080/lab/error-rate -H "X-Lab-Token: $token" -H "Content-Type: application/json" --data-binary "@-"
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
    }
}
Write-Host "Scenario $Scenario injected." -ForegroundColor Green
