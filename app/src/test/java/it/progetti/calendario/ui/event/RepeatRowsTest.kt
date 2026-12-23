package it.progetti.calendario.ui.event

import android.provider.CalendarContract.Reminders
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import it.progetti.calendario.data.CalendarInfo
import it.progetti.calendario.data.ReminderInfo
import it.progetti.calendario.data.Repeat
import it.progetti.calendario.data.RepeatFreq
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

/** Piano 3.2: ripetizione nel modulo, scelta dal menu; la fine compare solo se l'evento si ripete. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "it-w461dp-h1026dp-night-374dpi")
class RepeatRowsTest {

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
    fun `scegliere ogni quanto e fino a quando`() {
        show()
        compose.onNodeWithText("Per sempre").assertDoesNotExist()
        tap("Non si ripete")
        tap("Ogni settimana")
        assertEquals(Repeat(RepeatFreq.WEEKLY), form.repeat)
        tap("Per sempre")
        tap("Scegli una data")
        // Il calendarietto si apre sul mese dell'inizio (nel collaudo del 22/12 si apriva più avanti, e "28" era di gennaio)
        compose.onNodeWithText("MAR 22 DIC 2026").assertExists()
        compose.onNodeWithText("28 dicembre", substring = true).performClick()
        tap("OK")
        assertEquals(Repeat(RepeatFreq.WEEKLY, LocalDate.of(2026, 12, 28)), form.repeat)
        compose.onNodeWithText("Fino a lunedì 28 dicembre 2026").assertExists()
    }

    @Test
    fun `tornando a non si ripete sparisce anche la fine`() {
        form = form.withRepeat(RepeatFreq.DAILY)
        show()
        tap("Ogni giorno")
        tap("Non si ripete")
        assertEquals(null, form.repeat)
        compose.onNodeWithText("Per sempre").assertDoesNotExist()
    }

    /** Piano 3.3d. */
    @Test
    fun `una serie particolare si legge com'e, e il menu non propone Non si ripete`() {
        form = form.copy(recurring = true, repeat = Repeat(RepeatFreq.WEEKLY, count = 10, base = "FREQ=WEEKLY;INTERVAL=2"))
        show()
        compose.onNodeWithText("10 volte").assertExists()
        tap("Ogni 2 settimane")
        compose.onNodeWithText("Non si ripete").assertDoesNotExist()
        tap("Ogni mese")
        assertEquals(Repeat(RepeatFreq.MONTHLY, count = 10), form.repeat)
    }

    @Test
    fun `in una serie che non si capisce o in una sua volta gia modificata la ripetizione non si cambia`() {
        val single = form
        form = single.copy(recurring = true)
        show()
        compose.onNodeWithText("Non si ripete").assertDoesNotExist()
        form = single.copy(exception = true)
        compose.waitForIdle()
        compose.onNodeWithText("Non si ripete").assertDoesNotExist()
        // Una volta già modificata resta nel calendario della sua serie; un evento singolo no
        compose.onNodeWithText("Personale").assertIsNotEnabled()
        form = single
        compose.waitForIdle()
        compose.onNodeWithText("Non si ripete").assertExists()
        compose.onNodeWithText("Personale").assertIsEnabled()
    }
}
