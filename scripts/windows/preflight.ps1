$ErrorActionPreference = 'Stop'

Write-Host "=== InfraCare Preflight Check ===" -ForegroundColor Cyan
$failures = @()

function Check-Tool {
    param([string]$Name, [scriptblock]$Probe)
    try {
        $out = & $Probe 2>&1 | Select-Object -First 1
        Write-Host ("[OK]   {0}: {1}" -f $Name, $out) -ForegroundColor Green
        return $true
    } catch {
        Write-Host ("[FAIL] {0}: {1}" -f $Name, $_.Exception.Message) -ForegroundColor Red
        return $false
    }
}

# 1. PowerShell version
if ($PSVersionTable.PSVersion.Major -ge 5) {
    Write-Host ("[OK]   PowerShell: {0}" -f $PSVersionTable.PSVersion) -ForegroundColor Green
} else {
    $failures += "PowerShell 5.1+ required"
}

# 2. Java 21
$javaExe = $null
if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\java.exe"))) {
    $javaExe = Join-Path $env:JAVA_HOME "bin\java.exe"
} elseif (Test-Path "$env:USERPROFILE\.jdks") {
    $candidate = Get-ChildItem "$env:USERPROFILE\.jdks" -Directory | Where-Object { $_.Name -match "21" } | Select-Object -First 1
    if ($candidate -and (Test-Path (Join-Path $candidate.FullName "bin\java.exe"))) {
        $javaExe = Join-Path $candidate.FullName "bin\java.exe"
    }
}
if (-not $javaExe) {
    $cmd = Get-Command java -ErrorAction SilentlyContinue
    if ($cmd) { $javaExe = $cmd.Source }
}

if ($javaExe) {
    $verOutput = cmd /c "`"$javaExe`" -version 2>&1"
    $firstLine = ($verOutput | Select-Object -First 1)
    if ($firstLine -match '"21\.') {
        Write-Host ("[OK]   Java 21: {0} ({1})" -f $firstLine, $javaExe) -ForegroundColor Green
    } else {
        Write-Host ("[WARN] Java found ({0}) at {1}, but JDK 21 LTS is required." -f $firstLine, $javaExe) -ForegroundColor Yellow
        $failures += "JDK 21 LTS not found in JAVA_HOME or PATH"
    }
} else {
    Write-Host "[FAIL] Java not found" -ForegroundColor Red
    $failures += "JDK 21 LTS not installed"
}

# 3. Node.js & npm
if (-not (Check-Tool "Node.js" { node -v })) { $failures += "Node.js LTS not installed" }
if (-not (Check-Tool "npm" { npm -v })) { $failures += "npm not installed" }

# 4. Git
if (-not (Check-Tool "Git" { git --version })) { $failures += "Git not installed" }

# 5. Docker (native Docker Desktop or WSL2 Docker Engine)
$dockerMode = $null
$nativeDocker = Get-Command docker -ErrorAction SilentlyContinue
if ($nativeDocker) {
    try {
        $dVer = & docker --version
        $null = & docker info 2>&1
        if ($LASTEXITCODE -eq 0) {
            Write-Host ("[OK]   Docker Desktop: {0}" -f $dVer) -ForegroundColor Green
            $dockerMode = "native"
        }
    } catch {}
}

if (-not $dockerMode) {
    $wsl = Get-Command wsl -ErrorAction SilentlyContinue
    if ($wsl) {
        try {
            $wslVer = wsl -d Ubuntu -- docker --version 2>&1
            if ($LASTEXITCODE -eq 0) {
                $null = wsl -d Ubuntu -- docker info 2>&1
                if ($LASTEXITCODE -eq 0) {
                    Write-Host ("[OK]   Docker Engine (WSL2 Ubuntu): {0}" -f $wslVer) -ForegroundColor Green
                    $dockerMode = "wsl"
                }
            }
        } catch {}
    }
}

if (-not $dockerMode) {
    Write-Host "[FAIL] Docker daemon not reachable (checked Docker Desktop and WSL2 Ubuntu)" -ForegroundColor Red
    $failures += "Start Docker Desktop (WSL2 backend) or WSL2 Docker Engine"
}

# 6. Port checks (configurable defaults)
$portsToCheck = @(8080, 3000, 9090, 9093, 8025)
if (Test-Path ".env") {
    Get-Content ".env" | ForEach-Object {
        if ($_ -match "^(WEB_PORT|GRAFANA_PORT|PROMETHEUS_PORT|ALERTMANAGER_PORT|MAILPIT_PORT)=(\d+)$") {
            $portsToCheck += [int]$matches[2]
        }
    }
    $portsToCheck = $portsToCheck | Select-Object -Unique
}

$excludedRaw = netsh interface ipv4 show excludedportrange protocol=tcp 2>&1
$excludedRanges = @()
foreach ($line in $excludedRaw) {
    if ($line -match "^\s*(\d+)\s+(\d+)") {
        $excludedRanges += [pscustomobject]@{ Start = [int]$matches[1]; End = [int]$matches[2] }
    }
}

$listeners = Get-NetTCPConnection -State Listen -ErrorAction SilentlyContinue | Select-Object -ExpandProperty LocalPort
foreach ($port in $portsToCheck) {
    $inExcluded = $excludedRanges | Where-Object { $port -ge $_.Start -and $port -le $_.End }
    if ($inExcluded) {
        Write-Host ("[FAIL] Port {0} is in a Hyper-V excluded range ({1}-{2}). Override in .env." -f $port, $inExcluded[0].Start, $inExcluded[0].End) -ForegroundColor Red
        $failures += "Port $port in Hyper-V excluded range"
    } elseif ($listeners -contains $port) {
        Write-Host ("[WARN] Port {0} is currently in use on host." -f $port) -ForegroundColor Yellow
    } else {
        Write-Host ("[OK]   Port {0} is free" -f $port) -ForegroundColor Green
    }
}

# 7. RAM check
try {
    $ramGb = [math]::Round((Get-CimInstance Win32_ComputerSystem).TotalPhysicalMemory / 1GB, 1)
    if ($ramGb -lt 8) {
        Write-Host ("[WARN] System RAM: {0} GB (8 GB minimum, 16 GB recommended)" -f $ramGb) -ForegroundColor Yellow
    } else {
        Write-Host ("[OK]   System RAM: {0} GB" -f $ramGb) -ForegroundColor Green
    }
} catch {
    Write-Host "[INFO] System RAM check skipped (CIM unavailable in restricted shell)" -ForegroundColor DarkGray
}

if ($failures.Count -gt 0) {
    Write-Host "`nPreflight failed:" -ForegroundColor Red
    $failures | ForEach-Object { Write-Host " - $_" -ForegroundColor Red }
    exit 1
}

Write-Host "`nPreflight passed. Ready for setup." -ForegroundColor Cyan
