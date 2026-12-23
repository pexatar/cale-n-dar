package it.progetti.calendario.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Un calendario presente sul telefono (es. un calendario Google sincronizzato). */
data class CalendarInfo(
    val id: Long,
    val name: String,
    val accountName: String,
    val color: Int,
    /** true se l'utente può creare/modificare eventi in questo calendario. */
    val writable: Boolean,
    val isPrimary: Boolean,
    /** Quanti promemoria accetta per ogni evento (lo dice il calendario; Google: 5). */
    val maxReminders: Int = DEFAULT_MAX_REMINDERS,
    val accountType: String = "",
    /** I colori che un evento può avere al posto di quello del calendario (piano 3.4); vuoto = non si può scegliere. */
    val eventColors: List<EventColor> = emptyList(),
) {
    /** I colori di Google hanno un nome per ogni codice. */
    val isGoogle: Boolean get() = accountType == "com.google"
}

/**
 * Colore proprio di un evento. [key]: il codice nella tavolozza dell'account (Google non accetta altri colori); null se un
 * altro programma ha scritto un colore qualsiasi.
 */
data class EventColor(val key: String?, val color: Int) : java.io.Serializable

/**
 * Una singola "occorrenza" da mostrare a schermo.
 * Un evento ricorrente produce più occorrenze con lo stesso [eventId].
 */
data class EventInstance(
    val eventId: Long,
    /** Inizio occorrenza in millisecondi. Per gli eventi "tutto il giorno" è la mezzanotte UTC. */
    val begin: Long,
    val end: Long,
    val title: String,
    val location: String?,
    val allDay: Boolean,
    val calendarId: Long,
    val color: Int,
    val calendarName: String,
    val recurring: Boolean,
    /** true se il calendario di questa occorrenza è modificabile dall'utente. */
    val writable: Boolean = false,
) {
    /** Primo giorno (incluso) in cui l'occorrenza è visibile. */
    fun firstDay(zone: ZoneId = ZoneId.systemDefault()): LocalDate =
        if (allDay) Instant.ofEpochMilli(begin).atOffset(ZoneOffset.UTC).toLocalDate()
        else Instant.ofEpochMilli(begin).atZone(zone).toLocalDate()

    /** Ultimo giorno (incluso) in cui l'occorrenza è visibile. */
    fun lastDay(zone: ZoneId = ZoneId.systemDefault()): LocalDate {
        // La fine è "esclusiva": un evento 10:00-11:00 finisce lo stesso giorno,
        // un evento tutto il giorno del 25 finisce alla mezzanotte UTC del 26.
        val endInclusive = if (end > begin) end - 1 else begin
        return if (allDay) Instant.ofEpochMilli(endInclusive).atOffset(ZoneOffset.UTC).toLocalDate()
        else Instant.ofEpochMilli(endInclusive).atZone(zone).toLocalDate()
    }

    fun occursOn(date: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Boolean =
        !date.isBefore(firstDay(zone)) && !date.isAfter(lastDay(zone))

    fun startLocal(zone: ZoneId = ZoneId.systemDefault()): LocalDateTime =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(begin), if (allDay) ZoneOffset.UTC else zone)

    fun endLocal(zone: ZoneId = ZoneId.systemDefault()): LocalDateTime =
        LocalDateTime.ofInstant(Instant.ofEpochMilli(end), if (allDay) ZoneOffset.UTC else zone)

    /**
     * Va nella fascia "tutto il giorno" (e nel Mese è un rettangolo pieno): gli eventi di tutto il giorno e quelli
     * lunghi 24 ore o più. Un evento con orario più breve resta nella griglia delle ore anche se passa la mezzanotte
     * (piano 2.7: un concerto 23:30-00:30 finiva in alto in tutti e due i giorni, come una giornata intera).
     */
    fun isAllDayLike(): Boolean = allDay || end - begin >= DAY_MS

    /** Evento con orario sotto le 24 ore che passa la mezzanotte (es. 23:30-00:30). */
    fun crossesMidnightBriefly(zone: ZoneId = ZoneId.systemDefault()): Boolean =
        !isAllDayLike() && firstDay(zone) != lastDay(zone)
}

/** Chiave che identifica due copie dello "stesso" evento: stesso titolo, inizio, fine e tipo. */
private data class DuplicateKey(val title: String, val begin: Long, val end: Long, val allDay: Boolean)

/**
 * Unisce gli eventi doppi: succede quando lo stesso calendario è presente due volte sul telefono
 * (es. sottoscritto da due account). Di ogni gruppo resta una sola copia, preferendo quella di un
 * calendario modificabile (così "Modifica" ed "Elimina" funzionano). L'ordine della lista è mantenuto.
 * Va applicato DOPO aver tolto i calendari nascosti, altrimenti potrebbe sparire un evento ancora visibile.
 */
fun List<EventInstance>.withoutDuplicates(): List<EventInstance> {
    val chosen = LinkedHashMap<DuplicateKey, EventInstance>()
    for (e in this) {
        val key = DuplicateKey(e.title.trim(), e.begin, e.end, e.allDay)
        val current = chosen[key]
        if (current == null || (!current.writable && e.writable)) chosen[key] = e
    }
    return chosen.values.toList()
}

