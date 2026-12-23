package it.progetti.calendario.ui

import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.WeekFields

/** Il primo giorno della settimana segue il PAESE del telefono, non la sola lingua. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class WeekStartTest {

    private fun update() = AppClock.update(ApplicationProvider.getApplicationContext())

    @Test
    @Config(qualifiers = "it")
    fun `italiano senza paese parte dal lunedi`() {
        update()
        assertEquals(DayOfWeek.MONDAY, AppWeekFields.firstDayOfWeek)
        assertEquals(53, LocalDate.of(2026, 12, 31).weekNumber()) // numerazione ISO
        // Anche il calendarietto del modulo (che ricava il primo giorno dalla sua lingua)
        assertEquals(DayOfWeek.MONDAY, WeekFields.of(AppClock.pickerLocale).firstDayOfWeek)
        assertEquals("it", AppClock.pickerLocale.language)
    }

    @Test
    @Config(qualifiers = "en-rUS")
    fun `inglese degli Stati Uniti parte dalla domenica`() {
        update()
        assertEquals(DayOfWeek.SUNDAY, AppWeekFields.firstDayOfWeek)
        assertEquals(DayOfWeek.SUNDAY, WeekFields.of(AppClock.pickerLocale).firstDayOfWeek)
    }

    @Test
    @Config(qualifiers = "en-rGB")
    fun `inglese del Regno Unito parte dal lunedi`() {
        update()
        assertEquals(DayOfWeek.MONDAY, AppWeekFields.firstDayOfWeek)
    }
}
