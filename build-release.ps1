# Build with the same private release key on subsequent updates.
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    $fromEnvironment = $env:NOTHING_SCHEDULE_KEYSTORE -or $env:NOTHING_SCHEDULE_KEYSTORE_PASSWORD
    if ($fromEnvironment -and !($env:NOTHING_SCHEDULE_KEYSTORE -and $env:NOTHING_SCHEDULE_KEYSTORE_PASSWORD)) {
        throw 'Set both NOTHING_SCHEDULE_KEYSTORE and NOTHING_SCHEDULE_KEYSTORE_PASSWORD.'
    }
    if (!$fromEnvironment) {
        $key = Join-Path $PSScriptRoot '.signing/nothing-schedule.p12'
        $protected = Join-Path $PSScriptRoot '.signing/password.dpapi'
        if (!(Test-Path -LiteralPath $key) -or !(Test-Path -LiteralPath $protected)) {
            throw 'The local release key and DPAPI password file are required. See README.md.'
        }
        $password = Get-Content -Raw -LiteralPath $protected | ConvertTo-SecureString
        $env:NOTHING_SCHEDULE_KEYSTORE = $key
        $env:NOTHING_SCHEDULE_KEYSTORE_PASSWORD = [System.Net.NetworkCredential]::new('', $password).Password
    }
    & .\gradlew.bat :app:assembleRelease @args
    if ($LASTEXITCODE) { throw "Release build failed (exit code $LASTEXITCODE)." }
} finally {
    if (!$fromEnvironment) {
        Remove-Item -LiteralPath Env:NOTHING_SCHEDULE_KEYSTORE -ErrorAction SilentlyContinue
        Remove-Item -LiteralPath Env:NOTHING_SCHEDULE_KEYSTORE_PASSWORD -ErrorAction SilentlyContinue
    }
    Pop-Location
}
