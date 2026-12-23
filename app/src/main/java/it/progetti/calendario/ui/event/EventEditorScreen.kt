package it.progetti.calendario.ui.event

import it.progetti.calendario.ui.silent
import androidx.compose.ui.semantics.hintText
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.foundation.selection.toggleable
import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicText
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.progetti.calendario.ui.components.PillKind
import it.progetti.calendario.ui.components.NothingDialog
import it.progetti.calendario.ui.components.DialogAction
import it.progetti.calendario.R
import it.progetti.calendario.ui.components.TopBarTitle
import it.progetti.calendario.ui.components.TopBarIcon
import it.progetti.calendario.ui.components.AppTopBar
import it.progetti.calendario.data.CalendarInfo
import it.progetti.calendario.data.DEFAULT_MAX_REMINDERS
import it.progetti.calendario.data.EventColor
import it.progetti.calendario.data.WriteResult
import it.progetti.calendario.data.localTimes
import it.progetti.calendario.data.PlaceGeocoder
import it.progetti.calendario.data.ReminderInfo
import it.progetti.calendario.ui.describeRecurrence
import it.progetti.calendario.ui.repeatLabel
import it.progetti.calendario.ui.longLabelInSentence
import it.progetti.calendario.data.RepeatFreq
import it.progetti.calendario.data.distinctPlaces
import it.progetti.calendario.data.otherAddresses
import it.progetti.calendario.data.suggestedPlaces
import it.progetti.calendario.ui.AppLocale
import it.progetti.calendario.ui.CalendarViewModel
import it.progetti.calendario.ui.Screen
import it.progetti.calendario.ui.TimeFormat
import it.progetti.calendario.ui.capitalized
import it.progetti.calendario.ui.dayMonthLabel
import it.progetti.calendario.ui.eventColorName
import it.progetti.calendario.ui.fullName
import it.progetti.calendario.ui.mediumLabel
import it.progetti.calendario.ui.reminderLabel
import it.progetti.calendario.ui.remindersLabels
import it.progetti.calendario.ui.shortLabel
import it.progetti.calendario.ui.theme.CalendarType
import it.progetti.calendario.ui.theme.LocalExtraColors
import it.progetti.calendario.ui.theme.Palette
import it.progetti.calendario.ui.theme.Radius
import it.progetti.calendario.ui.theme.Sizes
import it.progetti.calendario.ui.theme.Spacing
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

/** Gli indirizzi si chiedono da 3 lettere in su, dopo una breve pausa nella scrittura (meno richieste inutili). */
private const val MIN_ADDRESS_QUERY = 3
private const val ADDRESS_PAUSE_MS = 400L

/**
 * Modulo di creazione/modifica. Qui vivono lo stato e il salvataggio, che scrive direttamente nel
 * calendario di sistema; il disegno è in [EventEditorContent], la logica in [FormState].
 */
