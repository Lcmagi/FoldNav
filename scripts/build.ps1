<#
.SYNOPSIS
    Build FoldNav.apk (and optionally FoldNavInnerBarOverlay.apk + KernelSU module zip).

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

.EXAMPLE
    .\scripts\build.ps1 -BuildKsuModule ...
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
    [string]$OutDir = "dist",
    [switch]$BuildKsuModule
)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
$build = Join-Path $root "build"
$outPath = if ([System.IO.Path]::IsPathRooted($OutDir)) { $OutDir } else { Join-Path $root $OutDir }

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

if (Test-Path $build) { Remove-Item -Recurse -Force $build }
New-Item -ItemType Directory -Force -Path "$build\app\gen", "$build\app\classes", "$build\app\dex", $outPath | Out-Null

Add-Type -AssemblyName System.IO.Compression
Add-Type -AssemblyName System.IO.Compression.FileSystem

Write-Host "[1/6] Compiling FoldNav resources..."
& $Aapt2 compile --dir "$root\res" -o "$build\app\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }

Write-Host "[2/6] Linking FoldNav APK..."
& $Aapt2 link -I $AndroidJar --manifest "$root\AndroidManifest.xml" --java "$build\app\gen" -A "$root\assets" -o "$build\app\unaligned.apk" "$build\app\res.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

Write-Host "[3/6] Compiling Java sources..."
$rjava = Get-ChildItem -Recurse "$build\app\gen" -Filter 'R.java' | Select-Object -ExpandProperty FullName
& $JavacExe --release 17 -encoding UTF-8 -cp "$AndroidJar;$XposedApiJar" -d "$build\app\classes" "$root\FoldNav.java" "$root\ConfigProvider.java" "$root\MainActivity.java" $rjava
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

Write-Host "[4/6] Dexing with D8..."
$classes = Get-ChildItem -Recurse "$build\app\classes" -Filter '*.class' | Select-Object -ExpandProperty FullName
& $JavaExe -cp $R8Jar com.android.tools.r8.D8 --min-api 35 --lib $AndroidJar --output "$build\app\dex" $classes
if ($LASTEXITCODE -ne 0) { throw "D8 failed" }

Write-Host "[5/6] Packaging & zipaligning FoldNav APK..."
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

Write-Host "[6/6] Signing FoldNav.apk..."
$appOut = Join-Path $outPath "FoldNav.apk"
& $JavaExe -jar $ApkSignerJar sign --ks $Keystore --ks-key-alias $KeyAlias --ks-pass "pass:$StorePass" --key-pass "pass:$KeyPass" --out $appOut "$build\app\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "apksigner sign failed" }

& $JavaExe -jar $ApkSignerJar verify --print-certs $appOut
if ($LASTEXITCODE -ne 0) { throw "apksigner verify failed" }
Write-Host "Built: $appOut"

if ($BuildKsuModule) {
    Write-Host "[KSU] Building FoldNavInnerBarOverlay.apk & module zip..."
    New-Item -ItemType Directory -Force -Path "$build\rro", "$build\ksu\overlay" | Out-Null

    & $Aapt2 compile --dir "$root\rro-overlay\res" -o "$build\rro\res.zip"
    if ($LASTEXITCODE -ne 0) { throw "RRO aapt2 compile failed" }

    & $Aapt2 link -I $AndroidJar --manifest "$root\rro-overlay\AndroidManifest.xml" -o "$build\rro\unaligned.apk" "$build\rro\res.zip"
    if ($LASTEXITCODE -ne 0) { throw "RRO aapt2 link failed" }

    & $Zipalign -f -p 4 "$build\rro\unaligned.apk" "$build\rro\aligned.apk"
    if ($LASTEXITCODE -ne 0) { throw "RRO zipalign failed" }

    $rroApk = "$build\ksu\overlay\FoldNavInnerBarOverlay.apk"
    & $JavaExe -jar $ApkSignerJar sign --ks $Keystore --ks-key-alias $KeyAlias --ks-pass "pass:$StorePass" --key-pass "pass:$KeyPass" --out $rroApk "$build\rro\aligned.apk"
    if ($LASTEXITCODE -ne 0) { throw "RRO apksigner sign failed" }

    Copy-Item "$root\ksu-module\*" "$build\ksu\" -Recurse -Force
    $ksuZip = Join-Path $outPath "FoldNav-InnerBar110-KSU-v1.0.zip"
    if (Test-Path $ksuZip) { Remove-Item -Force $ksuZip }
    [System.IO.Compression.ZipFile]::CreateFromDirectory("$build\ksu", $ksuZip)
    Write-Host "Built: $ksuZip"
}
