package it.progetti.calendario.ui.event

import android.graphics.Bitmap
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import it.progetti.calendario.data.CalendarInfo
import it.progetti.calendario.data.EventColor
import it.progetti.calendario.ui.AppClock
import it.progetti.calendario.ui.theme.CalendarioTheme
import it.progetti.calendario.ui.theme.Spacing
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Disegna il modulo evento VERO (variante B "Orologio") alla misura del CMF Phone (1) dell'utente,
 * in tema scuro, in varie situazioni; più il calendarietto e l'orologio. Immagini in app/build/screens/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "it-w461dp-h1026dp-night-374dpi")
class EditorRenderTest {

    @get:Rule val compose = createComposeRule()

    private val today = LocalDate.now()
    /** Con una tavolozza, come gli account Google: senza, il quadratino del colore non ha la freccina. */
    private val palette = listOf(EventColor("1", 0xFF7986CB.toInt()))
    private val calendars = listOf(
        CalendarInfo(1, "Personale", "mario.rossi@gmail.com", 0xFF039BE5.toInt(), writable = true, isPrimary = true, eventColors = palette),
        CalendarInfo(2, "Famiglia", "mario.rossi@gmail.com", 0xFF16A765.toInt(), writable = true, isPrimary = false, eventColors = palette),
    )
    private val empty = newForm(today, LocalTime.of(21, 0), LocalDateTime.now()).copy(calendarId = 1)
    private val filled = empty.copy(
        title = "Cena con gli amici",
        location = "Via Giuseppe Verdi, 10, 00000 Garbello MI",
        description = "Portare il dolce",
    ).withEnd(today.atTime(22, 30))

    private fun shot(name: String, content: @Composable () -> Unit) {
        AppClock.update(ApplicationProvider.getApplicationContext()) // come fa MainActivity
        compose.setContent {
            CalendarioTheme(dark = true) { Surface(color = MaterialTheme.colorScheme.background) { content() } }
        }
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File("build/screens").mkdirs()
        FileOutputStream("build/screens/$name.png").use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Composable
    private fun Editor(
        form: FormState,
        isNew: Boolean = true,
        used: List<String> = emptyList(),
        addresses: List<String> = emptyList(),
        recent: Boolean = false,
    ) = EventEditorContent(
        form = form, calendars = calendars, isNew = isNew, usedPlaces = used, addresses = addresses, recentPlaces = recent,
        onForm = {}, onLocationTyped = {}, onPlacePicked = {}, onLocationFocus = {}, onSave = {}, onClose = {},
    )

    @Test fun `modulo nuovo`() = shot("editor-nuovo-it") { Editor(empty) }

    @Test fun `modulo compilato`() = shot("editor-compilato-it") { Editor(filled) }

    @Test fun `modulo con i suggerimenti del luogo`() = shot("editor-luoghi-it") {
        Editor(
            filled.copy(location = "Garbello"),
            used = listOf("Via Giuseppe Verdi, 10, 00000 Garbello MI", "Via Milano, 12, 00000 Garbello MI, Italia"),
            addresses = listOf("00000 Garbello MI, Italia"),
        )
    }

    @Test fun `campo luogo vuoto con i luoghi recenti`() = shot("editor-recenti-it") {
        Editor(
            empty.copy(title = "Allenamento"),
            used = listOf(
                "Via Giuseppe Verdi, 10, 00000 Garbello MI", "Palestra", "Ufficio",
                "Piazza Duomo, Milano", "Via Milano, 12, 00000 Garbello MI, Italia",
            ),
            recent = true,
        )
    }

    @Test fun `evento ricorrente di tutto il giorno`() = shot("editor-ricorrente-it") {
        Editor(filled.copy(recurring = true, allDay = true, end = filled.start.plusDays(2)), isNew = false)
    }

    @Test
    @Config(qualifiers = "en-w461dp-h1026dp-night-374dpi")
    fun `modulo in inglese`() = shot("editor-compilato-en") { Editor(filled) }

    /** Schermo stretto e orologio a 12 ore: "10:30 PM" deve restare intero (si rimpicciolisce). */
    @Test
    @Config(qualifiers = "en-w360dp-h780dp-night-420dpi")
    fun `modulo in inglese su schermo stretto`() = shot("editor-stretto-en") { Editor(filled) }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun `calendarietto`() = shot("editor-calendarietto-it") {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) {
            NothingDatePicker(rememberNothingDatePickerState(today.plusDays(3)))
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun `orologio`() = shot("editor-orologio-it") {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.padding(Spacing.XXL)) {
            DotTimePicker(rememberDotTimeState(LocalTime.of(21, 30)))
        }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test
    @Config(qualifiers = "en-w461dp-h1026dp-night-374dpi")
    fun `orologio in inglese`() = shot("editor-orologio-en") {
        Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.padding(Spacing.XXL)) {
            DotTimePicker(rememberDotTimeState(LocalTime.of(21, 30)))
        }
    }
}
