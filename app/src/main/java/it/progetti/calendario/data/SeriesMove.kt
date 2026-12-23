package it.progetti.calendario.data

import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/*
 * CALCOLI della voce 3.3b del piano ("Tutte le ripetizioni" con date e orari), separati dal calendario per poterli provare.
 * Si ragiona sull'ora da parete (quella che si legge sull'orologio), non sui millisecondi: "due ore dopo" deve valere
 * anche per le volte che cadono dopo il cambio dell'ora legale.
 */

/** Cosa si può fare spostando tutta una serie. */
data class SeriesInfo(
    /** Ha volte modificate da sole. */
    val modified: Boolean = false,
    /** Ha volte modificate o eliminate: per spostarla va rifatta. */
    val touched: Boolean = false,
    val guests: Boolean = false,
    /** Si ripete nel giorno in cui comincia: spostandola di giorno la regola resta vera. No per "lunedì e mercoledì". */
    val plain: Boolean = true,
    /** false per le serie rare che non sappiamo spostare (date aggiunte a mano, più regole insieme). */
    val movable: Boolean = true,
    /** Inizio della prima volta. */
    val start: Long = 0,
    /** Le volte modificate o eliminate da sole. */
    val onces: List<SeriesOnce> = emptyList(),
) : java.io.Serializable {
    /** [dayChanged]: cambia il giorno tenendo la stessa regola (con una nuova dal menu il giorno è libero). */
    fun allowsMove(dayChanged: Boolean): Boolean = movable && (plain || !dayChanged) && !(guests && touched)

    /**
     * "Da questa in poi" (piano 3.3c) dalla volta che comincia a [begin]: non dalla prima, che sarebbe uguale a "Tutte"; mai
     * con invitati (scelta dell'utente: si perderebbero).
     */
    fun allowsSplit(begin: Long): Boolean = movable && !guests && begin > start

    /** true se tagliando a [begin] le volte modificate da sole diventano eventi separati (vedi CalendarRepository.splitSeries). */
    fun splitDetaches(begin: Long): Boolean = modified && onces.any { it.original >= begin }

    /** Eventi delle volte modificate da sole, da [from] in poi (null = tutte): eliminando la serie spariscono anche loro. */
    fun modifiedEvents(from: Long? = null): Set<Long> =
        onces.filter { it.modified && (from == null || it.original >= from) }.map { it.eventId }.toSet()
}

/** Una volta toccata: doveva cominciare a [original]; [modified] = cambiata, altrimenti eliminata. */
data class SeriesOnce(val eventId: Long, val original: Long, val modified: Boolean) : java.io.Serializable

/** La serie com'è nel calendario. [zone]: il suo fuso (UTC per "tutto il giorno"); [excluded]: volte già escluse. */
internal class SeriesTimes(
    val start: Long,
    val allDay: Boolean,
    val zone: ZoneId,
    val rule: String,
    val excluded: List<Long> = emptyList(),
    /** Giorno dell'ultima volta, se la serie finisce: serve per tagliare quelle "per N volte". */
    val last: LocalDate? = null,
) {
    val first: LocalDateTime get() = local(start)
    fun local(ms: Long): LocalDateTime = LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), zone)

    /** La ripetizione come la mostra il modulo (piano 3.3d); null se non si capisce ogni quanto si ripete. */
    fun repeat(): Repeat? {
        val parts = ruleParts(rule)
        val freq = RepeatFreq.entries.firstOrNull { it.name == parts["FREQ"] } ?: return null
        val simple = isPlainRule(rule, first.toLocalDate()) && (parts["INTERVAL"] ?: "1") == "1"
        return Repeat(
            freq = freq,
            until = parts["UNTIL"]?.let { lastDay(it) },
            count = parts["COUNT"]?.toIntOrNull(),
            base = if (simple) null else (parts - "UNTIL" - "COUNT").entries.joinToString(";") { "${it.key}=${it.value}" },
        )
    }

    /** Ultimo giorno in cui la serie può ancora ripetersi. UNTIL è un istante: se cade prima dell'orario, quel giorno non conta. */
    fun lastDay(until: String): LocalDate {
        val day = LocalDate.parse(until.take(8), DateTimeFormatter.BASIC_ISO_DATE)
        if (allDay || until.length == 8) return day
        val time = LocalDateTime.of(day, LocalTime.parse(until.substring(9, 15), DateTimeFormatter.ofPattern("HHmmss")))
        val end = if (until.endsWith("Z")) local(time.toInstant(ZoneOffset.UTC).toEpochMilli()) else time
        return if (end.toLocalTime() < first.toLocalTime()) end.toLocalDate().minusDays(1) else end.toLocalDate()
    }

    /** Le volte prima di [begin]: la serie finisce il giorno prima. */
    fun before(begin: Long) = SeriesTimes(start, allDay, zone, endingOn(local(begin).toLocalDate().minusDays(1)), excluded.filter { it < begin })

    /**
     * Le volte da [begin] in poi. "Per N volte" diventa una data di fine, così la serie finisce lo stesso giorno di prima;
     * null se quel giorno non si conosce.
     */
    fun from(begin: Long): SeriesTimes? {
        val rest = if ("COUNT" in ruleParts(rule)) endingOn(last ?: return null) else rule
        return SeriesTimes(begin, allDay, zone, rest, excluded.filter { it >= begin }, last)
    }

    private fun endingOn(day: LocalDate): String =
        (ruleParts(rule) - "COUNT" + ("UNTIL" to untilText(day, allDay, zone))).entries.joinToString(";") { "${it.key}=${it.value}" }
}

