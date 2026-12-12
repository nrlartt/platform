[CmdletBinding()]
param(
    [Parameter(Mandatory = $true)] [string]$Apk,
    [ValidatePattern('^[0-9a-fA-F]{64}$')] [string]$ExpectedSha256
)

$ErrorActionPreference = 'Stop'
$project = Split-Path -Parent $PSScriptRoot
$apkFile = Get-Item -LiteralPath $Apk
if ($apkFile.PSIsContainer -or $apkFile.Extension -ne '.apk') {
    throw 'Provide a release APK file.'
}

$identity = Get-Content -LiteralPath (Join-Path $project 'proxy/src/identity.ts') -Raw
$package = [regex]::Match($identity, 'const packageName = "([a-zA-Z0-9_.]+)";').Groups[1].Value
$fingerprint = [regex]::Match($identity, 'const releaseFingerprint = "((?:[0-9A-Fa-f]{2}:){31}[0-9A-Fa-f]{2})";').Groups[1].Value.Replace(':', '')
if (-not $package -or -not $fingerprint) {
    throw 'The Platform release package or certificate pin is missing.'
}

$sdk = $env:ANDROID_HOME
if (-not $sdk) { $sdk = $env:ANDROID_SDK_ROOT }
if (-not $sdk) { $sdk = Join-Path $env:LOCALAPPDATA 'Android\Sdk' }
$tools = Get-ChildItem -LiteralPath (Join-Path $sdk 'build-tools') -Directory | Where-Object {
    $_.Name -match '^\d+\.\d+\.\d+$' -and
    (Test-Path -LiteralPath (Join-Path $_.FullName 'apksigner.bat')) -and
    (Test-Path -LiteralPath (Join-Path $_.FullName 'zipalign.exe')) -and
    (Test-Path -LiteralPath (Join-Path $_.FullName 'aapt.exe'))
} | Sort-Object { [Version]$_.Name } -Descending | Select-Object -First 1
if (-not $tools) { throw 'Install Android SDK Build Tools to verify Platform releases.' }

$previousJavaHome = $env:JAVA_HOME
try {
    if (-not $previousJavaHome) {
        $studioJbr = Join-Path $env:ProgramFiles 'Android\Android Studio\jbr'
        if (Test-Path -LiteralPath (Join-Path $studioJbr 'bin\java.exe')) { $env:JAVA_HOME = $studioJbr }
    }
    $signature = & (Join-Path $tools.FullName 'apksigner.bat') verify -Werr --print-certs $apkFile.FullName
    if ($LASTEXITCODE -ne 0) { throw 'The APK signature did not verify.' }
    $certificates = @($signature | Select-String -Pattern 'certificate SHA-256 digest:\s*([0-9a-fA-F]{64})\s*$')
    if ($certificates.Count -eq 0 -or @($certificates | Where-Object { $_.Matches[0].Groups[1].Value -ne $fingerprint }).Count -ne 0) {
        throw 'The APK is not signed with the pinned Platform release certificate.'
    }

    $badging = & (Join-Path $tools.FullName 'aapt.exe') dump badging $apkFile.FullName
    if ($LASTEXITCODE -ne 0 -or -not ($badging | Select-String -SimpleMatch "package: name='$package'")) {
        throw 'The APK package name does not match the Platform release identity.'
    }
    if ($badging | Select-String '^application-debuggable:') { throw 'Platform release must not be debuggable.' }
    if (-not ($badging | Select-String "^native-code:.*'arm64-v8a'")) { throw 'The APK is missing arm64-v8a support.' }
    & (Join-Path $tools.FullName 'zipalign.exe') -c -P 16 4 $apkFile.FullName
    if ($LASTEXITCODE -ne 0) { throw 'The APK failed 16 KiB ZIP alignment verification.' }

    $digest = (Get-FileHash -LiteralPath $apkFile.FullName -Algorithm SHA256).Hash.ToLowerInvariant()
    if ($ExpectedSha256 -and $digest -ne $ExpectedSha256) { throw 'The APK does not match the expected SHA-256 digest.' }
    Write-Output "$digest  $($apkFile.Name)"
} finally {
    $env:JAVA_HOME = $previousJavaHome
}
