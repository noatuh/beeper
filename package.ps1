# Build the personal install package. Keep .signing private for future updates.
$ErrorActionPreference = "Stop"
Set-Location -LiteralPath $PSScriptRoot
if (-not (Test-Path -LiteralPath "$env:JAVA_HOME\bin\keytool.exe")) {
    throw "Set JAVA_HOME to a JDK 17 or newer."
}
$signer = "$env:ANDROID_HOME\build-tools\36.0.0\apksigner.bat"
if (-not (Test-Path -LiteralPath $signer)) {
    throw "Set ANDROID_HOME to an Android SDK with build-tools 36.0.0."
}
& .\gradlew.bat --console=plain testDebugUnitTest lintDebug assembleRelease
if ($LASTEXITCODE -ne 0) { throw "Android build failed." }

$folder = Join-Path $PSScriptRoot ".signing"
$key = Join-Path $folder "beeper.p12"
$secret = Join-Path $folder "password.dpapi"
if (-not (Test-Path -LiteralPath $folder)) {
    New-Item -Path $folder -ItemType Directory | Out-Null
    $bytes = New-Object byte[] 32
    $random = [Security.Cryptography.RandomNumberGenerator]::Create()
    $random.GetBytes($bytes)
    $random.Dispose()
    $password = ConvertTo-SecureString ([Convert]::ToBase64String($bytes)) -AsPlainText -Force
    ConvertFrom-SecureString $password | Set-Content -LiteralPath $secret
} else {
    if (-not (Test-Path -LiteralPath $key)) { throw "Missing signing key. Restore .signing before rebuilding." }
    $password = Get-Content -LiteralPath $secret | ConvertTo-SecureString
}

try {
    $env:BEEPER_SIGNING_PASS = [System.Net.NetworkCredential]::new("", $password).Password
    if (-not (Test-Path -LiteralPath $key)) {
        & "$env:JAVA_HOME\bin\keytool.exe" -genkeypair -keystore $key -alias beeper -keyalg RSA -keysize 3072 -validity 12000 -dname "CN=Beeper" -storetype PKCS12 -storepass:env BEEPER_SIGNING_PASS
        if ($LASTEXITCODE -ne 0) { throw "Key generation failed." }
    }
    & $signer sign --ks $key --ks-pass env:BEEPER_SIGNING_PASS --ks-key-alias beeper --v4-signing-enabled false --out Beeper.apk app\build\outputs\apk\release\app-release-unsigned.apk
    if ($LASTEXITCODE -ne 0) { throw "APK signing failed." }
} finally {
    $env:BEEPER_SIGNING_PASS = $null
}
& $signer verify --verbose Beeper.apk
if ($LASTEXITCODE -ne 0) { throw "APK verification failed." }
Get-Item -LiteralPath Beeper.apk | Select-Object FullName, Length
