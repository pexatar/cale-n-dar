package it.progetti.calendario.ui

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.util.Locale

class FormatsTest {

    // Questi test descrivono il comportamento in italiano (settimana dal lunedì, nomi italiani)
    private val previous = Locale.getDefault()
    @Before fun italiano() { Locale.setDefault(Locale.ITALY) }
    @After fun ripristina() { Locale.setDefault(previous) }

    @Test fun `la settimana inizia di lunedi`() {
        assertEquals(DayOfWeek.MONDAY, LocalDate.of(2026, 12, 16).startOfWeek().dayOfWeek)
        assertEquals(LocalDate.of(2026, 12, 14), LocalDate.of(2026, 12, 20).startOfWeek())
    }

    @Test fun `numero di settimana ISO`() {
        assertEquals(51, LocalDate.of(2026, 12, 16).weekNumber())
        assertEquals(53, LocalDate.of(2026, 12, 31).weekNumber())
    }

    @Test fun `griglia del mese fatta di settimane intere`() {
        val dic = YearMonth.of(2026, 12)
        val r = dic.gridRange()
        assertEquals(LocalDate.of(2026, 11, 30), r.start)
        assertEquals(LocalDate.of(2027, 1, 3), r.endInclusive)
        assertEquals(5, dic.weeksInGrid())
        // Febbraio 2027 inizia di lunedì e ha 28 giorni: esattamente 4 settimane
        assertEquals(4, YearMonth.of(2027, 2).weeksInGrid())
        // Agosto 2027 inizia di domenica: servono 6 settimane
        assertEquals(6, YearMonth.of(2027, 8).weeksInGrid())
    }

    @Test fun `nomi in italiano`() {
        assertEquals("dicembre", YearMonth.of(2026, 12).monthName())
        assertEquals("lun", DayOfWeek.MONDAY.shortName())
        assertEquals("Mercoledì 16 dicembre 2026", LocalDate.of(2026, 12, 16).longLabel())
    }
}
