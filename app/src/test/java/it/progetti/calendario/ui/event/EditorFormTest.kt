package it.progetti.calendario.ui.event

import android.provider.CalendarContract.Reminders
import it.progetti.calendario.R
import it.progetti.calendario.data.EventColor
import it.progetti.calendario.data.EventDetails
import it.progetti.calendario.data.ReminderInfo
import it.progetti.calendario.data.Repeat
import it.progetti.calendario.data.RepeatFreq
import it.progetti.calendario.data.SeriesInfo
import it.progetti.calendario.data.SeriesOnce
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

class EditorFormTest {

    private val day = LocalDate.of(2026, 12, 17)
    private val form = newForm(day, LocalTime.of(21, 0), LocalDateTime.of(2026, 12, 17, 10, 15))

    @Test fun `nuovo evento con ora indicata dura un'ora e ha il promemoria di 10 minuti`() {
        assertEquals(day.atTime(21, 0), form.start)
        assertEquals(day.atTime(22, 0), form.end)
        assertEquals(listOf(DEFAULT_TIMED_REMINDER), form.reminders.map { it.minutes })
    }

    @Test fun `nuovo evento senza ora - oggi la prossima ora piena, altri giorni le 9`() {
        val now = LocalDateTime.of(2026, 12, 17, 10, 15)
        assertEquals(LocalTime.of(11, 0), newForm(day, null, now).start.toLocalTime())
        assertEquals(LocalTime.of(9, 0), newForm(day.plusDays(1), null, now).start.toLocalTime())
    }

    /**
     * Piano 2.1: alle 23:18 e alle 23:46 (orari visti nei collaudi della 1.0.34 e 1.0.35) l'app proponeva
     * la mezzanotte dello STESSO giorno, cioè nel passato. La prossima ora piena è la mezzanotte di domani.
     */
    @Test fun `dopo le 23 la prossima ora piena e' la mezzanotte di domani, non quella passata`() {
        for (minute in listOf(18, 46)) {
            val now = LocalDateTime.of(2026, 12, 17, 23, minute)
            val f = newForm(day, null, now)
            assertEquals(day.plusDays(1).atStartOfDay(), f.start)
            assertEquals(day.plusDays(1).atTime(1, 0), f.end)
            assertTrue("l'inizio non è nel passato", f.start.isAfter(now))
        }
        // Alle 22:30 si comincia alle 23 di oggi e si finisce a mezzanotte, di domani
        val f = newForm(day, null, LocalDateTime.of(2026, 12, 17, 22, 30))
        assertEquals(day.atTime(23, 0), f.start)
        assertEquals(day.plusDays(1).atStartOfDay(), f.end)
    }

    /** Piano 3.5: una volta gia modificata da sola, copiata, e un evento qualunque che si puo far ripetere e spostare di calendario. */
    @Test fun `la copia di una volta modificata da sola non e' piu' legata alla serie`() {
        val once = EventDetails(
            id = 50, calendarId = 3, title = "Speciale", description = "", location = "", allDay = true, start = day.atStartOfDay(), end = day.plusDays(1).atStartOfDay(),
            rrule = null, color = 1, calendarName = "Personale", writable = true, reminders = emptyList(), exception = true, ownColor = EventColor("11", 1),
        )
        val copy = form.copiedFrom(once, null, null)
        assertFalse(copy.exception)
        assertFalse(copy.recurring)
        assertEquals(3L, copy.calendarId)
        assertEquals(EventColor("11", 1), copy.color)
        assertEquals("nessun promemoria: non se ne aggiunge uno", emptyList<ReminderInfo>(), copy.reminders)
        assertEquals(day.plusDays(1).atStartOfDay(), copy.end)
        assertTrue("in modifica invece resta una volta della serie", form.filledWith(once, null, null).exception)
    }

    /** Sul telefono i calendari di solito sono gia caricati: quello scelto dall'app per gli eventi nuovi non va perso. */
    @Test fun `la copia da un calendario di sola lettura resta in quello degli eventi nuovi`() {
        val race = EventDetails(
            id = 9, calendarId = 5, title = "Gara", description = "", location = "", allDay = false, start = day.atTime(14, 0), end = day.atTime(16, 0),
            rrule = null, color = 1, calendarName = "Gare", writable = false, reminders = emptyList(), ownColor = EventColor("11", 1),
        )
        val copy = form.copy(calendarId = 2).copiedFrom(race, null, null)
        assertEquals(2L, copy.calendarId)
        assertEquals(null, copy.color)
        assertEquals(day.atTime(14, 0), copy.start)
    }

