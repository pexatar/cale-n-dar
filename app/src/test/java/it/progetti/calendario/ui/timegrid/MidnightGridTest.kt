package it.progetti.calendario.ui.timegrid

import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.unit.dp
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.ui.theme.CalendarioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.ZoneId

/**
 * Piano 2.7: nella Settimana un evento 23:30-00:30 sta nella griglia delle ore di tutti e due i giorni (23:30-24:00 e
 * 00:00-00:30); la fascia "tutto il giorno" resta per i veri "tutto il giorno" e gli eventi di 24 ore o più.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "it-w461dp-h1026dp-night-374dpi")
class MidnightGridTest {

    @get:Rule val compose = createComposeRule()

    private val zone = ZoneId.systemDefault()
    private val monday = LocalDate.of(2026, 12, 21)

    private fun timed(title: String, from: LocalDate, fromH: Int, fromM: Int, to: LocalDate, toH: Int, toM: Int) = EventInstance(
        eventId = title.hashCode().toLong(), title = title, location = null, allDay = false, calendarId = 1, color = 0xFF4986E7.toInt(),
        calendarName = "Personale", recurring = false,
        begin = from.atTime(fromH, fromM).atZone(zone).toInstant().toEpochMilli(),
        end = to.atTime(toH, toM).atZone(zone).toInstant().toEpochMilli(),
    )

    private fun show(events: List<EventInstance>) {
        compose.setContent {
            CalendarioTheme(dark = true) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    TimeGridPage(
                        days = listOf(monday, monday.plusDays(1)), today = monday, selected = monday, events = events,
                        scroll = rememberScrollState(), bottomSpace = 0.dp, onDayClick = {}, onOpenEvent = {}, onCreate = { _, _ -> },
                    )
                }
            }
        }
    }

    @Test
    fun `evento breve oltre la mezzanotte nella griglia di tutti e due i giorni`() {
        show(listOf(timed("Concerto", monday, 23, 30, monday.plusDays(1), 0, 30)))
        compose.onNodeWithText("tutto il\ngiorno").assertDoesNotExist()
        assertEquals("un riquadro per giorno nella griglia", 2, compose.onAllNodesWithText("Concerto").fetchSemanticsNodes().size)
    }

    @Test
    fun `un evento di 24 ore o piu resta nella fascia in alto`() {
        show(listOf(timed("Trasferta", monday, 10, 0, monday.plusDays(1), 12, 0)))
        compose.onNodeWithText("tutto il\ngiorno").assertExists()
    }
}
