$ErrorActionPreference = "Stop"

$ScriptDir = Split-Path -Parent $MyInvocation.MyCommand.Path
Push-Location $ScriptDir
try {
    $PyInstaller = Get-Command pyinstaller -ErrorAction SilentlyContinue
    if (-not $PyInstaller) {
        $PyInstaller = Get-Command python -ErrorAction SilentlyContinue
        if (-not $PyInstaller) {
            throw "PyInstaller was not found. Install it with: pip install pyinstaller -r requirements.txt"
        }
        $UseModule = $true
    } else {
        $UseModule = $false
    }

    Write-Host "Building nova_windows_agent.exe (console=False tray daemon)..."
    if ($UseModule) {
        python -m PyInstaller --noconfirm --clean nova_windows_agent.spec
    } else {
        pyinstaller --noconfirm --clean nova_windows_agent.spec
    }

    Write-Host "Building nova_native_host.exe (console=True Chrome stdio bridge)..."
    if ($UseModule) {
        python -m PyInstaller --noconfirm --clean nova_native_host.spec
    } else {
        pyinstaller --noconfirm --clean nova_native_host.spec
    }

    $DaemonExe = Join-Path $ScriptDir "dist\nova_windows_agent.exe"
    $HostExe = Join-Path $ScriptDir "dist\nova_native_host.exe"
    if (-not (Test-Path $DaemonExe)) { throw "Expected build artifact missing: $DaemonExe" }
    if (-not (Test-Path $HostExe)) { throw "Expected build artifact missing: $HostExe" }

    $SumPath = Join-Path $ScriptDir "dist\SHA256SUMS.txt"
    $Lines = @($DaemonExe, $HostExe) | ForEach-Object {
        $h = Get-FileHash -Path $_ -Algorithm SHA256
        "$($h.Hash.ToLower())  $(Split-Path -Leaf $_)"
    }
    $Lines | Set-Content -Path $SumPath -Encoding UTF8
    Write-Host "Built release executables and wrote SHA-256 checksums to $SumPath"
} finally {
    Pop-Location
}