    @Test fun `spostando l'inizio la durata resta uguale`() {
        val moved = form.withEnd(day.atTime(23, 30)).withStart(day.plusDays(1).atTime(8, 0))
        assertEquals(day.plusDays(1).atTime(8, 0), moved.start)
        assertEquals(day.plusDays(1).atTime(10, 30), moved.end)
    }

    @Test fun `una fine prima dell'inizio diventa un'ora dopo l'inizio`() {
        assertEquals(day.atTime(22, 0), form.withEnd(day.atTime(20, 0)).end)
    }

    @Test fun `tutto il giorno toglie il promemoria automatico, ma non quelli scelti`() {
        assertTrue(form.withAllDay(true).reminders.isEmpty())
        assertEquals(listOf(DEFAULT_TIMED_REMINDER), form.withAllDay(true).withAllDay(false).reminders.map { it.minutes })
        assertEquals(listOf(10, 30), form.addReminder(30).withAllDay(true).reminders.map { it.minutes })
        // Tolto dall'utente: non torna da solo
        val none = form.removeReminder(form.reminders.single())
        assertTrue(none.withAllDay(true).withAllDay(false).reminders.isEmpty())
    }

    /** Piano 3.1: prima sceglierne uno cancellava tutti gli altri, email comprese. */
    @Test fun `piu promemoria - aggiungere, cambiare e togliere non tocca gli altri`() {
        val email = ReminderInfo(1440, Reminders.METHOD_EMAIL)
        val f = form.copy(reminders = listOf(notification(10), email))
        assertEquals("in ordine, dal piu vicino", listOf(notification(10), notification(60), email), f.addReminder(60).reminders)
        assertEquals("un doppione non si aggiunge", f.reminders, f.addReminder(10).reminders)
        assertEquals("stessa ora ma notifica: non e un doppione dell'email", 3, f.addReminder(1440).reminders.size)
        assertEquals("cambiandola resta email", listOf(notification(10), email.copy(minutes = 2880)), f.changeReminder(email, 2880).reminders)
        assertEquals(listOf(email), f.removeReminder(notification(10)).reminders)
        // Cambiarne uno in un altro che c'e gia: ne resta uno solo
        assertEquals(listOf(notification(30)), form.copy(reminders = listOf(notification(10), notification(30))).changeReminder(notification(10), 30).reminders)
    }

    @Test fun `il menu non propone promemoria che ci sono gia`() {
        val email = ReminderInfo(1440, Reminders.METHOD_EMAIL)
        val list = listOf(notification(10), email)
        assertFalse(10 in list.choices())
        assertTrue("1440 c'e solo come email", 1440 in list.choices())
        assertFalse(1440 in list.choices(changing = email))
        assertTrue("un'email puo andare a 10 minuti", 10 in list.choices(changing = email))
    }

    /** Piano 2.2: si chiede conferma alla chiusura solo se qualcosa che si salverebbe è cambiato. */
    @Test fun `modifiche non salvate - contano i contenuti, non i passaggi`() {
        assertFalse(form.hasChangesFrom(form))
        assertTrue(form.copy(title = "Dentista").hasChangesFrom(form))
        assertFalse("scritto e poi cancellato", form.copy(title = "D").copy(title = "").hasChangesFrom(form))
        assertTrue(form.copy(location = "Milano").hasChangesFrom(form))
        assertTrue(form.copy(description = "nota").hasChangesFrom(form))
        assertTrue(form.copy(calendarId = 7).hasChangesFrom(form))
        assertTrue(form.withStart(day.atTime(8, 0)).hasChangesFrom(form))
        assertTrue(form.withEnd(day.atTime(23, 0)).hasChangesFrom(form))
        assertTrue(form.addReminder(30).hasChangesFrom(form))
        assertTrue(form.withAllDay(true).hasChangesFrom(form))
        assertFalse("tutto il giorno acceso e rispento", form.withAllDay(true).withAllDay(false).hasChangesFrom(form))
    }

