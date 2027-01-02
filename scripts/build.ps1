<#
.SYNOPSIS
    Build FoldNav.apk (with bundled dual portrait 72-136px & landscape 48-136px signed static RRO presets for built-in KernelSU management).

.DESCRIPTION
    Reproducible local build script using Android SDK build tools, JDK 17+, Xposed API 82 jar, and R8/D8.
    Pass paths via parameters or environment variables:
      ANDROID_JAR, XPOSED_API_JAR, AAPT2, ZIPALIGN, R8_JAR, APKSIGNER_JAR,
      KEYSTORE_PATH, KEY_ALIAS, KEYSTORE_PASS, KEY_PASS

.EXAMPLE
    .\scripts\build.ps1 `
        -AndroidJar C:\path\to\android-35.jar `
        -XposedApiJar C:\path\to\api-82.jar `
        -Aapt2 C:\path\to\aapt2.exe `
        -Zipalign C:\path\to\zipalign.exe `
        -R8Jar C:\path\to\r8.jar `
        -ApkSignerJar C:\path\to\apksigner.jar `
        -Keystore C:\path\to\my-release.jks `
        -KeyAlias myalias `
        -KeyPass mypass
#>
param(
    [string]$AndroidJar = $env:ANDROID_JAR,
    [string]$XposedApiJar = $env:XPOSED_API_JAR,
    [string]$Aapt2 = $env:AAPT2,
    [string]$Zipalign = $env:ZIPALIGN,
    [string]$R8Jar = $env:R8_JAR,
    [string]$ApkSignerJar = $env:APKSIGNER_JAR,
    [string]$JavaExe = "java",
    [string]$JavacExe = "javac",
    [string]$Keystore = $env:KEYSTORE_PATH,
    [string]$KeyAlias = $env:KEY_ALIAS,
    [string]$StorePass = $env:KEYSTORE_PASS,
    [string]$KeyPass = $env:KEY_PASS,
    [string]$OutDir = "dist"
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$build = Join-Path $root "build"
$outPath = if ([System.IO.Path]::IsPathRooted($OutDir)) { $OutDir } else { Join-Path $root $OutDir }
$utf8NoBom = New-Object System.Text.UTF8Encoding($false)

foreach ($item in @(
    @{ Name = "AndroidJar"; Value = $AndroidJar },
    @{ Name = "XposedApiJar"; Value = $XposedApiJar },
    @{ Name = "Aapt2"; Value = $Aapt2 },
    @{ Name = "Zipalign"; Value = $Zipalign },
    @{ Name = "R8Jar"; Value = $R8Jar },
    @{ Name = "ApkSignerJar"; Value = $ApkSignerJar },
    @{ Name = "Keystore"; Value = $Keystore },
    @{ Name = "KeyAlias"; Value = $KeyAlias }
)) {
    if ([string]::IsNullOrWhiteSpace($item.Value)) {
        throw "Missing required parameter: -$($item.Name)"
    }
}

if ([string]::IsNullOrWhiteSpace($StorePass)) { $StorePass = $KeyPass }
if ([string]::IsNullOrWhiteSpace($KeyPass)) { $KeyPass = $StorePass }
if ([string]::IsNullOrWhiteSpace($StorePass)) {
    throw "Missing signing password: provide -StorePass/-KeyPass or KEYSTORE_PASS/KEY_PASS."
}

$rroCache = Join-Path $build "rro_cache"
foreach ($sub in @("assets", "rro_work", "app")) {
    $p = Join-Path $build $sub
    if (Test-Path $p) { Remove-Item -Recurse -Force $p }
}
New-Item -ItemType Directory -Force -Path "$build\assets", "$build\rro_work", $rroCache, "$build\app\gen", "$build\app\classes", "$build\app\dex", $outPath | Out-Null

Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

Write-Host "[1/7] Preparing static RRO presets (portrait 72-136px + landscape 48-136px, step 2px)..."
Copy-Item "$root\assets\xposed_init" "$build\assets\xposed_init" -Force

function Build-RroPreset([string]$kind, [int]$h, [string]$pkg, [int]$priority, [string]$dimensXml, [string]$assetName) {
    $cachedApk = Join-Path $rroCache $assetName
    $presetApk = "$build\assets\$assetName"
    if (Test-Path $cachedApk) {
        Copy-Item $cachedApk $presetApk -Force
        return
    }
    $d = "$build\rro_work\${kind}_$h"
    New-Item -ItemType Directory -Force -Path "$d\res\values-sw550dp" | Out-Null
    $manifest = @"
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="$pkg"
    android:versionCode="$h"
    android:versionName="1.0-${h}px">
    <uses-sdk android:minSdkVersion="35" android:targetSdkVersion="35"/>
    <overlay
        android:targetPackage="android"
        android:isStatic="true"
        android:priority="$priority"/>
    <application
        android:label="FoldNavOverlay_${kind}"
        android:hasCode="false"
        android:extractNativeLibs="false"/>
</manifest>
"@
    [System.IO.File]::WriteAllText("$d\AndroidManifest.xml", ($manifest -replace "`r`n", "`n"), $utf8NoBom)
    [System.IO.File]::WriteAllText("$d\res\values-sw550dp\dimens.xml", ($dimensXml -replace "`r`n", "`n"), $utf8NoBom)

    & $Aapt2 compile --dir "$d\res" -o "$d\res.zip"
    if ($LASTEXITCODE -ne 0) { throw "RRO aapt2 compile failed for $kind $h" }

    & $Aapt2 link -I $AndroidJar --manifest "$d\AndroidManifest.xml" -o "$d\unaligned.apk" "$d\res.zip"
    if ($LASTEXITCODE -ne 0) { throw "RRO aapt2 link failed for $kind $h" }

    & $Zipalign -f -p 4 "$d\unaligned.apk" "$d\aligned.apk"
    if ($LASTEXITCODE -ne 0) { throw "RRO zipalign failed for $kind $h" }

    & $JavaExe -jar $ApkSignerJar sign --ks $Keystore --ks-key-alias $KeyAlias --ks-pass "pass:$StorePass" --key-pass "pass:$KeyPass" --out $cachedApk "$d\aligned.apk"
    if ($LASTEXITCODE -ne 0) { throw "RRO apksigner sign failed for $kind $h" }
    Remove-Item -Force "$cachedApk.idsig" -ErrorAction SilentlyContinue
    Copy-Item $cachedApk $presetApk -Force
}

