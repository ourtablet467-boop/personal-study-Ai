$ErrorActionPreference = "Stop"

$RootDir = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
Push-Location $RootDir
try {
    $OutDir = Join-Path $RootDir "release-checksums"
    New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

    $ApkPath = Join-Path $RootDir "app\build\outputs\apk\debug\app-debug.apk"
    if (Test-Path $ApkPath) {
        $h = Get-FileHash -Path $ApkPath -Algorithm SHA256
        "$($h.Hash.ToLower())  app-debug.apk" | Set-Content -Path (Join-Path (Split-Path -Parent $ApkPath) "SHA256SUMS.txt") -Encoding UTF8
    }

    $ExtFiles = Get-ChildItem -Path "integrations\chrome-extension" -File | Sort-Object Name
    ($ExtFiles | ForEach-Object {
        $h = Get-FileHash -Path $_.FullName -Algorithm SHA256
        "$($h.Hash.ToLower())  $($_.Name)"
    }) | Set-Content -Path (Join-Path $OutDir "chrome-extension.sha256") -Encoding UTF8

    $WinFiles = Get-ChildItem -Path "integrations\windows-agent" -File | Sort-Object Name
    ($WinFiles | ForEach-Object {
        $h = Get-FileHash -Path $_.FullName -Algorithm SHA256
        "$($h.Hash.ToLower())  $($_.Name)"
    }) | Set-Content -Path (Join-Path $OutDir "windows-agent-source.sha256") -Encoding UTF8

    Write-Host "Release checksums generated cleanly."
} finally {
    Pop-Location
}