    @Test fun `ripetizione - la fine non cade mai prima dell'inizio e si dimentica se non si ripete`() {
        val end = day.plusMonths(3)
        val weekly = form.withRepeat(RepeatFreq.WEEKLY).withUntil(end)
        assertEquals(Repeat(RepeatFreq.WEEKLY, end), weekly.repeat)
        assertEquals("cambiando frequenza la fine resta", Repeat(RepeatFreq.MONTHLY, end), weekly.withRepeat(RepeatFreq.MONTHLY).repeat)
        assertEquals(day, weekly.withUntil(day.minusDays(5)).repeat!!.until)
        val later = end.plusDays(10)
        assertEquals("spostando l'inizio oltre la fine", later, weekly.withStart(later.atTime(9, 0)).repeat!!.until)
        assertEquals(null, weekly.withRepeat(null).repeat)
        assertTrue(weekly.hasChangesFrom(form))
        assertFalse(weekly.withRepeat(null).hasChangesFrom(form))
    }

    /** Piano 3.3: date e orari anche a tutte se la serie si puo spostare, il calendario solo a tutte. */
    @Test fun `serie - a cosa si possono applicare le modifiche`() {
        val both = setOf(SeriesChoice.ONE, SeriesChoice.ALL)
        assertEquals(both, form.copy(title = "Nuovo").addReminder(30).seriesChoicesFrom(form))
        val later = form.withStart(day.atTime(8, 0))
        for (f in listOf(later, form.withEnd(day.atTime(23, 0)), form.withAllDay(true))) assertEquals(both, f.seriesChoicesFrom(form))
        val fixed = form.copy(series = SeriesInfo(plain = false))
        assertEquals("giorni precisi: l'orario si", both, fixed.withStart(day.atTime(8, 0)).seriesChoicesFrom(fixed))
        val otherDay = fixed.withStart(day.plusDays(1).atTime(21, 0))
        assertEquals("il giorno no", setOf(SeriesChoice.ONE), otherDay.seriesChoicesFrom(fixed))
        assertEquals(R.string.series_only_one_days, otherDay.onlyOneReasonFrom(fixed))
        val guests = form.copy(series = SeriesInfo(guests = true, touched = true))
        assertEquals(setOf(SeriesChoice.ONE), guests.withStart(day.atTime(8, 0)).seriesChoicesFrom(guests))
        assertEquals(R.string.series_only_one_guests, guests.withStart(day.atTime(8, 0)).onlyOneReasonFrom(guests))
        assertEquals(setOf(SeriesChoice.ALL), form.copy(calendarId = 7).seriesChoicesFrom(form))
        assertEquals(setOf(SeriesChoice.ALL), later.copy(calendarId = 7).seriesChoicesFrom(form))
        assertTrue(otherDay.copy(calendarId = 7).seriesChoicesFrom(fixed).isEmpty())
    }

    /** Piano 3.3c. */
    @Test fun `serie - da questa in poi`() {
        val info = SeriesInfo(start = 100, modified = true, touched = true, onces = listOf(SeriesOnce(5, 300, true)))
        val opened = form.copy(series = info, occurrence = 200)
        assertEquals(SeriesChoice.entries.toSet(), opened.copy(title = "x").seriesChoicesFrom(opened))
        assertEquals(R.string.series_note_split, opened.nextNote())
        assertEquals("niente di toccato da li in poi", null, opened.copy(occurrence = 400).nextNote())
        val first = opened.copy(occurrence = 100)
        assertEquals("dalla prima no", setOf(SeriesChoice.ONE, SeriesChoice.ALL), first.copy(title = "x").seriesChoicesFrom(first))
        assertEquals("un altro calendario: non per una sola", setOf(SeriesChoice.NEXT, SeriesChoice.ALL), opened.copy(calendarId = 7).seriesChoicesFrom(opened))
    }

    /** Piano 3.4. */
    @Test fun `il colore e una modifica, e si perde cambiando calendario`() {
        val colored = form.copy(calendarId = 1, color = EventColor("11", 0x11))
        assertTrue(colored.hasChangesFrom(colored.copy(color = null)))
        assertEquals(colored, colored.withCalendar(1))
        assertEquals(null, colored.withCalendar(2).color)
        assertEquals(colored.color, colored.toDraft().color)
    }

