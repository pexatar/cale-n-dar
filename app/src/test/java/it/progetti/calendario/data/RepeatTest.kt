package it.progetti.calendario.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** Piano 3.2: le regole di ripetizione come le vogliono Android e Google (RFC 5545), con l'ultimo giorno compreso. */
class RepeatTest {

    private val rome = ZoneId.of("Europe/Rome")

    @Test fun `per sempre`() {
        assertEquals("FREQ=DAILY", Repeat(RepeatFreq.DAILY).toRule(allDay = false, rome))
        assertEquals("FREQ=YEARLY", Repeat(RepeatFreq.YEARLY).toRule(allDay = true, rome))
    }

    @Test fun `la fine e l'ultimo istante del giorno, in ora UTC`() {
        val winter = Repeat(RepeatFreq.WEEKLY, LocalDate.of(2027, 3, 20))
        assertEquals("FREQ=WEEKLY;UNTIL=20270320T225959Z", winter.toRule(allDay = false, rome))
        val summer = Repeat(RepeatFreq.MONTHLY, LocalDate.of(2027, 7, 20)) // ora legale: due ore di differenza
        assertEquals("FREQ=MONTHLY;UNTIL=20270720T215959Z", summer.toRule(allDay = false, rome))
    }

    @Test fun `tutto il giorno - la fine e solo una data`() {
        assertEquals("FREQ=WEEKLY;UNTIL=20270320", Repeat(RepeatFreq.WEEKLY, LocalDate.of(2027, 3, 20)).toRule(allDay = true, rome))
    }

    @Test fun `rileggendo la regola si ritrova lo stesso giorno`() {
        for (day in listOf(LocalDate.of(2027, 3, 20), LocalDate.of(2027, 7, 20), LocalDate.of(2026, 12, 31))) for (allDay in listOf(true, false)) {
            val rule = Repeat(RepeatFreq.WEEKLY, day).toRule(allDay, rome)
            assertEquals(day, Repeat.parseUntil(rule.substringAfter("UNTIL="), allDay, rome))
        }
        assertNull(Repeat.parseUntil(null, allDay = false, rome))
        assertNull("una fine che non si capisce non fa danni", Repeat.parseUntil("boh", allDay = false, rome))
    }
}
