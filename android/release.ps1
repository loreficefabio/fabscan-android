# Compila la versione firmata (APK) di FabScan in C:\Build\FabScan.
# Prima crei una tua chiave di firma (una volta sola, vedi README) e il file android\keystore.properties:
#   storeFile=C:/percorso/della/tua/chiave.p12
#   storePassword=...
#   keyAlias=fabscan
#   keyPassword=...
# Il file keystore.properties e la chiave NON vanno mai messi su GitHub (sono già esclusi da .gitignore).
# Uso: .\release.ps1   -> C:\Build\FabScan\app\build\outputs\apk\release\app-release.apk
$ErrorActionPreference = 'Stop'
$env:JAVA_HOME = 'C:\Program Files\Android\Android Studio\jbr'
$env:ANDROID_HOME = Join-Path $env:LOCALAPPDATA 'Android\Sdk'
$dst = 'C:\Build\FabScan'
$props = Join-Path $PSScriptRoot 'keystore.properties'
if (-not (Test-Path $props)) { throw "Manca $props: vedi le istruzioni nel README (sezione firma)." }
robocopy $PSScriptRoot $dst /MIR /XD build .gradle /XF local.properties keystore.properties *.p12 /NFL /NDL /NJH /NJS /NP | Out-Null
if ($LASTEXITCODE -ge 8) { throw "copia non riuscita ($LASTEXITCODE)" }
Set-Content -Path (Join-Path $dst 'local.properties') -Value ('sdk.dir=' + $env:ANDROID_HOME.Replace([char]92, [char]47)) -Encoding ascii
Copy-Item $props (Join-Path $dst 'keystore.properties') -Force
Push-Location $dst
try { & .\gradlew.bat --console=plain assembleRelease; $code = $LASTEXITCODE } finally {
    Pop-Location
    Remove-Item -Force -ErrorAction SilentlyContinue (Join-Path $dst 'keystore.properties')
}
exit $code
