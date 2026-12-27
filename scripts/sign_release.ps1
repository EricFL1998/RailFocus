[CmdletBinding()]
param(
    [Parameter(Mandatory)][string]$ApkDir,
    [Parameter(Mandatory)][string]$OutDir,
    [Parameter(Mandatory)][string]$SdkRoot,
    [Parameter(Mandatory)][string]$JavaHome
)

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
# A Gradle daemon launched from pwsh may pass PowerShell 7 modules to 5.1.
$env:PSModulePath = "$PSHOME\Modules"
$keys = Join-Path $env:LOCALAPPDATA 'RailFocus\signing'
$tools = Join-Path $SdkRoot 'build-tools\37.0.0'
$java = Join-Path $JavaHome 'bin\java.exe'
$signer = Join-Path $tools 'lib\apksigner.jar'
$legacy = '66022734a3adbc0f76eef85607c8f4c61a933864119bcdf04d14782ad1395c91'
$release = 'd9b348dd967ce56368946d62ca24beb8fd535e44dc005ed9a7ef240d93de3dcb'

$metadata = Get-Content -LiteralPath "$ApkDir\output-metadata.json" -Raw | ConvertFrom-Json
if ($metadata.applicationId -ne 'com.railfocus.focus' -or $metadata.variantName -ne 'release' -or
    $metadata.elements.Count -ne 1 -or $metadata.elements[0].outputFile -ne 'app-release-unsigned.apk') {
    throw 'Expected one unsigned Rail Focus release APK.'
}
$version = $metadata.elements[0].versionName
if ($version -notmatch '^\d+(\.\d+)+$') { throw 'Expected a numeric release version.' }
$inputApk = Join-Path $ApkDir 'app-release-unsigned.apk'
$name = "RailFocus-$version.apk"
$outputApk = Join-Path $OutDir $name
$staging = Join-Path $OutDir "$name.tmp"
New-Item -ItemType Directory -Force -Path $OutDir | Out-Null

# Only the signing process needs access to the DPAPI-protected credential.
try {
    $password = Get-Content -LiteralPath "$keys\signing.dpapi" -Raw | ConvertTo-SecureString
    $env:RF_APK_PASS = [System.Net.NetworkCredential]::new('', $password).Password
    try {
        $arguments = @(
            'sign', '--rotation-min-sdk-version', '33', '--lineage', "$keys\RailFocus.lineage",
            '--v4-signing-enabled', 'false', '--out', $staging,
            '--ks', "$keys\RailFocus-legacy.jks", '--ks-key-alias', 'railfocus-legacy',
            '--ks-pass', 'env:RF_APK_PASS', '--key-pass', 'env:RF_APK_PASS',
            '--next-signer',
            '--ks', "$keys\RailFocus-release.jks", '--ks-key-alias', 'railfocus-release',
            '--ks-pass', 'env:RF_APK_PASS', '--key-pass', 'env:RF_APK_PASS', $inputApk
        )
        & $java -jar $signer @arguments
        if ($LASTEXITCODE) { throw 'APK signing failed.' }
    } finally {
        Remove-Item Env:RF_APK_PASS -ErrorAction SilentlyContinue
        $password.Dispose()
    }

    $oldCheck = & $java -jar $signer verify --print-certs --min-sdk-version 31 --max-sdk-version 32 $staging
    if ($LASTEXITCODE -or !($oldCheck -match "^V3\.0 Signer: .*certificate SHA-256 digest: $legacy$")) {
        throw 'Android 12/12L signature check failed.'
    }
    $newCheck = & $java -jar $signer verify --print-certs --min-sdk-version 33 $staging
    if ($LASTEXITCODE -or !($newCheck -match "^V3\.1 Signer: .*certificate SHA-256 digest: $release$")) {
        throw 'Android 13+ signature check failed.'
    }
    $history = & $java -jar $signer lineage --in $staging --print-certs -v
    if ($LASTEXITCODE -or !($history -match "^Signer #1 in lineage certificate SHA-256 digest: $legacy$") -or
        !($history -match "^Signer #2 in lineage certificate SHA-256 digest: $release$") -or
        ($history -match 'Has installed data capability\s*: false|Has rollback capability\s*: true')) {
        throw 'Unexpected signing history or update permissions.'
    }
    & "$tools\zipalign.exe" -c -P 16 4 $staging
    if ($LASTEXITCODE) { throw 'APK alignment check failed.' }
    $hash = (Get-FileHash -LiteralPath $staging -Algorithm SHA256).Hash.ToLowerInvariant()
    Move-Item -LiteralPath $staging -Destination $outputApk -Force
    Set-Content -LiteralPath "$outputApk.sha256" -Encoding ASCII -Value "$hash  $name"
    Write-Host "Verified Android 12/12L and 13+ signatures: $outputApk"
    Write-Host "SHA-256: $hash"
} finally {
    if (Test-Path -LiteralPath $staging) { Remove-Item -LiteralPath $staging }
}