@Composable
fun EventEditorScreen(viewModel: CalendarViewModel, screen: Screen.Editor) {
    val calendars by viewModel.calendars.collectAsStateWithLifecycle()
    val writable = calendars.filter { it.writable }
    var form by rememberSaveable(screen) { mutableStateOf(newForm(screen.date, screen.time, LocalDateTime.now())) }
    // Il modulo com'era all'apertura: se alla chiusura è diverso, si chiede conferma (piano 2.2)
    var original by rememberSaveable(screen) { mutableStateOf(form) }

    // In modifica, o duplicando: carico i dati dell'evento una volta sola
    val source = screen.eventId ?: screen.copyOf
    LaunchedEffect(source) {
        if (source == null || form.loaded) return@LaunchedEffect
        val d = viewModel.repository.loadEvent(source) ?: return@LaunchedEffect viewModel.back()
        form = if (screen.eventId != null) form.filledWith(d, screen.begin, screen.end) else form.copiedFrom(d, screen.begin, screen.end)
        original = form
    }
    // In creazione: scelgo il calendario (l'ultimo usato, altrimenti il principale)
    LaunchedEffect(writable) {
        if (screen.eventId == null && writable.isNotEmpty() && writable.none { it.id == form.calendarId }) {
            val last = viewModel.prefs.lastCalendarId
            val pick = writable.firstOrNull { it.id == last } ?: writable.firstOrNull { it.isPrimary } ?: writable.first()
            form = form.copy(calendarId = pick.id)
            original = original.copy(calendarId = pick.id) // scelta dell'app, non dell'utente
        }
    }
    if (source != null && !form.loaded) {
        // Caricamento in corso: schermata vuota per un istante
        Box(Modifier.fillMaxSize())
        return
    }

    var showError by remember { mutableStateOf<Int?>(null) }
    // Scrittura in corso: un secondo tocco su SALVA non deve creare un doppione
    var saving by remember { mutableStateOf(false) }
    // Serie: a cosa applicare le modifiche; non vuoto = la finestra è aperta (piano 3.3a)
    var choosing by remember { mutableStateOf(emptySet<SeriesChoice>()) }
    val requestClose = unsavedChangesGuard(hasChanges = form.hasChangesFrom(original), onExit = viewModel::back)

    // --- Suggerimenti del luogo: luoghi già usati + indirizzi del servizio di Android ---
    val context = LocalContext.current
    val geocoder = remember { PlaceGeocoder(context) }
    var places by remember { mutableStateOf(emptyList<String>()) }
    // Prima i luoghi salvati con l'app (sicuramente dell'utente), poi quelli del calendario principale
    LaunchedEffect(Unit) { places = distinctPlaces(viewModel.prefs.savedPlaces + viewModel.repository.loadPlaces()) }
    // Con il campo attivo: vuoto → i luoghi recenti; mentre si scrive → quelli che corrispondono + indirizzi.
    // Per il luogo già salvato e non toccato, niente. Dopo la scelta il campo si chiude e il pannello sparisce.
    var placeTyping by remember { mutableStateOf(false) }
    var placeFocused by remember { mutableStateOf(false) }
    val placeQuery = form.location.trim()
    val usedPlaces = remember(places, placeQuery, placeTyping) {
        suggestedPlaces(places, placeQuery, placeTyping, MAX_RECENT_PLACES, MAX_USED_PLACES)
    }
    var foundAddresses by remember { mutableStateOf(emptyList<String>()) }
    LaunchedEffect(placeQuery, placeTyping) {
        if (!placeTyping || placeQuery.length < MIN_ADDRESS_QUERY) {
            foundAddresses = emptyList()
            return@LaunchedEffect
        }
        delay(ADDRESS_PAUSE_MS) // se l'utente scrive ancora, questa attesa si annulla e riparte
        foundAddresses = geocoder.addresses(placeQuery, MAX_ADDRESSES + MAX_USED_PLACES, AppLocale)
    }
    val showPlaces = placeFocused

    /** Scrive nel calendario; [choice]: a cosa applicare le modifiche a una serie (null = evento singolo). */
    fun store(choice: SeriesChoice?) {
        if (saving) return
        val draft = form.toDraft()
        val before = original.toDraft() // com'era all'apertura: si scrivono solo le differenze (piano 2.9)
        val id = screen.eventId
        val timesChanged = form.hasTimeChangesFrom(original)
        // Cambiando ogni quanto si ripete tutta la serie, il giorno aperto può non farne più parte: si torna alla prima volta
        val firstDay = if (choice != SeriesChoice.ALL || !form.hasPaceChangesFrom(original)) null
        else localTimes(form.series.start, form.series.start, original.allDay).first.toLocalDate()
            .plusDays(ChronoUnit.DAYS.between(original.start.toLocalDate(), form.start.toLocalDate()))
        val showDate = form.start.toLocalDate()
        // Evento da mostrare nel dettaglio dopo il salvataggio: una volta modificata da sola diventa un evento nuovo
        var shown = id
        saving = true
        viewModel.write(
            {
                when {
                    id == null -> insertEvent(draft)
                    choice == SeriesChoice.NEXT && screen.begin != null -> splitSeries(id, screen.begin, draft, before) { shown = it }
                    choice == SeriesChoice.ONE && screen.begin != null -> updateOccurrence(id, screen.begin, draft, before) { shown = it }
                    form.recurring && (timesChanged || form.hasRepeatChangesFrom(original)) -> moveSeries(id, draft, before) { shown = it }
                    else -> updateEvent(id, draft, before, form.recurring)
                }
            },
        ) { result ->
            saving = false
            // Solo se il salvataggio è riuscito si chiude il modulo; altrimenti resta aperto con i dati (piano 2.3)
            when (result) {
                WriteResult.DONE -> {
                    viewModel.prefs.lastCalendarId = draft.calendarId
                    viewModel.prefs.rememberPlace(draft.location) // un luogo vuoto non cambia nulla
                    val detail = shown
                    if (id == null || detail == null || firstDay != null) viewModel.backToCalendar(showDate = firstDay ?: showDate)
                    else {
                        val (begin, end) = draft.beginEnd()
                        viewModel.backToDetail(Screen.Detail(detail, begin, end, draft.allDay))
                    }
                }
                WriteResult.GONE -> showError = R.string.editor_error_gone
                WriteResult.FAILED -> showError = R.string.editor_error_save
            }
        }
    }

    fun save() {
        if (saving) return
        val error = when {
            form.title.isBlank() -> R.string.editor_error_title
            writable.none { it.id == form.calendarId } -> R.string.editor_error_calendar
            form.end < form.start -> R.string.editor_error_end
            else -> null
        }
        if (error != null) {
            showError = error
            return
        }
        if (screen.eventId != null && !form.hasChangesFrom(original)) return viewModel.back() // niente da salvare, niente da chiedere
        if (!form.recurring) return store(choice = null)
        val choices = form.seriesChoicesFrom(original)
        if (choices.isEmpty()) showError = form.seriesErrorFrom(original) else choosing = choices
    }

    EventEditorContent(
        form = form,
        calendars = writable,
        isNew = screen.eventId == null,
        usedPlaces = if (showPlaces) usedPlaces else emptyList(),
        recentPlaces = placeQuery.isEmpty(),
        addresses = if (showPlaces) otherAddresses(foundAddresses, placeQuery, usedPlaces, MAX_ADDRESSES) else emptyList(),
        onForm = { form = it },
        onLocationTyped = {
            form = form.copy(location = it)
            placeTyping = true
        },
        onPlacePicked = {
            form = form.copy(location = it)
            placeTyping = false
        },
        onLocationFocus = { placeFocused = it },
        onSave = ::save,
        onClose = requestClose,
    )

    if (choosing.isNotEmpty()) {
        SeriesDialog(
            choices = choosing,
            note = form.seriesNoteFrom(original),
            nextNote = form.nextNote(),
            onlyOneReason = form.onlyOneReasonFrom(original),
            onlyAllReason = form.onlyAllReasonFrom(original),
            question = form.seriesQuestionFrom(original),
            onDismiss = { choosing = emptySet() },
            onChoose = { choice -> choosing = emptySet(); store(choice) },
        )
    }
    showError?.let { message -> EditorErrorDialog(message, onDismiss = { showError = null }) }
}

