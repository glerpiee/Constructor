$ErrorActionPreference = "Stop"

Write-Host "== BotConstructor Windows Installer Build ==" -ForegroundColor Cyan

# Проверка JDK и jpackage
if (-not (Get-Command "jpackage" -ErrorAction SilentlyContinue)) {
    Write-Error "jpackage не найден в PATH. Установите JDK 17+ и настройте JAVA_HOME."
    exit 1
}

# Проверка WiX Toolset v3 (candle.exe и light.exe)
if (-not (Get-Command "candle.exe" -ErrorAction SilentlyContinue) -or -not (Get-Command "light.exe" -ErrorAction SilentlyContinue)) {
    Write-Error "WiX Toolset v3 (candle.exe / light.exe) не найден в PATH. Установите WiX Toolset v3.11+."
    exit 1
}

$RepoRoot = Resolve-Path (Join-Path $PSScriptRoot "..\..")
Push-Location $RepoRoot
try {
    & .\gradlew.bat :desktopApp:packageMsi :desktopApp:packageWindowsBundle --no-configuration-cache
    if ($LASTEXITCODE -ne 0) {
        exit $LASTEXITCODE
    }

    $MsiPath = Join-Path $RepoRoot "desktopApp\build\compose\binaries\main\msi"
    $ZipPath = Join-Path $RepoRoot "desktopApp\build\compose\binaries\main\windows\Constructor-Windows-Standalone.zip"

    Write-Host "`nГотовые артефакты:" -ForegroundColor Green
    if (Test-Path $MsiPath) {
        Get-ChildItem $MsiPath -Filter "*.msi" | ForEach-Object { Write-Host "  MSI: $($_.FullName)" }
    }
    if (Test-Path $ZipPath) {
        Write-Host "  ZIP: $ZipPath"
    }
} finally {
    Pop-Location
}
