param(
    [switch]$PurgeData
)

$ErrorActionPreference = "Stop"

$InstallDir = Join-Path $env:LOCALAPPDATA "NOVA"

# Remove Chrome NativeMessagingHosts registry key
$NativeRegPath = "HKCU:\Software\Google\Chrome\NativeMessagingHosts\com.nova.local_bridge"
if (Test-Path $NativeRegPath) {
    Remove-Item -Path $NativeRegPath -Recurse -Force
    Write-Host "Removed HKCU NativeMessagingHosts entry."
}

# Remove opt-in Run autostart entry if present
$RunPath = "HKCU:\Software\Microsoft\Windows\CurrentVersion\Run"
if (Test-Path $RunPath) {
    Remove-ItemProperty -Path $RunPath -Name "NOVACompanion" -ErrorAction SilentlyContinue
    Write-Host "Removed HKCU Run autostart entry if present."
}

if ($PurgeData -and (Test-Path $InstallDir)) {
    Remove-Item -Path $InstallDir -Recurse -Force
    Write-Host "Deleted $InstallDir cleanly."
} else {
    Write-Host "Unregistered NOVA Windows Companion. Local SQLite database retained in $InstallDir (pass -PurgeData to delete)."
}
