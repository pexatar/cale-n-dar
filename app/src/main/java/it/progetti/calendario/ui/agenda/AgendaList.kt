package it.progetti.calendario.ui.agenda

import it.progetti.calendario.ui.theme.timeColumnWidth
import androidx.compose.ui.semantics.heading
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import it.progetti.calendario.R
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.ui.components.EventListRow
import it.progetti.calendario.ui.longLabel
import it.progetti.calendario.ui.monthName
import it.progetti.calendario.ui.shortName
import it.progetti.calendario.ui.theme.ListSpacing
import it.progetti.calendario.ui.theme.LocalExtraColors
import it.progetti.calendario.ui.theme.Palette
import it.progetti.calendario.ui.theme.Sizes
import it.progetti.calendario.ui.theme.Spacing
import java.time.LocalDate
import java.time.YearMonth

/** Righe evento dentro un giorno dell'Agenda: la colonna della data sta già a sinistra. */
private val AgendaEventPadding = PaddingValues(end = Spacing.XL, top = ListSpacing.EventRow, bottom = ListSpacing.EventRow)

/**
 * Elenco dell'Agenda e dei risultati della ricerca (bibbia §8): titolo a puntini per ogni mese,
 * poi i giorni con la data a sinistra e gli eventi a destra.
 */
@Composable
fun AgendaList(
    items: List<AgendaItem>,
    state: LazyListState,
    today: LocalDate,
    bottomSpace: Dp,
    onOpenEvent: (EventInstance) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    modifier: Modifier = Modifier,
    footer: (@Composable () -> Unit)? = null,
) {
    LazyColumn(
        modifier.fillMaxSize(),
        state = state,
        contentPadding = PaddingValues(bottom = bottomSpace + Spacing.S),
    ) {
        items(items, key = { it.key }, contentType = { if (it is MonthHeader) 0 else 1 }) { item ->
            when (item) {
                is MonthHeader -> AgendaMonthHeader(item.month, today)
                is DayGroup -> AgendaDay(item, onOpenEvent, onOpenDay)
            }
        }
        if (footer != null) item(key = "footer") { footer() }
    }
}

/** Titolo del mese a puntini; l'anno compare solo se non è quello in corso (come nella barra in alto). */
@Composable
fun AgendaMonthHeader(month: YearMonth, today: LocalDate) {
    val name = month.monthName().uppercase()
    Text(
        if (month.year == today.year) name else stringResource(R.string.common_month_year, name, month.year),
        style = MaterialTheme.typography.headlineSmall,
        modifier = Modifier.semantics { heading() }.padding(start = Spacing.XL, end = Spacing.XL, top = Spacing.XXL, bottom = Spacing.XS),
    )
}

/** Un giorno: data a sinistra (oggi in rosso), eventi a destra; se oggi è libero, lo dice. */
@Composable
fun AgendaDay(group: DayGroup, onOpenEvent: (EventInstance) -> Unit, onOpenDay: (LocalDate) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = Spacing.XL, bottom = ListSpacing.BetweenDays), verticalAlignment = Alignment.Top) {
        DateColumn(group.day, group.isToday, onClick = { onOpenDay(group.day) })
        Column(Modifier.weight(1f)) {
            if (group.events.isEmpty()) {
                Text(
                    stringResource(R.string.agenda_nothing_today),
                    style = MaterialTheme.typography.bodyMedium,
                    color = LocalExtraColors.current.secondaryText,
                    modifier = Modifier.padding(vertical = Spacing.M),
                )
            } else {
                group.events.forEach { event ->
                    EventListRow(event, group.day, onClick = { onOpenEvent(event) }, contentPadding = AgendaEventPadding)
                }
            }
        }
    }
}

/** Numero del giorno a puntini e giorno della settimana; in rosso se è oggi. Toccandola si apre quel giorno. */
@Composable
private fun DateColumn(day: LocalDate, isToday: Boolean, onClick: () -> Unit) {
    val color = if (isToday) Palette.Red else MaterialTheme.colorScheme.onBackground
    val label = day.longLabel().let { if (isToday) stringResource(R.string.voice_pair, it, stringResource(R.string.voice_today)) else it }
    Column(
        Modifier
            .width(timeColumnWidth())
            .clickable(onClickLabel = stringResource(R.string.voice_open_day), onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label }
            .padding(top = ListSpacing.EventRow, bottom = ListSpacing.EventRow),
    ) {
        Text(day.dayOfMonth.toString(), style = MaterialTheme.typography.headlineSmall, color = color)
        Text(
            day.dayOfWeek.shortName().uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = if (isToday) Palette.Red else LocalExtraColors.current.secondaryText,
        )
    }
}
