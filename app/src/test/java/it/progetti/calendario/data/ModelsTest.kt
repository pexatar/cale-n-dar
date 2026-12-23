package it.progetti.calendario.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

class ModelsTest {

    private val rome = ZoneId.of("Europe/Rome")

    private fun instance(begin: Long, end: Long, allDay: Boolean) = EventInstance(
        eventId = 1, begin = begin, end = end, title = "t", location = null, allDay = allDay,
        calendarId = 1, color = 0, calendarName = "c", recurring = false,
    )

    private fun utcMidnight(d: LocalDate) = d.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli()

    @Test fun `evento tutto il giorno resta sul suo giorno anche in Italia`() {
        // Natale salvato come Android: mezzanotte UTC del 25 -> mezzanotte UTC del 26
        val natale = LocalDate.of(2026, 12, 25)
        val e = instance(utcMidnight(natale), utcMidnight(natale.plusDays(1)), allDay = true)
        assertEquals(natale, e.firstDay(rome))
        assertEquals(natale, e.lastDay(rome))
        assertTrue(e.occursOn(natale, rome))
        assertFalse(e.occursOn(natale.minusDays(1), rome))
        assertFalse(e.occursOn(natale.plusDays(1), rome))
    }

    @Test fun `evento di piu giorni copre tutti i giorni`() {
        val from = LocalDate.of(2026, 12, 4)
        val e = instance(utcMidnight(from), utcMidnight(from.plusDays(3)), allDay = true)
        assertEquals(LocalDate.of(2026, 12, 6), e.lastDay(rome))
        assertTrue(e.isAllDayLike())
    }

    @Test fun `evento che finisce a mezzanotte non sconfina nel giorno dopo`() {
        val day = LocalDate.of(2026, 12, 16)
        val begin = day.atTime(22, 0).atZone(rome).toInstant().toEpochMilli()
        val end = day.plusDays(1).atStartOfDay(rome).toInstant().toEpochMilli()
        val e = instance(begin, end, allDay = false)
        assertEquals(day, e.lastDay(rome))
        assertFalse(e.isAllDayLike())
    }

    @Test fun `evento a cavallo della mezzanotte occupa due giorni`() {
        val day = LocalDate.of(2026, 12, 31)
        val begin = day.atTime(22, 0).atZone(rome).toInstant().toEpochMilli()
        val end = day.plusDays(1).atTime(2, 0).atZone(rome).toInstant().toEpochMilli()
        val e = instance(begin, end, allDay = false)
        assertTrue(e.occursOn(day, rome))
        assertTrue(e.occursOn(day.plusDays(1), rome))
    }

    /** Piano 2.7: in alto solo "tutto il giorno" e gli eventi di 24 ore o più; i brevi oltre la mezzanotte restano nella griglia. */
    @Test fun `evento breve oltre la mezzanotte resta nella griglia, uno di 24 ore va in alto`() {
        val day = LocalDate.of(2026, 12, 21)
        fun timed(fromH: Int, toDay: LocalDate, toH: Int) = instance(
            day.atTime(fromH, 0).atZone(rome).toInstant().toEpochMilli(),
            toDay.atTime(toH, 0).atZone(rome).toInstant().toEpochMilli(),
            allDay = false,
        )
        val concert = timed(23, day.plusDays(1), 1)
        assertFalse(concert.isAllDayLike())
        assertTrue(concert.crossesMidnightBriefly(rome))
        val nearlyDay = timed(10, day.plusDays(1), 9) // 23 ore
        assertFalse(nearlyDay.isAllDayLike())
        val fullDay = timed(10, day.plusDays(1), 10) // 24 ore
        assertTrue(fullDay.isAllDayLike())
        assertFalse(fullDay.crossesMidnightBriefly(rome))
        val sameDay = timed(10, day, 12)
        assertFalse(sameDay.crossesMidnightBriefly(rome))
    }

    private fun copia(title: String, begin: Long, calendarId: Long, writable: Boolean) = EventInstance(
        eventId = calendarId * 100, begin = begin, end = begin + 3_600_000, title = title, location = null,
        allDay = false, calendarId = calendarId, color = 0, calendarName = "c$calendarId", recurring = false,
        writable = writable,
    )

    @Test fun `eventi doppi da due calendari diventano uno solo`() {
        val lista = listOf(
            copia("Practice 1", 1000, calendarId = 1, writable = false),
            copia("Practice 1", 1000, calendarId = 2, writable = false),
            copia("Practice 2", 5000, calendarId = 1, writable = false),
            copia("Practice 2", 5000, calendarId = 2, writable = false),
        )
        val unici = lista.withoutDuplicates()
        assertEquals(listOf("Practice 1", "Practice 2"), unici.map { it.title })
    }

    @Test fun `tra due copie tengo quella modificabile`() {
        val lista = listOf(
            copia("Riunione", 1000, calendarId = 1, writable = false),
            copia("Riunione", 1000, calendarId = 2, writable = true),
        )
        assertEquals(2L, lista.withoutDuplicates().single().calendarId)
    }

    @Test fun `eventi diversi non vengono uniti`() {
        val lista = listOf(
            copia("Practice 1", 1000, calendarId = 1, writable = false),
            copia("Practice 1", 2000, calendarId = 1, writable = false), // altro orario
            copia("Practice 2", 1000, calendarId = 1, writable = false), // altro titolo
        )
        assertEquals(3, lista.withoutDuplicates().size)
    }

    @Test fun `giorni con impegni`() {
        val natale = LocalDate.of(2026, 12, 25)
        val ferie = instance(utcMidnight(natale), utcMidnight(natale.plusDays(3)), allDay = true)
        val cena = instance(
            natale.plusDays(10).atTime(20, 0).atZone(rome).toInstant().toEpochMilli(),
            natale.plusDays(10).atTime(22, 0).atZone(rome).toInstant().toEpochMilli(), allDay = false,
        )
        val busy = listOf(ferie, cena).busyDays(LocalDate.of(2026, 12, 26), LocalDate.of(2027, 1, 31), rome)
        // Il 25 resta fuori (prima del periodo); le ferie segnano 26 e 27; la cena il 4 gennaio
        assertEquals(setOf(LocalDate.of(2026, 12, 26), LocalDate.of(2026, 12, 27), LocalDate.of(2027, 1, 4)), busy)
    }

    @Test fun `durate RFC 5545`() {
        assertEquals(3_600_000L, CalendarRepository.parseDurationMs("PT3600S"))
        assertEquals(86_400_000L, CalendarRepository.parseDurationMs("P1D"))
        assertEquals(7 * 86_400_000L, CalendarRepository.parseDurationMs("P1W"))
        assertEquals(5_400_000L, CalendarRepository.parseDurationMs("PT1H30M"))
        assertEquals(0L, CalendarRepository.parseDurationMs(null))
        assertEquals(0L, CalendarRepository.parseDurationMs("boh"))
    }
}
