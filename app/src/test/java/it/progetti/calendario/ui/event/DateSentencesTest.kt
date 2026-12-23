package it.progetti.calendario.ui.event

import android.content.res.Resources
import androidx.test.core.app.ApplicationProvider
import it.progetti.calendario.ui.agenda.agendaEndText
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime

/**
 * Piano 2.6, date dentro una frase. Dettaglio: giorno minuscolo a metà frase in italiano ("Da venerdì… a sabato…"),
 * anno una volta sola, forma breve per gli eventi sotto le 24 ore che passano la mezzanotte. Agenda: "oltre l'8",
 * "oltre il 1º". L'inglese segue le sue regole.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class DateSentencesTest {

    private val res: Resources get() = ApplicationProvider.getApplicationContext<android.app.Application>().resources
    private fun at(day: Int, h: Int, m: Int = 0, month: Int = 12, year: Int = 2026) = LocalDateTime.of(year, month, day, h, m)
    private fun lines(start: LocalDateTime, end: LocalDateTime, allDay: Boolean = false) = whenLines(res, start, end, allDay)

    @Test
    @Config(qualifiers = "it")
    fun `italiano - stesso giorno e fine a mezzanotte`() {
        assertEquals("Venerdì 18 dicembre 2026" to "21:00 – 22:00", lines(at(18, 21), at(18, 22)))
        assertEquals("Venerdì 18 dicembre 2026" to "23:00 – 00:00", lines(at(18, 23), at(19, 0)))
    }

    @Test
    @Config(qualifiers = "it")
    fun `italiano - evento breve oltre la mezzanotte in forma breve`() {
        assertEquals("Venerdì 18 dicembre 2026" to "23:35 – 00:35 (sabato)", lines(at(18, 23, 35), at(19, 0, 35)))
    }

    @Test
    @Config(qualifiers = "it")
    fun `italiano - piu giorni con da e a, giorni minuscoli e anno una volta`() {
        assertEquals(
            "Da venerdì 18 dicembre\na domenica 20 dicembre 2026" to "10:00 – 12:00",
            lines(at(18, 10), at(20, 12)),
        )
        assertEquals(
            "Da venerdì 18 dicembre\na sabato 19 dicembre 2026" to "Tutto il giorno",
            lines(at(18, 0), at(19, 0), allDay = true),
        )
        // Più di 24 ore, anche se finisce il giorno dopo: forma con "da… a…"
        assertEquals(
            "Da venerdì 18 dicembre\na sabato 19 dicembre 2026" to "10:00 – 12:00",
            lines(at(18, 10), at(19, 12)),
        )
    }

    @Test
    @Config(qualifiers = "it")
    fun `italiano - a cavallo dell'anno restano tutti e due gli anni`() {
        assertEquals(
            "Da giovedì 31 dicembre 2026\na venerdì 1 gennaio 2027" to "Tutto il giorno",
            lines(at(31, 0), at(1, 0, month = 1, year = 2027), allDay = true),
        )
    }

    @Test
    @Config(qualifiers = "it")
    fun `italiano - fine dell'Agenda con l'articolo giusto`() {
        assertEquals("Niente in programma oltre il 17 dicembre 2027", agendaEndText(res, LocalDate.of(2027, 12, 17)))
        assertEquals("Niente in programma oltre l'8 gennaio 2028", agendaEndText(res, LocalDate.of(2028, 1, 8)))
        assertEquals("Niente in programma oltre l'11 marzo 2028", agendaEndText(res, LocalDate.of(2028, 3, 11)))
        assertEquals("Niente in programma oltre il 1º gennaio 2028", agendaEndText(res, LocalDate.of(2028, 1, 1)))
        assertEquals("Niente in programma oltre il 18 aprile 2028", agendaEndText(res, LocalDate.of(2028, 4, 18)))
    }

    @Test
    @Config(qualifiers = "en")
    fun `inglese - giorni maiuscoli come vuole la lingua`() {
        assertEquals("Friday, December 18, 2026" to "23:35 – 00:35 (Saturday)", lines(at(18, 23, 35), at(19, 0, 35)))
        assertEquals(
            "From Friday, December 18\nto Sunday, December 20, 2026" to "10:00 – 12:00",
            lines(at(18, 10), at(20, 12)),
        )
        assertEquals("Nothing planned after January 8, 2028", agendaEndText(res, LocalDate.of(2028, 1, 8)))
        assertEquals("Nothing planned after January 1, 2028", agendaEndText(res, LocalDate.of(2028, 1, 1)))
    }
}
