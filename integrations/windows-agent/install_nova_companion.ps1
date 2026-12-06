param(
    [Parameter(Mandatory = $true)]
    [string]$ExtensionId,

    [string]$DeviceName = $env:COMPUTERNAME,

    [string]$DeskUrl = "http://localhost:5173",

    [switch]$EnableAutoStart
)

$ErrorActionPreference = "Stop"

# Strictly validate Chromium Extension ID format (32 lowercase letters a-p)
$TrimmedExtId = $ExtensionId.Trim()
if ($TrimmedExtId -notmatch "^[a-p]{32}$") {
    throw "Invalid Chrome Extension ID '$ExtensionId'. Expected exactly 32 lowercase characters in range a-p from chrome://extensions."
}

$InstallDir = Join-Path $env:LOCALAPPDATA "NOVA"
$LogDir = Join-Path $InstallDir "logs"
New-Item -ItemType Directory -Force -Path $InstallDir | Out-Null
New-Item -ItemType Directory -Force -Path $LogDir | Out-Null

# Existing %LOCALAPPDATA%\NOVA\nova_companion.db (and WAL files) and config.json are strictly preserved across upgrades.
$SourceDir = Split-Path -Parent $MyInvocation.MyCommand.Path
$DistDir = Join-Path $SourceDir "dist"

$DistDaemonExe = Join-Path $DistDir "nova_windows_agent.exe"
$DistNativeExe = Join-Path $DistDir "nova_native_host.exe"
$LocalDaemonExe = Join-Path $SourceDir "nova_windows_agent.exe"
$LocalNativeExe = Join-Path $SourceDir "nova_native_host.exe"

if ((-not (Test-Path $DistDaemonExe) -or -not (Test-Path $DistNativeExe)) -and
    (-not (Test-Path $LocalDaemonExe) -or -not (Test-Path $LocalNativeExe))) {
    $BuildScript = Join-Path $SourceDir "build_windows_release.ps1"
    if (Test-Path $BuildScript) {
        Write-Host "Prebuilt Windows .exe binaries not found; building standalone PyInstaller executables..."
        & $BuildScript
    }
}

$ResolvedDaemonExe = if (Test-Path $DistDaemonExe) { $DistDaemonExe } elseif (Test-Path $LocalDaemonExe) { $LocalDaemonExe } else { "" }
$ResolvedNativeExe = if (Test-Path $DistNativeExe) { $DistNativeExe } elseif (Test-Path $LocalNativeExe) { $LocalNativeExe } else { "" }

if (-not $ResolvedDaemonExe -or -not $ResolvedNativeExe) {
    throw "Missing nova_windows_agent.exe or nova_native_host.exe. Run .\build_windows_release.ps1 with PyInstaller installed before installing."
}

$InstalledDaemonExe = Join-Path $InstallDir "nova_windows_agent.exe"
$InstalledNativeExe = Join-Path $InstallDir "nova_native_host.exe"

Copy-Item -Path $ResolvedDaemonExe -Destination $InstalledDaemonExe -Force
Copy-Item -Path $ResolvedNativeExe -Destination $InstalledNativeExe -Force

# Remove any legacy .cmd wrapper artifacts from prior Phase 4.2 alpha installs
foreach ($LegacyCmd in @("nova_native_host.cmd", "nova_companion_start.cmd")) {
    $LegacyPath = Join-Path $InstallDir $LegacyCmd
    if (Test-Path $LegacyPath) {
        Remove-Item -Path $LegacyPath -Force
    }
}

# Generate config.json only if absent (never overwrites custom user rules or device config; no secrets embedded)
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

# Write NativeMessagingHosts manifest pointing directly to standalone nova_native_host.exe (no .cmd/.bat wrapper)
$ManifestPath = Join-Path $InstallDir "com.nova.local_bridge.json"
$Manifest = @{
    name = "com.nova.local_bridge"
    description = "NOVA Windows Companion Native Messaging Bridge"
    path = $InstalledNativeExe
    type = "stdio"
    allowed_origins = @("chrome-extension://$TrimmedExtId/")
}
$Manifest | ConvertTo-Json -Depth 3 | Set-Content -Path $ManifestPath -Encoding UTF8

# Register per-user HKCU NativeMessagingHosts keys for both Google Chrome and Microsoft Edge (no admin needed)
$BrowserRegPaths = @(
    "HKCU:\Software\Google\Chrome\NativeMessagingHosts\com.nova.local_bridge",
    "HKCU:\Software\Microsoft\Edge\NativeMessagingHosts\com.nova.local_bridge"
)
foreach ($RegPath in $BrowserRegPaths) {
    New-Item -Path $RegPath -Force | Out-Null
    Set-ItemProperty -Path $RegPath -Name "(Default)" -Value $ManifestPath
}

# Strictly opt-in autostart
$RunPath = "HKCU:\Software\Microsoft\Windows\CurrentVersion\Run"
if ($EnableAutoStart) {
    if (-not (Test-Path $RunPath)) {
        New-Item -Path $RunPath -Force | Out-Null
    }
    Set-ItemProperty -Path $RunPath -Name "NOVACompanion" -Value "`"$InstalledDaemonExe`""
    Write-Host "Enabled opt-in HKCU Run autostart for $InstalledDaemonExe."
} else {
    Write-Host "HKCU Run autostart skipped (pass -EnableAutoStart to enable)."
}

Write-Host "NOVA Windows Companion installed cleanly to $InstallDir"
Write-Host "Registered Native Messaging EXE: $InstalledNativeExe"
Write-Host "Allowed Chrome/Edge Extension Origin: chrome-extension://$TrimmedExtId/"
