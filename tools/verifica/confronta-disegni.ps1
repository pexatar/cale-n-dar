<#
.SYNOPSIS
    Confronta l'inventario disegnato di prima con quello di adesso, pixel per pixel.
.DESCRIPTION
    Da usare con Windows PowerShell (la 7 non trova le librerie per le immagini):
        powershell -ExecutionPolicy Bypass -File tools/verifica/confronta-disegni.ps1 -Prima <cartella>
    Prima di cambiare il codice copiare app/build/screens/inventario in una cartella a parte: sono i disegni "di prima".
    Per ogni immagine diversa dice quanti pixel cambiano, quanti sono rossi e in quali righe: nelle viste orarie
    una differenza quasi tutta rossa in una o due fasce sottili è solo la linea dell'ora che si è spostata.
#>
param([Parameter(Mandatory)][string]$Prima, [string]$Dopo)
$ErrorActionPreference = 'Stop'
if (-not $Dopo) { $Dopo = Join-Path (Split-Path -Parent (Split-Path -Parent $PSScriptRoot)) 'app\build\screens\inventario' }
Add-Type -ReferencedAssemblies System.Drawing -TypeDefinition @'
using System; using System.Drawing; using System.Drawing.Imaging; using System.Runtime.InteropServices;
public static class Disegni {
    static int[] Pixel(string file, out int w, out int h) {
        using (var b = new Bitmap(file)) {
            w = b.Width; h = b.Height;
            var d = b.LockBits(new Rectangle(0, 0, w, h), ImageLockMode.ReadOnly, PixelFormat.Format32bppArgb);
            var p = new int[w * h]; Marshal.Copy(d.Scan0, p, 0, p.Length); b.UnlockBits(d); return p;
        }
    }
    static bool Rosso(int c) { return ((c >> 16) & 255) > 180 && ((c >> 8) & 255) < 80; }
    public static string Confronta(string a, string b) {
        int w, h, w2, h2; var A = Pixel(a, out w, out h); var B = Pixel(b, out w2, out h2);
        if (w != w2 || h != h2) return "misure diverse: " + w + "x" + h + " -> " + w2 + "x" + h2;
        int n = 0, r = 0, da = -1, ultima = -99; string fasce = "";
        for (int y = 0; y < h; y++) {
            bool diversa = false;
            for (int x = 0; x < w; x++) { int i = y * w + x; if (A[i] != B[i]) { diversa = true; n++; if (Rosso(A[i]) || Rosso(B[i])) r++; } }
            if (diversa) { if (y > ultima + 4) { if (da >= 0) fasce += da + "-" + ultima + " "; da = y; } ultima = y; }
        }
        if (n == 0) return null;
        return n + " pixel, rossi " + r + ", righe " + fasce + da + "-" + ultima;
    }
}
'@
$p = @(Get-ChildItem -LiteralPath $Prima -Filter *.png | ForEach-Object Name); $d = @(Get-ChildItem -LiteralPath $Dopo -Filter *.png | ForEach-Object Name)
if (-not $p -or -not $d) { throw 'una delle due cartelle non ha immagini' }
"prima $($p.Count), dopo $($d.Count)"
$p | Where-Object { $_ -notin $d } | ForEach-Object { "MANCA    $_" }
$d | Where-Object { $_ -notin $p } | ForEach-Object { "NUOVA    $_" }
$uguali = 0
foreach ($n in $p | Where-Object { $_ -in $d }) {
    $e = [Disegni]::Confronta((Join-Path $Prima $n), (Join-Path $Dopo $n))
    if ($e) { "DIVERSA  $n : $e" } else { $uguali++ }
}
"uguali $uguali"
