package it.progetti.calendario.ui.agenda

import it.progetti.calendario.data.EventInstance
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Elementi della lista dell'Agenda (e dei risultati della ricerca). Ogni elemento ha una chiave UNICA e stabile. */
sealed interface AgendaItem {
    val key: String
}

/** Titolo a puntini all'inizio di ogni mese. */
data class MonthHeader(val month: YearMonth) : AgendaItem {
    override val key get() = "m-$month"
}

/** Un giorno con i suoi eventi (vuoto solo per OGGI, che resta come punto di riferimento). */
data class DayGroup(val day: LocalDate, val events: List<EventInstance>, val isToday: Boolean) : AgendaItem {
    override val key get() = "d-$day"
}

/**
 * Costruisce la lista dei giorni da [from] a [to] inclusi: solo i giorni con impegni, più [today]
 * se è nel periodo ([keepToday]); un [MonthHeader] prima del primo giorno di ogni mese.
 * Un evento di più giorni compare in ognuno dei suoi giorni. [events] arrivano già ordinati
 * (tutto il giorno prima, poi per orario) e senza calendari nascosti né doppioni.
 * Funzione "pura": si collauda con i test.
 */
fun buildAgendaItems(
    events: List<EventInstance>,
    from: LocalDate,
    to: LocalDate,
    today: LocalDate,
    keepToday: Boolean = true,
    zone: ZoneId = ZoneId.systemDefault(),
): List<AgendaItem> {
    val byDay = HashMap<LocalDate, MutableList<EventInstance>>()
    for (e in events) {
        var d = maxOf(e.firstDay(zone), from)
        val last = minOf(e.lastDay(zone), to)
        while (!d.isAfter(last)) {
            byDay.getOrPut(d) { mutableListOf() } += e
            d = d.plusDays(1)
        }
    }
    val days = byDay.keys.toMutableSet()
    if (keepToday && !today.isBefore(from) && !today.isAfter(to)) days += today

    val items = mutableListOf<AgendaItem>()
    var month: YearMonth? = null
    for (day in days.sorted()) {
        val m = YearMonth.from(day)
        if (m != month) {
            items += MonthHeader(m)
            month = m
        }
        items += DayGroup(day, byDay[day].orEmpty(), day == today)
    }
    return items
}

/** Posizione di [day] nella lista, o del primo giorno successivo che c'è (per "vai a oggi"). */
fun List<AgendaItem>.indexOfDay(day: LocalDate): Int {
    val exact = indexOfFirst { it is DayGroup && !it.day.isBefore(day) }
    if (exact < 0) return lastIndex.coerceAtLeast(0)
    // Se il giorno apre un mese, mostro anche il titolo del mese
    return if (exact > 0 && this[exact - 1] is MonthHeader) exact - 1 else exact
}
