package it.progetti.calendario.ui.components

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.paneTitle
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import it.progetti.calendario.ui.theme.LocalExtraColors
import it.progetti.calendario.ui.theme.Sizes
import it.progetti.calendario.ui.theme.Spacing

/**
 * Barra "Evento eliminato · ANNULLA" (piano 2.4, variante B scelta dall'utente il 21/12/2026 tra tre anteprime:
 * neutra, con i puntini, in negativo). Pillola neutra come la lente e la barra in basso; i puntini del conto
 * alla rovescia si spengono uno a ogni passo ([dotsLeft] accesi su [totalDots]).
 */
@Composable
internal fun UndoBar(
    text: String,
    action: String,
    onAction: () -> Unit,
    dotsLeft: Int,
    totalDots: Int,
    modifier: Modifier = Modifier,
) {
    val extra = LocalExtraColors.current
    val fg = MaterialTheme.colorScheme.onBackground
    Row(
        modifier
            .fillMaxWidth()
            .semantics { paneTitle = text } // comparendo, la voce la annuncia
            .height(Sizes.TouchTarget)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .border(Spacing.Hairline, extra.outline, CircleShape),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Spacer(Modifier.width(Spacing.L))
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = fg,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
        )
        // Conto alla rovescia a puntini: uno si spegne a ogni passo
        val dot = Spacing.XS
        Canvas(Modifier.size(width = (dot + Spacing.XS) * totalDots, height = dot)) {
            val step = (dot + Spacing.XS).toPx()
            val r = dot.toPx() / 2f
            for (i in 0 until totalDots) {
                drawCircle(if (i < dotsLeft) fg else extra.outline, r, Offset(step * i + r, size.height / 2f))
            }
        }
        Box(
            Modifier
                .fillMaxHeight()
                .clickable(role = Role.Button, onClick = onAction)
                .padding(horizontal = Spacing.L),
            contentAlignment = Alignment.Center,
        ) {
            Text(action.uppercase(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = fg)
        }
    }
}