    /** Piano 3.3d. */
    @Test fun `serie - cambiando la ripetizione`() {
        val info = SeriesInfo(start = 100, onces = emptyList())
        val opened = form.copy(recurring = true, series = info, occurrence = 200, repeat = Repeat(RepeatFreq.DAILY, count = 10))
        val weekly = opened.withRepeat(RepeatFreq.WEEKLY)
        assertEquals("il numero di volte resta", Repeat(RepeatFreq.WEEKLY, count = 10), weekly.repeat)
        assertEquals("mai per una volta sola", setOf(SeriesChoice.NEXT, SeriesChoice.ALL), weekly.seriesChoicesFrom(opened))
        assertEquals(R.string.series_text_repeat, weekly.seriesQuestionFrom(opened))
        assertEquals("con una data le volte non contano piu", Repeat(RepeatFreq.DAILY, day.plusDays(9)), opened.withUntil(day.plusDays(9)).repeat)
        val ending = opened.withUntil(day.plusDays(9))
        assertEquals("spostare la volta aperta oltre la fine non cambia la ripetizione: la fine si sposta con la serie", ending.repeat, ending.withStart(day.plusDays(20).atTime(9, 0)).repeat)
        val guests = opened.copy(series = info.copy(guests = true, touched = true))
        assertTrue(guests.withRepeat(RepeatFreq.WEEKLY).seriesChoicesFrom(guests).isEmpty())
        assertEquals(R.string.editor_error_series_guests, guests.withRepeat(RepeatFreq.WEEKLY).seriesErrorFrom(guests))
    }

    @Test fun `serie in giorni precisi - il giorno e libero solo con una regola nuova`() {
        val fixed = form.copy(recurring = true, series = SeriesInfo(plain = false), repeat = Repeat(RepeatFreq.WEEKLY, base = "FREQ=WEEKLY;BYDAY=MO,WE"))
        val otherDay = fixed.withStart(day.plusDays(1).atTime(21, 0))
        assertEquals(setOf(SeriesChoice.ONE), otherDay.seriesChoicesFrom(fixed))
        assertEquals(setOf(SeriesChoice.ALL), otherDay.withRepeat(RepeatFreq.WEEKLY).seriesChoicesFrom(fixed))
        val both = otherDay.withUntil(day.plusDays(30))
        assertTrue(both.seriesChoicesFrom(fixed).isEmpty())
        assertEquals(R.string.editor_error_series_days, both.seriesErrorFrom(fixed))
    }

    @Test fun `serie - cambiando la fine l'avviso compare solo se una volta resta fuori`() {
        val at = day.plusDays(5).atTime(9, 0).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
        val opened = form.copy(recurring = true, repeat = Repeat(RepeatFreq.DAILY), series = SeriesInfo(modified = true, touched = true, onces = listOf(SeriesOnce(5, at, true))))
        assertEquals(null, opened.withUntil(day.plusDays(9)).seriesNoteFrom(opened))
        assertEquals(R.string.series_note_split, opened.withUntil(day.plusDays(3)).seriesNoteFrom(opened))
        assertEquals(R.string.series_note_split, opened.withRepeat(RepeatFreq.WEEKLY).seriesNoteFrom(opened))
    }

    /** Piano 3.3b, variante B: l'avviso compare solo se la serie ha volte gia modificate da sole. */
    @Test fun `serie - avviso sotto tutte le ripetizioni`() {
        assertEquals(null, form.withStart(day.atTime(8, 0)).seriesNoteFrom(form))
        val onlyDeleted = form.copy(series = SeriesInfo(touched = true))
        assertEquals("solo eliminate: niente da dire", null, onlyDeleted.withStart(day.atTime(8, 0)).seriesNoteFrom(onlyDeleted))
        val modified = form.copy(series = SeriesInfo(modified = true, touched = true))
        assertEquals(R.string.series_note_split, modified.withStart(day.atTime(8, 0)).copy(title = "x").seriesNoteFrom(modified))
        assertEquals(R.string.series_note_texts, modified.copy(title = "x").seriesNoteFrom(modified))
        assertEquals(null, modified.addReminder(30).seriesNoteFrom(modified))
    }

    @Test fun `fine della ripetizione - si propone il giorno d'inizio, poi quella gia scelta`() {
        for (freq in RepeatFreq.entries) assertEquals("$freq: mai un altro mese", day, form.withRepeat(freq).suggestedUntil())
        val end = day.plusDays(40)
        assertEquals(end, form.withRepeat(RepeatFreq.DAILY).withUntil(end).suggestedUntil())
    }

    @Test fun `promemoria aggiunto e poi tolto non e una modifica`() {
        assertFalse(form.addReminder(30).removeReminder(notification(30)).hasChangesFrom(form))
    }
}
