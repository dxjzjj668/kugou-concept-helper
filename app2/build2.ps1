param(
    # Build a specific version without touching the source tree, used to
    # reproduce an older release (e.g. 2.3.0 after 2.3.1 shipped).
    [string]$Version,
    # Allow overwriting an existing release artifact. Off by default so a
    # published version can never be silently replaced.
    [switch]$Force
)

$ErrorActionPreference = 'Stop'
$Project = Split-Path -Parent $PSScriptRoot
$Jdk = Join-Path $Project 'tools\jdk-21-tmp\jdk-21.0.7+6'
$Gradle = Join-Path $Project 'tools\gradle-9.6.0\gradle-9.6.0\bin\gradle.bat'
$env:JAVA_HOME = $Jdk
$env:GRADLE_USER_HOME = Join-Path $Project 'tools\gradle-home'
$env:ANDROID_USER_HOME = Join-Path $Project 'tools\android-user-home'
$env:TMP = Join-Path $Project 'tools\tmp'
$env:TEMP = $env:TMP
New-Item -ItemType Directory -Force -Path $env:TMP, $env:ANDROID_USER_HOME | Out-Null
New-Item -ItemType Directory -Force -Path (Join-Path $Project 'tools\user-home') | Out-Null

# ---------------------------------------------------------------------------
# The version comes from build.gradle.kts; there is exactly one source of truth
# so an artifact filename can never disagree with what is inside the APK.
# ---------------------------------------------------------------------------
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

$FinalVersion = $DeclaredVersion
$FinalCode = $DeclaredCode

# Refuse to clobber an already published build.
$releases = Join-Path $Project 'releases'
New-Item -ItemType Directory -Force -Path $releases | Out-Null
$target = Join-Path $releases "KGConceptAutoSign-$FinalVersion.apk"
if ((Test-Path -LiteralPath $target) -and -not $Force) {
    throw "Release $FinalVersion already exists at $target. " +
          "Bump versionName/versionCode for new builds, or pass -Force to overwrite."
}

Write-Output "Building KGConceptAutoSign $FinalVersion (versionCode $FinalCode)"

& $Gradle -p $PSScriptRoot :app:testDebugUnitTest :app:assembleRelease --no-daemon
if ($LASTEXITCODE -ne 0) { throw 'Gradle build failed' }

$built = Join-Path $PSScriptRoot 'app\build\outputs\apk\release\app-release.apk'
Copy-Item -LiteralPath $built -Destination $target -Force

$sdkTools = Join-Path $Project 'tools\android-sdk\build-tools\37.0.0'
& (Join-Path $sdkTools 'apksigner.bat') verify --verbose $target
if ($LASTEXITCODE -ne 0) { throw 'APK signature verification failed' }

$hostApk = 'C:\Users\dxjzj\Documents\xwechat_files\wxid_sh1hufdnkdnl22_0f38\msg\file\2026-12\base.apk(1).1'
python (Join-Path $Project 'module\verify_contract.py') --host $hostApk --module $target
if ($LASTEXITCODE -ne 0) { throw 'Host/module contract verification failed' }
python (Join-Path $PSScriptRoot 'e2e\verify_quality_contract.py') $hostApk
if ($LASTEXITCODE -ne 0) { throw 'Quality hook contract verification failed' }

# Keep a copy in dist/ for convenience, but releases/ is the archive of record.
$dist = Join-Path $PSScriptRoot 'dist'
New-Item -ItemType Directory -Force -Path $dist | Out-Null
Copy-Item -LiteralPath $target -Destination (Join-Path $dist "KGConceptAutoSign-$FinalVersion.apk") -Force

Write-Output "Built: $target"
