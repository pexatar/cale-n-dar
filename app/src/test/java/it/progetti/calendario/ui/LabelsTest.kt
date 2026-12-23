package it.progetti.calendario.ui

import android.content.res.Resources
import android.provider.CalendarContract.Reminders
import androidx.test.core.app.ApplicationProvider
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.data.ReminderInfo
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId
import java.util.TimeZone

/** Frasi composte con i testi del file delle traduzioni (italiano). */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "it")
class LabelsTest {

    private val res: Resources = ApplicationProvider.getApplicationContext<android.content.Context>().resources

    @Test fun `testi dei promemoria`() {
        assertEquals("Nessun promemoria", reminderLabel(res, null))
        assertEquals("Promemoria all'ora dell'evento", reminderLabel(res, 0))
        assertEquals("1 minuto prima", reminderLabel(res, 1))
        assertEquals("10 minuti prima", reminderLabel(res, 10))
        assertEquals("1 ora prima", reminderLabel(res, 60))
        assertEquals("2 giorni prima", reminderLabel(res, 2880))
    }

    @Test fun `piu promemoria compaiono tutti e quelli via email lo dicono`() {
        val labels = remindersLabels(
            res,
            listOf(ReminderInfo(30, Reminders.METHOD_ALERT), ReminderInfo(1440, Reminders.METHOD_EMAIL)),
        )
        assertEquals(listOf("30 minuti prima", "1 giorno prima (email)"), labels)
        assertEquals(listOf("Nessun promemoria"), remindersLabels(res, emptyList()))
    }

    @Test fun `ripetizioni`() {
        assertEquals("Ogni giorno", describeRecurrence(res, "FREQ=DAILY"))
        assertEquals("Ogni 2 settimane", describeRecurrence(res, "FREQ=WEEKLY;INTERVAL=2;BYDAY=MO"))
        assertEquals("Ogni anno, 5 volte", describeRecurrence(res, "FREQ=YEARLY;COUNT=5"))
        assertEquals("Ogni mese, 1 volta", describeRecurrence(res, "FREQ=MONTHLY;COUNT=1"))
        assertEquals("Evento ricorrente", describeRecurrence(res, "FREQ=HOURLY"))
        // Piano 3.3d: i giorni si dicono, se la regola ne elenca piu d'uno
        assertEquals("Ogni settimana (lun, mer)", describeRecurrence(res, "FREQ=WEEKLY;BYDAY=MO,WE"))
        assertEquals("Ogni settimana (lun, mer), 5 volte", describeRecurrence(res, "FREQ=WEEKLY;BYDAY=MO,WE;COUNT=5"))
        assertEquals("Ogni mese (giorni precisi)", describeRecurrence(res, "FREQ=MONTHLY;BYDAY=2TU"))
        assertEquals("Ogni mese", describeRecurrence(res, "FREQ=MONTHLY;BYMONTHDAY=27"))
        // Piano 3.2: la data di fine si legge, con l'articolo giusto
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Rome"))
        assertEquals("Ogni settimana, fino al 20 marzo 2027", describeRecurrence(res, "FREQ=WEEKLY;UNTIL=20270320T225959Z"))
        assertEquals("Ogni 2 settimane, fino all'8 marzo 2027", describeRecurrence(res, "FREQ=WEEKLY;INTERVAL=2;UNTIL=20270308", allDay = true))
        assertEquals("Ogni anno, fino al 1º gennaio 2030", describeRecurrence(res, "FREQ=YEARLY;UNTIL=20300101", allDay = true))
    }

    @Test fun `date brevi del modulo`() {
        val day = LocalDate.of(2026, 12, 17)
        assertEquals("Gio 17 dic", day.shortLabel())
        assertEquals("17 dic", day.dayMonthLabel())
        assertEquals("Gio 17 dic 2026", day.mediumLabel())
    }

    @Test fun `orari visti da un giorno`() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Rome"))
        val zone = ZoneId.of("Europe/Rome")
        val day = LocalDate.of(2026, 12, 17)
        fun event(fromDay: LocalDate, fromHour: Int, toDay: LocalDate, toHour: Int) = EventInstance(
            eventId = 1, title = "t", location = null, allDay = false, calendarId = 1, color = 0, calendarName = "c",
            recurring = false,
            begin = fromDay.atTime(fromHour, 0).atZone(zone).toInstant().toEpochMilli(),
            end = toDay.atTime(toHour, 0).atZone(zone).toInstant().toEpochMilli(),
        )
        assertEquals("10:00 – 11:00", event(day, 10, day, 11).timeLabel(res, day))
        // Piano 2.7: sotto le 24 ore, nel primo giorno si legge per intero; dal secondo resta "Fino alle"
        assertEquals("22:00 – 02:00", event(day, 22, day.plusDays(1), 2).timeLabel(res, day))
        assertEquals("Fino alle 02:00", event(day, 22, day.plusDays(1), 2).timeLabel(res, day.plusDays(1)))
        // Dalle 24 ore in su resta "Dalle…"
        assertEquals("Dalle 10:00", event(day, 10, day.plusDays(1), 12).timeLabel(res, day))
        assertEquals("Fino alle 02:00", event(day.minusDays(1), 22, day, 2).timeLabel(res, day))
        assertEquals("Tutto il giorno", event(day.minusDays(1), 10, day.plusDays(1), 10).timeLabel(res, day))
    }
}
