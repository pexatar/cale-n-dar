package it.progetti.calendario.ui.event

import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.heading
import android.content.ActivityNotFoundException
import android.content.Intent
import android.content.res.Resources
import android.net.Uri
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.res.vectorResource
import androidx.core.net.toUri
import it.progetti.calendario.ui.components.PillKind
import it.progetti.calendario.ui.components.NothingDialog
import it.progetti.calendario.ui.components.DialogAction
import it.progetti.calendario.R
import it.progetti.calendario.ui.components.TopBarIcon
import it.progetti.calendario.ui.components.AppTopBar
import it.progetti.calendario.data.EventDetails
import it.progetti.calendario.data.localTimes
import it.progetti.calendario.ui.DeletionQueue
import it.progetti.calendario.ui.PendingDeletion
import it.progetti.calendario.ui.CalendarViewModel
import it.progetti.calendario.ui.Screen
import it.progetti.calendario.ui.TimeFormat
import it.progetti.calendario.ui.describeRecurrence
import it.progetti.calendario.ui.longLabel
import it.progetti.calendario.ui.remindersLabels
import it.progetti.calendario.ui.theme.Palette
import it.progetti.calendario.ui.theme.CalendarType
import it.progetti.calendario.ui.theme.LocalExtraColors
import it.progetti.calendario.ui.theme.Radius
import it.progetti.calendario.ui.theme.Sizes
import it.progetti.calendario.ui.theme.Spacing
import java.time.LocalDateTime
import it.progetti.calendario.ui.weekdayInSentence
import it.progetti.calendario.ui.weekdayDayMonthInSentence
import it.progetti.calendario.ui.longLabelInSentence
import java.time.Duration

@Composable
fun EventDetailScreen(viewModel: CalendarViewModel, screen: Screen.Detail) {
    var details by remember { mutableStateOf<EventDetails?>(null) }
    var loaded by remember { mutableStateOf(false) }
    // Ricarica da solo se l'evento cambia (anche da un'altra app o dalla sincronizzazione)
    LaunchedEffect(screen.eventId) {
        viewModel.repository.changes().collect {
            details = viewModel.repository.loadEvent(screen.eventId)
            loaded = true
        }
    }
    // Evento eliminato nel frattempo: torno indietro
    LaunchedEffect(loaded, details) {
        if (loaded && details == null) viewModel.back()
    }
    var askDelete by remember { mutableStateOf(false) }

    val context = LocalContext.current

    // Piano 2.4: l'eliminazione parte con la barra ANNULLA e si scrive solo alla fine; se poi non riesce,
    // l'evento ricompare e la finestra d'errore lo dice (piano 2.3), su qualunque schermata
    fun deleteWithUndo(deletion: PendingDeletion) {
        askDelete = false
        viewModel.deleteWithUndo(deletion, DeletionQueue.stepMs(context))
        viewModel.back()
    }

    EventDetailContent(
        details = details,
        screen = screen,
        onBack = viewModel::back,
        onEdit = { d ->
            // Di una serie si modifica la volta aperta, non la prima (piano 3.3a)
            val occurrence = screen.takeIf { d.rrule != null }
            viewModel.navigate(Screen.Editor(d.id, d.start.toLocalDate(), null, occurrence?.begin, occurrence?.end))
        },
        onDuplicate = { d ->
            // Di un evento che si ripete si copia la volta aperta (piano 3.5)
            val occurrence = screen.takeIf { d.repeats }
            viewModel.navigate(Screen.Editor(null, d.start.toLocalDate(), null, occurrence?.begin, occurrence?.end, copyOf = d.id))
        },
        onDelete = { askDelete = true },
        onOpenLocation = { location ->
            // Apre la posizione nell'app di mappe installata
            val uri = ("geo:0,0?q=" + Uri.encode(location)).toUri()
            try {
                context.startActivity(Intent(Intent.ACTION_VIEW, uri))
            } catch (_: ActivityNotFoundException) {
            }
        },
    )

    val d = details
    if (askDelete && d != null) {
        DeleteDialog(
            recurring = d.rrule != null,
            onDismiss = { askDelete = false },
            onDeleteOne = { deleteWithUndo(PendingDeletion(d.id, screen.begin)) },
            onDeleteNext = {
                deleteWithUndo(PendingDeletion(d.id, screen.begin, onwards = true, others = d.series.modifiedEvents(from = screen.begin)))
            }.takeIf { d.rrule != null && d.series.allowsSplit(screen.begin) },
            onDeleteAll = { deleteWithUndo(PendingDeletion(d.id, null, others = d.series.modifiedEvents())) },
        )
    }
}

