# Fetch the frida-inject binary that matches the bundled frida-server.
#
#   powershell -NoProfile -ExecutionPolicy Bypass -File tools/fetch-frida-inject.ps1 [-Out <path>]
#
# The gradle build runs this automatically (app/build.gradle.kts) and stages
# the result into app/build/generated/jniLibs/arm64-v8a/libfrida-inject.so.
# The download is cached in tools/frida-inject/ (gitignored).
param(
    [string]$Out = "app/build/generated/jniLibs/arm64-v8a/libfrida-inject.so"
)
$ErrorActionPreference = "Stop"

# must match the frida-server bundled in app/src/main/jniLibs (libfrida-server.so)
$Version = "17.32.1"
$BaseUrl = "https://github.com/frida/frida/releases/download/$Version"
$Cache = Join-Path $PSScriptRoot "frida-inject"

New-Item -ItemType Directory -Force -Path $Cache, (Split-Path $Out -Parent) | Out-Null

$plain = Join-Path $Cache "frida-inject-$Version-android-arm64"
$xz = "$plain.xz"

if (-not (Test-Path $plain)) {
    if (-not (Test-Path $xz)) {
        Write-Host "fetch-frida-inject: downloading $Version (android-arm64)"
        Invoke-WebRequest -Uri "$BaseUrl/frida-inject-$Version-android-arm64.xz" `
            -OutFile $xz -UseBasicParsing
    }
    # .xz -> raw with python's lzma (no native xz tools on stock windows)
    $py = Get-Command py -ErrorAction SilentlyContinue
    if (-not $py) { $py = Get-Command python -ErrorAction SilentlyContinue }
    if (-not $py) { throw "fetch-frida-inject: python (py launcher) is required to unpack .xz" }
    & $py.Source "$PSScriptRoot\unxz.py" $xz $plain
    if ($LASTEXITCODE -ne 0) { throw "fetch-frida-inject: unpack failed" }
}

# sanity: must be an ELF64 aarch64 image
$bytes = [System.IO.File]::ReadAllBytes($plain)[0..19]
$magic = (($bytes | ForEach-Object { '{0:X2}' -f $_ }) -join ' ')
if ($magic -notlike '7F 45 4C 46 02*') {
    throw "fetch-frida-inject: downloaded file is not an aarch64 ELF (magic: $magic)"
}

Copy-Item $plain $Out -Force
Write-Host "fetch-frida-inject: OK -> $Out"
