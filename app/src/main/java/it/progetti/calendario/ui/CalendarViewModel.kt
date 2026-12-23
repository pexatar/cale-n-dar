package it.progetti.calendario.ui

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import it.progetti.calendario.data.CalendarInfo
import it.progetti.calendario.data.CalendarRepository
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.data.Prefs
import it.progetti.calendario.data.ViewMode
import it.progetti.calendario.data.WriteResult
import it.progetti.calendario.data.withoutDuplicates
import it.progetti.calendario.ui.theme.TimeGridSizes
import it.progetti.calendario.widget.WidgetUpdater
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.LocalDate
import java.time.LocalTime

sealed interface Screen {
    data object Calendar : Screen

    /** Dettaglio di una singola occorrenza ([begin]/[end] servono per gli eventi ricorrenti). */
    data class Detail(val eventId: Long, val begin: Long, val end: Long, val allDay: Boolean) : Screen

    /**
     * Creazione ([eventId] = null) o modifica di un evento. [begin]/[end]: la volta toccata di un evento ricorrente,
     * così il modulo si apre su quella e non sulla prima della serie (piano 3.3a). [copyOf]: l'evento da duplicare (piano
     * 3.5); con [eventId] = null, perché SALVA crei un evento nuovo senza toccare l'originale.
     */
    data class Editor(
        val eventId: Long?, val date: LocalDate, val time: LocalTime?, val begin: Long? = null, val end: Long? = null,
        val copyOf: Long? = null,
    ) : Screen

    /** Easter egg: pressione lunga sul giorno di oggi nella vista mensile. */
    data object Game : Screen

    /** Ricerca negli eventi. */
    data object Search : Screen

    /** Vista Anno (dal nome del mese in alto). */
    data object Year : Screen
}

@OptIn(ExperimentalCoroutinesApi::class)
class CalendarViewModel(app: Application) : AndroidViewModel(app) {

    val repository = CalendarRepository(app)
    val prefs = Prefs(app)

    /**
     * Ambito che non si ferma con la schermata: per le scritture che devono completarsi comunque
     * (l'eliminazione rimandata, che può partire proprio mentre l'app si chiude).
     */
    private val lastingScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    private val permissionGranted = MutableStateFlow(repository.hasPermissions())
    val hasPermission: StateFlow<Boolean> = permissionGranted

