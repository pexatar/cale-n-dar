package it.progetti.calendario.ui

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.ui.semantics.Role
import it.progetti.calendario.ui.theme.Elevation
import it.progetti.calendario.ui.theme.Radius
import it.progetti.calendario.ui.theme.readableTextColor
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.progetti.calendario.R
import it.progetti.calendario.data.CalendarInfo
import it.progetti.calendario.ui.theme.LocalExtraColors
import it.progetti.calendario.ui.theme.Sizes
import it.progetti.calendario.ui.theme.Spacing

/** Pannello per scegliere quali calendari mostrare. */
@Composable
fun CalendarsSheet(viewModel: CalendarViewModel, onDismiss: () -> Unit) {
    val calendars by viewModel.calendars.collectAsStateWithLifecycle()
    val hidden by viewModel.hiddenCalendars.collectAsStateWithLifecycle()
    CalendarsSheet(calendars, hidden, onToggle = viewModel::setCalendarHidden, onDismiss = onDismiss)
}

/**
 * Disegno del pannello Calendari (bibbia §8): pannello dal basso `ContainerHigh`, angoli `XL` in alto, bordo sottile,
 * niente maniglia standard (tre puntini al suo posto); titolo a puntini; gruppi per account; una riga per calendario,
 * alta almeno 48, con il colore del calendario indicato UNA volta: il quadratino del colore fa da spunta (variante B
 * scelta dall'utente il 20/12/2026 tra tre anteprime: interruttore, quadratino, spunta a destra). Solo disegno: [onToggle] riceve il calendario e
 * se va NASCOSTO.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun CalendarsSheet(
    calendars: List<CalendarInfo>,
    hidden: Set<Long>,
    onToggle: (id: Long, hidden: Boolean) -> Unit,
    onDismiss: () -> Unit,
) {
    val extra = LocalExtraColors.current
    val shape = RoundedCornerShape(topStart = Radius.XL, topEnd = Radius.XL)
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        shape = shape,
        containerColor = MaterialTheme.colorScheme.surfaceContainerHigh,
        tonalElevation = Elevation.None,
        // Maniglia e bordo stanno nel contenuto: un bordo sul pannello stesso veniva tracciato anche sopra di esso
        dragHandle = null,
    ) {
      Column(Modifier.fillMaxWidth().border(Spacing.Hairline, extra.outline, shape)) {
        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) { DotHandle() }
        Text(
            stringResource(R.string.calendars_title).uppercase(),
            style = MaterialTheme.typography.headlineSmall,
            modifier = Modifier.semantics { heading() }.padding(horizontal = Spacing.XXL, vertical = Spacing.S),
        )
        if (calendars.isEmpty()) {
            Text(
                stringResource(R.string.calendars_empty),
                modifier = Modifier.padding(Spacing.XXL),
                color = extra.secondaryText,
            )
        }
        LazyColumn(Modifier.fillMaxWidth().navigationBarsPadding()) {
            calendars.groupBy { it.accountName }.forEach { (account, list) ->
                item(key = "acc-$account") {
                    Text(
                        account,
                        style = MaterialTheme.typography.labelMedium,
                        color = extra.secondaryText,
                        modifier = Modifier.semantics { heading() }.padding(start = Spacing.XXL, end = Spacing.XXL, top = Spacing.L, bottom = Spacing.XS),
                    )
                }
                items(list, key = { it.id }) { cal ->
                    CalendarRow(cal, visible = cal.id !in hidden, onToggle = { onToggle(cal.id, it) })
                }
            }
            item { Spacer(Modifier.height(Spacing.XXL)) }
        }
      }
    }
}

/** Al posto della maniglia standard: tre puntini (stile a matrice), per dire che il pannello si trascina. */
@Composable
private fun DotHandle() {
    Row(Modifier.padding(vertical = Spacing.M), horizontalArrangement = Arrangement.spacedBy(Spacing.XS)) {
        repeat(3) { Box(Modifier.size(Spacing.XS).background(LocalExtraColors.current.outline, CircleShape)) }
    }
}

/**
 * Una riga: quadratino-spunta del colore · nome (grigio se nascosto). Tocco in tutta la riga = mostra/nascondi
 * ([onToggle] riceve se va NASCOSTO). La spunta è bianca o nera a seconda del colore ([readableTextColor]).
 */
@Composable
private fun CalendarRow(cal: CalendarInfo, visible: Boolean, onToggle: (Boolean) -> Unit) {
    val extra = LocalExtraColors.current
    val color = Color(cal.color)
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = Sizes.TouchTarget)
            .toggleable(value = visible, role = Role.Checkbox, onValueChange = { onToggle(!it) })
            .padding(horizontal = Spacing.XXL),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Il quadratino del colore È la spunta: pieno con il segno quando il calendario si vede, vuoto quando no
        val square = RoundedCornerShape(Radius.S)
        Box(
            Modifier
                .size(Sizes.IconSmall)
                .then(if (visible) Modifier.background(color, square) else Modifier.border(Sizes.EventBarThin, color, square)),
            contentAlignment = Alignment.Center,
        ) {
            if (visible) Icon(Icons.Filled.Check, contentDescription = null, tint = color.readableTextColor(), modifier = Modifier.size(Sizes.ColorMarker))
        }
        Spacer(Modifier.width(Spacing.L))
        Text(
            cal.name,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = if (visible) MaterialTheme.colorScheme.onBackground else extra.secondaryText,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}
