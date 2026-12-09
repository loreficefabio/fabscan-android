# Compila FabScan in una copia su disco locale (C:\Build\FabScan): i file di compilazione non finiscono su Google Drive.
# Uso: .\build.ps1 testDebugUnitTest assembleDebug   -> l'APK resta in C:\Build\FabScan\app\build\outputs\apk
param([Parameter(ValueFromRemainingArguments = $true)][string[]]$Tasks)
$ErrorActionPreference = 'Stop'
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
$dst = 'C:\Build\FabScan'
robocopy $PSScriptRoot $dst /MIR /XD build .gradle /XF local.properties keystore.properties *.p12 /NFL /NDL /NJH /NJS /NP | Out-Null
if ($LASTEXITCODE -ge 8) { throw "copia non riuscita ($LASTEXITCODE)" }
Set-Content -Path (Join-Path $dst 'local.properties') -Value ('sdk.dir=' + $env:ANDROID_HOME.Replace([char]92, [char]47)) -Encoding ascii
Push-Location $dst
try { & .\gradlew.bat --console=plain @Tasks; exit $LASTEXITCODE } finally { Pop-Location }
