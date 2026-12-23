package it.progetti.calendario.ui.search

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import it.progetti.calendario.ui.UndoDeletionBar
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.hintText
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import it.progetti.calendario.ui.silent
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import it.progetti.calendario.R
import it.progetti.calendario.ui.components.TopBarIcon
import it.progetti.calendario.ui.components.AppTopBar
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.data.ViewMode
import it.progetti.calendario.ui.CalendarViewModel
import it.progetti.calendario.ui.agenda.AgendaItem
import it.progetti.calendario.ui.agenda.AgendaList
import it.progetti.calendario.ui.agenda.buildAgendaItems
import it.progetti.calendario.ui.agenda.indexOfDay
import it.progetti.calendario.ui.components.DotSmiley
import it.progetti.calendario.ui.theme.LocalExtraColors
import it.progetti.calendario.ui.theme.Palette
import it.progetti.calendario.ui.theme.Sizes
import it.progetti.calendario.ui.theme.Spacing
import kotlinx.coroutines.delay
import java.time.LocalDate

/** Periodo della ricerca: da un anno fa a due anni avanti. */
private const val SEARCH_PAST_DAYS = 365L
private const val SEARCH_FUTURE_DAYS = 730L
/** Si cerca da due lettere in su, dopo una breve pausa nella scrittura. */
const val MIN_QUERY_LENGTH = 2
private const val TYPING_PAUSE_MS = 250L

/** Ricerca negli eventi: recupera i risultati e li passa a [SearchContent]. */
@Composable
fun SearchScreen(viewModel: CalendarViewModel, onOpenEvent: (EventInstance) -> Unit) {
    val today = viewModel.today
    val from = remember(today) { today.minusDays(SEARCH_PAST_DAYS) }
    val to = remember(today) { today.plusDays(SEARCH_FUTURE_DAYS) }

    // Cerco solo quando l'utente fa una pausa nella scrittura
    var searched by remember { mutableStateOf(viewModel.searchQuery.trim()) }
    LaunchedEffect(viewModel.searchQuery) {
        delay(TYPING_PAUSE_MS)
        searched = viewModel.searchQuery.trim()
    }
    // Risultati: restano quelli di prima finché arrivano i nuovi (niente "lampi" vuoti)
    var results by remember { mutableStateOf<List<EventInstance>?>(null) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(searched) {
        if (searched.length < MIN_QUERY_LENGTH) {
            results = null
            return@LaunchedEffect
        }
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            viewModel.search(searched, from, to).collect { results = it }
        }
    }
    val items = remember(results, today) { results?.let { buildAgendaItems(it, from, to, today, keepToday = false) } }

    Box(Modifier.fillMaxSize()) {
    SearchContent(
        query = viewModel.searchQuery,
        onQueryChange = { viewModel.searchQuery = it },
        searched = searched,
        items = items,
        today = today,
        onBack = viewModel::back,
        onOpenEvent = onOpenEvent,
        onOpenDay = { day ->
            viewModel.backToCalendar(showDate = day)
            viewModel.monthCollapse = 1f
            viewModel.changeViewMode(ViewMode.MONTH)
        },
    )
    // Piano 2.4: il dettaglio si apre anche da qui, quindi anche qui c'è "Evento eliminato · ANNULLA"
    UndoDeletionBar(
        viewModel,
        Modifier
            .align(Alignment.BottomCenter)
            .navigationBarsPadding()
            .padding(start = Spacing.XL, end = Spacing.XL, bottom = Spacing.L),
    )
    }
}

/**
 * Schermata di ricerca (bibbia §8): campo a pillola con la lente, poi i risultati raggruppati per
 * giorno come nell'Agenda, a partire dal primo da oggi in poi. Solo disegno: i dati arrivano da fuori.
 */
@Composable
fun SearchContent(
    query: String,
    onQueryChange: (String) -> Unit,
    searched: String,
    items: List<AgendaItem>?,
    today: LocalDate,
    onBack: () -> Unit,
    onOpenEvent: (EventInstance) -> Unit,
    onOpenDay: (LocalDate) -> Unit,
    autoFocus: Boolean = true,
) {
    val focus = remember { FocusRequester() }
    Column(Modifier.fillMaxSize().statusBarsPadding().imePadding()) {
        AppTopBar(navigation = { TopBarIcon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back), onBack) }) {
            SearchField(query, onQueryChange, Modifier.weight(1f).focusRequester(focus))
        }
        when {
            searched.length < MIN_QUERY_LENGTH -> Message(stringResource(R.string.search_help))
            items == null -> Unit // prima risposta in arrivo
            items.isEmpty() -> NoResults(searched)
            else -> {
                val state = rememberLazyListState()
                // A ogni nuova ricerca parto dal primo risultato da oggi in poi; i passati restano sopra
                LaunchedEffect(searched) { state.scrollToItem(items.indexOfDay(today)) }
                AgendaList(
                    items = items,
                    state = state,
                    today = today,
                    bottomSpace = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding(),
                    onOpenEvent = onOpenEvent,
                    onOpenDay = onOpenDay,
                )
            }
        }
    }
    if (autoFocus) LaunchedEffect(Unit) { focus.requestFocus() }
}

/** Campo di ricerca a pillola, come la barra in basso: lente, testo, cursore rosso, X per cancellare. */
@Composable
private fun SearchField(value: String, onValueChange: (String) -> Unit, modifier: Modifier) {
    val extra = LocalExtraColors.current
    val focusManager = LocalFocusManager.current
    val hint = stringResource(R.string.search_hint)
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = modifier.height(Sizes.TouchTarget).semantics { hintText = hint }, // il nome del campo, per la voce
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyLarge.copy(color = MaterialTheme.colorScheme.onBackground),
        cursorBrush = SolidColor(Palette.Red),
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() }),
        decorationBox = { field ->
            Row(
                Modifier
                    .fillMaxSize()
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                    .border(Spacing.Hairline, extra.outline, CircleShape)
                    .padding(start = Spacing.M, end = Spacing.XS),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(Icons.Filled.Search, contentDescription = null, tint = extra.secondaryText, modifier = Modifier.size(Sizes.IconSmall))
                Spacer(Modifier.width(Spacing.S))
                Box(Modifier.weight(1f)) {
                    if (value.isEmpty()) {
                        Text(hint, Modifier.silent(), style = MaterialTheme.typography.bodyLarge, color = extra.secondaryText)
                    }
                    field()
                }
                if (value.isNotEmpty()) {
                    IconButton(onClick = { onValueChange("") }) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(R.string.search_clear), tint = extra.secondaryText)
                    }
                }
            }
        },
    )
}

@Composable
private fun Message(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = LocalExtraColors.current.secondaryText,
        modifier = Modifier.padding(horizontal = Spacing.XL, vertical = Spacing.L),
    )
}

/** Nessun risultato: la faccina a puntini, come per i giorni liberi. */
@Composable
private fun NoResults(query: String) {
    Column(
        Modifier.fillMaxWidth().padding(Spacing.XXXL),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(Spacing.XL),
    ) {
        DotSmiley(size = Sizes.SmileySmall)
        Text(
            stringResource(R.string.search_none, query),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
        )
    }
}