for ($h = 72; $h -le 136; $h += 2) {
    $dimens = @"
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <dimen name="status_bar_height_default">${h}px</dimen>
    <dimen name="status_bar_height_portrait">${h}px</dimen>
</resources>
"@
    Build-RroPreset "port" $h "local.foldnav.overlay.innerbar" 1100 $dimens "rro_port_${h}.apk"
}

for ($h = 48; $h -le 136; $h += 2) {
    $dimens = @"
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <dimen name="status_bar_height_landscape">${h}px</dimen>
</resources>
"@
    Build-RroPreset "land" $h "local.foldnav.overlay.innerbar.land" 1101 $dimens "rro_land_${h}.apk"
}

function Build-OuterRroPreset([int]$h) {
    $assetName = "rro_outer_${h}.apk"
    $cachedApk = Join-Path $rroCache $assetName
    $presetApk = "$build\assets\$assetName"
    if (Test-Path $cachedApk) {
        Copy-Item $cachedApk $presetApk -Force
        return
    }
    $d = "$build\rro_work\outer_$h"
    New-Item -ItemType Directory -Force -Path "$d\res\values-anydpi" | Out-Null
    $manifest = @"
<?xml version="1.0" encoding="utf-8"?>
<manifest xmlns:android="http://schemas.android.com/apk/res/android"
    package="local.foldnav.overlay.outerbar"
    android:versionCode="$h"
    android:versionName="1.0-${h}px">
    <uses-sdk android:minSdkVersion="35" android:targetSdkVersion="35"/>
    <overlay
        android:targetPackage="android"
        android:isStatic="true"
        android:priority="1090"/>
    <application
        android:label="FoldNavOverlay_outer"
        android:hasCode="false"
        android:extractNativeLibs="false"/>
</manifest>
"@
    $dimens = @"
<?xml version="1.0" encoding="utf-8"?>
<resources>
    <dimen name="status_bar_height_default">${h}px</dimen>
    <dimen name="status_bar_height_portrait">${h}px</dimen>
</resources>
"@
    [System.IO.File]::WriteAllText("$d\AndroidManifest.xml", ($manifest -replace "`r`n", "`n"), $utf8NoBom)
    [System.IO.File]::WriteAllText("$d\res\values-anydpi\dimens.xml", ($dimens -replace "`r`n", "`n"), $utf8NoBom)

    & $Aapt2 compile --dir "$d\res" -o "$d\res.zip"
    if ($LASTEXITCODE -ne 0) { throw "Outer RRO aapt2 compile failed for $h" }

    & $Aapt2 link -I $AndroidJar --manifest "$d\AndroidManifest.xml" -o "$d\unaligned.apk" "$d\res.zip"
    if ($LASTEXITCODE -ne 0) { throw "Outer RRO aapt2 link failed for $h" }

    & $Zipalign -f -p 4 "$d\unaligned.apk" "$d\aligned.apk"
    if ($LASTEXITCODE -ne 0) { throw "Outer RRO zipalign failed for $h" }

    & $JavaExe -jar $ApkSignerJar sign --ks $Keystore --ks-key-alias $KeyAlias --ks-pass "pass:$StorePass" --key-pass "pass:$KeyPass" --out $cachedApk "$d\aligned.apk"
    if ($LASTEXITCODE -ne 0) { throw "Outer RRO apksigner sign failed for $h" }
    Remove-Item -Force "$cachedApk.idsig" -ErrorAction SilentlyContinue
    Copy-Item $cachedApk $presetApk -Force
}

