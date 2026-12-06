param(
    [switch]$PurgeData
)

$ErrorActionPreference = "Stop"

$InstallDir = Join-Path $env:LOCALAPPDATA "NOVA"

# Remove Chrome and Edge NativeMessagingHosts HKCU registry keys
$BrowserRegPaths = @(
    "HKCU:\Software\Google\Chrome\NativeMessagingHosts\com.nova.local_bridge",
    "HKCU:\Software\Microsoft\Edge\NativeMessagingHosts\com.nova.local_bridge"
)
foreach ($NativeRegPath in $BrowserRegPaths) {
    if (Test-Path $NativeRegPath) {
        Remove-Item -Path $NativeRegPath -Recurse -Force
        Write-Host "Removed $NativeRegPath."
    }
}

# Remove opt-in Run autostart entry if present
$RunPath = "HKCU:\Software\Microsoft\Windows\CurrentVersion\Run"
if (Test-Path $RunPath) {
    Remove-ItemProperty -Path $RunPath -Name "NOVACompanion" -ErrorAction SilentlyContinue
    Write-Host "Removed HKCU Run autostart entry if present."
}

if ($PurgeData) {
    if (Test-Path $InstallDir) {
        Remove-Item -Path $InstallDir -Recurse -Force
        Write-Host "Purged $InstallDir including local SQLite queue and config."
    }
} elseif (Test-Path $InstallDir) {
    # Remove executables, manifest, and legacy wrappers while strictly preserving nova_companion.db* & config.json
    $BinaryTargets = @(
        "nova_windows_agent.exe",
        "nova_native_host.exe",
        "com.nova.local_bridge.json",
        "nova_native_host.cmd",
        "nova_companion_start.cmd"
    )
    foreach ($Name in $BinaryTargets) {
        $TargetPath = Join-Path $InstallDir $Name
        if (Test-Path $TargetPath) {
            Remove-Item -Path $TargetPath -Force
        }
    }
    $LegacyAgentDir = Join-Path $InstallDir "windows-agent"
    if (Test-Path $LegacyAgentDir) {
        Remove-Item -Path $LegacyAgentDir -Recurse -Force
    }
    Write-Host "Unregistered NOVA Windows Companion binaries and registry keys. Retained nova_companion.db and config.json in $InstallDir (pass -PurgeData to delete all local data)."
}
