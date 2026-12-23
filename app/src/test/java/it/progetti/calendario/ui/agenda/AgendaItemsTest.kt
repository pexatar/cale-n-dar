package it.progetti.calendario.ui.agenda

import it.progetti.calendario.data.EventInstance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

class AgendaItemsTest {

    private val rome = ZoneId.of("Europe/Rome")
    private val today = LocalDate.of(2026, 12, 17)

    private fun timed(title: String, day: LocalDate, hour: Int) = EventInstance(
        eventId = title.hashCode().toLong(), title = title, location = null, allDay = false, calendarId = 1, color = 0,
        calendarName = "c", recurring = false,
        begin = day.atTime(hour, 0).atZone(rome).toInstant().toEpochMilli(),
        end = day.atTime(hour + 1, 0).atZone(rome).toInstant().toEpochMilli(),
    )

    private fun allDay(title: String, from: LocalDate, days: Long) = EventInstance(
        eventId = title.hashCode().toLong(), title = title, location = null, allDay = true, calendarId = 1, color = 0,
        calendarName = "c", recurring = false,
        begin = from.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        end = from.plusDays(days).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )

    private fun build(events: List<EventInstance>, from: LocalDate = today.minusDays(30), to: LocalDate = today.plusDays(60)) =
        buildAgendaItems(events, from, to, today, zone = rome)

    @Test fun `oggi c'e' sempre anche senza impegni`() {
        val items = build(emptyList())
        assertEquals(listOf(MonthHeader(YearMonth.of(2026, 12)), DayGroup(today, emptyList(), true)), items)
    }

    @Test fun `solo i giorni con impegni, con il titolo di ogni mese`() {
        val natale = timed("Natale", LocalDate.of(2026, 12, 25), 12)
        val epifania = timed("Epifania", LocalDate.of(2027, 1, 6), 10)
        val items = build(listOf(natale, epifania))
        assertEquals(
            listOf("m-2026-12", "d-2026-12-17", "d-2026-12-25", "m-2027-01", "d-2027-01-06"),
            items.map { it.key },
        )
    }

    @Test fun `un evento di piu giorni compare in ognuno`() {
        val ferie = allDay("Ferie", LocalDate.of(2026, 12, 28), days = 3)
        val days = build(listOf(ferie)).filterIsInstance<DayGroup>().filter { it.events.isNotEmpty() }.map { it.day.dayOfMonth }
        assertEquals(listOf(28, 29, 30), days)
    }

    @Test fun `fuori dal periodo non entra nulla e oggi resta fuori se non c'e'`() {
        val lontano = timed("Lontano", today.plusDays(90), 9)
        val items = buildAgendaItems(listOf(lontano), today.plusDays(1), today.plusDays(30), today, zone = rome)
        assertTrue(items.isEmpty())
    }

    @Test fun `le chiavi sono tutte diverse`() {
        val events = (0 until 40).map { timed("e$it", today.plusDays(it.toLong()), 9) }
        val keys = build(events).map { it.key }
        assertEquals(keys.size, keys.toSet().size)
    }

    @Test fun `vai a oggi punta al titolo del mese se oggi lo apre, altrimenti al giorno`() {
        val primo = LocalDate.of(2027, 1, 1)
        val items = buildAgendaItems(listOf(timed("a", LocalDate.of(2026, 12, 30), 9)), today, primo.plusDays(5), primo, zone = rome)
        // Il primo gennaio apre il mese: "vai a oggi" mostra anche "GENNAIO"
        assertEquals(items.indexOfFirst { it is MonthHeader && it.month == YearMonth.of(2027, 1) }, items.indexOfDay(primo))
        val mid = build(listOf(timed("b", today.minusDays(3), 9)))
        assertEquals(mid.indexOfFirst { it.key == "d-$today" }, mid.indexOfDay(today))
    }
}
