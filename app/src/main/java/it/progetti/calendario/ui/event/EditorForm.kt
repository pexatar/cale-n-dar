package it.progetti.calendario.ui.event

import android.provider.CalendarContract.Reminders
import it.progetti.calendario.R
import it.progetti.calendario.data.EventColor
import it.progetti.calendario.data.EventDetails
import it.progetti.calendario.data.EventDraft
import it.progetti.calendario.data.ReminderInfo
import it.progetti.calendario.data.Repeat
import it.progetti.calendario.data.RepeatFreq
import it.progetti.calendario.data.SeriesInfo
import it.progetti.calendario.data.localTimes
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.ChronoUnit

/*
 * LOGICA del modulo evento, separata dal disegno: le regole (durata che si conserva, promemoria
 * automatico...) sono funzioni "pure" e si collaudano con i test (EditorFormTest).
 */

/** Promemoria proposti nel menu (minuti prima). Per non averne nessuno si tolgono con la ✕. */
internal val REMINDER_CHOICES: List<Int> = listOf(0, 5, 10, 15, 30, 60, 120, 1440, 2880)

/** Promemoria iniziale degli eventi con orario. */
internal const val DEFAULT_TIMED_REMINDER = 10

/** Promemoria aggiunto nel modulo: sempre una notifica. */
internal fun notification(minutes: Int) = ReminderInfo(minutes, Reminders.METHOD_ALERT)

/** Due promemoria sono "lo stesso" se arrivano alla stessa ora nello stesso modo (notifica o email). */
private fun ReminderInfo.sameAs(other: ReminderInfo) =
    minutes == other.minutes && (method == Reminders.METHOD_EMAIL) == (other.method == Reminders.METHOD_EMAIL)

/**
 * Voci del menu: quelle che non creerebbero un doppione. [changing]: il promemoria che si sta cambiando
 * (resta notifica o email com'era); null = se ne aggiunge uno nuovo.
 */
internal fun List<ReminderInfo>.choices(changing: ReminderInfo? = null): List<Int> =
    REMINDER_CHOICES.filter { minutes ->
        val candidate = changing?.copy(minutes = minutes) ?: notification(minutes)
        none { it.sameAs(candidate) }
    }

