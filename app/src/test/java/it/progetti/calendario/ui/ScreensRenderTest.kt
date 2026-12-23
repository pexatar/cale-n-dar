package it.progetti.calendario.ui

import android.app.Application
import android.graphics.Bitmap
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import it.progetti.calendario.R
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.ui.agenda.AgendaList
import it.progetti.calendario.ui.event.PlaceSuggestions
import it.progetti.calendario.ui.theme.Spacing
import it.progetti.calendario.ui.agenda.buildAgendaItems
import it.progetti.calendario.data.busyDays
import it.progetti.calendario.ui.search.SearchContent
import it.progetti.calendario.ui.year.YearGrid
import it.progetti.calendario.ui.theme.CalendarioTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Disegna le schermate (con dati di esempio) alla misura del CMF Phone (1), in tema scuro, per
 * controllarle prima di mandare l'APK. Immagini in app/build/screens/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "it-w411dp-h914dp-night-420dpi")
class ScreensRenderTest {

    @get:Rule val compose = createComposeRule()

    private val zone = ZoneId.systemDefault()
    private val today = LocalDate.now()

    private fun timed(id: Long, title: String, day: LocalDate, hour: Int, minutes: Int, color: Long, place: String? = null) =
        EventInstance(
            eventId = id, title = title, location = place, allDay = false, calendarId = 1, color = color.toInt(),
            calendarName = "c", recurring = false,
            begin = day.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli(),
            end = day.atTime(hour, 0).plusMinutes(minutes.toLong()).atZone(zone).toInstant().toEpochMilli(),
        )

    private fun allDay(id: Long, title: String, day: LocalDate, color: Long) = EventInstance(
        eventId = id, title = title, location = null, allDay = true, calendarId = 2, color = color.toInt(),
        calendarName = "c", recurring = false,
        begin = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        end = day.plusDays(1).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )

    private val sample: List<EventInstance> by lazy {
        val f1 = 0xFFD50000; val green = 0xFF16A765; val blue = 0xFF4986E7
        listOf(
            timed(1, "Dentista", today.plusDays(2), 9, 60, blue, "Via Roma 12, Garbello"),
            timed(2, "FORMULA 1 ETIHAD AIRWAYS ABU DHABI GRAND PRIX - Practice 1", today.plusDays(2), 10, 60, f1, "United Arab Emirates"),
            allDay(3, "Natale", today.plusDays(8), green),
            timed(4, "Cena con gli amici", today.plusDays(8), 20, 150, blue, "Milano"),
            allDay(5, "Capodanno", today.plusDays(15), green),
            timed(6, "Palestra", today.plusDays(20), 18, 90, blue),
        ).sortedWith(compareBy({ !it.allDay }, { it.begin }))
    }

    private fun shot(name: String, content: @Composable () -> Unit) {
        AppClock.update(ApplicationProvider.getApplicationContext()) // come fa MainActivity
        compose.mainClock.autoAdvance = false
        compose.setContent {
            CalendarioTheme(dark = true) { Surface(color = MaterialTheme.colorScheme.background) { content() } }
        }
        compose.mainClock.advanceTimeBy(1_000)
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File("build/screens").mkdirs()
        FileOutputStream("build/screens/$name.png").use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    @Composable
    private fun Agenda() {
        val items = buildAgendaItems(sample, today.minusDays(5), today.plusDays(40), today)
        AgendaList(items, rememberLazyListState(), today, bottomSpace = 0.dp, onOpenEvent = {}, onOpenDay = {})
    }

    @Test fun `agenda in italiano`() = shot("agenda-it") { Agenda() }

    @Test
    @Config(qualifiers = "en-w411dp-h914dp-night-420dpi")
    fun `agenda in inglese`() = shot("agenda-en") { Agenda() }

    @Composable
    private fun Search(query: String, results: List<EventInstance>?) {
        val items = results?.let { buildAgendaItems(it, today.minusDays(365), today.plusDays(730), today, keepToday = false) }
        SearchContent(
            query = query, onQueryChange = {}, searched = query, items = items, today = today,
            onBack = {}, onOpenEvent = {}, onOpenDay = {}, autoFocus = false,
        )
    }

    @Test fun `ricerca vuota`() = shot("search-help-it") { Search("", null) }

    @Test fun `ricerca con risultati`() = shot("search-results-it") {
        Search("cena", sample.filter { "Cena" in it.title } + timed(9, "Cena di lavoro", today.minusDays(40), 20, 120, 0xFF4986E7, "Roma"))
    }

    @Test fun `ricerca senza risultati`() = shot("search-none-it") { Search("dentistaa", emptyList()) }

    @Composable
    private fun Year() {
        val busy = sample.busyDays(LocalDate.of(today.year, 1, 1), LocalDate.of(today.year, 12, 31)) +
            (1..60 step 7).map { today.withDayOfYear(it) }
        YearGrid(today.year, today, busy, onOpenMonth = {})
    }

    @Test fun `vista anno`() = shot("year-it") { Year() }

    @Test
    @Config(qualifiers = "en-w411dp-h914dp-night-420dpi")
    fun `vista anno in inglese`() = shot("year-en") { Year() }

    /** Campo Luogo con i suggerimenti, come nel modulo mentre si scrive "Milano". */
    @Composable
    private fun Places() {
        Column(Modifier.padding(horizontal = Spacing.XL, vertical = Spacing.L), verticalArrangement = Arrangement.spacedBy(Spacing.XS)) {
            OutlinedTextField(
                value = "Milano", onValueChange = {}, singleLine = true, modifier = Modifier.fillMaxWidth(),
                label = { Text(stringResource(R.string.editor_location)) },
            )
            PlaceSuggestions(
                used = listOf("Milano Centrale", "Piazza Duomo, Milano", "Via Milano 3, Garbello"),
                addresses = listOf("Milano, Città Metropolitana di Milano, Italia", "Via Milano, 00000 Garbello MI, Italia"),
                onPick = {},
            )
        }
    }

    @Test fun `suggerimenti del luogo`() = shot("places-it") { Places() }

    @Test
    @Config(qualifiers = "en-w411dp-h914dp-night-420dpi")
    fun `suggerimenti del luogo in inglese`() = shot("places-en") { Places() }

    @Test fun `barra in basso con quattro viste`() = shot("main-it") {
        MainScreen(CalendarViewModel(ApplicationProvider.getApplicationContext<Application>()), onOpenEvent = {}, onCreate = { _, _ -> })
    }

    /** Il CMF Phone (1) dell'utente: dimensione di visualizzazione ridotta (2,34 pixel per punto). */
    @Test
    @Config(qualifiers = "it-w461dp-h1026dp-night-374dpi")
    fun `barra in basso sul telefono dell'utente`() = shot("main-it-utente") {
        MainScreen(CalendarViewModel(ApplicationProvider.getApplicationContext<Application>()), onOpenEvent = {}, onCreate = { _, _ -> })
    }

    /** Schermo stretto: la barra deve restare dentro lo schermo (voci più strette). */
    @Test
    @Config(qualifiers = "en-w360dp-h780dp-night-420dpi")
    fun `barra in basso su schermo stretto`() = shot("main-en-stretto") {
        MainScreen(CalendarViewModel(ApplicationProvider.getApplicationContext<Application>()), onOpenEvent = {}, onCreate = { _, _ -> })
    }

    @Test
    @Config(qualifiers = "en-w411dp-h914dp-night-420dpi")
    fun `barra in basso in inglese`() = shot("main-en") {
        MainScreen(CalendarViewModel(ApplicationProvider.getApplicationContext<Application>()), onOpenEvent = {}, onCreate = { _, _ -> })
    }
}
