package it.progetti.calendario.ui.agenda

import androidx.compose.ui.platform.LocalResources
import android.content.res.Resources
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import it.progetti.calendario.R
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.data.ViewMode
import it.progetti.calendario.ui.CalendarViewModel
import it.progetti.calendario.ui.dateInSentence
import it.progetti.calendario.ui.elidesArticle
import it.progetti.calendario.ui.month.EmptyDay
import it.progetti.calendario.ui.theme.LocalExtraColors
import it.progetti.calendario.ui.theme.Spacing
import java.time.LocalDate

// Periodo caricato: si parte stretti e ci si allarga scorrendo, fino a un limite
private const val INITIAL_PAST_DAYS = 30L
private const val INITIAL_FUTURE_DAYS = 365L
private const val STEP_PAST_DAYS = 90L
private const val STEP_FUTURE_DAYS = 180L
private const val MAX_PAST_DAYS = 730L
private const val MAX_FUTURE_DAYS = 1825L
/** A quanti elementi dalla fine si carica il periodo successivo. */
private const val LOAD_MORE_THRESHOLD = 6

/**
 * Vista Agenda: elenco continuo dei giorni con impegni (bibbia §8). Parte da oggi; il nome del mese
 * in alto segue lo scorrimento; il pulsante "oggi" riporta a oggi.
 */
@Composable
fun AgendaView(
    viewModel: CalendarViewModel,
    bottomSpace: Dp,
    onOpenEvent: (EventInstance) -> Unit,
    onCreate: (LocalDate) -> Unit,
    /**
     * false mentre l'Agenda passa solo di sfuggita (scorrendo tra le viste dalla barra in basso): in quel caso
     * non cambia il giorno scelto, altrimenti tornando al Mese ci si ritroverebbe su un altro mese.
     */
    isCurrent: Boolean = true,
) {
    val today = viewModel.today
    val current by rememberUpdatedState(isCurrent)
    var from by remember { mutableStateOf(today.minusDays(INITIAL_PAST_DAYS)) }
    var to by remember { mutableStateOf(today.plusDays(INITIAL_FUTURE_DAYS)) }
    val farthestPast = today.minusDays(MAX_PAST_DAYS)
    val farthestFuture = today.plusDays(MAX_FUTURE_DAYS)

    // Eventi del periodo: si tiene l'ultimo elenco finché arriva il nuovo (niente "lampi" vuoti)
    var events by remember { mutableStateOf<List<EventInstance>?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(from, to) {
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.instances(from, to).collect { events = it }
        }
    }
    val loaded = events ?: return
    val items = remember(loaded, from, to, today) { buildAgendaItems(loaded, from, to, today) }
    val currentItems by rememberUpdatedState(items)
    val state = rememberLazyListState()
    var positioned by remember { mutableStateOf(false) }

    // Prima apertura: parto da oggi
    LaunchedEffect(Unit) {
        state.scrollToItem(currentItems.indexOfDay(today))
        positioned = true
    }
    // Pulsante "oggi" in alto (solo le pressioni successive all'apertura)
    val jumpsAtOpen = remember { viewModel.todayJumps }
    LaunchedEffect(viewModel.todayJumps) {
        if (viewModel.todayJumps != jumpsAtOpen) state.animateScrollToItem(currentItems.indexOfDay(viewModel.today))
    }
    // Il nome del mese in alto (e il giorno su cui crea il "+") seguono lo scorrimento, solo se l'Agenda è la
    // vista attiva (anche nel momento in cui lo diventa: per questo "current" sta dentro l'osservazione)
    LaunchedEffect(state) {
        snapshotFlow { Triple(state.firstVisibleItemIndex, current, positioned) }.collect { (index, isActive, ready) ->
            if (!ready || !isActive) return@collect
            val day = currentItems.drop(index).firstNotNullOfOrNull { (it as? DayGroup)?.day } ?: return@collect
            if (viewModel.selectedDate != day) viewModel.selectedDate = day
        }
    }
    // Vicino alla fine o all'inizio della lista allargo il periodo (le chiavi tengono ferma la posizione)
    LaunchedEffect(state) {
        snapshotFlow { (state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0) to state.firstVisibleItemIndex }
            .collect { (last, first) ->
                if (!positioned) return@collect
                if (last >= currentItems.size - LOAD_MORE_THRESHOLD && to < farthestFuture) {
                    to = minOf(to.plusDays(STEP_FUTURE_DAYS), farthestFuture)
                }
                if (first == 0 && state.firstVisibleItemScrollOffset == 0 && from > farthestPast) {
                    from = maxOf(from.minusDays(STEP_PAST_DAYS), farthestPast)
                }
            }
    }

    val nothingAtAll = items.none { it is DayGroup && it.events.isNotEmpty() }
    AgendaList(
        items = items,
        state = state,
        today = today,
        bottomSpace = bottomSpace,
        onOpenEvent = onOpenEvent,
        onOpenDay = { day ->
            viewModel.selectedDate = day
            viewModel.monthCollapse = 1f
            viewModel.changeViewMode(ViewMode.MONTH)
        },
        footer = when {
            // Niente in tutto il periodo: la faccina del giorno vuoto, che invita a creare
            nothingAtAll -> ({ EmptyDay(today, onCreate = { onCreate(today) }) })
            to == farthestFuture -> ({ AgendaEnd(to) })
            else -> null
        },
    )
}

/** In fondo, quando non si carica oltre: fin dove arriva l'Agenda. */
@Composable
private fun AgendaEnd(last: LocalDate) {
    Box(Modifier.fillMaxWidth().padding(Spacing.XXL), contentAlignment = Alignment.Center) {
        Text(
            agendaEndText(LocalResources.current, last),
            style = MaterialTheme.typography.labelSmall,
            color = LocalExtraColors.current.secondaryText,
        )
    }
}

/**
 * "Niente in programma oltre il 17 dicembre 2027" con l'articolo giusto (piano 2.6): "oltre l'8", "oltre l'11",
 * "oltre il 1º". Le parole stanno nei testi di ogni lingua (in inglese la frase è sempre la stessa).
 */
internal fun agendaEndText(res: Resources, last: LocalDate): String =
    res.getString(if (last.elidesArticle) R.string.agenda_end_elided else R.string.agenda_end, last.dateInSentence(res))
