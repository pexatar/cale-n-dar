package it.progetti.calendario.widget

import it.progetti.calendario.data.EventInstance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class WidgetRowsTest {

    private val rome = ZoneId.of("Europe/Rome")
    private val today = LocalDate.of(2026, 12, 16)

    private fun ms(day: LocalDate, hour: Int) = day.atTime(hour, 0).atZone(rome).toInstant().toEpochMilli()

    private fun timed(title: String, day: LocalDate, from: Int, to: Int) = EventInstance(
        eventId = title.hashCode().toLong(), begin = ms(day, from), end = ms(day, to), title = title,
        location = null, allDay = false, calendarId = 1, color = 0, calendarName = "c", recurring = false,
    )

    private fun allDay(title: String, day: LocalDate) = EventInstance(
        eventId = title.hashCode().toLong(),
        begin = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        end = day.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        title = title, location = null, allDay = true, calendarId = 1, color = 0, calendarName = "c", recurring = false,
    )

    private fun titles(rows: List<WidgetRow>) = rows.filterIsInstance<EventRowData>().map { it.event.title }

    @Test fun `oggi spariscono gli eventi gia finiti ma non quelli di tutto il giorno`() {
        val now = ms(today, 12)
        val rows = buildWidgetRows(
            listOf(
                timed("finito", today, 9, 10),
                timed("in corso", today, 11, 13),
                timed("dopo", today, 18, 19),
                allDay("festa", today),
            ),
            today, now, rome,
        )
        assertEquals(listOf("in corso", "dopo", "festa"), titles(rows))
    }

    @Test fun `i giorni senza impegni non hanno riga`() {
        val rows = buildWidgetRows(listOf(timed("cena", today.plusDays(3), 20, 22)), today, ms(today, 12), rome)
        assertEquals(DayRow(0, today.plusDays(3)), rows.first())
        assertEquals(2, rows.size)
    }

    @Test fun `senza impegni compare una sola riga discreta`() {
        val rows = buildWidgetRows(emptyList(), today, ms(today, 12), rome)
        assertEquals(listOf(FreeRow(0)), rows)
    }

    @Test fun `oltre i 14 giorni non si mostra nulla`() {
        val rows = buildWidgetRows(
            listOf(timed("ultimo giorno", today.plusDays(DAYS_AHEAD - 1), 9, 10), timed("troppo avanti", today.plusDays(DAYS_AHEAD), 9, 10)),
            today, ms(today, 12), rome,
        )
        assertEquals(listOf("ultimo giorno"), titles(rows))
    }

    @Test fun `ogni riga ha un id diverso`() {
        val events = (0 until 5).flatMap { d -> listOf(timed("a$d", today.plusDays(d.toLong()), 15, 16), timed("b$d", today.plusDays(d.toLong()), 17, 18)) }
        val ids = buildWidgetRows(events, today, ms(today, 12), rome).map { it.id }
        assertTrue(ids.isNotEmpty())
        assertEquals(ids.size, ids.toSet().size)
    }
}