/**
 * Conferma prima di chiudere il modulo con modifiche non salvate (piano 2.2, variante A scelta dall'utente
 * il 21/12/2026): vale per la ✕ e per il gesto "indietro" di Android. Senza modifiche si esce subito.
 * Restituisce l'azione da dare alla ✕.
 */
@Composable
internal fun unsavedChangesGuard(hasChanges: Boolean, onExit: () -> Unit): () -> Unit {
    var asking by rememberSaveable { mutableStateOf(false) }
    // Registrato dopo quello generale dell'app (AppRoot), quindi ha la precedenza finché ci sono modifiche
    BackHandler(enabled = hasChanges && !asking) { asking = true }
    if (asking) {
        DiscardDialog(onDismiss = { asking = false }, onDiscard = { asking = false; onExit() })
    }
    return { if (hasChanges) asking = true else onExit() }
}

/** "Esci senza salvare?": come "Eliminare l'evento?", l'azione che fa perdere qualcosa è rossa, a destra. */
@Composable
internal fun DiscardDialog(onDismiss: () -> Unit, onDiscard: () -> Unit) {
    NothingDialog(
        onDismiss = onDismiss,
        title = stringResource(R.string.editor_discard_title),
        text = stringResource(R.string.editor_discard_text),
        actions = listOf(
            DialogAction(stringResource(R.string.common_cancel), PillKind.Neutral, onClick = onDismiss),
            DialogAction(stringResource(R.string.editor_discard_exit), PillKind.Primary, onClick = onDiscard),
        ),
    )
}

/**
 * SALVA su un evento ricorrente (piano 3.3a, variante A scelta dall'utente il 22/12/2026 tra tre anteprime): stessa
 * forma di "Eliminare l'evento?", la scelta più prudente in rosso. [note] e [nextNote]: avvisi sotto "Tutte le ripetizioni"
 * e "Da questa in poi" (piano 3.3b e 3.3c, ognuno sotto il suo pulsante: scelte dell'utente del 23/12/2026). Se le modifiche possono valere in un modo solo ([choices] con una voce), lo
 * dice e chiede conferma; [onlyOneReason]: perché solo per questa volta.
 */
@Composable
internal fun SeriesDialog(
    choices: Set<SeriesChoice>,
    onDismiss: () -> Unit,
    onChoose: (SeriesChoice) -> Unit,
    @StringRes note: Int? = null,
    @StringRes nextNote: Int? = null,
    @StringRes onlyOneReason: Int = R.string.series_only_one_text,
    @StringRes onlyAllReason: Int = R.string.series_only_all_text,
    @StringRes question: Int = R.string.series_text,
) {
    val cancel = DialogAction(stringResource(R.string.common_cancel), PillKind.Neutral, onClick = onDismiss)
    val only = choices.singleOrNull()
    if (only == null) {
        NothingDialog(
            onDismiss = onDismiss,
            title = stringResource(R.string.series_title),
            text = stringResource(question),
            // La prima voce è la più prudente tra quelle possibili: in rosso
            actions = SeriesChoice.entries.filter { it in choices }.mapIndexed { i, choice ->
                val (label, warning) = when (choice) {
                    SeriesChoice.ONE -> R.string.series_one to null
                    SeriesChoice.NEXT -> R.string.series_next to nextNote
                    SeriesChoice.ALL -> R.string.series_all to note
                }
                DialogAction(stringResource(label), if (i == 0) PillKind.Primary else PillKind.Neutral, warning?.let { stringResource(it) }) { onChoose(choice) }
            } + cancel,
        )
    } else {
        val one = only == SeriesChoice.ONE
        NothingDialog(
            onDismiss = onDismiss,
            title = stringResource(if (one) R.string.series_only_one_title else R.string.series_only_all_title),
            text = if (one) stringResource(onlyOneReason)
            else listOfNotNull(onlyAllReason, note).map { stringResource(it) }.joinToString("\n\n"),
            actions = listOf(cancel, DialogAction(stringResource(R.string.editor_save), PillKind.Primary) { onChoose(only) }),
        )
    }
}

