# Build Windows desktop packages for Pvelo (unpacked app, MSI, EXE).
# Requires JDK 17/21 with jpackage, plus WiX Toolset 3.x for MSI/EXE.
$ErrorActionPreference = "Stop"

$Root = Split-Path -Parent $PSScriptRoot
Set-Location $Root

function Find-JavaHome {
    if ($env:JAVA_HOME -and (Test-Path (Join-Path $env:JAVA_HOME "bin\java.exe"))) {
        return $env:JAVA_HOME
    }
    $java = Get-Command java -ErrorAction SilentlyContinue
    if ($java) {
        return (Resolve-Path (Join-Path $java.Source "..\..")).Path
    }
    throw "Set JAVA_HOME to a JDK 17+ install that includes jpackage."
}

$JavaHome = Find-JavaHome
$env:JAVA_HOME = $JavaHome
$env:PATH = "$(Join-Path $JavaHome 'bin');$env:PATH"

$Jpackage = Join-Path $JavaHome "bin\jpackage.exe"
if (-not (Test-Path $Jpackage)) {
    throw "jpackage.exe is missing from $JavaHome. Install a full JDK 17 or 21 (Temurin recommended)."
}

$WixCandle = Get-Command candle.exe -ErrorAction SilentlyContinue
if (-not $WixCandle) {
    Write-Host "WiX Toolset 3.x was not found on PATH. MSI/EXE packaging needs candle.exe and light.exe."
    Write-Host "Install from https://wixtoolset.org/ then re-run this script."
}

Write-Host "==> Unpacked Windows app"
& .\gradlew.bat :desktopApp:createDistributable --no-daemon
if ($LASTEXITCODE -ne 0) { throw "createDistributable failed" }

$Dist = Join-Path $Root "desktopApp\build\compose\binaries\main"
$AppExe = Join-Path $Dist "app\Pvelo\Pvelo.exe"

if ($WixCandle) {
    Write-Host "==> MSI installer"
    & .\gradlew.bat :desktopApp:packageMsi --no-daemon
    if ($LASTEXITCODE -ne 0) { throw "packageMsi failed" }

    Write-Host "==> EXE installer"
    & .\gradlew.bat :desktopApp:packageExe --no-daemon
    if ($LASTEXITCODE -ne 0) { throw "packageExe failed" }
}

Write-Host ""
Write-Host "Artifacts under: $Dist"
if (Test-Path $AppExe) {
    Write-Host "Unpacked app: $AppExe"
}
Get-ChildItem -Path $Dist -Recurse -Include *.msi, *.exe |
    Where-Object { $_.FullName -match '\\(msi|exe)\\' } |
    ForEach-Object { Write-Host $_.FullName }

Write-Host ""
Write-Host "Video compression needs ffmpeg on PATH, or set PVELO_FFMPEG to ffmpeg.exe."
Write-Host "Done."
