package it.progetti.calendario.ui.event

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import it.progetti.calendario.R
import it.progetti.calendario.ui.theme.LocalExtraColors
import it.progetti.calendario.ui.theme.Radius
import it.progetti.calendario.ui.theme.Sizes
import it.progetti.calendario.ui.theme.Spacing

/** Suggerimenti mostrati per gruppo: con la tastiera aperta lo spazio è poco. */
const val MAX_USED_PLACES = 3
const val MAX_ADDRESSES = 3
/** A campo vuoto c'è un solo gruppo (niente indirizzi): si possono mostrare più luoghi recenti. */
const val MAX_RECENT_PLACES = 5

/**
 * Suggerimenti del luogo (bibbia §8): pannello sotto il campo Luogo. A campo vuoto i luoghi RECENTI
 * ([recent] = true); mentre si scrive i luoghi GIÀ USATI che corrispondono, poi gli INDIRIZZI del
 * servizio di Android, con la fonte dichiarata in fondo. Toccando una riga, il luogo va nel campo.
 * Solo disegno: i dati arrivano da fuori. Vuoto = niente pannello.
 */
@Composable
fun PlaceSuggestions(
    used: List<String>,
    addresses: List<String>,
    onPick: (String) -> Unit,
    modifier: Modifier = Modifier,
    recent: Boolean = false,
) {
    if (used.isEmpty() && addresses.isEmpty()) return
    val extra = LocalExtraColors.current
    val shape = RoundedCornerShape(Radius.L)
    // Piatto (niente ombre): il pannello si stacca dallo sfondo con il tono di grigio e un bordo sottile
    Column(
        modifier
            .fillMaxWidth()
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .border(Spacing.Hairline, extra.outline, shape)
            .padding(vertical = Spacing.XS),
    ) {
        if (used.isNotEmpty()) {
            SectionLabel(stringResource(if (recent) R.string.editor_places_recent else R.string.editor_places_used))
            used.forEach { PlaceRow(it, onPick) }
        }
        if (addresses.isNotEmpty()) {
            SectionLabel(stringResource(R.string.editor_places_addresses))
            addresses.forEach { PlaceRow(it, onPick) }
            Text(
                stringResource(R.string.editor_places_source),
                style = MaterialTheme.typography.labelSmall,
                color = extra.secondaryText,
                modifier = Modifier.padding(horizontal = Spacing.M, vertical = Spacing.XS),
            )
        }
    }
}

/** Titolo di un gruppo, MAIUSCOLO e grigio come le didascalie. */
@Composable
private fun SectionLabel(text: String) {
    Text(
        text.uppercase(),
        style = MaterialTheme.typography.labelSmall,
        color = LocalExtraColors.current.secondaryText,
        modifier = Modifier.semantics { heading() }.padding(start = Spacing.M, end = Spacing.M, top = Spacing.S, bottom = Spacing.XXS),
    )
}

/** Una riga toccabile (alta almeno 48): segnaposto grigio e luogo su massimo due righe. */
@Composable
private fun PlaceRow(place: String, onPick: (String) -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Sizes.TouchTarget)
            .clickable(role = Role.Button) { onPick(place) }
            .padding(horizontal = Spacing.M, vertical = Spacing.XS),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            Icons.Filled.LocationOn,
            contentDescription = null,
            tint = LocalExtraColors.current.secondaryText,
            modifier = Modifier.size(Sizes.IconSmall),
        )
        Spacer(Modifier.width(Spacing.M))
        Text(place, style = MaterialTheme.typography.bodyLarge, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}
