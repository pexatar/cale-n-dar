#Requires -Version 7
<#
.SYNOPSIS
    Crea l'APK di rilascio di cale(N)dar e lo controlla da cima a fondo.

.DESCRIPTION
    Dalla cartella del progetto:
        pwsh tools/release.ps1          usa la versione scritta in app/build.gradle.kts
        pwsh tools/release.ps1 -Force   sovrascrive un APK con lo stesso numero di versione

    Passi (si ferma al primo problema):
      1. legge versione e strumenti da app/build.gradle.kts e local.properties (niente valori a mano);
      2. controlla che la chiave di firma ci sia (keystore/, esclusa da git);
      3. test sul PC, controllo automatico (lint) e creazione dell'APK firmato;
      4. riassume test e segnalazioni del lint;
      5. copia l'APK in APK/cale(N)dar-<versione>.apk;
      6. verifica la firma: deve essere SEMPRE la stessa, altrimenti gli aggiornamenti non si installano;
      7. verifica che dentro l'APK ci sia la versione giusta.

    Non alza il numero di versione, non fa commit e non pubblica niente: sono decisioni separate
    (regola del progetto: APK -> collaudo dell'utente -> "VIA LIBERA").
#>
param([switch]$Force)

$ErrorActionPreference = 'Stop'
$root = Split-Path -Parent $PSScriptRoot
Set-Location $root

# Impronta SHA-256 del certificato di firma: è pubblica (si legge da ogni APK), non è un segreto.
# Se un APK ne avesse un'altra, sul telefono non si installerebbe sopra la versione precedente.
$ExpectedCert = '0149fe79e6f25e769a91424ce512021a7e2b81a2e5e2675a574ea314412bf3ff'

function Write-Step([string]$text) { Write-Host "`n== $text" -ForegroundColor Cyan }
function Stop-Release([string]$text) { Write-Host "ERRORE: $text" -ForegroundColor Red; exit 1 }

# 1. Versione e strumenti, dai file del progetto
Write-Step 'Versione'
$gradle = Get-Content app/build.gradle.kts -Raw
$versionName = [regex]::Match($gradle, 'versionName\s*=\s*"([^"]+)"').Groups[1].Value
$versionCode = [regex]::Match($gradle, 'versionCode\s*=\s*(\d+)').Groups[1].Value
$buildTools = [regex]::Match($gradle, 'buildToolsVersion\s*=\s*"([^"]+)"').Groups[1].Value
if (-not $versionName -or -not $versionCode -or -not $buildTools) { Stop-Release 'versione o buildToolsVersion non trovate in app/build.gradle.kts' }
$apk = "APK/cale(N)dar-$versionName.apk"
Write-Host "versione $versionName (codice $versionCode) -> $apk"
if ((Test-Path -LiteralPath $apk) -and -not $Force) {
    Stop-Release "$apk esiste già: alza la versione in app/build.gradle.kts oppure usa -Force"
}

$sdkLine = Get-Content local.properties | Where-Object { $_ -match '^sdk\.dir=' } | Select-Object -First 1
if (-not $sdkLine) { Stop-Release 'sdk.dir non trovato in local.properties' }
# In local.properties ":" e "\" sono scritti con la barra davanti (A\:\\Android\\Sdk)
$sdk = ($sdkLine -replace '^sdk\.dir=', '') -replace '\\:', ':' -replace '\\\\', '\'
$tools = Join-Path $sdk "build-tools/$buildTools"
$apksigner = Join-Path $tools 'apksigner.bat'
$aapt2 = Join-Path $tools 'aapt2.exe'
foreach ($tool in $apksigner, $aapt2) { if (-not (Test-Path -LiteralPath $tool)) { Stop-Release "strumento non trovato: $tool" } }

# 2. Chiave di firma
Write-Step 'Chiave di firma'
if (-not (Test-Path keystore/keystore.properties)) {
    Stop-Release "manca keystore/keystore.properties: l'APK non sarebbe firmato (vedi keystore/README.txt)"
}
Write-Host 'presente'

# 3. Test, lint e APK
Write-Step 'Test, controllo automatico e APK (qualche minuto)'
& ./gradlew.bat testDebugUnitTest lintRelease assembleRelease --console=plain -q
if ($LASTEXITCODE -ne 0) { Stop-Release 'build, test o lint non riusciti (vedi i messaggi sopra)' }

# 4. Riassunto di test e lint
Write-Step 'Risultati'
$results = Get-ChildItem app/build/test-results/testDebugUnitTest/*.xml | ForEach-Object { [xml](Get-Content $_) }
$tests = ($results | ForEach-Object { [int]$_.testsuite.tests } | Measure-Object -Sum).Sum
$failed = ($results | ForEach-Object { [int]$_.testsuite.failures + [int]$_.testsuite.errors } | Measure-Object -Sum).Sum
Write-Host "test: $tests, falliti: $failed"
if ($failed -gt 0) { Stop-Release 'ci sono test falliti' }
$sarif = Get-Content app/build/reports/lint-results-release.sarif -Raw | ConvertFrom-Json
$issues = @($sarif.runs[0].results)
Write-Host "segnalazioni del lint: $($issues.Count)"
$issues | ForEach-Object { Write-Host "  - $($_.ruleId): $($_.message.text)" -ForegroundColor Yellow }

# 5. Copia dell'APK
New-Item -ItemType Directory -Force APK | Out-Null
Copy-Item -LiteralPath app/build/outputs/apk/release/app-release.apk -Destination $apk -Force

# 6. Firma
Write-Step 'Firma'
$certs = & $apksigner verify --print-certs $apk 2>&1
if ($LASTEXITCODE -ne 0) { Stop-Release "firma non valida:`n$certs" }
$digest = ($certs | Select-String 'SHA-256 digest: ([0-9a-f]+)' | Select-Object -First 1).Matches.Groups[1].Value
if ($digest -ne $ExpectedCert) { Stop-Release "firma DIVERSA dalle versioni precedenti ($digest): sul telefono non si installerebbe sopra" }
Write-Host "stessa firma di sempre ($($digest.Substring(0, 8))…)"

# 7. Versione dentro l'APK
Write-Step "Versione nell'APK"
$badging = (& $aapt2 dump badging $apk 2>&1 | Select-String '^package:' | Select-Object -First 1).Line
if ($badging -notmatch "versionCode='$versionCode'" -or $badging -notmatch "versionName='$versionName'") {
    Stop-Release "versione nell'APK diversa da quella attesa: $badging"
}
Write-Host $badging

$size = [math]::Round((Get-Item -LiteralPath $apk).Length / 1MB, 1)
Write-Host "`nPRONTO: $apk ($size MB). Prossimo passo: collaudo sul telefono." -ForegroundColor Green
