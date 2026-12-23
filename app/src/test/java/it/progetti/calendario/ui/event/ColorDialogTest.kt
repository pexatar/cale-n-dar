package it.progetti.calendario.ui.event

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.isSelectable
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import it.progetti.calendario.data.CalendarInfo
import it.progetti.calendario.data.EventColor
import it.progetti.calendario.ui.eventColorName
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

/** Piano 3.4, variante B: dal quadratino accanto al titolo alla finestra dei colori. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "it-w461dp-h1026dp-night-374dpi")
class ColorDialogTest {

    @get:Rule val compose = createComposeRule()

    private val palette = (1..11).map { EventColor(it.toString(), 0xFF000000.toInt() + it) }
    private val google = CalendarInfo(1, "Personale", "a", 0xFF039BE5.toInt(), writable = true, isPrimary = true, accountType = "com.google", eventColors = palette)
    private var form by mutableStateOf(newForm(LocalDate.of(2026, 12, 22), LocalTime.of(21, 0), LocalDateTime.of(2026, 12, 21, 22, 0)).copy(calendarId = 1))

    private fun show(calendar: CalendarInfo) = compose.setContent {
        CalendarioTheme(dark = true) {
            Surface(color = MaterialTheme.colorScheme.background) {
                EventEditorContent(
                    form = form, calendars = listOf(calendar), isNew = true, usedPlaces = emptyList(), addresses = emptyList(), onForm = { form = it },
                    onLocationTyped = {}, onPlacePicked = {}, onLocationFocus = {}, onSave = {}, onClose = {},
                )
            }
        }
    }

    private fun touch(name: String) { compose.onNodeWithContentDescription(name).performClick(); compose.waitForIdle() }
    private fun press(text: String) { compose.onNodeWithText(text).performClick(); compose.waitForIdle() }

    @Test
    fun `si sceglie un colore, vale solo con OK, e si torna a quello del calendario`() {
        show(google)
        touch("Colore del calendario")
        touch("Mandarino")
        compose.onNodeWithText("Mandarino").assertExists() // il nome in alto segue la scelta
        assertEquals("prima di OK non cambia nulla", null, form.color)
        press("ANNULLA")
        assertEquals(null, form.color)
        touch("Colore del calendario")
        touch("Pomodoro")
        press("OK")
        assertEquals(palette[10], form.color)
        touch("Pomodoro")
        compose.onNodeWithText("COLORE").assertExists()
        touch("Colore del calendario")
        press("OK")
        assertEquals(null, form.color)
    }

    @Test
    fun `riaprendo la finestra il colore attuale e gia scelto`() {
        form = form.copy(color = palette[0])
        show(google)
        touch("Lavanda")
        // Dietro la finestra c'e anche il quadratino del modulo, che si chiama uguale: conta quello selezionabile
        compose.onNode(hasContentDescription("Lavanda") and isSelectable()).assertIsSelected()
        compose.onNode(hasContentDescription("Pomodoro") and isSelectable()).assertIsNotSelected()
    }

    @Test
    fun `senza tavolozza il quadratino non si tocca`() {
        show(google.copy(eventColors = emptyList()))
        compose.onNodeWithContentDescription("Colore del calendario").assertDoesNotExist()
    }

    @Test
    fun `i nomi sono quelli di Google solo per Google`() {
        val res = ApplicationProvider.getApplicationContext<android.app.Application>().resources
        assertEquals("Mandarino", eventColorName(res, palette[5], google))
        assertEquals("Colore 6", eventColorName(res, palette[5], google.copy(accountType = "altro")))
        assertEquals("Colore personalizzato", eventColorName(res, EventColor(null, 5), google))
    }
}