/**
 * Disegno del dettaglio (bibbia §8): barra con indietro, duplica, modifica ed elimina; quadratino del colore, titolo,
 * calendario; righe icona + testo; note. Solo disegno: i dati arrivano da fuori ([details] null = in caricamento).
 */
@Composable
internal fun EventDetailContent(
    details: EventDetails?,
    screen: Screen.Detail,
    onBack: () -> Unit,
    onEdit: (EventDetails) -> Unit,
    onDelete: () -> Unit,
    onOpenLocation: (String) -> Unit,
    onDuplicate: (EventDetails) -> Unit,
) {
    val extra = LocalExtraColors.current
    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        AppTopBar(
            navigation = { TopBarIcon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back), onBack) },
            endsWithIcons = true,
        ) {
            Spacer(Modifier.weight(1f))
            val d = details
            // Anche da un calendario di sola lettura: la copia va in uno dell'utente (piano 3.5, variante A scelta il 23/12/2026)
            if (d != null) TopBarIcon(ImageVector.vectorResource(R.drawable.ic_duplicate), stringResource(R.string.detail_duplicate)) { onDuplicate(d) }
            if (d != null && d.writable) {
                TopBarIcon(Icons.Filled.Edit, stringResource(R.string.detail_edit)) { onEdit(d) }
                TopBarIcon(Icons.Filled.Delete, stringResource(R.string.detail_delete), onDelete)
            }
        }
        val d = details ?: return@Column
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.XXL),
            verticalArrangement = Arrangement.spacedBy(Spacing.XL),
        ) {
            Row(verticalAlignment = Alignment.Top) {
                Box(
                    Modifier
                        .padding(top = Spacing.S)
                        .size(Sizes.ColorMarker)
                        .background(Color(d.color), RoundedCornerShape(Radius.S)),
                )
                Spacer(Modifier.width(Spacing.L))
                Column {
                    Text(
                        d.title.ifBlank { stringResource(R.string.common_untitled) },
                        Modifier.semantics { heading() },
                        style = CalendarType.EventTitle,
                    )
                    Text(d.calendarName, style = MaterialTheme.typography.bodyMedium, color = extra.secondaryText)
                }
            }

            InfoRow(Icons.Filled.DateRange, stringResource(R.string.voice_date)) {
                // Evento singolo: i dati letti adesso, così una modifica si vede subito; di una serie, la volta aperta
                val (start, end) = if (d.repeats) localTimes(screen.begin, screen.end, screen.allDay) else d.start to d.end
                val (dateLine, timeLine) = whenLines(LocalResources.current, start, end, if (d.repeats) screen.allDay else d.allDay)
                Text(dateLine, style = MaterialTheme.typography.bodyLarge)
                Text(timeLine, style = MaterialTheme.typography.bodyLarge, color = extra.secondaryText)
            }

            d.rrule?.let { rule ->
                InfoRow(Icons.Filled.Refresh, stringResource(R.string.voice_repeat)) {
                    Text(describeRecurrence(LocalResources.current, rule, d.allDay), style = MaterialTheme.typography.bodyLarge)
                }
            }

            if (d.location.isNotBlank()) {
                InfoRow(Icons.Filled.LocationOn, stringResource(R.string.editor_location), onClick = { onOpenLocation(d.location) }) {
                    Text(d.location, style = MaterialTheme.typography.bodyLarge)
                }
            }

            InfoRow(Icons.Filled.Notifications, stringResource(R.string.voice_reminders)) {
                // Tutti i promemoria, uno per riga (prima ne compariva solo il primo)
                remindersLabels(LocalResources.current, d.reminders).forEach { Text(it, style = MaterialTheme.typography.bodyLarge) }
            }

            if (d.description.isNotBlank()) {
                // Piano 2.5 (stile A scelto dall'utente il 21/12/2026): link sottolineati, stesso colore e peso del
                // testo; il resto non reagisce al tocco. Riga con l'icona delle note, come nel modulo.
                val notes = remember(d.description) { parseNotes(d.description) }
                val uriHandler = LocalUriHandler.current
                val text = remember(notes, uriHandler) {
                    notes.annotated(NotesLinkStyles) { link ->
                        // Nessuna app per aprirlo (raro): il tocco non fa nulla invece di chiudere l'app
                        runCatching { uriHandler.openUri((link as LinkAnnotation.Url).url) }
                    }
                }
                InfoRow(Icons.AutoMirrored.Filled.List, stringResource(R.string.editor_notes), whole = false) { Text(text, style = MaterialTheme.typography.bodyLarge) }
            }
            if (!d.writable) {
                Text(
                    stringResource(R.string.detail_read_only),
                    style = MaterialTheme.typography.bodySmall,
                    color = extra.secondaryText,
                )
            }
            Spacer(Modifier.height(Spacing.XXL))
        }
    }
}

