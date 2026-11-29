[CmdletBinding()]
param(
    [Parameter(Position = 0)]
    [ValidateSet("preflight", "setup", "up", "down", "status", "logs", "test", "inject", "reset", "demo", "purge", "help")]
    [string]$Command = "help",

    [Parameter(Position = 1)]
    [string]$Arg1 = "",

    [ValidateSet("core", "observability", "full")]
    [string]$Profile = "full",

    [switch]$Purge
)

$ErrorActionPreference = 'Stop'
$RepoRoot = $PSScriptRoot
Set-Location $RepoRoot

function Ensure-Java21 {
    if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\java.exe"))) {
        return
    }
    if (Test-Path "$env:USERPROFILE\.jdks") {
        $jdk = Get-ChildItem "$env:USERPROFILE\.jdks" -Directory | Where-Object { $_.Name -match "21" } | Select-Object -First 1
        if ($jdk) {
            $env:JAVA_HOME = $jdk.FullName
            $env:PATH = "$($env:JAVA_HOME)\bin;$env:PATH"
        }
    }
}

function Invoke-DockerCompose {
    param([string[]]$ComposeArgs)
    $native = Get-Command docker -ErrorAction SilentlyContinue
    if ($native) {
        & docker compose @ComposeArgs
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
        return
    }
    $wslPath = "/mnt/" + ($RepoRoot.Substring(0,1).ToLower()) + ($RepoRoot.Substring(2) -replace '\\','/')
    $joined = ($ComposeArgs | ForEach-Object { "'$_'" }) -join " "
    wsl -d Ubuntu -- bash -lc "cd '$wslPath' && docker compose $joined"
    if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
}

switch ($Command) {
    "preflight" {
        & "$RepoRoot\scripts\windows\preflight.ps1"
    }
    "setup" {
        & "$RepoRoot\scripts\windows\setup.ps1"
    }
    "up" {
        if (-not (Test-Path ".env")) {
            Write-Host ".env not found; running setup first..." -ForegroundColor Yellow
            & "$RepoRoot\scripts\windows\setup.ps1"
        }
        Invoke-DockerCompose @("--profile", $Profile, "up", "-d", "--build")
        & "$RepoRoot\scripts\windows\wait-healthy.ps1" -Profile $Profile
    }
    "down" {
        Invoke-DockerCompose @("--profile", "full", "down")
    }
    "status" {
        Invoke-DockerCompose @("--profile", "full", "ps")
    }
    "logs" {
        if ([string]::IsNullOrWhiteSpace($Arg1)) {
            Invoke-DockerCompose @("--profile", "full", "logs", "-f", "--tail=100")
        } else {
            Invoke-DockerCompose @("--profile", "full", "logs", "-f", "--tail=100", $Arg1)
        }
    }
    "test" {
        Ensure-Java21
        & "$RepoRoot\mvnw.cmd" -B verify
        if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
        if (Test-Path "$RepoRoot\apps\web\package.json") {
            Push-Location "$RepoRoot\apps\web"
            try {
                npm test
                if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
            } finally {
                Pop-Location
            }
        }
    }
    "inject" {
        & "$RepoRoot\demo\fault-injection\inject.ps1" -Scenario $Arg1
    }
    "reset" {
        & "$RepoRoot\demo\fault-injection\reset.ps1"
    }
    "demo" {
        & "$RepoRoot\demo\fault-injection\demo.ps1"
    }
    "purge" {
        if (-not $Purge) {
            Write-Host "WARNING: This will stop and remove all InfraCare containers AND database/monitoring volumes." -ForegroundColor Red
            $confirm = Read-Host "Type PURGE to continue"
            if ($confirm -ne "PURGE") {
                Write-Host "Aborted."
                exit 0
            }
        }
        Invoke-DockerCompose @("--profile", "full", "down", "-v", "--remove-orphans")
    }
    default {
        Write-Host @"
InfraCare Task Runner (Windows PowerShell)

Usage:
  .\infracare.ps1 preflight                 Check prerequisites, ports, and Docker
  .\infracare.ps1 setup                     Generate .env with random local secrets
  .\infracare.ps1 up [-Profile core|full]   Start stack, wait for health
  .\infracare.ps1 down                      Stop containers (keep volumes)
  .\infracare.ps1 status                    Show container status
  .\infracare.ps1 logs [service]            Follow logs
  .\infracare.ps1 test                      Run backend and frontend tests
  .\infracare.ps1 inject <A|B|C|D|E|F|G>    Inject a lab fault scenario
  .\infracare.ps1 reset                     Reset lab containers only
  .\infracare.ps1 demo                      Run scripted end-to-end demo
  .\infracare.ps1 purge                     Remove project containers AND volumes
"@
    }
}