/** Finestra con l'errore che impedisce di salvare ([message]: id del testo). */
@Composable
internal fun EditorErrorDialog(message: Int, onDismiss: () -> Unit) {
    NothingDialog(
        onDismiss = onDismiss,
        text = stringResource(message),
        actions = listOf(DialogAction(stringResource(R.string.common_ok), PillKind.Primary, onClick = onDismiss)),
    )
}

/**
 * Disegno del modulo (bibbia §8, variante B "Orologio" scelta dall'utente il 17/12/2026): come il
 * dettaglio dell'evento (quadratino del colore, titolo, calendario), con gli orari grandi a puntini e
 * "SALVA" in basso, a portata di pollice. Solo disegno: stato e regole arrivano da fuori.
 */
@Composable
internal fun EventEditorContent(
    form: FormState,
    calendars: List<CalendarInfo>,
    isNew: Boolean,
    usedPlaces: List<String>,
    addresses: List<String>,
    onForm: (FormState) -> Unit,
    /** true a campo Luogo vuoto: i luoghi proposti sono i più recenti (titolo RECENTI). */
    recentPlaces: Boolean = false,
    onLocationTyped: (String) -> Unit,
    onPlacePicked: (String) -> Unit,
    onLocationFocus: (Boolean) -> Unit,
    onSave: () -> Unit,
    onClose: () -> Unit,
) {
    val extra = LocalExtraColors.current
    val focusManager = LocalFocusManager.current
    // Con la tastiera aperta il pannello dei luoghi finirebbe sotto: la pagina scorre per mostrarlo
    val placeArea = remember { BringIntoViewRequester() }
    LaunchedEffect(usedPlaces.size + addresses.size) {
        if (usedPlaces.isNotEmpty() || addresses.isNotEmpty()) placeArea.bringIntoView()
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().imePadding()) {
        AppTopBar(navigation = { TopBarIcon(Icons.Filled.Close, stringResource(R.string.common_cancel), onClose) }) {
            TopBarTitle(stringResource(if (isNew) R.string.editor_new else R.string.editor_edit).uppercase(), MaterialTheme.typography.headlineSmall)
        }

        Column(
            Modifier.fillMaxWidth().weight(1f).verticalScroll(rememberScrollState()).padding(horizontal = Spacing.XXL),
            verticalArrangement = Arrangement.spacedBy(Spacing.XL),
        ) {
            Header(form, calendars, onTitle = { onForm(form.copy(title = it.replace('\n', ' '))) }, onCalendar = { onForm(form.withCalendar(it)) }, onColor = { onForm(form.copy(color = it)) })
            val note = when {
                form.recurring -> R.string.editor_recurring_note
                form.exception -> R.string.editor_exception_note
                else -> null
            }
            if (note != null) {
                Text(stringResource(note), style = MaterialTheme.typography.bodySmall, color = extra.secondaryText)
            }
            Clock(form, onStart = { onForm(form.withStart(it)) }, onEnd = { onForm(form.withEnd(it)) })
            // Tutta la riga accende e spegne: per la voce è un elemento solo, con il suo nome
            Row(
                Modifier.heightIn(min = Sizes.TouchTarget).toggleable(form.allDay, role = Role.Switch) { onForm(form.withAllDay(it)) },
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(stringResource(R.string.editor_all_day), style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
                NothingSwitch(form.allDay, onCheckedChange = null)
            }
            HorizontalDivider(color = extra.divider)
            // Una volta già modificata da sola non può ripetersi; una serie con una regola che non si capisce resta com'è
            if (!form.exception && !(form.recurring && form.repeat == null)) RepeatRows(form, onRepeat = { onForm(form.withRepeat(it)) }, onUntil = { onForm(form.withUntil(it)) })
            // Luogo con i suggerimenti sotto
            Column(Modifier.bringIntoViewRequester(placeArea), verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
                InfoRow(Icons.Filled.LocationOn) {
                    InlineField(
                        value = form.location,
                        onChange = { onLocationTyped(it.replace('\n', ' ')) },
                        hint = stringResource(R.string.editor_location),
                        modifier = Modifier.onFocusChanged { onLocationFocus(it.isFocused) },
                    )
                }
                PlaceSuggestions(
                    used = usedPlaces,
                    addresses = addresses,
                    recent = recentPlaces,
                    onPick = {
                        onPlacePicked(it)
                        focusManager.clearFocus() // luogo scelto: si chiude la tastiera
                    },
                )
            }
            ReminderRows(
                reminders = form.reminders,
                max = calendars.firstOrNull { it.id == form.calendarId }?.maxReminders ?: DEFAULT_MAX_REMINDERS,
                onAdd = { onForm(form.addReminder(it)) },
                onChange = { reminder, minutes -> onForm(form.changeReminder(reminder, minutes)) },
                onRemove = { onForm(form.removeReminder(it)) },
            )
            InfoRow(Icons.AutoMirrored.Filled.List) {
                InlineField(
                    value = form.description,
                    onChange = { onForm(form.copy(description = it)) },
                    hint = stringResource(R.string.editor_notes),
                    multiLine = true,
                )
            }
        }

        SaveButton(onSave)
    }
}

/**
 * Come l'intestazione del dettaglio: quadratino del colore, titolo grande e, sotto, il calendario. Toccando il quadratino si
 * sceglie il colore dell'evento (piano 3.4), se l'account ha una tavolozza.
 */
@Composable
private fun Header(form: FormState, calendars: List<CalendarInfo>, onTitle: (String) -> Unit, onCalendar: (Long) -> Unit, onColor: (EventColor?) -> Unit) {
    val selected = calendars.firstOrNull { it.id == form.calendarId }
    Row(Modifier.padding(top = Spacing.S), verticalAlignment = Alignment.Top) {
        ColorSquare(form.color, selected, onColor)
        Column(Modifier.weight(1f)) {
            PlainField(
                value = form.title,
                onChange = onTitle,
                hint = stringResource(R.string.editor_title_hint),
                style = CalendarType.EventTitle,
                imeAction = ImeAction.Next,
            )
            CalendarPicker(calendars, selected, enabled = !form.exception, onCalendar)
        }
    }
}

/**
 * Quadratino del colore con la freccina, che apre la finestra dei colori (variante B scelta dall'utente il 23/12/2026 tra tre
 * anteprime: riga con menu, finestra, striscia). Largo quanto lo spazio prima del titolo, che resta nella sua colonna.
 */
@Composable
private fun ColorSquare(color: EventColor?, calendar: CalendarInfo?, onColor: (EventColor?) -> Unit) {
    val extra = LocalExtraColors.current
    val res = LocalResources.current
    var choosing by rememberSaveable { mutableStateOf(false) }
    val shown = color?.color ?: calendar?.color
    val pickable = calendar != null && calendar.eventColors.isNotEmpty()
    val label = stringResource(R.string.color_change)
    Box(
        Modifier
            .size(width = Sizes.ColorMarker + Spacing.L, height = Spacing.XXXL)
            .then(
                if (!pickable) Modifier
                else Modifier
                    .clickable(onClickLabel = label, role = Role.Button) { choosing = true }
                    .semantics { contentDescription = eventColorName(res, color, calendar) },
            ),
        contentAlignment = Alignment.CenterStart,
    ) {
        Box(Modifier.size(Sizes.ColorMarker).background(shown?.let { Color(it) } ?: extra.secondaryText, RoundedCornerShape(Radius.S)))
        if (pickable) {
            Icon(
                Icons.Filled.ArrowDropDown,
                contentDescription = null,
                tint = extra.secondaryText,
                modifier = Modifier.offset(x = Sizes.ColorMarker - Spacing.XXS).requiredSize(Sizes.IconSmall),
            )
        }
    }
    if (choosing && calendar != null) {
        ColorDialog(color, calendar, onDismiss = { choosing = false }) { choosing = false; onColor(it) }
    }
}

/**
 * Nome del calendario con la freccina: toccandolo si sceglie un altro calendario. Non per una volta già modificata di
 * una serie ([enabled] = false): resta nel calendario della serie, quindi solo il nome, senza freccina.
 */
@Composable
private fun CalendarPicker(calendars: List<CalendarInfo>, selected: CalendarInfo?, enabled: Boolean, onSelect: (Long) -> Unit) {
    var open by remember { mutableStateOf(false) }
    val extra = LocalExtraColors.current
    Box {
        Row(
            Modifier
                .heightIn(min = Sizes.TouchTarget)
                .clip(RoundedCornerShape(Radius.S))
                .clickable(enabled, onClickLabel = stringResource(R.string.editor_calendar), role = Role.Button) { open = true },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                selected?.name ?: stringResource(R.string.editor_no_writable_calendar),
                style = MaterialTheme.typography.bodyMedium,
                color = extra.secondaryText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (enabled) Icon(Icons.Filled.ArrowDropDown, contentDescription = null, tint = extra.secondaryText, modifier = Modifier.size(Sizes.IconSmall))
        }
        NothingMenu(open, onDismiss = { open = false }) {
            calendars.forEach { cal ->
                DropdownMenuItem(
                    text = {
                        Column {
                            Text(cal.name, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            // Per i calendari Google principali nome e account coincidono: non ripeto lo stesso testo
                            if (cal.accountName != cal.name) {
                                Text(cal.accountName, style = MaterialTheme.typography.bodySmall, color = extra.secondaryText, maxLines = 1)
                            }
                        }
                    },
                    leadingIcon = { Box(Modifier.size(Sizes.ColorDot).background(Color(cal.color), CircleShape)) },
                    onClick = {
                        onSelect(cal.id)
                        open = false
                    },
                )
            }
        }
    }
}

/** Quale finestra dell'orologio è aperta: data o ora, dell'inizio o della fine. */
private enum class ClockPick { START_DATE, START_TIME, END_DATE, END_TIME }

/**
 * Gli orari grandi a puntini, come un orologio di Nothing: INIZIO → FINE su tre righe allineate
 * (etichette, orari, date). Tocco sull'orario = orologio, tocco sulla data = calendarietto.
 * Per gli eventi di tutto il giorno in grande c'è la data e sotto il giorno della settimana.
 */
@Composable
private fun Clock(form: FormState, onStart: (LocalDateTime) -> Unit, onEnd: (LocalDateTime) -> Unit) {
    var pick by remember { mutableStateOf<ClockPick?>(null) }
    val extra = LocalExtraColors.current
    // Lo spazio della freccia tra le due metà: le tre righe restano in colonna
    val arrowSlot = Spacing.S + Sizes.Icon + Spacing.L
    val start = stringResource(R.string.editor_start)
    val end = stringResource(R.string.editor_end)
    Column(
        Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.XL))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(start = Spacing.L, end = Spacing.L, top = Spacing.L),
    ) {
        Row {
            ClockLabel(start, Modifier.weight(1f))
            Spacer(Modifier.width(arrowSlot))
            ClockLabel(end, Modifier.weight(1f))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            ClockBig(start, form.start, form.allDay, Modifier.weight(1f)) { pick = if (form.allDay) ClockPick.START_DATE else ClockPick.START_TIME }
            Spacer(Modifier.width(Spacing.S))
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = extra.secondaryText)
            Spacer(Modifier.width(Spacing.L))
            ClockBig(end, form.end, form.allDay, Modifier.weight(1f)) { pick = if (form.allDay) ClockPick.END_DATE else ClockPick.END_TIME }
        }
        Row {
            ClockDate(start, form.start, form.allDay, Modifier.weight(1f)) { pick = ClockPick.START_DATE }
            Spacer(Modifier.width(arrowSlot))
            ClockDate(end, form.end, form.allDay, Modifier.weight(1f)) { pick = ClockPick.END_DATE }
        }
    }
    val close = { pick = null }
    when (pick) {
        ClockPick.START_DATE -> NothingDatePickerDialog(form.start.toLocalDate(), close) { onStart(it.atTime(form.start.toLocalTime())); close() }
        ClockPick.END_DATE -> NothingDatePickerDialog(form.end.toLocalDate(), close) { onEnd(it.atTime(form.end.toLocalTime())); close() }
        ClockPick.START_TIME -> NothingTimePickerDialog(form.start.toLocalTime(), close) { onStart(form.start.toLocalDate().atTime(it)); close() }
        ClockPick.END_TIME -> NothingTimePickerDialog(form.end.toLocalTime(), close) { onEnd(form.end.toLocalDate().atTime(it)); close() }
        null -> Unit
    }
}

