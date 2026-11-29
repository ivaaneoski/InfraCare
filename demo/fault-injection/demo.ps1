$ErrorActionPreference = 'Stop'

Write-Host "=== InfraCare End-to-End Demo (Scenario A) ===" -ForegroundColor Cyan
$envMap = @{}
Get-Content ".env" | ForEach-Object {
    if ($_ -match "^([^#=]+)=(.*)$") { $envMap[$matches[1].Trim()] = $matches[2].Trim() }
}
$webPort = if ($envMap["WEB_PORT"]) { $envMap["WEB_PORT"] } else { "8080" }
$baseUrl = "http://127.0.0.1:$webPort"

Write-Host "1. Injecting Scenario A (stopping infracare-nw-storefront)..."
& "$PSScriptRoot\inject.ps1" -Scenario A

Write-Host "2. Waiting up to 90s for Prometheus/Alertmanager to fire ServiceEndpointDown and create an incident..."
$session = New-Object Microsoft.PowerShell.Commands.WebRequestSession
$null = Invoke-RestMethod -Uri "$baseUrl/api/v1/auth/login" -Method Post -ContentType "application/json" -WebSession $session `
    -Body (@{ username = "e.eng"; password = $envMap["SEED_ENGINEER_PASSWORD"] } | ConvertTo-Json)

$incident = $null
for ($i = 0; $i -lt 30; $i++) {
    $res = Invoke-RestMethod -Uri "$baseUrl/api/v1/incidents?activeOnly=true" -WebSession $session
    $incident = $res.items | Where-Object { $_.serviceKey -eq "nw-storefront" } | Select-Object -First 1
    if ($incident) { break }
    Start-Sleep -Seconds 3
}
if (-not $incident) { throw "Timed out waiting for Alertmanager incident for nw-storefront." }
Write-Host ("   Created incident: {0} ({1})" -f $incident.reference, $incident.status) -ForegroundColor Green

Write-Host "3. Acknowledging and requesting recovery (restart-nginx-demo) as e.eng..."
$csrf = (Invoke-RestMethod -Uri "$baseUrl/api/v1/auth/csrf" -WebSession $session).token
$headers = @{ "X-XSRF-TOKEN" = $csrf }
$null = Invoke-RestMethod -Uri "$baseUrl/api/v1/incidents/$($incident.id)/acknowledge" -Method Post -WebSession $session -Headers $headers
$task = Invoke-RestMethod -Uri "$baseUrl/api/v1/incidents/$($incident.id)/recovery-requests" -Method Post -WebSession $session -Headers $headers `
    -ContentType "application/json" -Body (@{ actionId = "restart-nginx-demo"; reason = "Demo Scenario A recovery" } | ConvertTo-Json)
Write-Host ("   Requested task: {0} ({1})" -f $task.reference, $task.status) -ForegroundColor Green

Write-Host "4. Logging in as e.lead (four-eyes approval) and approving..."
$leadSession = New-Object Microsoft.PowerShell.Commands.WebRequestSession
$null = Invoke-RestMethod -Uri "$baseUrl/api/v1/auth/login" -Method Post -ContentType "application/json" -WebSession $leadSession `
    -Body (@{ username = "e.lead"; password = $envMap["SEED_LEAD_PASSWORD"] } | ConvertTo-Json)
$leadCsrf = (Invoke-RestMethod -Uri "$baseUrl/api/v1/auth/csrf" -WebSession $leadSession).token
$null = Invoke-RestMethod -Uri "$baseUrl/api/v1/recovery-requests/$($task.id)/approve" -Method Post -WebSession $leadSession -Headers @{ "X-XSRF-TOKEN" = $leadCsrf }

Write-Host "5. Waiting for worker execution and API health verification..."
for ($i = 0; $i -lt 30; $i++) {
    $updated = Invoke-RestMethod -Uri "$baseUrl/api/v1/incidents/$($incident.id)" -WebSession $leadSession
    if ($updated.status -eq "RESOLVED") {
        Write-Host ("   Incident {0} RESOLVED (resolutionType={1})" -f $updated.reference, $updated.resolutionType) -ForegroundColor Green
        exit 0
    }
    Start-Sleep -Seconds 3
}
throw "Incident did not reach RESOLVED within 90s."