/** Stato del modulo, salvabile (sopravvive alla rotazione dello schermo). */
internal data class FormState(
    val loaded: Boolean,
    val recurring: Boolean,
    val calendarId: Long,
    val title: String,
    val description: String,
    val location: String,
    val allDay: Boolean,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val reminders: List<ReminderInfo>,
    /** true se i promemoria sono stati caricati o toccati: allora "Tutto il giorno" non li cambia più da solo. */
    val reminderTouched: Boolean,
    /** Ripetizione (piano 3.2); null = non si ripete. Di una serie che esiste già ([recurring]) è la sua (piano 3.3d). */
    val repeat: Repeat? = null,
    /** true se è una volta di una serie già modificata da sola: si salva solo lei, senza domande (piano 3.3a). */
    val exception: Boolean = false,
    /** Di una serie: cosa si può fare spostandola tutta (piano 3.3b). */
    val series: SeriesInfo = SeriesInfo(),
    /** Quando comincia la volta aperta di una serie, prima delle modifiche. */
    val occurrence: Long? = null,
    /** Colore proprio dell'evento (piano 3.4); null = quello del calendario. */
    val color: EventColor? = null,
) : java.io.Serializable {

    /**
     * Nuovo inizio: la fine si sposta della stessa quantità (la durata resta uguale). La fine di una serie che esiste già non si
     * tocca qui: la sposta il calendario insieme alla serie.
     */
    fun withStart(newStart: LocalDateTime): FormState =
        copy(start = newStart, end = newStart.plus(Duration.between(start, end)), repeat = if (recurring) repeat else repeat?.endingFrom(newStart.toLocalDate()))

    /** Altro calendario: il colore proprio si perde, perché vale solo nella tavolozza del suo account (piano 3.4). */
    fun withCalendar(id: Long): FormState = if (id == calendarId) this else copy(calendarId = id, color = null)

    /** Sceglie ogni quanto si ripete (null = non si ripete); la fine già scelta resta. */
    fun withRepeat(freq: RepeatFreq?): FormState = copy(repeat = freq?.let { Repeat(it, repeat?.until, repeat?.count) })

    /** Ultimo giorno della serie, compreso (null = per sempre); mai prima dell'inizio. */
    fun withUntil(until: LocalDate?): FormState = copy(repeat = repeat?.copy(until = until, count = null)?.endingFrom(start.toLocalDate()))

    /**
     * Giorno su cui si apre il calendarietto della fine: quella già scelta, altrimenti l'inizio. Prima si proponeva una
     * data più avanti (un mese, tre mesi, un anno…): il mese cambiava senza accorgersene e "28" era di gennaio invece che
     * di dicembre (collaudo dell'utente, 22/12/2026).
     */
    fun suggestedUntil(): LocalDate = repeat?.until ?: start.toLocalDate()

    private fun Repeat.endingFrom(first: LocalDate) = if (until != null && until < first) copy(until = first) else this

    /** Nuova fine: se cadesse prima dell'inizio, diventa un'ora dopo l'inizio. */
    fun withEnd(newEnd: LocalDateTime): FormState =
        copy(end = if (newEnd < start) start.plusHours(1) else newEnd)

    /**
     * "Tutto il giorno" acceso o spento. Se l'utente non ha mai toccato il promemoria, si adegua:
     * "10 minuti prima" non ha senso per un evento di giornata intera.
     */
    fun withAllDay(allDay: Boolean): FormState = copy(
        allDay = allDay,
        reminders = if (reminderTouched) reminders else if (allDay) emptyList() else listOf(notification(DEFAULT_TIMED_REMINDER)),
    )

    /** Aggiunge una notifica [minutes] prima; se c'è già non cambia nulla (piano 3.1). */
    fun addReminder(minutes: Int): FormState =
        if (reminders.any { it.sameAs(notification(minutes)) }) this else withReminders(reminders + notification(minutes))

    /** Cambia l'anticipo di [reminder]; resta notifica o email com'era. */
    fun changeReminder(reminder: ReminderInfo, minutes: Int): FormState {
        val changed = reminder.copy(minutes = minutes)
        val others = reminders - reminder
        return withReminders(if (others.any { it.sameAs(changed) }) others else others + changed)
    }

    /** Toglie [reminder]; gli altri, anche quelli via email, restano. */
    fun removeReminder(reminder: ReminderInfo): FormState = withReminders(reminders - reminder)

    /** Sempre in ordine, dal più vicino all'evento al più lontano, come quando si caricano dal calendario. */
    private fun withReminders(list: List<ReminderInfo>) = copy(reminders = list.sortedBy { it.minutes }, reminderTouched = true)

    /**
     * true se il modulo è diverso da [original] (com'era all'apertura) in qualcosa che si salverebbe
     * (piano 2.2: solo allora, chiudendo, si chiede conferma). Contano i contenuti, non come ci si è arrivati:
     * un titolo scritto e poi cancellato, o "Tutto il giorno" acceso e rispento, non sono modifiche.
     */
    fun hasChangesFrom(original: FormState): Boolean =
        calendarId != original.calendarId || title != original.title || description != original.description ||
            location != original.location || allDay != original.allDay || start != original.start ||
            end != original.end || reminders != original.reminders || repeat != original.repeat || color != original.color

    /** I dati da scrivere nel calendario. */
    fun toDraft() = EventDraft(calendarId, title, description, location, allDay, start, end, reminders, repeat, color)

    /** true se è cambiato quando: data, orari o "Tutto il giorno". */
    fun hasTimeChangesFrom(original: FormState): Boolean = allDay != original.allDay || start != original.start || end != original.end

    /** true se è cambiato il giorno d'inizio, non solo l'orario. */
    private fun dayChangedFrom(original: FormState) = start.toLocalDate() != original.start.toLocalDate()

    /** true se tutta la serie, o da una volta in poi, si può cambiare così. */
    private fun canChangeSeriesFrom(original: FormState): Boolean =
        !hasTimeChangesFrom(original) && !hasRepeatChangesFrom(original) ||
            series.allowsMove(dayChangedFrom(original) && toDraft().keepsRule(original.toDraft()))

    fun hasRepeatChangesFrom(original: FormState): Boolean = repeat != original.repeat

    /** true se cambia ogni quanto si ripete (non solo la fine): con "Tutte" le volte cadono in altri giorni. */
    fun hasPaceChangesFrom(original: FormState): Boolean = toDraft().paceDiffers(original.toDraft())

    /**
     * Modificando una serie, a cosa si possono applicare le modifiche (piano 3.3): il calendario solo a tutte (Android lo
     * rifiuta per una volta sola); la ripetizione mai a una volta sola (piano 3.3d); date e orari anche a tutte, se la serie si
     * può spostare ([SeriesInfo.allowsMove]).
     */
    fun seriesChoicesFrom(original: FormState): Set<SeriesChoice> = buildSet {
        if (calendarId == original.calendarId && !hasRepeatChangesFrom(original)) add(SeriesChoice.ONE)
        if (canChangeSeriesFrom(original)) {
            if (occurrence != null && series.allowsSplit(occurrence)) add(SeriesChoice.NEXT)
            add(SeriesChoice.ALL)
        }
    }

    /** Avviso sotto "Da questa in poi" (piano 3.3c): le volte modificate da sole diventano eventi separati, qualunque sia la modifica. */
    fun nextNote(): Int? = R.string.series_note_split.takeIf { occurrence != null && series.splitDetaches(occurrence) }

    /** Avviso sotto "Tutte le ripetizioni", solo se la serie ha volte già modificate da sole; null = niente da dire. */
    fun seriesNoteFrom(original: FormState): Int? = when {
        !series.modified -> null
        hasTimeChangesFrom(original) || hasPaceChangesFrom(original) || cutsOnces() -> R.string.series_note_split
        title != original.title || location != original.location || description != original.description -> R.string.series_note_texts
        else -> null
    }

    /** true se accorciando la serie qualche volta toccata resta fuori. */
    private fun cutsOnces(): Boolean {
        val end = repeat?.until ?: return false
        return series.onces.any { localTimes(it.original, it.original, allDay).first.toLocalDate() > end }
    }

    /** Domanda della finestra. */
    fun seriesQuestionFrom(original: FormState): Int = if (hasRepeatChangesFrom(original)) R.string.series_text_repeat else R.string.series_text

    /** Perché le modifiche possono valere solo per tutta la serie. */
    fun onlyAllReasonFrom(original: FormState): Int =
        if (hasRepeatChangesFrom(original)) R.string.series_only_all_repeat else R.string.series_only_all_text

    /** Errore quando le modifiche, messe insieme, non possono valere né per una volta né per la serie. */
    fun seriesErrorFrom(original: FormState): Int = when {
        !hasRepeatChangesFrom(original) -> R.string.editor_error_series_mix
        series.guests && series.touched -> R.string.editor_error_series_guests
        else -> R.string.editor_error_series_days
    }

    /** Perché date e orari possono valere solo per questa volta. */
    fun onlyOneReasonFrom(original: FormState): Int = when {
        series.guests && series.touched -> R.string.series_only_one_guests
        !series.plain && dayChangedFrom(original) -> R.string.series_only_one_days
        else -> R.string.series_only_one_text
    }
}