@Composable
private fun ClockLabel(text: String, modifier: Modifier) = // la voce lo dice insieme all'orario
    Text(text.uppercase(), style = MaterialTheme.typography.labelSmall, color = LocalExtraColors.current.secondaryText, modifier = modifier.silent())

/** Orario grande a puntini (o la data, se tutto il giorno); si rimpicciolisce da solo se non ci sta. */
@Composable
private fun ClockBig(name: String, value: LocalDateTime, allDay: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val spoken = stringResource(R.string.voice_pair, name, if (allDay) value.toLocalDate().longLabelInSentence() else TimeFormat.format(value))
    val style = MaterialTheme.typography.headlineLarge
    Box(
        modifier
            .heightIn(min = Sizes.TouchTarget)
            .clip(RoundedCornerShape(Radius.S))
            .clickable(
                onClickLabel = stringResource(if (allDay) R.string.editor_change_date else R.string.editor_change_time),
                role = Role.Button,
                onClick = onClick,
            )
            .semantics { contentDescription = spoken },
        contentAlignment = Alignment.CenterStart,
    ) {
        BasicText(
            if (allDay) value.toLocalDate().dayMonthLabel().uppercase() else TimeFormat.format(value),
            style = style.copy(color = MaterialTheme.colorScheme.onBackground),
            maxLines = 1,
            autoSize = TextAutoSize.StepBased(minFontSize = CalendarType.ClockMinSize, maxFontSize = style.fontSize),
        )
    }
}

