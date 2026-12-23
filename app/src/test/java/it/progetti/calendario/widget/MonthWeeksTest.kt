package it.progetti.calendario.widget

import it.progetti.calendario.data.EventInstance
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Locale

class MonthWeeksTest {

    // Questi test descrivono il comportamento in italiano (settimana dal lunedì, nomi italiani)
    private val previous = Locale.getDefault()
    @Before fun italiano() { Locale.setDefault(Locale.ITALY) }
    @After fun ripristina() { Locale.setDefault(previous) }

    private val rome = ZoneId.of("Europe/Rome")
    private val today = LocalDate.of(2026, 12, 17)

    private fun allDay(from: LocalDate, days: Long = 1) = EventInstance(
        eventId = from.toEpochDay(), title = "e", location = null, allDay = true, calendarId = 1, color = 0,
        calendarName = "c", recurring = false,
        begin = from.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        end = from.plusDays(days).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )

    private fun timed(day: LocalDate, hour: Int) = EventInstance(
        eventId = day.toEpochDay() * 100 + hour, title = "t", location = null, allDay = false, calendarId = 1, color = 0,
        calendarName = "c", recurring = false,
        begin = day.atTime(hour, 0).atZone(rome).toInstant().toEpochMilli(),
        end = day.atTime(hour + 1, 0).atZone(rome).toInstant().toEpochMilli(),
    )

    private fun List<List<MonthCell>>.cell(day: Int) = flatten().first { it.date?.dayOfMonth == day }

    @Test fun `dicembre 2026 ha 5 settimane e inizia di martedi`() {
        val weeks = buildMonthWeeks(today, emptyList(), rome)
        assertEquals(5, weeks.size)
        assertTrue(weeks.all { it.size == 7 })
        assertNull(weeks[0][0].date)                                 // lunedì 30 novembre: casella vuota
        assertEquals(LocalDate.of(2026, 12, 1), weeks[0][1].date)
        assertEquals(LocalDate.of(2026, 12, 31), weeks[4][3].date)   // giovedì 31
        assertNull(weeks[4][4].date)                                 // venerdì 1 gennaio: vuota
        assertEquals(31, weeks.flatten().count { it.date != null })
    }

    @Test fun `oggi e segnato`() {
        val weeks = buildMonthWeeks(today, emptyList(), rome)
        assertTrue(weeks.cell(17).isToday)
        assertEquals(1, weeks.flatten().count { it.isToday })
    }

    @Test fun `i giorni con impegni hanno il puntino anche per eventi di piu giorni`() {
        val events = listOf(allDay(LocalDate.of(2026, 12, 25), days = 2), timed(LocalDate.of(2026, 12, 4), 10))
        val weeks = buildMonthWeeks(today, events, rome)
        assertEquals(setOf(4, 25, 26), weeks.flatten().filter { it.hasEvents }.map { it.date!!.dayOfMonth }.toSet())
    }

    @Test fun `un mese da 6 settimane resta dentro il limite di Glance`() {
        // Agosto 2027 inizia di domenica: 6 settimane; con titolo e intestazione fanno 8 elementi (limite 10)
        assertEquals(6, buildMonthWeeks(LocalDate.of(2027, 8, 10), emptyList(), rome).size)
    }
}
