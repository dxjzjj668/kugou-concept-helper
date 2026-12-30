param(
    # Build a specific version without touching the source tree, used to
    # reproduce an older release. Must match build.gradle.kts.
    [string]$Version,
    # Allow overwriting an existing release artifact. Off by default so a
    # published version can never be silently replaced.
    [switch]$Force
)

# Builds, tests, signs and contract-verifies the module, then copies the APK to
# releases/. The version comes from app/build.gradle.kts only, so an artifact
# filename can never disagree with what is inside the APK.

$ErrorActionPreference = 'Stop'
$Project = Split-Path -Parent $PSScriptRoot
$Jdk = Join-Path $Project 'tools\jdk-21-tmp\jdk-21.0.7+6'
$Gradle = Join-Path $Project 'tools\gradle-9.6.0\gradle-9.6.0\bin\gradle.bat'
$Sdk = Join-Path $Project 'tools\android-sdk'
$Apksigner = Join-Path $Sdk 'build-tools\37.0.0\apksigner.bat'

$env:JAVA_HOME = $Jdk
$env:ANDROID_HOME = $Sdk
$env:ANDROID_SDK_ROOT = $Sdk
$env:GRADLE_USER_HOME = Join-Path $Project 'tools\gradle-home'
$env:ANDROID_USER_HOME = Join-Path $Project 'tools\android-user-home'
New-Item -ItemType Directory -Force -Path $env:ANDROID_USER_HOME | Out-Null

# The AGP needs to find the SDK; local.properties is the least surprising way.
$sdkDir = $Sdk -replace '\\', '\\'
Set-Content -Path (Join-Path $PSScriptRoot 'local.properties') -Value "sdk.dir=$sdkDir" -Encoding ASCII

# ---- version, read straight out of the build file -------------------------
$gradleFile = Join-Path $PSScriptRoot 'app\build.gradle.kts'
$gradleText = Get-Content $gradleFile -Raw -Encoding UTF8
if ($gradleText -notmatch 'versionName\s*=\s*"([0-9]+\.[0-9]+\.[0-9]+(?:-[0-9A-Za-z.]+)?)"') {
    throw 'Cannot read versionName from app/build.gradle.kts'
}
$DeclaredVersion = $Matches[1]
if ($gradleText -notmatch 'versionCode\s*=\s*(\d+)') {
    throw 'Cannot read versionCode from app/build.gradle.kts'
}
$DeclaredCode = [int]$Matches[1]

if ($Version -and $Version -ne $DeclaredVersion) {
    throw "Requested version $Version does not match build.gradle.kts ($DeclaredVersion). " +
          "Change versionName/versionCode in app/build.gradle.kts first."
}

# ---- refuse to clobber an already published build -------------------------
$releases = Join-Path $Project 'releases'
New-Item -ItemType Directory -Force -Path $releases | Out-Null
$target = Join-Path $releases "KGConceptAutoSign-$DeclaredVersion.apk"
if ((Test-Path -LiteralPath $target) -and -not $Force) {
    throw "Release $DeclaredVersion already exists at $target. " +
          "Bump versionName/versionCode for new builds, or pass -Force to overwrite."
}

Write-Output "Building KGConceptAutoSign $DeclaredVersion (versionCode $DeclaredCode)"

# ---- strip BOMs before anything compiles ----------------------------------
& powershell -NoProfile -ExecutionPolicy Bypass -File (Join-Path $PSScriptRoot 'fix-encoding.ps1')
if ($LASTEXITCODE -ne 0) { throw 'Encoding normalisation failed' }

# ---- build + unit tests ---------------------------------------------------
& $Gradle -p $PSScriptRoot :app:testDebugUnitTest :app:assembleRelease --no-daemon --console=plain
if ($LASTEXITCODE -ne 0) { throw 'Gradle build failed' }

$built = Join-Path $PSScriptRoot 'app\build\outputs\apk\release\app-release.apk'
Copy-Item -LiteralPath $built -Destination $target -Force

# ---- signature ------------------------------------------------------------
& $Apksigner verify --verbose $target
if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed' }

# ---- host contract --------------------------------------------------------
$hostApk = 'C:\Users\dxjzj\Documents\xwechat_files\wxid_sh1hufdnkdnl22_0f38\msg\file\2026-12\base.apk(1).1'
if (-not (Test-Path -LiteralPath $hostApk)) {
    Write-Warning "Host APK not found at $hostApk; skipping contract verification."
} else {
    python (Join-Path $Project 'module\verify_contract.py') --host $hostApk --module $target
    if ($LASTEXITCODE -ne 0) { throw 'Host/module contract verification failed' }
    python (Join-Path $PSScriptRoot 'e2e\verify_quality_contract.py') $hostApk
    if ($LASTEXITCODE -ne 0) { throw 'Quality hook contract verification failed' }
}

# Keep a copy in dist/ for convenience; releases/ is the archive of record.
$dist = Join-Path $PSScriptRoot 'dist'
New-Item -ItemType Directory -Force -Path $dist | Out-Null
Copy-Item -LiteralPath $target -Destination (Join-Path $dist "KGConceptAutoSign-$DeclaredVersion.apk") -Force

$hash = (Get-FileHash -LiteralPath $target -Algorithm SHA256).Hash
Write-Output "Built: $target"
Write-Output "SHA256: $hash"