/**
 * Giorni da [from] a [to] (inclusi) che hanno almeno un impegno; un evento di più giorni li segna
 * tutti. Usato dal widget Mese e dalla vista Anno.
 */
fun List<EventInstance>.busyDays(from: LocalDate, to: LocalDate, zone: ZoneId = ZoneId.systemDefault()): Set<LocalDate> {
    val busy = HashSet<LocalDate>()
    for (e in this) {
        var d = maxOf(e.firstDay(zone), from)
        val last = minOf(e.lastDay(zone), to)
        while (!d.isAfter(last)) {
            busy += d
            d = d.plusDays(1)
        }
    }
    return busy
}

/** Dati completi di un evento, per la schermata di dettaglio/modifica. */
data class EventDetails(
    val id: Long,
    val calendarId: Long,
    val title: String,
    val description: String,
    val location: String,
    val allDay: Boolean,
    val start: LocalDateTime,
    val end: LocalDateTime,
    val rrule: String?,
    val color: Int,
    val calendarName: String,
    val writable: Boolean,
    /** Tutti i promemoria dell'evento, dal più vicino all'evento al più lontano. */
    val reminders: List<ReminderInfo>,
    /** true se ha più volte (regola o elenco di date): allora data e orari da mostrare sono quelli della volta aperta. */
    val repeats: Boolean = rrule != null,
    /** true se è una volta di una serie già modificata da sola: non si può far ripetere né spostare di calendario. */
    val exception: Boolean = false,
    /** Di una serie: cosa si può fare spostandola tutta (piano 3.3b). */
    val series: SeriesInfo = SeriesInfo(),
    /** Di una serie: la sua ripetizione, come la mostra il modulo (piano 3.3d). */
    val repeat: Repeat? = null,
    /** Il suo colore, se non è quello del calendario (piano 3.4). [color] è quello da mostrare. */
    val ownColor: EventColor? = null,
)

/**
 * Inizio e fine in ora locale (UTC per "tutto il giorno", dove la fine diventa il giorno finale INCLUSO), da
 * millisecondi come li dà il calendario. Una regola sola per dettaglio, modulo e lettura dell'evento.
 */
internal fun localTimes(begin: Long, end: Long, allDay: Boolean): Pair<LocalDateTime, LocalDateTime> {
    val zone: ZoneId = if (allDay) ZoneOffset.UTC else ZoneId.systemDefault()
    val start = LocalDateTime.ofInstant(Instant.ofEpochMilli(begin), zone)
    val last = LocalDateTime.ofInstant(Instant.ofEpochMilli(end), zone)
    return start to if (allDay) last.minusDays(1).coerceAtLeast(start) else last
}

/**
 * Un promemoria: quanti [minutes] prima dell'evento e come avvisa ([method]: una delle costanti
 * CalendarContract.Reminders.METHOD_*, es. notifica o email).
 */
data class ReminderInfo(val minutes: Int, val method: Int) : java.io.Serializable

/**
 * Esito di una scrittura nel calendario (piano 2.3): riuscita, non riuscita, oppure l'evento non c'è più
 * (eliminato nel frattempo, per esempio da un altro dispositivo).
 */
enum class WriteResult { DONE, FAILED, GONE }

/** Dati inseriti dall'utente nel modulo di creazione/modifica. */
data class EventDraft(
    val calendarId: Long,
    val title: String,
    val description: String,
    val location: String,
    val allDay: Boolean,
    /** Per "tutto il giorno" conta solo la data; la fine è il giorno finale INCLUSO. */
    val start: LocalDateTime,
    val end: LocalDateTime,
    /** Tutti i promemoria da salvare, ognuno con il suo modo di avvisare (piano 3.1). */
    val reminders: List<ReminderInfo>,
    /** Ripetizione (piano 3.2); null = l'evento non si ripete. */
    val repeat: Repeat? = null,
    /** Colore proprio (piano 3.4); null = quello del calendario. */
    val color: EventColor? = null,
) {
    /** true se è cambiato quando comincia o finisce, rispetto a [original]. */
    fun timesDiffer(original: EventDraft): Boolean = allDay != original.allDay || beginEnd() != original.beginEnd()

    /** true se cambia ogni quanto si ripete, non solo la fine. */
    fun paceDiffers(original: EventDraft): Boolean = repeat?.freq != original.repeat?.freq || repeat?.base != original.repeat?.base

    /** true se la regola resta quella di [original] (magari con un'altra fine), quindi anche i suoi giorni. */
    fun keepsRule(original: EventDraft): Boolean = repeat?.base != null || !paceDiffers(original)

    /**
     * Inizio e fine in millisecondi, come li vuole Android: tutto il giorno = mezzanotte UTC con la fine esclusiva,
     * altrimenti l'ora del telefono.
     */
    fun beginEnd(): Pair<Long, Long> =
        if (allDay) start.toLocalDate().atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli() to
            end.toLocalDate().plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()
        else ZoneId.systemDefault().let { start.atZone(it).toInstant().toEpochMilli() to end.atZone(it).toInstant().toEpochMilli() }
}

/** Un giorno in millisecondi (24 ore). */
internal const val DAY_MS = 24L * 60 * 60 * 1000

/** Promemoria per evento se il calendario non lo dice: il valore predefinito di Android, lo stesso di Google. */
const val DEFAULT_MAX_REMINDERS = 5
