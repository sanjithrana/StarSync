param(
 [Parameter(Mandatory=$true)][string]$KeyStore,
 [Parameter(Mandatory=$true)][string]$KeyAlias,
 [string]$BuildTools="$env:LOCALAPPDATA\Android\Sdk\build-tools\36.1.0",
 [switch]$CreateKey
)
$ErrorActionPreference='Stop'
$inputApk=Join-Path $PSScriptRoot 'StarSync-0.19.0-unsigned.apk'
$outputApk=Join-Path $PSScriptRoot 'StarSync-0.19.0-release.apk'
$sign=Join-Path $BuildTools 'apksigner.bat'
if(!(Test-Path -LiteralPath $inputApk) -or !(Test-Path -LiteralPath $sign)){throw 'Missing unsigned APK or Android build tools'}
if(Test-Path -LiteralPath $outputApk){throw 'Release APK already exists'}
$KeyStore=[IO.Path]::GetFullPath($KeyStore)
if($KeyStore.StartsWith($PSScriptRoot+'\',[StringComparison]::OrdinalIgnoreCase)){throw 'Keep the signing key outside the release folder'}
if($CreateKey){
 if(Test-Path -LiteralPath $KeyStore){throw 'Key store already exists'}
 & keytool -genkeypair -keystore $KeyStore -alias $KeyAlias -storetype PKCS12 -keyalg RSA -keysize 3072 -validity 10000
 if($LASTEXITCODE){throw 'Key generation failed'}
}
if(!(Test-Path -LiteralPath $KeyStore)){throw 'Missing signing key'}
& $sign sign --ks $KeyStore --ks-key-alias $KeyAlias --out $outputApk $inputApk
if($LASTEXITCODE){throw 'Signing failed'}
& $sign verify --verbose --print-certs $outputApk
if($LASTEXITCODE){throw 'Verification failed'}
$hash=(Get-FileHash -Algorithm SHA256 -LiteralPath $outputApk).Hash.ToLowerInvariant()
Set-Content -Encoding ascii -LiteralPath "$outputApk.sha256" -Value "$hash  StarSync-0.19.0-release.apk"