    /** Tutti i calendari visibili sul telefono. */
    val calendars: StateFlow<List<CalendarInfo>> = permissionGranted
        .flatMapLatest { if (it) repository.calendarsFlow() else flowOf(emptyList()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val hiddenCalendars: StateFlow<Set<Long>> = prefs.hiddenCalendars

    var today by mutableStateOf(LocalDate.now())
        private set

    var selectedDate by mutableStateOf(LocalDate.now())

    /** Stato della vista mensile: 0 = griglia espansa, 1 = compatta con riepilogo del giorno. */
    var monthCollapse by mutableFloatStateOf(0f)

    /** Posizione verticale (pixel) della griglia oraria in settimana/giorno; -1 = non ancora impostata. */
    var timeGridScroll by mutableIntStateOf(-1)

    /** Altezza di un'ora, in punti: una sola per Settimana e Giorno, cambia con due dita e si ricorda (piano 3.6). */
    var hourHeight by mutableFloatStateOf(
        (prefs.hourHeight ?: TimeGridSizes.Hour.value).coerceIn(TimeGridSizes.HourMin.value, TimeGridSizes.HourMax.value),
    )

    var viewMode by mutableStateOf(prefs.viewMode)
        private set

    /** true se il Giorno è stato aperto toccando un giorno della Settimana: allora "indietro" ci ritorna (piano 5.1). */
    var dayFromWeek by mutableStateOf(false)
        private set

    fun changeViewMode(mode: ViewMode) {
        viewMode = mode
        prefs.viewMode = mode
        dayFromWeek = false
    }

    /** Dalla Settimana al Giorno, su [date]. */
    fun openDay(date: LocalDate) {
        selectedDate = date
        changeViewMode(ViewMode.DAY)
        dayFromWeek = true
    }

    init {
        // Allo scoccare della mezzanotte "oggi" passa al giorno nuovo anche con l'app aperta
        viewModelScope.launch {
            while (true) {
                val nextMidnight = LocalDate.now().plusDays(1).atStartOfDay(ZoneId.systemDefault())
                delay(Duration.between(ZonedDateTime.now(), nextMidnight).toMillis().coerceAtLeast(0) + 1_000)
                refreshToday()
            }
        }
    }

    /** Da chiamare quando l'app torna in primo piano (permessi o data possono essere cambiati). */
    fun onResume() {
        permissionGranted.value = repository.hasPermissions()
        refreshToday()
    }

    private fun refreshToday() {
        val now = LocalDate.now()
        if (now != today) {
            if (selectedDate == today) selectedDate = now
            today = now
        }
    }

    /** Pressioni del pulsante "oggi": l'Agenda le ascolta per tornare a oggi. */
    var todayJumps by mutableIntStateOf(0)
        private set

    fun goToToday() {
        selectedDate = today
        todayJumps++
    }

    fun setCalendarHidden(id: Long, hidden: Boolean) {
        prefs.setCalendarHidden(id, hidden)
        WidgetUpdater.requestUpdate(getApplication())
    }

    /**
     * Eventi tra due date (incluse), già filtrati per calendari nascosti e senza l'eliminazione in attesa
     * (piano 2.4: sparisce subito, anche se nel calendario si scrive solo alla fine della barra ANNULLA).
     */
    fun instances(from: LocalDate, to: LocalDate): Flow<List<EventInstance>> =
        combine(
            permissionGranted.flatMapLatest {
                if (it) repository.instancesFlow(from, to) else flowOf(emptyList())
            },
            prefs.hiddenCalendars,
            deletions.pending,
        ) { list, hidden, pending -> list.visible(hidden, pending) }

    /** Testo della ricerca: resta quando si apre un risultato e si torna indietro. */
    var searchQuery by mutableStateOf("")

    /** Risultati della ricerca, già senza calendari nascosti, doppioni ed eliminazione in attesa. Si aggiornano da soli. */
    fun search(query: String, from: LocalDate, to: LocalDate): Flow<List<EventInstance>> =
        combine(
            permissionGranted.flatMapLatest {
                if (it) repository.searchFlow(query, from, to) else flowOf(emptyList())
            },
            prefs.hiddenCalendars,
            deletions.pending,
        ) { list, hidden, pending -> list.visible(hidden, pending) }

    private fun List<EventInstance>.visible(hidden: Set<Long>, pending: PendingDeletion?) =
        filter { it.calendarId !in hidden && pending?.hides(it) != true }.withoutDuplicates()

    // --- Eliminazione con "Annulla" (piano 2.4) ---

    /**
     * Le eliminazioni non si scrivono subito: [deleteWithUndo] nasconde l'evento e mostra la barra ANNULLA; solo
     * alla fine si scrive nel calendario. La scrittura gira in [lastingScope], così si completa anche se la
     * schermata si chiude (es. l'utente esce dall'app proprio in quel momento).
     */
    val deletions = DeletionQueue { deletion ->
        write(
            {
                val once = deletion.occurrenceBegin
                when {
                    once == null -> deleteEvent(deletion.eventId)
                    deletion.onwards -> deleteFrom(deletion.eventId, once)
                    else -> deleteOccurrence(deletion.eventId, once)
                }
            },
            scope = lastingScope,
        ) { if (it == WriteResult.FAILED) deleteFailed = true }
    }

    /** Eliminazione non riuscita alla fine dell'attesa: l'evento è ricomparso, la finestra d'errore lo dice. */
    var deleteFailed by mutableStateOf(false)

    private var countdown: Job? = null

    /** Elimina con la possibilità di annullare: [stepMs] è la durata di ogni puntino (più lunga con TalkBack). */
    fun deleteWithUndo(deletion: PendingDeletion, stepMs: Long) {
        countdown?.cancel()
        deletions.schedule(deletion)
        countdown = viewModelScope.launch {
            do delay(stepMs) while (deletions.tick())
        }
    }

    fun undoDeletion() {
        countdown?.cancel()
        deletions.undo()
    }

    /** L'app va in secondo piano: l'eliminazione in attesa si scrive subito, niente resta in sospeso. */
    fun commitPendingDeletion() {
        countdown?.cancel()
        deletions.commitNow()
    }

    // --- Navigazione tra le schermate (pila: l'ultima è quella visibile) ---

    val backStack = mutableStateListOf<Screen>(Screen.Calendar)
    val currentScreen: Screen get() = backStack.last()

    fun navigate(screen: Screen) {
        backStack += screen
    }

    fun back() {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }

    /** Chiude il modulo dopo una modifica: il dettaglio sotto passa a [detail], con i dati nuovi (piano 3.3a). */
    fun backToDetail(detail: Screen.Detail) {
        back()
        if (currentScreen is Screen.Detail) backStack[backStack.lastIndex] = detail
    }

    /** Torna al calendario mostrando il giorno indicato (es. dopo aver creato un evento). */
    fun backToCalendar(showDate: LocalDate? = null) {
        while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
        if (showDate != null) selectedDate = showDate
    }

    /** Tasto "Aggiorna" (piano 2.8): chiede ad Android di sincronizzare subito gli account dei calendari. */
    fun refresh() {
        viewModelScope.launch { repository.requestSync() }
    }

    /**
     * Esegue una scrittura nel calendario e consegna l'esito a [onResult] (piano 2.3: chi salva o elimina
     * aspetta l'esito e, se non riesce, lo dice e resta dov'è). Gira nel ViewModel, così non si interrompe
     * se la schermata si ridisegna. Se qualcosa è cambiato aggiorna anche i widget.
     */
    fun write(
        block: suspend CalendarRepository.() -> WriteResult,
        scope: CoroutineScope = viewModelScope,
        onResult: (WriteResult) -> Unit,
    ) {
        scope.launch {
            val result = repository.block()
            if (result != WriteResult.FAILED) WidgetUpdater.requestUpdate(getApplication())
            onResult(result)
        }
    }
}
