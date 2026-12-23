package it.progetti.calendario.ui.event

import android.Manifest
import android.app.Application
import android.content.ContentValues
import android.os.Looper
import android.provider.CalendarContract
import android.provider.CalendarContract.Events
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import it.progetti.calendario.data.FakeCalendarProvider
import it.progetti.calendario.ui.AppClock
import it.progetti.calendario.ui.AppRoot
import it.progetti.calendario.ui.CalendarViewModel
import it.progetti.calendario.ui.Screen
import it.progetti.calendario.ui.theme.CalendarioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * Piano 3.3a, tutto il percorso con il calendario finto: dal dettaglio di una volta di una serie al modulo (che si apre
 * su QUELLA volta), a SALVA con la finestra, fino al dettaglio con i dati nuovi.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "it-w461dp-h1026dp-night-374dpi")
class SeriesEditFlowTest {

    // Versione v2: dopo una lettura in sottofondo lo schermo riprende sul filo principale, come sul telefono (la v1 no)
    @get:Rule val compose = createComposeRule()

    private val fake = FakeCalendarProvider
    private lateinit var vm: CalendarViewModel
    private val first = LocalDate.of(2026, 12, 22)
    private val opened = LocalDate.of(2026, 12, 24)

    private fun ms(t: LocalDateTime) = t.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Before
    fun setUp() {
        fake.reset()
        fake.calendarAccounts += "mario.rossi@gmail.com" to "com.google"
        Robolectric.setupContentProvider(FakeCalendarProvider::class.java, CalendarContract.AUTHORITY)
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        // Orologio a 24 ore: un altro test nello stesso processo può averlo lasciato a 12
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, "24")
        AppClock.update(app)
        vm = CalendarViewModel(app)
    }

    private fun event(id: Long, rrule: String?) {
        fake.events += id
        fake.rows[id] = ContentValues().apply {
            put(Events.CALENDAR_ID, 1L); put(Events.TITLE, "Corso"); put(Events.ALL_DAY, 0)
            put(Events.DTSTART, ms(first.atTime(9, 0)))
            if (rrule != null) { put(Events.RRULE, rrule); put(Events.DURATION, "PT3600S") } else put(Events.DTEND, ms(first.atTime(10, 0)))
            put(Events.CALENDAR_DISPLAY_NAME, "Personale"); put(Events.CALENDAR_ACCESS_LEVEL, CalendarContract.Calendars.CAL_ACCESS_OWNER)
        }
    }

    /** Le scritture girano in sottofondo e consegnano l'esito al filo principale: qui va fatto avanzare a mano. */
    private fun until(condition: () -> Boolean) = compose.waitUntil(5_000) {
        shadowOf(Looper.getMainLooper()).idle()
        condition()
    }

    private fun waitFor(text: String) = until { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun tap(text: String) { waitFor(text); compose.onNodeWithText(text).performClick(); compose.waitForIdle() }

    /** Apre il dettaglio della volta del giorno [day]. */
    private fun open(id: Long, day: LocalDate) {
        vm.navigate(Screen.Detail(id, ms(day.atTime(9, 0)), ms(day.atTime(10, 0)), allDay = false))
        compose.setContent {
            CalendarioTheme(dark = true) { Surface(color = MaterialTheme.colorScheme.background) { AppRoot(vm) } }
        }
        waitFor("Corso")
    }

    /** Apre il dettaglio e poi il modulo. */
    private fun edit(id: Long, day: LocalDate) {
        open(id, day)
        compose.onNodeWithContentDescription("Modifica").performClick()
        waitFor("SALVA")
        until { vm.calendars.value.isNotEmpty() }
    }

    private fun retitle(title: String) = compose.onNode(hasSetTextAction() and hasText("Corso")).performTextReplacement(title)

    private fun waitSaved() = until { vm.currentScreen is Screen.Detail }

    @Test
    fun `il modulo si apre sulla volta toccata e solo quella cambia`() {
        event(7, "FREQ=DAILY")
        edit(7, opened)
        waitFor("Gio 24 dic") // non "Mar 22 dic", la prima della serie
        retitle("Corso speciale")
        tap("SALVA")
        tap("SOLO QUESTA VOLTA")
        waitSaved()
        assertEquals("la serie resta com'era", "Corso", fake.rows[7]!!.getAsString(Events.TITLE))
        assertEquals(ms(opened.atTime(9, 0)), fake.lastEvent!!.getAsLong(Events.ORIGINAL_INSTANCE_TIME))
        assertEquals("il dettaglio mostra l'evento nuovo", 100L, (vm.currentScreen as Screen.Detail).eventId)
        waitFor("Corso speciale")
    }

    @Test
    fun `tutte le ripetizioni cambia la serie, annulla torna al modulo`() {
        event(7, "FREQ=DAILY")
        edit(7, opened)
        retitle("Corso B")
        tap("SALVA")
        tap("ANNULLA")
        assertTrue("ancora nel modulo", vm.currentScreen is Screen.Editor)
        assertEquals("Corso", fake.rows[7]!!.getAsString(Events.TITLE))
        tap("SALVA")
        tap("TUTTE LE RIPETIZIONI")
        waitSaved()
        assertEquals("Corso B", fake.rows[7]!!.getAsString(Events.TITLE))
        assertEquals("date e orari della serie non si toccano", ms(first.atTime(9, 0)), fake.rows[7]!!.getAsLong(Events.DTSTART))
        assertEquals(setOf(7L), fake.events)
    }

    private fun moveTo15() {
        tap("09:00")
        compose.onNodeWithContentDescription("15 ore").performClick()
        tap("OK")
        tap("SALVA")
    }

    @Test
    fun `orario cambiato solo a questa volta, il dettaglio lo mostra subito`() {
        event(7, "FREQ=DAILY")
        edit(7, opened)
        moveTo15()
        tap("SOLO QUESTA VOLTA")
        waitSaved()
        assertEquals(ms(opened.atTime(15, 0)), fake.lastEvent!!.getAsLong(Events.DTSTART))
        assertEquals("la serie resta alle 9", ms(first.atTime(9, 0)), fake.rows[7]!!.getAsLong(Events.DTSTART))
        waitFor("15:00 – 16:00")
    }

    /** Piano 3.3b. */
    @Test
    fun `orario cambiato a tutte - la serie si sposta e il dettaglio lo mostra subito`() {
        event(7, "FREQ=DAILY")
        edit(7, opened)
        moveTo15()
        compose.onNodeWithText("Le volte che avevi già modificato da sole diventano eventi separati.").assertDoesNotExist()
        tap("TUTTE LE RIPETIZIONI")
        waitSaved()
        assertEquals(ms(first.atTime(15, 0)), fake.rows[7]!!.getAsLong(Events.DTSTART))
        waitFor("Giovedì 24 dicembre 2026")
        waitFor("15:00 – 16:00")
    }

    /** Piano 3.3d: cambiando ogni quanto, il giorno aperto puo non farne piu parte. */
    @Test
    fun `ogni settimana per tutta la serie - si torna al calendario sulla prima volta`() {
        event(7, "FREQ=DAILY")
        edit(7, opened)
        tap("Ogni giorno")
        tap("Ogni settimana")
        tap("SALVA")
        waitFor("Hai cambiato la ripetizione. Da dove vuoi applicarla?")
        compose.onNodeWithText("SOLO QUESTA VOLTA").assertDoesNotExist()
        tap("TUTTE LE RIPETIZIONI")
        until { vm.currentScreen is Screen.Calendar }
        assertEquals("FREQ=WEEKLY", fake.rows[7]!!.getAsString(Events.RRULE))
        assertEquals(first, vm.selectedDate)
    }

    /** Piano 3.3c. */
    @Test
    fun `da questa in poi - la serie si divide e il dettaglio passa a quella nuova`() {
        event(7, "FREQ=DAILY")
        edit(7, opened)
        moveTo15()
        tap("DA QUESTA IN POI")
        waitSaved()
        assertTrue(fake.rows[7]!!.getAsString(Events.RRULE).startsWith("FREQ=DAILY;UNTIL=20261223"))
        assertEquals(100L, (vm.currentScreen as Screen.Detail).eventId)
        waitFor("15:00 – 16:00")
    }

    @Test
    fun `sulla prima volta da questa in poi non compare`() {
        event(7, "FREQ=DAILY")
        edit(7, first)
        retitle("Corso B")
        tap("SALVA")
        waitFor("TUTTE LE RIPETIZIONI")
        compose.onNodeWithText("DA QUESTA IN POI").assertDoesNotExist()
    }

    @Test
    fun `eliminare da questa in poi, dopo la barra ANNULLA`() {
        event(7, "FREQ=DAILY")
        open(7, opened)
        compose.onNodeWithContentDescription("Elimina").performClick()
        tap("DA QUESTA IN POI")
        assertEquals("durante l'attesa non si tocca nulla", "FREQ=DAILY", fake.rows[7]!!.getAsString(Events.RRULE))
        compose.runOnIdle { vm.commitPendingDeletion() }
        until { fake.rows[7]!!.getAsString(Events.RRULE).startsWith("FREQ=DAILY;UNTIL=20261223") }
    }

    @Test
    fun `serie con una volta modificata - avviso, poi rifatta e il dettaglio passa a quella nuova`() {
        event(7, "FREQ=DAILY")
        fake.events += 50L
        fake.rows[50] = ContentValues(fake.rows[7]).apply {
            remove(Events.RRULE); put(Events.ORIGINAL_ID, 7L); put(Events.TITLE, "Speciale")
            put(Events.DTSTART, ms(first.plusDays(1).atTime(9, 0))); put(Events.ORIGINAL_INSTANCE_TIME, ms(first.plusDays(1).atTime(9, 0)))
        }
        edit(7, opened)
        moveTo15()
        waitFor("Le volte che avevi già modificato da sole diventano eventi separati.")
        tap("TUTTE LE RIPETIZIONI")
        waitSaved()
        assertTrue(7L !in fake.events)
        assertEquals("il dettaglio mostra la serie nuova", 100L, (vm.currentScreen as Screen.Detail).eventId)
        waitFor("15:00 – 16:00")
        assertEquals("Speciale", fake.rows[101]!!.getAsString(Events.TITLE))
    }

    @Test
    fun `senza modifiche SALVA chiude e non scrive nulla`() {
        event(7, "FREQ=DAILY")
        edit(7, opened)
        tap("SALVA")
        waitSaved()
        assertEquals(null, fake.lastEvent)
    }

    /** Difetto trovato il 22/12/2026: dopo una modifica il dettaglio mostrava ancora data e orario di prima. */
    @Test
    fun `evento singolo - dopo la modifica il dettaglio mostra l'orario nuovo, senza domande`() {
        event(8, null)
        edit(8, first)
        tap("09:00")
        compose.onNodeWithContentDescription("15 ore").performClick()
        tap("OK")
        tap("SALVA")
        waitSaved()
        waitFor("15:00 – 16:00")
    }
}
