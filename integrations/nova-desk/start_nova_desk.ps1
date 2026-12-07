$ErrorActionPreference = "Stop"

$ProjectRoot = "C:\NOVA\personal-study-Ai"
$DeskDir = Join-Path $ProjectRoot "integrations\nova-desk"
$ExpectedProjectId = "gen-lang-client-0652941312"
$ExpectedDatabaseId = "ai-studio-android-personal-85f6b1cb-a57e-4f2d-8df0-0b33709c3b31"

Write-Host "=== NOVA Desk Setup & Launcher ===" -ForegroundColor Cyan

if (-not (Test-Path $DeskDir)) {
    throw "NOVA Desk folder not found at '$DeskDir'. Please verify your extracted folder path."
}
if (-not (Test-Path (Join-Path $DeskDir "package-lock.json"))) {
    throw "package-lock.json is missing in '$DeskDir'."
}

$NodeCmd = Get-Command node -ErrorAction SilentlyContinue
$NpmCmd = Get-Command npm -ErrorAction SilentlyContinue
if (-not $NodeCmd -or -not $NpmCmd) {
    throw "Node.js and npm were not found. Please install Node.js LTS from https://nodejs.org/ and reopen PowerShell."
}
Write-Host ("Node.js detected: " + (& node -v) + " | npm: " + (& npm -v)) -ForegroundColor Green

$EnvExamplePath = Join-Path $DeskDir ".env.example"
$EnvPath = Join-Path $DeskDir ".env"

if (-not (Test-Path $EnvExamplePath)) {
    throw "Missing template file: '$EnvExamplePath'."
}

$RawLines = if (Test-Path $EnvPath) {
    Get-Content -Path $EnvPath -Encoding UTF8
} else {
    Get-Content -Path $EnvExamplePath -Encoding UTF8
}

function Get-EnvValue([string[]]$Lines, [string]$Key) {
    foreach ($Line in $Lines) {
        if ($Line -match ("^\s*" + [regex]::Escape($Key) + "\s*=\s*(.*)$")) {
            return $Matches[1].Trim().Trim('"').Trim("'")
        }
    }
    return ""
}

function Set-EnvValue([string[]]$Lines, [string]$Key, [string]$Value) {
    $Updated = $false
    $Result = New-Object System.Collections.Generic.List[string]
    foreach ($Line in $Lines) {
        if ($Line -match ("^\s*" + [regex]::Escape($Key) + "\s*=")) {
            if (-not $Updated) {
                $Result.Add("$Key=$Value")
                $Updated = $true
            }
        } else {
            $Result.Add($Line)
        }
    }
    if (-not $Updated) {
        $Result.Add("$Key=$Value")
    }
    return $Result.ToArray()
}

function Clean-PastedValue([string]$Raw) {
    if ($null -eq $Raw) { return "" }
    $Val = $Raw.Trim()
    if ($Val -match '^(?:apiKey|appId)\s*:\s*(.+)$') {
        $Val = $Matches[1].Trim()
    }
    return $Val.Trim(',').Trim().Trim('"').Trim("'")
}

$ApiKey = Get-EnvValue $RawLines "VITE_FIREBASE_API_KEY"
$AppId = Get-EnvValue $RawLines "VITE_FIREBASE_APP_ID"
$NeedSave = -not (Test-Path $EnvPath)

if ([string]::IsNullOrWhiteSpace($ApiKey)) {
    Write-Host "`nEnter your Firebase Web App apiKey (from Firebase Console -> Project Settings -> Your apps -> NOVA Desk):" -ForegroundColor Yellow
    $ApiKey = Clean-PastedValue (Read-Host "VITE_FIREBASE_API_KEY (starts with AIza...)")
    if ([string]::IsNullOrWhiteSpace($ApiKey)) {
        throw "VITE_FIREBASE_API_KEY cannot be empty."
    }
    if ($ApiKey -match ":android:" -or $ApiKey -match ":web:") {
        throw "That looks like an App ID, not an apiKey. Please paste the apiKey starting with AIza..."
    }
    $NeedSave = $true
}

