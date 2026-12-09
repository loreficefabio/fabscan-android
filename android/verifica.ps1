# Controllo completo prima di consegnare una modifica: test automatici, compilazione e verifica che l'app
# non abbia il permesso Internet. Uso: .\verifica.ps1
$ErrorActionPreference = 'Stop'
& "$PSScriptRoot\build.ps1" testDebugUnitTest assembleDebug
if ($LASTEXITCODE -ne 0) { throw "compilazione o test non riusciti ($LASTEXITCODE)" }
$manifest = Get-ChildItem 'C:\Build\FabScan\app\build\intermediates' -Recurse -Filter AndroidManifest.xml |
    Where-Object { $_.FullName -match 'merged_manifests.debug' } | Select-Object -First 1
if (-not $manifest) { throw 'manifest finale non trovato' }
if (Select-String -Path $manifest.FullName -SimpleMatch 'android.permission.INTERNET' -Quiet) {
    throw 'Trovato il permesso INTERNET nel manifest finale: non è ammesso.'
}
Write-Host 'OK: test passati, app compilata, nessun permesso Internet.'
