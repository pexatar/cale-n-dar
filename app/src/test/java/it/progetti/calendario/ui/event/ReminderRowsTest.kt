package it.progetti.calendario.ui.event

import android.provider.CalendarContract.Reminders
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import it.progetti.calendario.data.CalendarInfo
import it.progetti.calendario.data.ReminderInfo
import it.progetti.calendario.ui.theme.CalendarioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/** Piano 3.1: nel modulo ogni promemoria ha la sua riga; si aggiunge, si cambia e si toglie senza toccare gli altri. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "it-w461dp-h1026dp-night-374dpi")
class ReminderRowsTest {

    @get:Rule val compose = createComposeRule()

    private val email = ReminderInfo(1440, Reminders.METHOD_EMAIL)
    private var form by mutableStateOf(
        newForm(LocalDate.of(2026, 12, 22), LocalTime.of(21, 0), LocalDateTime.of(2026, 12, 21, 22, 0))
            .copy(calendarId = 1, reminders = listOf(notification(10), email)),
    )

    private fun show(max: Int = 5) = compose.setContent {
        CalendarioTheme(dark = true) {
            Surface(color = MaterialTheme.colorScheme.background) {
                EventEditorContent(
                    form = form, calendars = listOf(CalendarInfo(1, "Personale", "a", 0, writable = true, isPrimary = true, maxReminders = max)),
                    isNew = true, usedPlaces = emptyList(), addresses = emptyList(), onForm = { form = it }, onLocationTyped = {},
                    onPlacePicked = {}, onLocationFocus = {}, onSave = {}, onClose = {},
                )
            }
        }
    }

    private fun tap(text: String) { compose.onNodeWithText(text).performClick(); compose.waitForIdle() }

    @Test
    fun `aggiungere e cambiare dal menu lascia gli altri`() {
        show()
        tap("Aggiungi promemoria")
        tap("1 ora prima")
        assertEquals(listOf(notification(10), notification(60), email), form.reminders)
        tap("10 minuti prima")
        tap("30 minuti prima")
        assertEquals(listOf(notification(30), notification(60), email), form.reminders)
    }

    @Test
    fun `la croce toglie solo la sua riga`() {
        show()
        compose.onNodeWithContentDescription("Togli promemoria: 10 minuti prima").performClick()
        compose.waitForIdle()
        assertEquals(listOf(email), form.reminders)
        compose.onNodeWithText("1 giorno prima (email)").assertExists()
    }

    @Test
    fun `raggiunto il massimo del calendario non si aggiunge, tolto uno si`() {
        show(max = 2)
        compose.onNodeWithText("Aggiungi promemoria").assertDoesNotExist()
        compose.onNodeWithContentDescription("Togli promemoria: 1 giorno prima (email)").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Aggiungi promemoria").assertExists()
    }
}
