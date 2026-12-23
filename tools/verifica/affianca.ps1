<#
.SYNOPSIS
    Mette più immagini una accanto all'altra in un foglio solo, tutte alla stessa scala (anteprime A/B/C, screenshot).
.DESCRIPTION
    Da usare con Windows PowerShell. Ogni immagine è "file=etichetta", separate da punto e virgola:
        powershell -ExecutionPolicy Bypass -File tools/verifica/affianca.ps1 -Cartella app\build\screens\inventario `
            -Immagini "11-modulo-scuro.png=A;11d-modulo-ripetizione-scuro.png=B" -Uscita foglio.png -Scala 0.4
#>
param([Parameter(Mandatory)][string]$Cartella, [Parameter(Mandatory)][string]$Immagini, [Parameter(Mandatory)][string]$Uscita, [double]$Scala = 0.5)
$ErrorActionPreference = 'Stop'
Add-Type -AssemblyName System.Drawing
$voci = @($Immagini.Split(';') | ForEach-Object {
    $file, $testo = $_.Split('=', 2)
    @{ Img = [System.Drawing.Image]::FromFile((Join-Path (Resolve-Path -LiteralPath $Cartella) $file)); Testo = $(if ($testo) { $testo } else { $file }) }
})
$w = 0; $h = 0
foreach ($v in $voci) { $w += [int]($v.Img.Width * $Scala) + 12; $h = [math]::Max($h, [int]($v.Img.Height * $Scala)) }
$foglio = New-Object System.Drawing.Bitmap $w, ($h + 28)
$g = [System.Drawing.Graphics]::FromImage($foglio)
$g.Clear([System.Drawing.Color]::FromArgb(255, 90, 90, 140)); $g.InterpolationMode = 'HighQualityBicubic'
$font = New-Object System.Drawing.Font 'Arial', 12, ([System.Drawing.FontStyle]::Bold)
$x = 0
foreach ($v in $voci) {
    $g.DrawString($v.Testo, $font, [System.Drawing.Brushes]::White, $x + 4, 4)
    $g.DrawImage($v.Img, $x, 26, [int]($v.Img.Width * $Scala), [int]($v.Img.Height * $Scala))
    $x += [int]($v.Img.Width * $Scala) + 12; $v.Img.Dispose()
}
$foglio.Save([System.IO.Path]::Combine((Get-Location).ProviderPath, $Uscita), [System.Drawing.Imaging.ImageFormat]::Png)
"$Uscita  $($foglio.Width)x$($foglio.Height)"
