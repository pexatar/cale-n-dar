package it.progetti.calendario.ui.event

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.platform.UriHandler
import androidx.compose.ui.test.click
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performFirstLinkClick
import androidx.compose.ui.test.performTouchInput
import it.progetti.calendario.data.EventDetails
import it.progetti.calendario.data.ReminderInfo
import it.progetti.calendario.ui.Screen
import it.progetti.calendario.ui.theme.CalendarioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

/** Piano 2.5: nel dettaglio un tocco su un link delle note lo apre; sul resto del testo non succede nulla. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "it-w461dp-h1026dp-night-374dpi")
class NotesLinkClickTest {

    @get:Rule val compose = createComposeRule()

    private val opened = mutableListOf<String>()

    @Before
    fun show() {
        val day = LocalDate.of(2026, 12, 22)
        val details = EventDetails(
            id = 5, calendarId = 1, title = "Riunione",
            description = "Ordine del giorno<br><a href=\"https://zoom.us/j/123\">Entra nella riunione</a>",
            location = "", allDay = false, start = day.atTime(10, 0), end = day.atTime(11, 0), rrule = null,
            color = 0xFF4986E7.toInt(), calendarName = "Personale", writable = true, reminders = listOf(ReminderInfo(10, 1)),
        )
        val zone = ZoneId.systemDefault()
        val screen = Screen.Detail(
            eventId = 5, allDay = false,
            begin = details.start.atZone(zone).toInstant().toEpochMilli(), end = details.end.atZone(zone).toInstant().toEpochMilli(),
        )
        val recorder = object : UriHandler {
            override fun openUri(uri: String) { opened += uri }
        }
        compose.setContent {
            CompositionLocalProvider(LocalUriHandler provides recorder) {
                CalendarioTheme(dark = true) {
                    Surface(color = MaterialTheme.colorScheme.background) { EventDetailContent(details, screen, {}, {}, {}, {}, {}) }
                }
            }
        }
    }

    @Test
    fun `toccando il link si apre il suo indirizzo, anche se si vede solo la scritta`() {
        compose.onNodeWithText("Entra nella riunione", substring = true).performFirstLinkClick()
        assertEquals(listOf("https://zoom.us/j/123"), opened)
    }

    @Test
    fun `toccando il testo normale non si apre nulla`() {
        // In alto a sinistra c'è "Ordine del giorno", che non è un link
        compose.onNodeWithText("Ordine del giorno", substring = true).performTouchInput { click(Offset(4f, 4f)) }
        compose.waitForIdle()
        assertTrue(opened.isEmpty())
    }
}