/** Fine di una serie, giorno [day] compreso, come la scrive la regola: una data per "tutto il giorno", altrimenti un istante UTC. */
private fun untilText(day: LocalDate, allDay: Boolean, zone: ZoneId): String =
    if (allDay) DateTimeFormatter.BASIC_ISO_DATE.format(day)
    else DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'").format(day.atTime(23, 59, 59).atZone(zone).withZoneSameInstant(ZoneOffset.UTC))

private fun ruleParts(rule: String): Map<String, String> =
    rule.split(';').filter { '=' in it }.associate { it.substringBefore('=').uppercase() to it.substringAfter('=') }

/** Vedi [SeriesInfo.plain]: nessuna indicazione di giorni, oppure proprio quella del giorno [first] in cui comincia. */
internal fun isPlainRule(rule: String, first: LocalDate): Boolean {
    val parts = ruleParts(rule)
    val expected = buildMap {
        when (parts["FREQ"]) {
            "WEEKLY" -> put("BYDAY", first.dayOfWeek.name.take(2))
            "MONTHLY" -> put("BYMONTHDAY", first.dayOfMonth.toString())
            "YEARLY" -> { put("BYMONTHDAY", first.dayOfMonth.toString()); put("BYMONTH", first.monthValue.toString()) }
        }
    }
    return parts.filterKeys { it.startsWith("BY") }.all { (key, value) -> expected[key] == value }
}

/**
 * Spostamento di tutta la serie [series], dato dalla volta aperta nel modulo: com'era ([before]) e com'è diventata
 * ([after]). [phone]: il fuso del telefono, in cui sono scritti gli orari del modulo.
 */
internal class SeriesMove(private val series: SeriesTimes, private val before: EventDraft, private val after: EventDraft, private val phone: ZoneId = ZoneId.systemDefault()) {

    val days: Long = ChronoUnit.DAYS.between(before.start.toLocalDate(), after.start.toLocalDate())
    private val shift = Duration.between(before.start, after.start)

    /** Il fuso della serie resta il suo; cambia solo accendendo o spegnendo "Tutto il giorno". */
    val zone: ZoneId = if (after.allDay) ZoneOffset.UTC else if (series.allDay) phone else series.zone

    /** Dove finisce la volta che cominciava a [ms]. */
    fun move(ms: Long): Long {
        val old = series.local(ms)
        val moved = when {
            series.allDay && after.allDay -> old.plusDays(days)
            series.allDay -> old.toLocalDate().plusDays(days).atTime(after.start.toLocalTime())
            after.allDay -> LocalDateTime.ofInstant(Instant.ofEpochMilli(ms), phone).toLocalDate().plusDays(days).atStartOfDay()
            else -> old.plus(shift)
        }
        return moved.atZone(zone).toInstant().toEpochMilli()
    }

    val start: Long get() = move(series.start)

