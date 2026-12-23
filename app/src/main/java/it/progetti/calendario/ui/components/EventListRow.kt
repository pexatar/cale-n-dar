package it.progetti.calendario.ui.components

import it.progetti.calendario.ui.theme.timeColumnWidth
import it.progetti.calendario.ui.spoken
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.text.style.TextOverflow
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.ui.theme.ListSpacing
import it.progetti.calendario.ui.theme.LocalExtraColors
import it.progetti.calendario.ui.theme.Radius
import it.progetti.calendario.ui.theme.Sizes
import it.progetti.calendario.ui.theme.Spacing
import it.progetti.calendario.ui.timeLabel
import java.time.LocalDate

/** Separatore tra orario e luogo (simbolo grafico, uguale in tutte le lingue). */
const val DETAIL_SEPARATOR = "  ·  "

/** Margini standard di una riga evento in un elenco a tutta larghezza (bibbia §4: margine liste XL, righe `ListSpacing`). */
val EventListRowPadding = PaddingValues(horizontal = Spacing.XL, vertical = ListSpacing.EventRow)

/**
 * Riga evento degli elenchi (bibbia §8): [leading] facoltativo (es. l'orario nel riepilogo del
 * giorno, largo [Sizes.TimeColumn]), barretta del colore dell'evento, titolo su massimo due
 * righe e, sotto, orario · luogo visti da [day]. Usata da riepilogo del giorno, Agenda e ricerca.
 */
@Composable
fun EventListRow(
    event: EventInstance,
    day: LocalDate,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    contentPadding: PaddingValues = EventListRowPadding,
    leading: (@Composable () -> Unit)? = null,
) {
    val extra = LocalExtraColors.current
    val spoken = event.spoken(LocalResources.current, day)
    Row(
        modifier
            .fillMaxWidth()
            // Altezza "intrinseca": la barretta colorata si allunga quando il titolo va su due righe
            .height(IntrinsicSize.Min)
            .clickable(onClick = onClick)
            .semantics { contentDescription = spoken }
            .padding(contentPadding),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) Box(Modifier.width(timeColumnWidth())) { leading() }
        Box(
            Modifier
                .width(Sizes.EventBar)
                .fillMaxHeight()
                .background(Color(event.color), RoundedCornerShape(Radius.XS)),
        )
        Spacer(Modifier.width(Spacing.M))
        Column(Modifier.weight(1f)) {
            // Due righe: titoli lunghi con un inizio comune (es. "FORMULA 1 … Practice 1/2")
            // restano distinguibili senza dover aprire l'evento
            Text(
                event.title,
                style = MaterialTheme.typography.bodyLarge,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val details = listOfNotNull(event.timeLabel(LocalResources.current, day), event.location)
                .joinToString(DETAIL_SEPARATOR)
            Text(
                details,
                style = MaterialTheme.typography.bodySmall,
                color = extra.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
