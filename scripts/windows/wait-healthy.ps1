param(
    [string]$Profile = "full",
    [int]$TimeoutSeconds = 240
)
$ErrorActionPreference = 'Stop'

$deadline = (Get-Date).AddSeconds($TimeoutSeconds)
Write-Host ("Waiting up to {0}s for containers (profile: {1}) to become healthy..." -f $TimeoutSeconds, $Profile) -ForegroundColor Cyan

function Get-ContainerStates {
    $native = Get-Command docker -ErrorAction SilentlyContinue
    if ($native) {
        $raw = docker compose --profile $Profile ps --format json 2>&1
    } else {
        $wslPath = "/mnt/" + ((Get-Location).Path.Substring(0,1).ToLower()) + ((Get-Location).Path.Substring(2) -replace '\\','/')
        $raw = wsl -d Ubuntu -- bash -lc "cd '$wslPath' && docker compose --profile $Profile ps --format json" 2>&1
    }
    $items = @()
    foreach ($line in $raw) {
        if ($line -match '^\{') {
            $items += ($line | ConvertFrom-Json)
        }
    }
    return $items
}

while ((Get-Date) -lt $deadline) {
    $containers = Get-ContainerStates
    if ($containers.Count -gt 0) {
        $unhealthy = $containers | Where-Object {
            $_.State -ne "running" -or ($_.Health -and $_.Health -ne "healthy")
        }
        if ($unhealthy.Count -eq 0) {
            Write-Host ("All {0} containers are running and healthy." -f $containers.Count) -ForegroundColor Green
            exit 0
        }
    }
    Start-Sleep -Seconds 3
}

Write-Host "Timed out waiting for containers to become healthy. Current state:" -ForegroundColor Red
Get-ContainerStates | Format-Table Name, State, Health, Status -AutoSize
exit 1
