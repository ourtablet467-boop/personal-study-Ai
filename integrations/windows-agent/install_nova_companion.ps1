param(
    [Parameter(Mandatory = $true)]
    [string]$ExtensionId,

    [string]$DeviceName = $env:COMPUTERNAME,

    [string]$DeskUrl = "http://localhost:5173",

    [switch]$EnableAutoStart
)

$ErrorActionPreference = "Stop"

$InstallDir = Join-Path $env:LOCALAPPDATA "NOVA"
$AgentDir = Join-Path $InstallDir "windows-agent"
New-Item -ItemType Directory -Force -Path $AgentDir | Out-Null

# Copy Windows companion scripts into %LOCALAPPDATA%\NOVA\windows-agent
$SourceDir = Split-Path -Parent $MyInvocation.MyCommand.Path
Get-ChildItem -Path $SourceDir -Filter "*.py" | Copy-Item -Destination $AgentDir -Force

# Locate Python interpreter
$PythonExe = (Get-Command python.exe -ErrorAction SilentlyContinue | Select-Object -First 1).Source
if (-not $PythonExe) {
    $PythonExe = (Get-Command py.exe -ErrorAction SilentlyContinue | Select-Object -First 1).Source
}
if (-not $PythonExe) {
    throw "Python 3.10+ was not found on PATH. Install Python or build nova_windows_agent.exe via PyInstaller first."
}

# Create Native Messaging launcher .cmd (Chrome spawns this with --native-host)
$NativeHostCmd = Join-Path $InstallDir "nova_native_host.cmd"
@"
@echo off
"$PythonExe" "$AgentDir\nova_windows_agent.py" --native-host %*
"@ | Set-Content -Path $NativeHostCmd -Encoding ASCII

# Create Daemon launcher .cmd
$DaemonCmd = Join-Path $InstallDir "nova_companion_start.cmd"
@"
@echo off
start "" /B "$PythonExe"w "$AgentDir\nova_windows_agent.py"
"@ | Set-Content -Path $DaemonCmd -Encoding ASCII

# Generate config.json in %LOCALAPPDATA%\NOVA\config.json if missing (no secrets/tokens embedded)
$ConfigPath = Join-Path $InstallDir "config.json"
if (-not (Test-Path $ConfigPath)) {
    $DefaultConfig = @{
        firebase_project_id = "gen-lang-client-0652941312"
        firestore_database_id = "ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31"
        device_id = ("win_" + ($env:COMPUTERNAME.ToLower() -replace "[^a-z0-9_-]", "_"))
        device_name = $DeviceName
        desk_url = $DeskUrl
        monitoring_enabled = $true
        focus_shield_active = $false
        poll_interval_seconds = 5
        idle_threshold_seconds = 180
        sync_interval_seconds = 180
        rules = @{}
    }
    $DefaultConfig | ConvertTo-Json -Depth 4 | Set-Content -Path $ConfigPath -Encoding UTF8
}

# Write NativeMessagingHosts manifest with Extension ID
$ManifestPath = Join-Path $InstallDir "com.nova.local_bridge.json"
$Manifest = @{
    name = "com.nova.local_bridge"
    description = "NOVA Windows Companion Native Messaging Bridge"
    path = $NativeHostCmd
    type = "stdio"
    allowed_origins = @("chrome-extension://$ExtensionId/")
}
$Manifest | ConvertTo-Json -Depth 3 | Set-Content -Path $ManifestPath -Encoding UTF8

# Register HKCU NativeMessagingHosts entry for Google Chrome (non-admin per-user install)
$RegPath = "HKCU:\Software\Google\Chrome\NativeMessagingHosts\com.nova.local_bridge"
New-Item -Path $RegPath -Force | Out-Null
Set-ItemProperty -Path $RegPath -Name "(Default)" -Value $ManifestPath

if ($EnableAutoStart) {
    $RunPath = "HKCU:\Software\Microsoft\Windows\CurrentVersion\Run"
    Set-ItemProperty -Path $RunPath -Name "NOVACompanion" -Value "`"$PythonExe`" `"$AgentDir\nova_windows_agent.py`""
    Write-Host "Enabled HKCU Run autostart as requested."
}

Write-Host "NOVA Windows Companion installed to $InstallDir"
Write-Host "Registered com.nova.local_bridge for chrome-extension://$ExtensionId/"