for ($h = 60; $h -le 120; $h += 2) {
    Build-OuterRroPreset $h
}

Write-Host "[2/7] Compiling FoldNav resources..."
& $Aapt2 compile --dir "$root\res" -o "$build\app\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }

Write-Host "[3/7] Linking FoldNav APK..."
& $Aapt2 link -I $AndroidJar --manifest "$root\AndroidManifest.xml" --java "$build\app\gen" -A "$build\assets" -o "$build\app\unaligned.apk" "$build\app\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

Write-Host "[4/7] Compiling Java sources..."
$rjava = Get-ChildItem -Recurse "$build\app\gen" -Filter 'R.java' | Select-Object -ExpandProperty FullName
& $JavacExe --release 17 -encoding UTF-8 -cp "$AndroidJar;$XposedApiJar" -d "$build\app\classes" "$root\FoldNav.java" "$root\ConfigProvider.java" "$root\KsuModuleManager.java" "$root\LogExporter.java" "$root\UpdateChecker.java" "$root\SwipePager.java" "$root\MainActivity.java" $rjava
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

Write-Host "[5/7] Dexing with D8..."
$classes = Get-ChildItem -Recurse "$build\app\classes" -Filter '*.class' | Select-Object -ExpandProperty FullName
& $JavaExe -cp $R8Jar com.android.tools.r8.D8 --min-api 35 --lib $AndroidJar --output "$build\app\dex" $classes
if ($LASTEXITCODE -ne 0) { throw "D8 failed" }

Write-Host "[6/7] Packaging & zipaligning FoldNav APK..."
$zip = [System.IO.Compression.ZipFile]::Open("$build\app\unaligned.apk", [System.IO.Compression.ZipArchiveMode]::Update)
try {
    $existing = $zip.GetEntry("classes.dex")
    if ($existing) { $existing.Delete() }
    [System.IO.Compression.ZipFileExtensions]::CreateEntryFromFile(
        $zip, "$build\app\dex\classes.dex", "classes.dex", [System.IO.Compression.CompressionLevel]::Optimal
    ) | Out-Null
} finally {
    $zip.Dispose()
}

& $Zipalign -f -p 4 "$build\app\unaligned.apk" "$build\app\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

Write-Host "[7/7] Signing FoldNav.apk..."
$appOut = Join-Path $outPath "FoldNav.apk"
& $JavaExe -jar $ApkSignerJar sign --ks $Keystore --ks-key-alias $KeyAlias --ks-pass "pass:$StorePass" --key-pass "pass:$KeyPass" --out $appOut "$build\app\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "apksigner sign failed" }

& $JavaExe -jar $ApkSignerJar verify --print-certs $appOut
if ($LASTEXITCODE -ne 0) { throw "apksigner verify failed" }
Write-Host "Built: $appOut"