/** La data sotto l'orario (con l'anno solo se non è quello in corso); per tutto il giorno, il giorno della settimana. */
@Composable
private fun ClockDate(name: String, value: LocalDateTime, allDay: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val date = value.toLocalDate()
    val spoken = stringResource(R.string.voice_pair, name, date.longLabelInSentence())
    val otherYear = date.year != LocalDate.now().year
    val text = when {
        allDay -> listOfNotNull(date.dayOfWeek.fullName().capitalized(), date.year.takeIf { otherYear }?.toString()).joinToString(" ")
        otherYear -> date.mediumLabel()
        else -> date.shortLabel()
    }
    Box(
        modifier
            .heightIn(min = Sizes.TouchTarget)
            .clip(RoundedCornerShape(Radius.S))
            .clickable(onClickLabel = stringResource(R.string.editor_change_date), role = Role.Button, onClick = onClick)
            .semantics {
                contentDescription = spoken
                if (allDay) hideFromAccessibility() // la data intera è già in grande, sopra
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        Text(text, style = MaterialTheme.typography.bodyMedium, color = LocalExtraColors.current.secondaryText, maxLines = 1)
    }
}

/** Riga come nel dettaglio: icona grigia a sinistra, contenuto a destra; alta almeno 48. */
@Composable
private fun InfoRow(icon: ImageVector, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Row(modifier.fillMaxWidth().heightIn(min = Sizes.TouchTarget), verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = LocalExtraColors.current.secondaryText, modifier = Modifier.padding(top = Spacing.M))
        Spacer(Modifier.width(Spacing.L))
        Box(Modifier.weight(1f)) { content() }
    }
}

