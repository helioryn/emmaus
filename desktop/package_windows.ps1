# Build the Windows MSI installer for Emmaus.
#
# Run on Windows 10/11 with JDK 21 and WiX Toolset 3.14 on PATH
# (candle.exe and light.exe), from this desktop folder:
#
#   .\package_windows.ps1             # version from build.gradle.kts
#   .\package_windows.ps1 1.1.3       # explicit version
#   $env:EMMAUS_DIST = "D:\out"; .\package_windows.ps1
#
# It runs the tests and packageMsi, copies the MSI to ..\dist\Emmaus-<version>.msi
# and prints the path, size and SHA-256.
param(
    [string]$Version = ""
)
$ErrorActionPreference = "Stop"
Set-Location -LiteralPath $PSScriptRoot

if ([string]::IsNullOrWhiteSpace($Version)) {
    $match = Select-String -Path (Join-Path $PSScriptRoot "build.gradle.kts") -Pattern '^version = "([^"]+)"' | Select-Object -First 1
    if (-not $match) {
        throw "Could not read the app version from build.gradle.kts"
    }
    $Version = $match.Matches[0].Groups[1].Value
}

$out = if ([string]::IsNullOrWhiteSpace($env:EMMAUS_DIST)) { Join-Path $PSScriptRoot "..\dist" } else { $env:EMMAUS_DIST }
New-Item -ItemType Directory -Force -Path $out | Out-Null

$gradlew = Join-Path $PSScriptRoot "gradlew.bat"
if (-not (Test-Path -LiteralPath $gradlew)) {
    throw "gradlew.bat not found in $PSScriptRoot"
}

Write-Host "Building Windows MSI for Emmaus $Version..."
& $gradlew test packageMsi --no-daemon --stacktrace
if ($LASTEXITCODE -ne 0) {
    throw "Gradle build failed (exit code $LASTEXITCODE). Check the test/packageMsi output above."
}

$msiDir = Join-Path $PSScriptRoot "build\compose\binaries\main\msi"
$msi = Get-ChildItem -LiteralPath $msiDir -Filter "*.msi" -ErrorAction SilentlyContinue |
    Sort-Object LastWriteTime -Descending |
    Select-Object -First 1
if (-not $msi) {
    throw "No MSI was produced under $msiDir. Check that WiX Toolset 3.14 is installed and candle.exe/light.exe are on PATH."
}

$target = Join-Path $out "Emmaus-$Version.msi"
Copy-Item -LiteralPath $msi.FullName -Destination $target -Force
$file = Get-Item -LiteralPath $target
$hash = Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256

Write-Host ""
Write-Host "MSI:     $($file.FullName)"
Write-Host "Size:    $($file.Length) bytes"
Write-Host "SHA-256: $($hash.Hash.ToLowerInvariant())"