if ([string]::IsNullOrWhiteSpace($AppId)) {
    Write-Host "`nEnter your Firebase Web App appId (example format: 1:857057040908:web:...):" -ForegroundColor Yellow
    $AppId = Clean-PastedValue (Read-Host "VITE_FIREBASE_APP_ID")
    if ([string]::IsNullOrWhiteSpace($AppId)) {
        throw "VITE_FIREBASE_APP_ID cannot be empty."
    }
    if ($AppId -match ":android:") {
        throw "You entered the Android App ID (:android:). NOVA Desk requires a Firebase Web App ID (:web:)."
    }
    if ($AppId -notmatch ":web:") {
        throw "Invalid Web App ID format. Expected a Firebase Web App ID containing ':web:'."
    }
    $NeedSave = $true
}

$LinesToWrite = Set-EnvValue $RawLines "VITE_FIREBASE_API_KEY" $ApiKey
$LinesToWrite = Set-EnvValue $LinesToWrite "VITE_FIREBASE_APP_ID" $AppId
$LinesToWrite = Set-EnvValue $LinesToWrite "VITE_FIREBASE_PROJECT_ID" $ExpectedProjectId
$LinesToWrite = Set-EnvValue $LinesToWrite "VITE_FIREBASE_DATABASE_ID" $ExpectedDatabaseId

if ($NeedSave -or (Get-EnvValue $RawLines "VITE_FIREBASE_DATABASE_ID") -ne $ExpectedDatabaseId -or (Get-EnvValue $RawLines "VITE_FIREBASE_PROJECT_ID") -ne $ExpectedProjectId) {
    $Utf8NoBom = New-Object System.Text.UTF8Encoding($false)
    [System.IO.File]::WriteAllLines($EnvPath, $LinesToWrite, $Utf8NoBom)
    Write-Host "Saved $EnvPath cleanly (project & named Firestore DB preserved; keys hidden)." -ForegroundColor Green
} else {
    Write-Host "Existing $EnvPath verified (reusing saved Firebase Web config)." -ForegroundColor Green
}

Push-Location $DeskDir
try {
    $HasVite = Test-Path (Join-Path $DeskDir "node_modules\vite")
    $HasFirebase = Test-Path (Join-Path $DeskDir "node_modules\firebase")
    if (-not ($HasVite -and $HasFirebase)) {
        Write-Host "Installing dependencies from package-lock.json (npm ci)..." -ForegroundColor Cyan
        & npm ci
        if ($LASTEXITCODE -ne 0) {
            throw "npm ci failed with exit code $LASTEXITCODE. Fix the error above and rerun."
        }
        Write-Host "Dependencies installed successfully." -ForegroundColor Green
    } else {
        Write-Host "Dependencies already installed." -ForegroundColor Green
    }

    $PortInUse = $false
    try {
        $Probe = New-Object System.Net.Sockets.TcpClient
        $Probe.Connect("127.0.0.1", 5173)
        $Probe.Close()
        $PortInUse = $true
    } catch {
        $PortInUse = $false
    }

    if ($PortInUse) {
        Write-Host "NOVA Desk is already listening on http://localhost:5173. Opening Chrome..." -ForegroundColor Green
        try { Start-Process "chrome.exe" "http://localhost:5173" } catch { Start-Process "http://localhost:5173" }
    } else {
        Write-Host "Starting NOVA Desk on http://localhost:5173 (press Ctrl+C here to stop)..." -ForegroundColor Cyan
        $OpenJob = Start-Job -ScriptBlock {
            for ($i = 0; $i -lt 40; $i++) {
                try {
                    $Tcp = New-Object System.Net.Sockets.TcpClient
                    $Tcp.Connect("127.0.0.1", 5173)
                    $Tcp.Close()
                    try { Start-Process "chrome.exe" "http://localhost:5173" } catch { Start-Process "http://localhost:5173" }
                    break
                } catch {
                    Start-Sleep -Milliseconds 500
                }
            }
        }

        try {
            & npm run dev
            if ($LASTEXITCODE -ne 0) {
                throw "NOVA Desk dev server exited with code $LASTEXITCODE."
            }
        } finally {
            if ($OpenJob) {
                Stop-Job $OpenJob -ErrorAction SilentlyContinue | Out-Null
                Remove-Job $OpenJob -Force -ErrorAction SilentlyContinue | Out-Null
            }
        }
    }
} finally {
    Pop-Location
}
