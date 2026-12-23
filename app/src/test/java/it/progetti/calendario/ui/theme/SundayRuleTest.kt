package it.progetti.calendario.ui.theme

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.DayOfWeek

/** Regola della domenica (variante B): rossa solo l'intestazione della domenica, nessun altro giorno. */
class SundayRuleTest {
    @Test fun `solo la domenica ha l'intestazione rossa`() {
        assertEquals(listOf(DayOfWeek.SUNDAY), DayOfWeek.entries.filter { SundayRule.redHeader(it) })
    }
}
