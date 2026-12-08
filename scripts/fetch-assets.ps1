$ErrorActionPreference = "Stop"

$RootDir = Split-Path -Parent $PSScriptRoot
$JniDir = Join-Path $RootDir "citrus-core\src\main\jniLibs"
$GeoDir = Join-Path $RootDir "app\src\main\assets\geo"
$Abis = @("arm64-v8a", "armeabi-v7a", "x86_64")

New-Item -ItemType Directory -Force -Path $GeoDir | Out-Null
foreach ($abi in $Abis) {
    New-Item -ItemType Directory -Force -Path (Join-Path $JniDir $abi) | Out-Null
}

Write-Host "==> Downloading GeoIP.dat & GeoSite.dat (runetfreedom)..."
Invoke-WebRequest -Uri "https://github.com/runetfreedom/russia-v2ray-rules-dat/releases/latest/download/geoip.dat" `
    -OutFile (Join-Path $GeoDir "GeoIP.dat")
Invoke-WebRequest -Uri "https://github.com/runetfreedom/russia-v2ray-rules-dat/releases/latest/download/geosite.dat" `
    -OutFile (Join-Path $GeoDir "GeoSite.dat")

$TempApk = Join-Path $env:TEMP "mikan-alpha-universal.apk"
Write-Host "==> Downloading Citrus/Mihomo native libs from MikanApp v0.2.1-beta.1..."
Invoke-WebRequest -Uri "https://github.com/getmikan/MikanApp/releases/download/v0.2.1-beta.1/mikan-alpha-universal.apk" `
    -OutFile $TempApk

Add-Type -AssemblyName System.IO.Compression.FileSystem
$Zip = [System.IO.Compression.ZipFile]::OpenRead($TempApk)
try {
    foreach ($abi in $Abis) {
        foreach ($lib in @("libbridge.so", "libclash.so")) {
            $entryPath = "lib/$abi/$lib"
            $entry = $Zip.GetEntry($entryPath)
            if ($null -eq $entry) {
                throw "Missing entry in APK archive: $entryPath"
            }
            $dest = Join-Path (Join-Path $JniDir $abi) $lib
            [System.IO.Compression.ZipFileExtensions]::ExtractToFile($entry, $dest, $true)
            Write-Host "    Extracted $entryPath -> $dest"
        }
    }
}
finally {
    $Zip.Dispose()
    Remove-Item -Force -ErrorAction SilentlyContinue $TempApk
}

Write-Host "Done! Native libraries and Geo databases are ready."
