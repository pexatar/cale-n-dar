package it.progetti.calendario.ui.event

import android.Manifest
import android.app.Application
import android.content.ContentValues
import android.os.Looper
import android.provider.CalendarContract
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Reminders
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
import org.junit.Assert.assertNull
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

/** Piano 3.5, tutto il percorso con il calendario finto: dal dettaglio "Duplica", al modulo già compilato, a SALVA. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "it-w461dp-h1026dp-night-374dpi")
class DuplicateFlowTest {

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
        fake.calendarAccounts += "famiglia@gmail.com" to "com.google"
        Robolectric.setupContentProvider(FakeCalendarProvider::class.java, CalendarContract.AUTHORITY)
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, "24")
        AppClock.update(app)
        vm = CalendarViewModel(app)
        vm.prefs.lastCalendarId = 1L
    }

    /** Evento delle 9 nel calendario [calendar], con un colore suo e due promemoria. */
    private fun event(id: Long, calendar: Long, rrule: String? = null, access: Int = Calendars.CAL_ACCESS_OWNER) {
        fake.events += id
        fake.rows[id] = ContentValues().apply {
            put(Events.CALENDAR_ID, calendar); put(Events.TITLE, "Corso"); put(Events.ALL_DAY, 0)
            put(Events.EVENT_LOCATION, "Milano"); put(Events.DESCRIPTION, "Portare il libro")
            put(Events.DTSTART, ms(first.atTime(9, 0)))
            if (rrule != null) { put(Events.RRULE, rrule); put(Events.DURATION, "PT3600S") } else put(Events.DTEND, ms(first.atTime(10, 0)))
            put(Events.EVENT_COLOR, 0xFFD50000.toInt()); put(Events.EVENT_COLOR_KEY, "11")
            put(Events.CALENDAR_DISPLAY_NAME, "Personale"); put(Events.CALENDAR_ACCESS_LEVEL, access)
        }
        fake.reminders += FakeCalendarProvider.Saved(id, 30)
        fake.reminders += FakeCalendarProvider.Saved(id, 1440, Reminders.METHOD_EMAIL)
    }

    private fun until(condition: () -> Boolean) = compose.waitUntil(5_000) {
        shadowOf(Looper.getMainLooper()).idle()
        condition()
    }

    private fun waitFor(text: String) = until { compose.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun tap(text: String) { waitFor(text); compose.onNodeWithText(text).performClick(); compose.waitForIdle() }

    /** Dal dettaglio della volta del giorno [day] al modulo della copia. */
    private fun duplicate(id: Long, day: LocalDate) {
        vm.navigate(Screen.Detail(id, ms(day.atTime(9, 0)), ms(day.atTime(10, 0)), allDay = false))
        compose.setContent {
            CalendarioTheme(dark = true) { Surface(color = MaterialTheme.colorScheme.background) { AppRoot(vm) } }
        }
        waitFor("Corso")
        compose.onNodeWithContentDescription("Duplica").performClick()
        waitFor("SALVA")
        waitFor("NUOVO EVENTO")
        until { vm.calendars.value.isNotEmpty() }
        compose.waitForIdle()
    }

    private fun save(): ContentValues {
        tap("SALVA")
        until { vm.currentScreen is Screen.Calendar }
        return fake.rows[100L]!!
    }

    @Test
    fun `evento singolo - nasce una copia uguale e l'originale non cambia`() {
        event(8, calendar = 2)
        val before = ContentValues(fake.rows[8])
        duplicate(8, first)
        assertNull("prima di SALVA non si scrive nulla", fake.lastEvent)
        val copy = save()
        assertEquals(setOf(8L, 100L), fake.events)
        assertEquals("l'originale resta com'era", before, fake.rows[8])
        assertEquals("Corso", copy.getAsString(Events.TITLE))
        assertEquals("Milano", copy.getAsString(Events.EVENT_LOCATION))
        assertEquals("Portare il libro", copy.getAsString(Events.DESCRIPTION))
        assertEquals("stesso calendario, non l'ultimo usato", 2L, copy.getAsLong(Events.CALENDAR_ID))
        assertEquals(ms(first.atTime(9, 0)), copy.getAsLong(Events.DTSTART))
        assertEquals(ms(first.atTime(10, 0)), copy.getAsLong(Events.DTEND))
        assertEquals("11", copy.getAsString(Events.EVENT_COLOR_KEY))
        assertEquals(
            setOf(30 to Reminders.METHOD_ALERT, 1440 to Reminders.METHOD_EMAIL),
            fake.reminders.filter { it.eventId == 100L }.map { it.minutes to it.method }.toSet(),
        )
        assertEquals("il calendario si apre sul giorno della copia", first, vm.selectedDate)
    }

    @Test
    fun `serie - si copia solo la volta aperta, come evento singolo e senza domande`() {
        event(7, calendar = 1, rrule = "FREQ=DAILY")
        val before = ContentValues(fake.rows[7])
        duplicate(7, opened)
        waitFor("Non si ripete")
        val copy = save()
        assertEquals("la serie resta com'era", before, fake.rows[7])
        assertEquals(ms(opened.atTime(9, 0)), copy.getAsLong(Events.DTSTART))
        assertEquals(ms(opened.atTime(10, 0)), copy.getAsLong(Events.DTEND))
        assertNull(copy.getAsString(Events.RRULE))
        assertNull(copy.getAsString(Events.ORIGINAL_ID))
        assertEquals(opened, vm.selectedDate)
    }

    @Test
    fun `sola lettura - si duplica nell'ultimo calendario usato, con il suo colore`() {
        event(9, calendar = 5, access = Calendars.CAL_ACCESS_READ)
        vm.prefs.lastCalendarId = 2L
        duplicate(9, first)
        waitFor("famiglia@gmail.com")
        val copy = save()
        assertEquals(2L, copy.getAsLong(Events.CALENDAR_ID))
        assertNull("il colore vale solo nel suo account", copy.getAsString(Events.EVENT_COLOR_KEY))
        assertNull(copy.getAsInteger(Events.EVENT_COLOR))
    }

    @Test
    fun `chiudendo senza modifiche si torna al dettaglio senza domande e senza copie`() {
        event(9, calendar = 5, access = Calendars.CAL_ACCESS_READ) // il calendario lo sceglie l'app: non e una modifica
        duplicate(9, first)
        compose.onNodeWithContentDescription("Annulla").performClick()
        until { vm.currentScreen is Screen.Detail }
        assertEquals(setOf(9L), fake.events)
    }

    @Test
    fun `chiudendo dopo una modifica si chiede conferma`() {
        event(8, calendar = 1)
        duplicate(8, first)
        compose.onNode(hasSetTextAction() and hasText("Corso")).performTextReplacement("Corso B")
        compose.onNodeWithContentDescription("Annulla").performClick()
        waitFor("ESCI SENZA SALVARE?")
        assertTrue(vm.currentScreen is Screen.Editor)
    }
}