/**
 * Promemoria (piano 3.1, variante A scelta dall'utente il 21/12/2026 tra tre anteprime: righe, menu a spunte, pillole):
 * una riga ciascuno, toccandola si cambia, la ✕ la toglie; in fondo "Aggiungi promemoria", finché il calendario ne
 * accetta altri ([max]). Prima sceglierne uno cancellava tutti gli altri, email comprese.
 */
@Composable
private fun ReminderRows(
    reminders: List<ReminderInfo>,
    max: Int,
    onAdd: (Int) -> Unit,
    onChange: (ReminderInfo, Int) -> Unit,
    onRemove: (ReminderInfo) -> Unit,
) {
    val extra = LocalExtraColors.current
    val res = LocalResources.current
    InfoRow(Icons.Filled.Notifications) {
        Column {
            reminders.forEach { reminder ->
                val label = remindersLabels(res, listOf(reminder)).single()
                Row(verticalAlignment = Alignment.CenterVertically) {
                    MenuLine(
                        label, MaterialTheme.colorScheme.onBackground, stringResource(R.string.editor_change_reminder),
                        reminders.choices(changing = reminder).map { reminderLabel(res, it) to { onChange(reminder, it) } }, Modifier.weight(1f),
                    )
                    val remove = stringResource(R.string.editor_remove_reminder, label)
                    IconButton(onClick = { onRemove(reminder) }) {
                        Icon(Icons.Filled.Close, contentDescription = remove, tint = extra.secondaryText, modifier = Modifier.size(Sizes.IconSmall))
                    }
                }
            }
            if (reminders.size < max) {
                MenuLine(
                    stringResource(R.string.editor_add_reminder), extra.secondaryText, null,
                    reminders.choices().map { reminderLabel(res, it) to { onAdd(it) } }, Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * Ripetizione (piano 3.2, variante A scelta dall'utente il 21/12/2026 tra tre anteprime: righe, valore a destra, finestra):
 * "Non si ripete" in grigio, oppure ogni quanto; solo se si ripete, sotto, la fine: "Per sempre" o "Fino a…" con il
 * calendarietto. Stessi gesti dei promemoria.
 */
@Composable
private fun RepeatRows(form: FormState, onRepeat: (RepeatFreq?) -> Unit, onUntil: (LocalDate?) -> Unit) {
    val res = LocalResources.current
    val fg = MaterialTheme.colorScheme.onBackground
    val repeat = form.repeat
    var pickingEnd by remember { mutableStateOf(false) }
    val never = stringResource(R.string.repeat_never)
    InfoRow(Icons.Filled.Refresh) {
        Column {
            MenuLine(
                repeat?.let { r -> r.base?.let { describeRecurrence(res, it) } ?: repeatLabel(res, r.freq) } ?: never,
                if (repeat == null) LocalExtraColors.current.secondaryText else fg,
                stringResource(R.string.repeat_change),
                // Di una serie "Non si ripete" non c'è: non si capirebbe quale volta resta (piano 3.3d)
                (if (form.recurring) emptyList() else listOf(never to { onRepeat(null) })) + RepeatFreq.entries.map { repeatLabel(res, it) to { onRepeat(it) } },
                Modifier.fillMaxWidth(),
            )
            if (repeat != null) {
                val forever = stringResource(R.string.repeat_forever)
                MenuLine(
                    repeat.until?.let { stringResource(R.string.repeat_until, it.longLabelInSentence()) }
                        ?: repeat.count?.let { pluralStringResource(R.plurals.repeat_times, it, it) } ?: forever,
                    fg, stringResource(R.string.repeat_change_end),
                    listOf(forever to { onUntil(null) }, stringResource(R.string.repeat_pick_date) to { pickingEnd = true }),
                    Modifier.fillMaxWidth(),
                )
            }
        }
    }
    if (pickingEnd) NothingDatePickerDialog(form.suggestedUntil(), onDismiss = { pickingEnd = false }) { onUntil(it); pickingEnd = false }
}

/** Una riga di testo alta 48 che apre un menu; ogni voce di [options] ha il suo testo e la sua azione. */
@Composable
private fun MenuLine(text: String, color: Color, clickLabel: String?, options: List<Pair<String, () -> Unit>>, modifier: Modifier) {
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Box(
            Modifier
                .fillMaxWidth()
                .heightIn(min = Sizes.TouchTarget)
                .clip(RoundedCornerShape(Radius.S))
                .clickable(onClickLabel = clickLabel, role = Role.Button) { open = true },
            contentAlignment = Alignment.CenterStart,
        ) {
            Text(text, style = MaterialTheme.typography.bodyLarge, color = color)
        }
        NothingMenu(open, onDismiss = { open = false }) {
            options.forEach { (label, action) ->
                DropdownMenuItem(text = { Text(label) }, onClick = {
                    open = false
                    action()
                })
            }
        }
    }
}

/** Campo di testo "nudo" (senza riquadro), con il suggerimento grigio quando è vuoto e il cursore rosso. */
@Composable
private fun PlainField(
    value: String,
    onChange: (String) -> Unit,
    hint: String,
    style: TextStyle,
    modifier: Modifier = Modifier,
    multiLine: Boolean = false,
    imeAction: ImeAction = ImeAction.Done,
    verticalPadding: Dp = 0.dp,
) {
    val extra = LocalExtraColors.current
    val focusManager = LocalFocusManager.current
    BasicTextField(
        value = value,
        onValueChange = onChange,
        modifier = modifier.fillMaxWidth().semantics { hintText = hint }, // il nome del campo resta anche quando è scritto
        textStyle = style.copy(color = MaterialTheme.colorScheme.onBackground),
        cursorBrush = SolidColor(Palette.Red),
        // Il titolo e il luogo vanno a capo da soli se lunghi, ma il tasto Invio non aggiunge righe
        keyboardOptions = KeyboardOptions(
            capitalization = KeyboardCapitalization.Sentences,
            imeAction = if (multiLine) ImeAction.Default else imeAction,
        ),
        keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
        // Il margine sta DENTRO il campo: così anche la fascia sopra e sotto il testo risponde al tocco
        decorationBox = { field ->
            Box(Modifier.padding(vertical = verticalPadding)) {
                if (value.isEmpty()) Text(hint, Modifier.silent(), style = style, color = extra.secondaryText)
                field()
            }
        },
    )
}

/** Campo di una riga con icona (luogo, note): testo normale, alto quanto la riga (48). */
@Composable
private fun InlineField(value: String, onChange: (String) -> Unit, hint: String, modifier: Modifier = Modifier, multiLine: Boolean = false) {
    PlainField(
        value = value,
        onChange = onChange,
        hint = hint,
        style = MaterialTheme.typography.bodyLarge,
        modifier = modifier,
        multiLine = multiLine,
        verticalPadding = Spacing.M,
    )
}

/** "SALVA": pillola rossa larga in basso, a portata di pollice (come la barra in basso). Sale sopra la tastiera. */
@Composable
private fun SaveButton(onSave: () -> Unit) {
    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = Spacing.XXL, vertical = Spacing.L)
            .height(Sizes.Dock)
            .clip(CircleShape)
            .background(Palette.Red)
            .clickable(role = Role.Button, onClick = onSave),
        contentAlignment = Alignment.Center,
    ) {
        Text(stringResource(R.string.editor_save).uppercase(), style = MaterialTheme.typography.headlineSmall, color = Palette.OnRed)
    }
}