    /**
     * La regola dopo lo spostamento. Le volte restano tutte: se la serie cambia giorno, anche il suo ultimo giorno si sposta.
     * Da usare con un cambio di giorno solo se la regola è semplice ([isPlainRule]).
     */
    fun rule(): String {
        val repeat = after.repeat
        if (repeat != null && repeat != before.repeat) return newRule(repeat)
        val parts = LinkedHashMap(ruleParts(series.rule))
        if (days != 0L) parts.keys.removeAll { it.startsWith("BY") } // il giorno lo dà la nuova data d'inizio
        parts["UNTIL"]?.let { parts["UNTIL"] = untilText(series.lastDay(it).plusDays(days), after.allDay, zone) }
        return parts.entries.joinToString(";") { "${it.key}=${it.value}" }
    }

    /** Regola scelta nel modulo (piano 3.3d). La fine non toccata è quella della serie, spostata con lei. */
    private fun newRule(repeat: Repeat): String {
        val parts = ruleParts(series.rule)
        val endChanged = repeat.until != before.repeat?.until || repeat.count != before.repeat?.count
        val base = repeat.base?.let { rule -> if (days == 0L) rule else rule.split(';').filterNot { it.startsWith("BY") }.joinToString(";") }
        val chosen = if (endChanged) repeat else repeat.copy(until = parts["UNTIL"]?.let { series.lastDay(it).plusDays(days) }, count = parts["COUNT"]?.toIntOrNull())
        return chosen.copy(base = base).toRule(after.allDay, zone)
    }

    /** true se la volta che cominciava a [ms] cade dopo la fine della serie spostata. */
    fun isPastEnd(ms: Long): Boolean {
        val until = ruleParts(rule())["UNTIL"] ?: return false
        val moved = SeriesTimes(start, after.allDay, zone, series.rule)
        return moved.local(move(ms)).toLocalDate() > moved.lastDay(until)
    }

    /** Volte da escludere, con il nuovo orario, nel formato di Android ("fuso;data,data"): le già escluse e [more]. */
    fun excluded(more: List<Long>): String? {
        val all = (series.excluded + more).distinct().sorted().map { LocalDateTime.ofInstant(Instant.ofEpochMilli(move(it)), zone) }
        if (all.isEmpty()) return null
        return if (after.allDay) all.joinToString(",") { DATE.format(it) } else "${zone.id};" + all.joinToString(",") { LOCAL.format(it) }
    }

    /**
     * Nuovo inizio di una volta modificata da sola, che doveva cominciare a [original] e comincia a [current]: prende il nuovo
     * orario della serie; se era stata spostata a un altro giorno, la distanza in giorni resta.
     */
    fun moveModified(original: Long, current: Long, currentAllDay: Boolean): Long {
        val from = series.local(original).toLocalDate()
        val to = LocalDateTime.ofInstant(Instant.ofEpochMilli(current), if (currentAllDay) ZoneOffset.UTC else series.zone.takeUnless { series.allDay } ?: phone).toLocalDate()
        val moved = LocalDateTime.ofInstant(Instant.ofEpochMilli(move(original)), zone).plusDays(ChronoUnit.DAYS.between(from, to))
        return moved.atZone(zone).toInstant().toEpochMilli()
    }

    companion object {
        private val DATE = DateTimeFormatter.BASIC_ISO_DATE
        private val LOCAL = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")
        private val UTC = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")

        /** Legge i giorni esclusi scritti nel calendario; null se non si capiscono. */
        fun parseExcluded(text: String?, series: ZoneId): List<Long>? = runCatching {
            if (text.isNullOrBlank()) return emptyList()
            val zone = if (';' in text) ZoneId.of(text.substringBefore(';')) else ZoneOffset.UTC
            text.substringAfter(';').split(',').map { it.trim() }.map {
                when {
                    it.length == 8 -> LocalDate.parse(it, DATE).atStartOfDay(if (';' in text) zone else series)
                    it.endsWith("Z") -> LocalDateTime.parse(it, UTC).atZone(ZoneOffset.UTC)
                    else -> LocalDateTime.parse(it, LOCAL).atZone(zone)
                }.toInstant().toEpochMilli()
            }
        }.getOrNull()
    }
}
