package it.progetti.calendario.ui

import kotlin.math.floor

/*
 * Calcoli della barra in basso (pillola delle viste), separati dal disegno per collaudarli (DockMathTest).
 * "Posizione" = dove stanno le viste: 0 = prima voce (Mese), 1 = seconda… e i valori intermedi durante il
 * trascinamento (0,5 = a metà tra Mese e Sett.): voce bianca e schermate seguono il dito in continuo.
 */

/**
 * Posizione sotto il dito in [x]: tra i centri di due voci si passa in proporzione (fluido, senza scatti);
 * prima del primo centro la prima voce, dopo l'ultimo l'ultima.
 */
internal fun fingerToPosition(x: Float, centers: FloatArray): Float {
    if (centers.size < 2 || x <= centers.first()) return 0f
    if (x >= centers.last()) return centers.lastIndex.toFloat()
    val i = (0 until centers.lastIndex).first { x < centers[it + 1] }
    return i + (x - centers[i]) / (centers[i + 1] - centers[i])
}

/**
 * Inizio e larghezza (in pixel) della pillola bianca alla [position]: a metà strada tra due voci sta a metà
 * strada e ha una larghezza a metà tra le due (le voci non sono larghe uguali).
 */
internal fun indicatorAt(position: Float, starts: FloatArray, widths: FloatArray): Pair<Float, Float> {
    if (starts.size < 2) return (starts.firstOrNull() ?: 0f) to (widths.firstOrNull() ?: 0f)
    val p = position.coerceIn(0f, starts.lastIndex.toFloat())
    val i = floor(p).toInt().coerceAtMost(starts.lastIndex - 1)
    val f = p - i
    return lerp(starts[i], starts[i + 1], f) to lerp(widths[i], widths[i + 1], f)
}

private fun lerp(a: Float, b: Float, fraction: Float) = a + (b - a) * fraction
