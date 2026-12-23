package it.progetti.calendario.ui.month

import it.progetti.calendario.ui.longLabel
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import it.progetti.calendario.R
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.ui.TimeFormat
import it.progetti.calendario.ui.components.DotSmiley
import it.progetti.calendario.ui.components.EventListRow
import it.progetti.calendario.ui.fullName
import it.progetti.calendario.ui.monthName
import it.progetti.calendario.ui.theme.LocalExtraColors
import it.progetti.calendario.ui.theme.Radius
import it.progetti.calendario.ui.theme.Sizes
import it.progetti.calendario.ui.theme.Spacing
import it.progetti.calendario.ui.timeLabel
import java.time.LocalDate
import java.time.YearMonth

/** Riepilogo degli eventi di un giorno, mostrato sotto la griglia compatta. */
@Composable
fun DaySummary(
    date: LocalDate,
    events: List<EventInstance>,
    bottomSpace: Dp,
    onOpenEvent: (EventInstance) -> Unit,
    onCreate: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalExtraColors.current
    val title = date.longLabel()
    Column(modifier.fillMaxWidth()) {
        Row(
            Modifier.fillMaxWidth().semantics(mergeDescendants = true) { contentDescription = title; heading() }
                .padding(start = Spacing.XL, end = Spacing.XL, top = Spacing.L, bottom = Spacing.S),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(date.dayOfMonth.toString(), style = MaterialTheme.typography.headlineLarge)
            Spacer(Modifier.width(Spacing.M))
            Column {
                Text(
                    date.dayOfWeek.fullName().uppercase(),
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    stringResource(R.string.common_month_year, YearMonth.from(date).monthName(), date.year),
                    style = MaterialTheme.typography.labelSmall,
                    color = extra.secondaryText,
                )
            }
        }
        if (events.isEmpty()) {
            // Scorribile apposta: così il gesto "trascina giù" arriva alla griglia e la riespande
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(bottom = bottomSpace),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                EmptyDay(date, onCreate)
            }
        } else {
            LazyColumn(
                Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = bottomSpace + Spacing.S),
            ) {
                items(events, key = { "${it.eventId}-${it.begin}" }) { event ->
                    EventListRow(event, date, onClick = { onOpenEvent(event) }, leading = { StartTime(event, date) })
                }
            }
        }
    }
}

/** Colonna dell'orario nel riepilogo: l'ora d'inizio, oppure "—" se l'evento non comincia oggi. */
@Composable
private fun StartTime(event: EventInstance, day: LocalDate) {
    val startsToday = !event.allDay && event.startLocal().toLocalDate() == day
    Text(
        text = if (startsToday) TimeFormat.format(event.startLocal()) else NO_START_TIME,
        style = MaterialTheme.typography.labelLarge,
        color = LocalExtraColors.current.secondaryText,
    )
}

/** Simbolo per "comincia un altro giorno" (grafico, uguale in tutte le lingue). */
private const val NO_START_TIME = "—"

/** Stato vuoto "simpatico": faccina a puntini che fa l'occhiolino + frase del giorno. */
@Composable
fun EmptyDay(date: LocalDate, onCreate: () -> Unit) {
    val extra = LocalExtraColors.current
    // Frase stabile per ogni data (non cambia a ogni apertura), ma diversa da un giorno all'altro
    val phrases = stringArrayResource(R.array.day_free_phrases)
    val phrase = phrases[Math.floorMod(date.toEpochDay(), phrases.size.toLong()).toInt()]
    Column(
        Modifier
            .fillMaxWidth()
            .clickable(onClick = onCreate)
            .padding(vertical = Spacing.XXL, horizontal = Spacing.XXXL),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        DotSmiley(size = Sizes.SmileySmall)
        Spacer(Modifier.height(Spacing.XL))
        Text(phrase, style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center)
        Spacer(Modifier.height(Spacing.M))
        Text(
            stringResource(R.string.day_tap_to_add),
            style = MaterialTheme.typography.labelSmall,
            color = extra.secondaryText,
        )
    }
}
