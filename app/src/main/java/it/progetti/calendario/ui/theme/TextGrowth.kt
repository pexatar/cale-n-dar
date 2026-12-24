package it.progetti.calendario.ui.theme

import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.modifiers.TextAutoSizeLayoutScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/*
 * CARATTERI GRANDI (bibbia §3, piano 4.3). Elenchi, dettaglio, modulo e finestre seguono fino in fondo l'impostazione del telefono.
 * Dove lo spazio è fisso (griglie, barre, quadrante) il testo cresce finché ci sta: oltre, il "23" diventava "2".
 */

/** Di quanto può crescere al massimo il testo dove lo spazio è fisso (1 = grandezza normale). */
object TextGrowth {
    /** Griglia del mese e griglia oraria: due cifre stanno nel quadratino di oggi. */
    const val Grid = 1.3f
    /** Barra in alto con il mese e barra in basso. */
    const val Bars = 1.3f
    /** Mesi in miniatura della vista Anno. */
    const val Year = 1.15f
    /** Widget Mese: numeri in caselle da circa 27x25, iniziali sopra. */
    const val WidgetNumber = 1.15f
    const val WidgetWeekday = 1.3f
    /** Quadrante dell'orologio: i due anelli di numeri non hanno altro spazio. */
    const val Dial = 1f
    /** Colonna degli orari e delle date negli elenchi: si allarga con il testo, ma lascia posto ai titoli. */
    const val TimeColumn = 1.7f
}

/** Dentro [content] il testo cresce con l'impostazione del telefono, ma non oltre [max] volte. */
@Composable
fun LimitedText(max: Float, content: @Composable () -> Unit) {
    val density = LocalDensity.current
    if (density.fontScale <= max) content()
    else CompositionLocalProvider(LocalDensity provides Density(density.density, max), content = content)
}

/** Larghezza della colonna degli orari ([Sizes.TimeColumn]), allargata quanto il testo che contiene. */
@Composable
fun timeColumnWidth(): Dp {
    val growth = with(LocalDensity.current) { 14.sp.toDp() / 14.dp }
    return Sizes.TimeColumn * growth.coerceIn(1f, TextGrowth.TimeColumn)
}

/**
 * Titolo di un riquadro stretto: se una parola andrebbe spezzata a metà ("Palestr / a") il testo si rimpicciolisce, da [max] fino a
 * [min]; se non basta resta [max]. La scelta dipende solo dalla larghezza e si ricorda: durante lo zoom non si rifà a ogni fotogramma.
 */
class WholeWords(private val max: TextUnit, private val min: TextUnit) : TextAutoSize {
    private var width = -1
    private var chosen = max

    override fun TextAutoSizeLayoutScope.getFontSize(constraints: Constraints, text: AnnotatedString): TextUnit {
        if (constraints.maxWidth != width) {
            width = constraints.maxWidth
            val free = Constraints(maxWidth = constraints.maxWidth)
            chosen = generateSequence(max.value) { it - STEP }.takeWhile { it >= min.value }.map { it.sp }
                .firstOrNull { !performLayout(free, text, it).breaksAWord() } ?: max
            // Compose disegna l'ultima prova fatta: dev'essere quella nello spazio vero, altrimenti una riga di troppo resta tagliata a metà
            performLayout(constraints, text, chosen)
        }
        return chosen
    }

    override fun equals(other: Any?): Boolean = other is WholeWords && other.max == max && other.min == min
    override fun hashCode(): Int = 31 * max.hashCode() + min.hashCode()

    private companion object { const val STEP = 0.5f }
}

/** true se una riga finisce in mezzo a una parola. */
internal fun TextLayoutResult.breaksAWord(): Boolean {
    val text = layoutInput.text.text
    return (0 until lineCount - 1).any { line ->
        val end = getLineEnd(line)
        end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()
    }
}