/** A cosa si applicano le modifiche a un evento ricorrente: alla volta aperta, da quella in poi o a tutte le ripetizioni. */
internal enum class SeriesChoice { ONE, NEXT, ALL }

/**
 * Modulo vuoto per un nuovo evento il giorno [date]: all'ora [time] se indicata (tocco sulla griglia
 * oraria), altrimenti oggi alla prossima ora piena e gli altri giorni alle 9; durata un'ora.
 * La prossima ora piena si calcola su data e ora insieme: dopo le 23 è la mezzanotte di DOMANI
 * (piano 2.1; calcolata sul solo orologio, 23 + 1 tornava a 00 dello stesso giorno, nel passato).
 */
internal fun newForm(date: LocalDate, time: LocalTime?, now: LocalDateTime): FormState {
    val start = when {
        time != null -> date.atTime(time)
        date == now.toLocalDate() -> now.truncatedTo(ChronoUnit.HOURS).plusHours(1)
        else -> date.atTime(DEFAULT_START)
    }
    return FormState(
        loaded = false,
        recurring = false,
        calendarId = -1,
        title = "",
        description = "",
        location = "",
        allDay = false,
        start = start,
        end = start.plusHours(1),
        reminders = listOf(notification(DEFAULT_TIMED_REMINDER)),
        reminderTouched = false,
    )
}

/** Il modulo con i dati dell'evento [d]. [begin]/[end]: la volta toccata, se si ripete; di una serie si apre quella, non la prima (piano 3.3a). */
internal fun FormState.filledWith(d: EventDetails, begin: Long?, end: Long?): FormState {
    val (from, to) = if (begin != null && end != null) localTimes(begin, end, d.allDay) else d.start to d.end
    return copy(
        loaded = true,
        recurring = d.rrule != null,
        calendarId = d.calendarId,
        title = d.title,
        description = d.description,
        location = d.location,
        allDay = d.allDay,
        start = from,
        end = to,
        reminders = d.reminders,
        reminderTouched = true,
        exception = d.exception,
        series = d.series,
        occurrence = begin,
        repeat = d.repeat,
        color = d.ownColor,
    )
}

/**
 * Il modulo di un evento NUOVO con i dati di [d] (piano 3.5, regole approvate dall'utente il 23/12/2026): di una serie si copia
 * solo la volta aperta, come evento singolo. Da un calendario di sola lettura si passa a quello degli eventi nuovi, e il
 * colore proprio si perde: vale solo nella tavolozza del suo account.
 */
internal fun FormState.copiedFrom(d: EventDetails, begin: Long?, end: Long?): FormState = filledWith(d, begin, end).copy(
    recurring = false,
    exception = false,
    series = SeriesInfo(),
    occurrence = null,
    repeat = null,
    calendarId = if (d.writable) d.calendarId else calendarId,
    color = d.ownColor.takeIf { d.writable },
)

private val DEFAULT_START: LocalTime = LocalTime.of(9, 0)
