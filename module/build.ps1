param()

$ErrorActionPreference = 'Stop'
$Project = Split-Path -Parent $PSScriptRoot
$Build = Join-Path $PSScriptRoot 'build'
$Dist = Join-Path $PSScriptRoot 'dist'
$BuildTools = Join-Path $Project 'tools\android-build-tools\android-15'
$AndroidJar = Join-Path $Project 'tools\android-platform\android-35\android.jar'
$XposedJar = Join-Path $Project 'tools\xposed-api-82.jar'
$Aapt2 = Join-Path $BuildTools 'aapt2.exe'
$D8 = Join-Path $BuildTools 'd8.bat'
$Zipalign = Join-Path $BuildTools 'zipalign.exe'
$Apksigner = Join-Path $BuildTools 'apksigner.bat'

if (Test-Path -LiteralPath $Build) {
    $resolved = (Resolve-Path -LiteralPath $Build).Path
    if ($resolved -ne (Join-Path $PSScriptRoot 'build')) { throw 'Unexpected build path' }
    Remove-Item -LiteralPath $resolved -Recurse -Force
}
New-Item -ItemType Directory -Force -Path $Build, $Dist | Out-Null

$Sources = Join-Path $PSScriptRoot 'src\main\java\com\dxjzjj\kgconcept\autosign'
$TestClasses = Join-Path $Build 'test-classes'
New-Item -ItemType Directory -Force -Path $TestClasses | Out-Null
& javac --release 8 -encoding UTF-8 -d $TestClasses `
    (Join-Path $Sources 'SignPolicy.java') `
    (Join-Path $PSScriptRoot 'tests\com\dxjzjj\kgconcept\autosign\SignPolicyTest.java')
if ($LASTEXITCODE -ne 0) { throw 'Policy test compilation failed' }
& java -ea -cp $TestClasses com.dxjzjj.kgconcept.autosign.SignPolicyTest
if ($LASTEXITCODE -ne 0) { throw 'Policy tests failed' }

$CompiledRes = Join-Path $Build 'compiled-res.zip'
& $Aapt2 compile --dir (Join-Path $PSScriptRoot 'src\main\res') -o $CompiledRes
if ($LASTEXITCODE -ne 0) { throw 'Resource compilation failed' }

$ResourcesApk = Join-Path $Build 'resources.apk'
& $Aapt2 link -o $ResourcesApk -I $AndroidJar `
    --manifest (Join-Path $PSScriptRoot 'src\main\AndroidManifest.xml') `
    -A (Join-Path $PSScriptRoot 'src\main\assets') `
    --min-sdk-version 23 --target-sdk-version 35 `
    --version-code 1 --version-name '1.0.0' $CompiledRes
if ($LASTEXITCODE -ne 0) { throw 'APK resource linking failed' }

$Classes = Join-Path $Build 'classes'
New-Item -ItemType Directory -Force -Path $Classes | Out-Null
& javac --release 8 -encoding UTF-8 -classpath "$AndroidJar;$XposedJar" -d $Classes `
    (Join-Path $Sources 'MainHook.java') `
    (Join-Path $Sources 'AutoSignWorker.java') `
    (Join-Path $Sources 'SignPolicy.java')
if ($LASTEXITCODE -ne 0) { throw 'Java compilation failed' }

$ClassesJar = Join-Path $Build 'classes.jar'
& jar cf $ClassesJar -C $Classes .
if ($LASTEXITCODE -ne 0) { throw 'Class jar creation failed' }
$DexDir = Join-Path $Build 'dex'
New-Item -ItemType Directory -Force -Path $DexDir | Out-Null
& $D8 --release --min-api 23 --lib $AndroidJar --classpath $XposedJar --output $DexDir $ClassesJar
if ($LASTEXITCODE -ne 0) { throw 'DEX compilation failed' }

python -c "import sys,zipfile; p=sys.argv[1]; z=zipfile.ZipFile(p,'a',zipfile.ZIP_DEFLATED); z.write(sys.argv[2],'classes.dex'); z.close()" $ResourcesApk (Join-Path $DexDir 'classes.dex')
if ($LASTEXITCODE -ne 0) { throw 'DEX packaging failed' }
$AlignedApk = Join-Path $Build 'aligned.apk'
& $Zipalign -f -p 4 $ResourcesApk $AlignedApk
if ($LASTEXITCODE -ne 0) { throw 'APK alignment failed' }

$SigningDir = Join-Path $PSScriptRoot '.signing'
$KeyStore = Join-Path $SigningDir 'module.jks'
New-Item -ItemType Directory -Force -Path $SigningDir | Out-Null
if (-not (Test-Path -LiteralPath $KeyStore)) {
    & keytool -genkeypair -keystore $KeyStore -storepass 'kg-autosign-build' `
        -keypass 'kg-autosign-build' -alias 'kg-autosign' -keyalg RSA -keysize 3072 `
        -validity 10000 -dname 'CN=KGConceptAutoSign' -noprompt
    if ($LASTEXITCODE -ne 0) { throw 'Signing key generation failed' }
}

$FinalApk = Join-Path $Dist 'KGConceptAutoSign-1.0.0.apk'
& $Apksigner sign --ks $KeyStore --ks-key-alias 'kg-autosign' `
    --ks-pass 'pass:kg-autosign-build' --key-pass 'pass:kg-autosign-build' `
    --out $FinalApk $AlignedApk
if ($LASTEXITCODE -ne 0) { throw 'APK signing failed' }
& $Apksigner verify --verbose --print-certs $FinalApk
if ($LASTEXITCODE -ne 0) { throw 'APK verification failed' }
Write-Output "Built: $FinalApk"