/**
 * Una riga: icona e testo. [name]: cosa dice la voce al posto dell'icona. [whole]: la riga si legge tutta insieme; non per le note, dove
 * i link vanno raggiunti uno a uno.
 */
@Composable
private fun InfoRow(icon: ImageVector, name: String, whole: Boolean = true, onClick: (() -> Unit)? = null, content: @Composable () -> Unit) {
    Row(
        Modifier.fillMaxWidth().then(if (onClick != null) Modifier.clickable(onClickLabel = stringResource(R.string.voice_open_maps), onClick = onClick) else Modifier)
            .then(if (whole) Modifier.semantics(mergeDescendants = true) {} else Modifier),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(icon, contentDescription = name, tint = LocalExtraColors.current.secondaryText, modifier = Modifier.padding(top = Spacing.XXS))
        Spacer(Modifier.width(Spacing.L))
        Column { content() }
    }
}

/**
 * Conferma dell'eliminazione (bibbia §8, finestra unica). Evento singolo: ANNULLA · ELIMINA (rosso).
 * Ricorrente: SOLO QUESTA VOLTA (rosso, la scelta più prudente) · DA QUESTA IN POI (piano 3.3c; [onDeleteNext] null = non
 * si può) · TUTTE LE RIPETIZIONI (scritte rosse) · ANNULLA.
 */
@Composable
internal fun DeleteDialog(
    recurring: Boolean,
    onDismiss: () -> Unit,
    onDeleteOne: () -> Unit,
    onDeleteAll: () -> Unit,
    onDeleteNext: (() -> Unit)? = null,
) {
    val cancel = DialogAction(stringResource(R.string.common_cancel), PillKind.Neutral, onClick = onDismiss)
    NothingDialog(
        onDismiss = onDismiss,
        title = stringResource(R.string.detail_delete_title),
        text = stringResource(if (recurring) R.string.detail_delete_recurring else R.string.detail_delete_single),
        actions = if (recurring) {
            listOfNotNull(
                DialogAction(stringResource(R.string.series_one), PillKind.Primary, onClick = onDeleteOne),
                onDeleteNext?.let { DialogAction(stringResource(R.string.series_next), PillKind.NeutralDestructive, onClick = it) },
                DialogAction(stringResource(R.string.series_all), PillKind.NeutralDestructive, onClick = onDeleteAll),
                cancel,
            )
        } else {
            listOf(cancel, DialogAction(stringResource(R.string.detail_delete), PillKind.Primary, onClick = onDeleteAll))
        },
    )
}

/**
 * Le due righe "quando" del dettaglio (piano 2.6): la data e, sotto in grigio, gli orari (o "Tutto il giorno").
 * - Stesso giorno (anche se finisce alla mezzanotte): "Venerdì 18 dicembre 2026" / "21:00 – 00:00".
 * - Con orario, meno di 24 ore e oltre la mezzanotte: forma breve, "Venerdì 18 dicembre 2026" / "23:35 – 00:35 (sabato)".
 * - Più giorni: "Da venerdì 18 dicembre\na sabato 19 dicembre 2026" (anno una volta sola se è lo stesso; giorni minuscoli
 *   a metà frase in italiano, maiuscoli in inglese come vuole la lingua).
 */
internal fun whenLines(res: Resources, start: LocalDateTime, end: LocalDateTime, allDay: Boolean): Pair<String, String> {
    val startDay = start.toLocalDate()
    val endDay = end.toLocalDate()
    val times = res.getString(R.string.time_range, TimeFormat.format(start), TimeFormat.format(end))
    val timeLine = if (allDay) res.getString(R.string.time_all_day) else times
    val endsAtMidnight = !allDay && endDay == startDay.plusDays(1) && end.toLocalTime().toSecondOfDay() == 0
    return when {
        startDay == endDay || endsAtMidnight -> startDay.longLabel() to timeLine
        !allDay && endDay == startDay.plusDays(1) && Duration.between(start, end) < Duration.ofDays(1) ->
            startDay.longLabel() to res.getString(R.string.time_range_next_day, TimeFormat.format(start), TimeFormat.format(end), endDay.weekdayInSentence())
        else -> {
            val from = if (startDay.year == endDay.year) startDay.weekdayDayMonthInSentence() else startDay.longLabelInSentence()
            res.getString(R.string.detail_date_range, from, endDay.longLabelInSentence()) to timeLine
        }
    }
}

/** Link nelle note (bibbia §8): solo sottolineati, nessun colore (il rosso è di "oggi" e dell'azione principale). */
private val NotesLinkStyles = TextLinkStyles(SpanStyle(textDecoration = TextDecoration.Underline))
