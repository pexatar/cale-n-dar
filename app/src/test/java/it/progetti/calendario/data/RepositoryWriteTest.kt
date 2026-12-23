package it.progetti.calendario.data

import android.Manifest
import android.app.Application
import android.content.ContentValues
import android.provider.CalendarContract
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Reminders
import it.progetti.calendario.data.FakeCalendarProvider.Saved
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.TimeZone

/**
 * Piano 2.3: ogni scrittura nel calendario restituisce un esito (riuscita, non riuscita, evento sparito)
 * invece di far chiudere l'app o fallire in silenzio; evento e promemoria si scrivono "tutto o niente".
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RepositoryWriteTest {

    private lateinit var repo: CalendarRepository
    private val fake = FakeCalendarProvider

    @Before
    fun setUp() {
        fake.reset()
        Robolectric.setupContentProvider(FakeCalendarProvider::class.java, CalendarContract.AUTHORITY)
        repo = CalendarRepository(ApplicationProvider.getApplicationContext())
    }

    private val tenMinutes = ReminderInfo(10, Reminders.METHOD_ALERT)

    private fun draft(vararg reminders: ReminderInfo = arrayOf(tenMinutes)) = draft(reminders.toList())

    private fun draft(reminders: List<ReminderInfo>) = EventDraft(
        calendarId = 1, title = "Dentista", description = "", location = "", allDay = false,
        start = LocalDateTime.of(2026, 12, 22, 9, 0), end = LocalDateTime.of(2026, 12, 22, 10, 0),
        reminders = reminders,
    )

    /** Lo stesso evento, due ore dopo. */
    private fun later(d: EventDraft) = d.copy(start = d.start.plusHours(2), end = d.end.plusHours(2))

    // --- Creazione ---

    @Test
    fun `creare un evento scrive evento e promemoria in una sola operazione`() = runBlocking {
        assertEquals(WriteResult.DONE, repo.insertEvent(draft()))
        assertEquals(1, fake.events.size)
        assertEquals(listOf(Saved(fake.events.single(), 10)), fake.reminders)
        assertEquals(1, fake.batches)
    }

    @Test
    fun `se il promemoria non si scrive non resta un evento a meta`() = runBlocking {
        fake.failReminderInsert = true
        assertEquals(WriteResult.FAILED, repo.insertEvent(draft()))
        assertTrue("nessun evento senza promemoria (ripremendo SALVA sarebbe un doppione)", fake.events.isEmpty())
    }

    @Test
    fun `un errore del calendario diventa un esito, non una chiusura dell'app`() = runBlocking {
        fake.failEventInsert = true
        assertEquals(WriteResult.FAILED, repo.insertEvent(draft()))
        assertTrue(fake.events.isEmpty())
    }

    // --- Modifica ---

    @Test
    fun `modificare un evento riscrive il promemoria solo se richiesto`() = runBlocking {
        fake.events += 7L
        fake.reminders += Saved(7, 10)
        assertEquals(WriteResult.DONE, repo.updateEvent(7, draft().copy(title = "Nuovo"), draft(), recurring = false))
        assertEquals(listOf(Saved(7, 10)), fake.reminders)
        assertEquals(WriteResult.DONE, repo.updateEvent(7, draft(ReminderInfo(30, Reminders.METHOD_ALERT)), draft(), recurring = false))
        assertEquals(listOf(Saved(7, 30)), fake.reminders)
    }

    @Test
    fun `modificare un evento eliminato altrove dice che non esiste piu`() = runBlocking {
        assertEquals(WriteResult.GONE, repo.updateEvent(7, draft(), draft(emptyList()), recurring = false))
        assertTrue("nessun promemoria orfano", fake.reminders.isEmpty())
        assertEquals(WriteResult.GONE, repo.updateEvent(7, draft().copy(title = "Nuovo"), draft(), recurring = false))
    }

    @Test
    fun `modifica non riuscita su un evento che esiste`() = runBlocking {
        fake.events += 7L
        fake.failUpdate = true
        assertEquals(WriteResult.FAILED, repo.updateEvent(7, draft().copy(title = "Nuovo"), draft(), recurring = false))
    }

    /** Piano 3.1: si salvano tutti i promemoria e quelli via email restano email. */
    @Test
    fun `piu promemoria si salvano tutti, le email restano email`() = runBlocking {
        val three = listOf(tenMinutes, ReminderInfo(60, Reminders.METHOD_ALERT), ReminderInfo(1440, Reminders.METHOD_EMAIL))
        assertEquals(WriteResult.DONE, repo.insertEvent(draft(three)))
        val id = fake.events.single()
        val saved = listOf(Saved(id, 10), Saved(id, 60), Saved(id, 1440, Reminders.METHOD_EMAIL))
        assertEquals(saved, fake.reminders)
        assertEquals("tutto in una sola operazione", 1, fake.batches)
        // Ne tolgo uno: gli altri due restano, email compresa
        assertEquals(WriteResult.DONE, repo.updateEvent(id, draft(three.drop(1)), draft(three), recurring = false))
        assertEquals(saved.drop(1), fake.reminders)
        // Li tolgo tutti
        assertEquals(WriteResult.DONE, repo.updateEvent(id, draft(emptyList()), draft(three.drop(1)), recurring = false))
        assertTrue(fake.reminders.isEmpty())
    }

    // --- Solo ciò che è cambiato (piano 2.9) ---

    private fun written() = fake.lastEvent!!.keySet()

    @Test
    fun `di un evento che esiste si scrive solo cio che e cambiato`() = runBlocking {
        fake.events += 7L
        assertEquals(WriteResult.DONE, repo.updateEvent(7, draft().copy(title = "Nuovo"), draft(), recurring = false))
        assertEquals("solo il titolo", setOf(Events.TITLE), written())
        assertEquals(WriteResult.DONE, repo.updateEvent(7, draft().copy(location = "Milano"), draft(), recurring = true))
        assertEquals("anche per tutta la serie", setOf(Events.EVENT_LOCATION), written())
        assertEquals(WriteResult.DONE, repo.updateEvent(7, draft().copy(calendarId = 2), draft(), recurring = false))
        assertEquals(setOf(Events.CALENDAR_ID), written())
    }

    @Test
    fun `spostando un evento il suo fuso resta, con tutto il giorno o una ripetizione no`() = runBlocking {
        fake.events += 7L
        assertEquals(WriteResult.DONE, repo.updateEvent(7, later(draft()), draft(), recurring = false))
        assertEquals(setOf(Events.DTSTART, Events.DTEND, Events.ALL_DAY), written())
        assertEquals(WriteResult.DONE, repo.updateEvent(7, draft().copy(allDay = true), draft(), recurring = false))
        assertEquals("UTC", fake.lastEvent!!.getAsString(Events.EVENT_TIMEZONE))
        assertEquals(WriteResult.DONE, repo.updateEvent(7, draft().copy(repeat = Repeat(RepeatFreq.DAILY)), draft(), recurring = false))
        assertTrue(Events.EVENT_TIMEZONE in written())
    }

    @Test
    fun `cambiando solo i promemoria l'evento non si riscrive`() = runBlocking {
        fake.events += 7L
        assertEquals(WriteResult.DONE, repo.updateEvent(7, draft(ReminderInfo(30, Reminders.METHOD_ALERT)), draft(), recurring = false))
        assertEquals(null, fake.lastEvent)
        assertEquals(listOf(Saved(7, 30)), fake.reminders)
    }

    @Test
    fun `un evento nuovo e confermato e con l'elenco degli invitati completo`() = runBlocking {
        assertEquals(WriteResult.DONE, repo.insertEvent(draft()))
        assertEquals(Events.STATUS_CONFIRMED, fake.lastEvent!!.getAsInteger(Events.STATUS))
        assertEquals(1, fake.lastEvent!!.getAsInteger(Events.HAS_ATTENDEE_DATA))
    }

    // --- Ripetizione (piano 3.2) ---

    @Test
    fun `un evento che si ripete ha regola e durata al posto della fine`() = runBlocking {
        val weekly = draft().copy(repeat = Repeat(RepeatFreq.WEEKLY))
        assertEquals(WriteResult.DONE, repo.insertEvent(weekly))
        with(fake.lastEvent!!) {
            assertEquals("FREQ=WEEKLY", getAsString(Events.RRULE))
            assertEquals("PT3600S", getAsString(Events.DURATION))
            assertTrue("la fine va azzerata, non dimenticata", containsKey(Events.DTEND) && get(Events.DTEND) == null)
        }
        // Tutto il giorno, due giorni (22 e 23)
        val days = weekly.copy(allDay = true, end = LocalDateTime.of(2026, 12, 23, 0, 0))
        assertEquals(WriteResult.DONE, repo.insertEvent(days))
        assertEquals("P2D", fake.lastEvent!!.getAsString(Events.DURATION))
        // Un evento gia esistente che inizia a ripetersi
        fake.events += 7L
        assertEquals(WriteResult.DONE, repo.updateEvent(7, weekly, draft(), recurring = false))
        assertEquals("FREQ=WEEKLY", fake.lastEvent!!.getAsString(Events.RRULE))
    }

    @Test
    fun `un evento singolo ha la fine e nessuna regola`() = runBlocking {
        assertEquals(WriteResult.DONE, repo.insertEvent(draft()))
        with(fake.lastEvent!!) {
            assertEquals(3_600_000L, getAsLong(Events.DTEND) - getAsLong(Events.DTSTART))
            assertTrue(!containsKey(Events.RRULE) && !containsKey(Events.DURATION))
        }
    }

    // --- Solo una volta di una serie (piano 3.3a) ---

    private val begin = 1_800_000_000_000L

    private fun series() {
        fake.events += 7L
        fake.rows[7] = ContentValues().apply { put(Events.RRULE, "FREQ=DAILY"); put(Events.DTSTART, 1L); put(Events.CALENDAR_ID, 1L) }
        fake.reminders += Saved(7, 10)
    }

    @Test
    fun `una volta sola - la serie non si tocca e data e orari restano i suoi`() = runBlocking {
        series()
        val before = ContentValues(fake.rows[7])
        var created = 0L
        assertEquals(WriteResult.DONE, repo.updateOccurrence(7, begin, draft().copy(title = "Speciale"), draft()) { created = it })
        assertEquals("la serie e intatta", before, fake.rows[7])
        with(fake.lastEvent!!) {
            assertEquals(begin, getAsLong(Events.ORIGINAL_INSTANCE_TIME))
            assertEquals("Speciale", getAsString(Events.TITLE))
            assertEquals("senza, Android la segna provvisoria", Events.STATUS_CONFIRMED, getAsInteger(Events.STATUS))
            assertTrue("solo cio che e cambiato", listOf(Events.DESCRIPTION, Events.EVENT_LOCATION, Events.DTSTART, Events.DURATION, Events.ALL_DAY, Events.EVENT_TIMEZONE, Events.RRULE).none { containsKey(it) })
        }
        assertEquals("promemoria copiati dalla serie, senza doppioni", listOf(Saved(7, 10), Saved(created, 10)), fake.reminders)
        assertEquals(7L, fake.rows[created]!!.getAsLong(Events.ORIGINAL_ID))
    }

    @Test
    fun `una volta sola - orario e promemoria nuovi in una sola operazione`() = runBlocking {
        series()
        var created = 0L
        val moved = later(draft(ReminderInfo(30, Reminders.METHOD_ALERT)))
        assertEquals(WriteResult.DONE, repo.updateOccurrence(7, begin, moved, draft()) { created = it })
        assertEquals(moved.beginEnd().first, fake.lastEvent!!.getAsLong(Events.DTSTART))
        assertEquals("PT3600S", fake.lastEvent!!.getAsString(Events.DURATION))
        assertFalse("il fuso della serie resta il suo", fake.lastEvent!!.containsKey(Events.EVENT_TIMEZONE))
        assertEquals("quelli della serie restano, le copie si sostituiscono", listOf(Saved(7, 10), Saved(created, 30)), fake.reminders)
        assertEquals(1, fake.batches)
        // Tutto il giorno, due giorni
        val days = moved.copy(allDay = true, end = LocalDateTime.of(2026, 12, 23, 0, 0))
        assertEquals(WriteResult.DONE, repo.updateOccurrence(7, begin, days, draft()))
        assertEquals("P2D", fake.lastEvent!!.getAsString(Events.DURATION))
        assertEquals("UTC", fake.lastEvent!!.getAsString(Events.EVENT_TIMEZONE))
    }

    @Test
    fun `una volta sola - se non riesce non resta nulla a meta`() = runBlocking {
        series()
        fake.failReminderInsert = true
        assertEquals(WriteResult.FAILED, repo.updateOccurrence(7, begin, later(draft()), draft(emptyList())))
        assertEquals(setOf(7L), fake.events)
        assertEquals(listOf(Saved(7, 10)), fake.reminders)
        assertEquals(WriteResult.GONE, repo.updateOccurrence(9, begin, later(draft()), draft()))
    }

    @Test
    fun `una volta gia modificata si riconosce, e eliminandola si annulla`() = runBlocking {
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        series()
        var created = 0L
        repo.updateOccurrence(7, begin, later(draft()), draft()) { created = it }
        val details = repo.loadEvent(created)!!
        assertTrue(details.exception && !details.repeats)
        with(repo.loadEvent(7)!!) { assertTrue(repeats && !exception) }
        assertEquals(WriteResult.DONE, repo.deleteEvent(created))
        assertTrue("cancellata, Android rimetterebbe quella originale", created in fake.events)
        assertEquals(Events.STATUS_CANCELED, fake.rows[created]!!.getAsInteger(Events.STATUS))
    }

    // --- Tutta la serie, date e orari (piano 3.3b) ---

    private fun at(day: Int, hour: Int) = LocalDateTime.of(2026, 12, day, hour, 0)
    private fun ms(t: LocalDateTime) = t.atZone(ZoneId.of("Europe/Rome")).toInstant().toEpochMilli()

    /** Ogni giorno dal 22 al 25 alle 9; la volta aperta nel modulo e quella del 24. */
    private val yellow = EventColor("5", 0x55)
    private val opened = draft().copy(start = at(24, 9), end = at(24, 10), color = yellow)
    private val moved = opened.copy(start = at(24, 15), end = at(24, 17))

    private fun daily() {
        TimeZone.setDefault(TimeZone.getTimeZone("Europe/Rome"))
        shadowOf(ApplicationProvider.getApplicationContext<Application>())
            .grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        fake.events += 7L
        fake.rows[7] = ContentValues().apply {
            put(Events.RRULE, "FREQ=DAILY;UNTIL=20261225T225959Z"); put(Events.DTSTART, ms(at(22, 9))); put(Events.DURATION, "PT3600S")
            put(Events.ALL_DAY, 0); put(Events.EVENT_TIMEZONE, "Europe/Rome"); put(Events.CALENDAR_ID, 1L); put(Events.TITLE, "Dentista")
            put(Events.EVENT_COLOR_KEY, yellow.key); put(Events.EVENT_COLOR, yellow.color)
        }
        fake.reminders += Saved(7, 10)
    }

    @Test
    fun `serie mai toccata - si sposta lo stesso evento`() = runBlocking {
        daily()
        var created = 0L
        assertEquals(WriteResult.DONE, repo.moveSeries(7, moved, opened) { created = it })
        assertEquals("nessuna serie nuova", 0L to setOf(7L), created to fake.events.toSet())
        with(fake.rows[7]!!) {
            assertEquals("dalla prima volta, non da quella aperta", ms(at(22, 15)), getAsLong(Events.DTSTART))
            assertEquals("PT7200S", getAsString(Events.DURATION))
            assertEquals("FREQ=DAILY;UNTIL=20261225T225959Z", getAsString(Events.RRULE))
            assertFalse(containsKey(Events.EXDATE))
        }
        assertFalse("il titolo non e cambiato", fake.lastEvent!!.containsKey(Events.TITLE))
        assertEquals(listOf(Saved(7, 10)), fake.reminders)
    }

    @Test
    fun `serie toccata - rifatta, eliminate escluse e modificate a parte`() = runBlocking {
        daily()
        repo.deleteOccurrence(7, ms(at(23, 9)))
        val special = opened.copy(title = "Speciale", start = at(25, 9), end = at(25, 10))
        var once = 0L
        repo.updateOccurrence(7, ms(at(25, 9)), special, special.copy(title = "Dentista")) { once = it }
        with(repo.loadEvent(7)!!.series) { assertTrue(modified && touched && plain && movable && !guests) }

        var created = 0L
        fake.batches = 0
        assertEquals(WriteResult.DONE, repo.moveSeries(7, moved, opened) { created = it })
        assertEquals("tutto o niente", 1, fake.batches)
        assertFalse("la vecchia serie non c'e piu", 7L in fake.events)
        with(fake.rows[created]!!) {
            assertEquals(ms(at(22, 15)), getAsLong(Events.DTSTART))
            assertEquals("Europe/Rome;20261223T150000,20261225T150000", getAsString(Events.EXDATE))
            assertEquals("Dentista", getAsString(Events.TITLE))
            assertEquals("il colore resta", "5", getAsString(Events.EVENT_COLOR_KEY))
        }
        val apart = fake.events.single { it != created && it != once }
        with(fake.rows[apart]!!) {
            assertEquals("Speciale", getAsString(Events.TITLE))
            assertEquals(ms(at(25, 15)), getAsLong(Events.DTSTART))
            assertEquals(ms(at(25, 17)), getAsLong(Events.DTEND))
            assertFalse("non piu legata alla serie", containsKey(Events.ORIGINAL_ID) || containsKey(Events.RRULE))
        }
        assertEquals(listOf(Saved(created, 10), Saved(apart, 10)), fake.reminders.filter { it.eventId in listOf(created, apart) })
    }

    @Test
    fun `serie rifatta - se qualcosa non riesce resta tutto com'era`() = runBlocking {
        daily()
        repo.deleteOccurrence(7, ms(at(23, 9)))
        val before = ContentValues(fake.rows[7])
        fake.failDelete = true
        assertEquals(WriteResult.FAILED, repo.moveSeries(7, moved, opened))
        assertEquals(setOf(7L), fake.events)
        assertEquals(before, fake.rows[7])
        assertEquals(listOf(Saved(7, 10)), fake.reminders)
    }

    @Test
    fun `serie toccata con invitati, o in giorni precisi, non si sposta`() = runBlocking {
        daily()
        fake.attendees[7] = 2
        assertEquals("nessuna volta toccata: si puo", WriteResult.DONE, repo.moveSeries(7, moved, opened))
        repo.deleteOccurrence(7, ms(at(23, 15)))
        assertEquals(WriteResult.FAILED, repo.moveSeries(7, moved, opened))
        fake.reset(); daily()
        fake.rows[7]!!.put(Events.RRULE, "FREQ=WEEKLY;BYDAY=TU,TH")
        assertEquals(WriteResult.FAILED, repo.moveSeries(7, moved.copy(start = at(25, 9), end = at(25, 10)), opened))
        assertEquals("solo l'orario si", WriteResult.DONE, repo.moveSeries(7, moved, opened))
        assertEquals(WriteResult.GONE, repo.moveSeries(9, moved, opened))
    }

    // --- Da questa in poi (piano 3.3c) ---

    private fun row(id: Long) = fake.rows[id]!!
    private val until23 = "FREQ=DAILY;UNTIL=20261223T225959Z"
    private val until25 = "FREQ=DAILY;UNTIL=20261225T225959Z"

    @Test
    fun `da questa in poi - la vecchia finisce il giorno prima, la nuova parte da li`() = runBlocking {
        daily()
        var created = 0L
        fake.batches = 0
        assertEquals(WriteResult.DONE, repo.splitSeries(7, ms(at(24, 9)), moved.copy(title = "Nuovo"), opened) { created = it })
        assertEquals("tutto o niente", 1, fake.batches)
        assertEquals(setOf(7L, created), fake.events)
        assertEquals(until23, row(7).getAsString(Events.RRULE))
        assertEquals("della vecchia cambia solo la fine", ms(at(22, 9)) to "Dentista", row(7).getAsLong(Events.DTSTART) to row(7).getAsString(Events.TITLE))
        assertEquals(ms(at(24, 15)), row(created).getAsLong(Events.DTSTART))
        assertEquals(until25, row(created).getAsString(Events.RRULE))
        assertEquals("Nuovo", row(created).getAsString(Events.TITLE))
        assertEquals(listOf(Saved(7, 10), Saved(created, 10)), fake.reminders)
    }

    /** 22 normale, 23 modificata e spostata alle 11, 24 da tagliare, 25 modificata. */
    private suspend fun touchedBothSides() {
        daily()
        val early = opened.copy(title = "Prima", start = at(23, 11), end = at(23, 12))
        repo.updateOccurrence(7, ms(at(23, 9)), early, opened.copy(start = at(23, 9), end = at(23, 10)))
        val late = opened.copy(title = "Dopo", start = at(25, 9), end = at(25, 10))
        repo.updateOccurrence(7, ms(at(25, 9)), late, late.copy(title = "Dentista"))
        // Android mette la fine; il calendario finto no
        row(100).put(Events.DTEND, ms(at(23, 12))); row(101).put(Events.DTEND, ms(at(25, 10)))
    }

    @Test
    fun `da questa in poi con volte toccate dopo - si rifanno le due meta, prima del taglio niente si muove`() = runBlocking {
        touchedBothSides()
        assertEquals(WriteResult.DONE, repo.splitSeries(7, ms(at(24, 9)), moved, opened))
        assertFalse(7L in fake.events)
        // Dopo le due volte gia toccate (100 e 101): serie nuova, "Dopo", prima meta, "Prima"
        val (tail, after, head, before) = (102L..105L).toList()
        assertEquals(ms(at(24, 15)) to "Europe/Rome;20261225T150000", row(tail).getAsLong(Events.DTSTART) to row(tail).getAsString(Events.EXDATE))
        assertEquals("Dopo" to ms(at(25, 15)), row(after).getAsString(Events.TITLE) to row(after).getAsLong(Events.DTSTART))
        assertEquals(until23, row(head).getAsString(Events.RRULE))
        assertEquals(ms(at(22, 9)) to "Europe/Rome;20261223T090000", row(head).getAsLong(Events.DTSTART) to row(head).getAsString(Events.EXDATE))
        assertEquals("tiene il suo orario", listOf(ms(at(23, 11)), ms(at(23, 12))), listOf(Events.DTSTART, Events.DTEND).map { row(before).getAsLong(it) })
        assertEquals("Prima", row(before).getAsString(Events.TITLE))
    }

    @Test
    fun `da questa in poi cambiando solo il titolo - le volte modificate tengono orario e titolo`() = runBlocking {
        touchedBothSides()
        row(101).put(Events.DTSTART, ms(at(25, 18))); row(101).put(Events.DTEND, ms(at(25, 19)))
        assertEquals(WriteResult.DONE, repo.splitSeries(7, ms(at(24, 9)), opened.copy(title = "Nuovo"), opened))
        assertEquals("Nuovo", row(102).getAsString(Events.TITLE))
        assertEquals("Dopo" to ms(at(25, 18)), row(103).getAsString(Events.TITLE) to row(103).getAsLong(Events.DTSTART))
    }

    @Test
    fun `da questa in poi - non dalla prima, non con invitati, e se non riesce resta tutto com'era`() = runBlocking {
        daily()
        assertEquals(WriteResult.FAILED, repo.splitSeries(7, ms(at(22, 9)), moved, opened))
        fake.attendees[7] = 2
        assertEquals(WriteResult.FAILED, repo.splitSeries(7, ms(at(24, 9)), moved, opened))
        assertEquals(WriteResult.FAILED, repo.deleteFrom(7, ms(at(24, 9))))
        fake.attendees.clear()
        fake.failUpdate = true
        assertEquals(WriteResult.FAILED, repo.splitSeries(7, ms(at(24, 9)), moved, opened))
        assertEquals(setOf(7L), fake.events)
        assertEquals(until25, row(7).getAsString(Events.RRULE))
    }

    @Test
    fun `eliminare da questa in poi`() = runBlocking {
        daily()
        assertEquals(WriteResult.DONE, repo.deleteFrom(7, ms(at(24, 9))))
        assertEquals(setOf(7L), fake.events)
        assertEquals(until23, row(7).getAsString(Events.RRULE))
        assertEquals("dalla prima: tutta la serie", WriteResult.DONE, repo.deleteFrom(7, ms(at(22, 9))))
        assertTrue(fake.events.isEmpty())
        assertEquals(WriteResult.GONE, repo.deleteFrom(7, ms(at(24, 9))))
    }

    @Test
    fun `eliminare da questa in poi con volte toccate - quelle dopo non rinascono`() = runBlocking {
        touchedBothSides()
        assertEquals(WriteResult.DONE, repo.deleteFrom(7, ms(at(24, 9))))
        val created = fake.events.filter { it > 101 }
        assertEquals(listOf("Dentista", "Prima"), created.map { row(it).getAsString(Events.TITLE) })
        assertEquals(until23, row(created.first()).getAsString(Events.RRULE))
        assertEquals("e il colore anche", yellow, repo.loadEvent(created.first())!!.ownColor)
        assertEquals("i promemoria della serie restano", listOf(10, 10), fake.reminders.filter { it.eventId in created }.map { it.minutes })
    }

    @Test
    fun `una serie per N volte si taglia con la data dell'ultima`() = runBlocking {
        daily()
        row(7).put(Events.RRULE, "FREQ=DAILY;COUNT=4"); row(7).put(Events.LAST_DATE, ms(at(25, 10)))
        assertEquals(WriteResult.DONE, repo.splitSeries(7, ms(at(24, 9)), moved, opened))
        assertEquals(until23 to until25, row(7).getAsString(Events.RRULE) to row(100).getAsString(Events.RRULE))
    }

    // --- Ripetizione di una serie (piano 3.3d) ---

    private val daily25 = Repeat(RepeatFreq.DAILY, LocalDate.of(2026, 12, 25))

    @Test
    fun `cambiare ogni quanto si ripete, a tutte e da una in poi`() = runBlocking {
        daily()
        val before = repo.loadEvent(7)!!.let { opened.copy(repeat = it.repeat) }
        assertEquals(daily25, before.repeat)
        val weekly = before.copy(repeat = Repeat(RepeatFreq.WEEKLY))
        assertEquals(WriteResult.DONE, repo.moveSeries(7, weekly, before))
        assertEquals("solo la regola", setOf(Events.RRULE), written())
        assertEquals("FREQ=WEEKLY", row(7).getAsString(Events.RRULE))

        fake.reset(); daily()
        var created = 0L
        assertEquals(WriteResult.DONE, repo.splitSeries(7, ms(at(24, 9)), weekly, before) { created = it })
        assertEquals(until23 to "FREQ=WEEKLY", row(7).getAsString(Events.RRULE) to row(created).getAsString(Events.RRULE))
        assertEquals(ms(at(24, 9)), row(created).getAsLong(Events.DTSTART))
    }

    @Test
    fun `cambiando solo la fine le volte toccate restano legate, se non finiscono fuori`() = runBlocking {
        touchedBothSides()
        val before = opened.copy(repeat = daily25)
        assertEquals("piu lunga", WriteResult.DONE, repo.moveSeries(7, before.copy(repeat = Repeat(RepeatFreq.DAILY)), before))
        assertEquals("FREQ=DAILY" to setOf(7L, 100L, 101L), row(7).getAsString(Events.RRULE) to fake.events.toSet())
        // Fino al 24: la volta modificata del 25 resterebbe orfana, quindi la serie si rifa
        val forever = opened.copy(repeat = Repeat(RepeatFreq.DAILY))
        assertEquals(WriteResult.DONE, repo.moveSeries(7, forever.copy(repeat = Repeat(RepeatFreq.DAILY, LocalDate.of(2026, 12, 24))), forever))
        assertFalse(7L in fake.events)
        assertEquals(listOf("Dentista", "Prima", "Dopo"), (102L..104L).map { row(it).getAsString(Events.TITLE) })
        assertEquals("tiene il suo orario", ms(at(23, 11)), row(103).getAsLong(Events.DTSTART))
    }

    @Test
    fun `cambiando ogni quanto, una serie toccata si rifa`() = runBlocking {
        touchedBothSides()
        val before = opened.copy(repeat = daily25)
        assertEquals(WriteResult.DONE, repo.moveSeries(7, before.copy(repeat = Repeat(RepeatFreq.WEEKLY)), before))
        assertFalse(7L in fake.events)
        assertEquals("FREQ=WEEKLY", row(102).getAsString(Events.RRULE))
    }

    // --- Colore dell'evento (piano 3.4) ---

    private val red = EventColor("11", 0x11)
    private fun colorOf(id: Long) = row(id).let { it.getAsString(Events.EVENT_COLOR_KEY) to it.getAsInteger(Events.EVENT_COLOR) }

    @Test
    fun `il colore si scrive con il suo codice, e si toglie azzerandoli tutti e due`() = runBlocking {
        assertEquals(WriteResult.DONE, repo.insertEvent(draft().copy(color = red)))
        assertEquals("11" to 0x11, colorOf(100))
        assertEquals(WriteResult.DONE, repo.updateEvent(100, draft().copy(color = yellow), draft().copy(color = red), recurring = false))
        assertEquals("solo il colore", setOf(Events.EVENT_COLOR_KEY, Events.EVENT_COLOR), written())
        assertEquals("5" to 0x55, colorOf(100))
        assertEquals(WriteResult.DONE, repo.updateEvent(100, draft(), draft().copy(color = yellow), recurring = false))
        assertEquals("di nuovo quello del calendario", null to null, colorOf(100))
        assertEquals(2, written().size)
        assertEquals(WriteResult.DONE, repo.insertEvent(draft()))
        assertFalse(Events.EVENT_COLOR in written())
    }

    @Test
    fun `il colore si rilegge, e il colore di una volta sola`() = runBlocking {
        daily()
        assertEquals(yellow, repo.loadEvent(7)!!.ownColor)
        assertEquals(WriteResult.DONE, repo.updateOccurrence(7, ms(at(24, 9)), opened.copy(color = red), opened))
        assertEquals("codice e colore: qui Android non lo ricava da se", "11" to 0x11, colorOf(100))
        assertEquals("la serie resta gialla", "5" to 0x55, colorOf(7))
        assertEquals(null, repo.run { insertEvent(draft()); loadEvent(101)!!.ownColor })
    }

    @Test
    fun `rifacendo una serie ogni volta tiene il colore scelto apposta`() = runBlocking {
        touchedBothSides()
        row(101).put(Events.EVENT_COLOR_KEY, red.key); row(101).put(Events.EVENT_COLOR, red.color)
        val green = EventColor("2", 0x22)
        assertEquals(WriteResult.DONE, repo.splitSeries(7, ms(at(24, 9)), moved.copy(color = green), opened))
        assertEquals("la parte nuova", "2" to 0x22, colorOf(102))
        assertEquals("quella colorata apposta", "11" to 0x11, colorOf(103))
        assertEquals("prima del taglio niente cambia", listOf("5" to 0x55, "5" to 0x55), listOf(colorOf(104), colorOf(105)))
    }

    @Test
    fun `in un altro calendario i colori scelti non seguono`() = runBlocking {
        touchedBothSides()
        row(101).put(Events.EVENT_COLOR_KEY, red.key); row(101).put(Events.EVENT_COLOR, red.color)
        assertEquals(WriteResult.DONE, repo.moveSeries(7, moved.copy(calendarId = 2, color = null), opened))
        assertTrue(listOf(102L, 103L, 104L).all { colorOf(it) == (null to null) })
    }

    // --- Eliminazione ---

    @Test
    fun `eliminare - riuscita, gia sparito, non riuscita`() = runBlocking {
        fake.events += 7L
        assertEquals(WriteResult.DONE, repo.deleteEvent(7))
        assertTrue(fake.events.isEmpty())
        assertEquals(WriteResult.GONE, repo.deleteEvent(7))
        fake.events += 8L
        fake.failDelete = true
        assertEquals(WriteResult.FAILED, repo.deleteEvent(8))
        assertEquals(setOf(8L), fake.events)
    }

    @Test
    fun `eliminare una sola volta di un evento ricorrente`() = runBlocking {
        fake.events += 7L
        assertEquals(WriteResult.DONE, repo.deleteOccurrence(7, 1_000L))
        assertEquals(listOf(7L), fake.cancelled)
        assertEquals(WriteResult.GONE, repo.deleteOccurrence(9, 1_000L))
    }
}
