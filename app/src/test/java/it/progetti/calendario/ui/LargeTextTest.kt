package it.progetti.calendario.ui

import android.app.Application
import android.provider.Settings
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.ui.agenda.AgendaDay
import it.progetti.calendario.ui.agenda.DayGroup
import it.progetti.calendario.ui.month.DaySummary
import it.progetti.calendario.ui.month.MonthGrid
import it.progetti.calendario.ui.theme.CalendarioTheme
import it.progetti.calendario.ui.theme.breaksAWord
import it.progetti.calendario.ui.timegrid.TimeGridPage
import it.progetti.calendario.ui.year.YearGrid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/**
 * Piano 4.3: con i caratteri ingranditi, dal normale al massimo di Android, numeri e sigle si leggono interi. Prima, al massimo, il
 * "23" delle griglie si leggeva "2" e "10:00" andava a capo.
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "it-w461dp-h1026dp-night-374dpi")
class LargeTextTest(private val scale: Float) {

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "x{0}")
        fun scales() = listOf(1f, 1.3f, 1.5f, 2f).map { arrayOf<Any>(it) }
    }

    @get:Rule val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 23)
    private val zone = ZoneId.systemDefault()

    private fun event(title: String, h: Int) = EventInstance(
        eventId = title.hashCode().toLong(), title = title, location = null, allDay = false, calendarId = 1, color = 0xFF4986E7.toInt(), calendarName = "P",
        recurring = false, begin = today.atTime(h, 0).atZone(zone).toInstant().toEpochMilli(), end = today.atTime(h + 2, 0).atZone(zone).toInstant().toEpochMilli(),
    )

    private fun show(clock12: Boolean = false, content: @Composable () -> Unit) {
        RuntimeEnvironment.setFontScale(scale)
        val app = ApplicationProvider.getApplicationContext<Application>()
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, if (clock12) "12" else "24")
        AppClock.update(app)
        compose.setContent { CalendarioTheme(dark = true) { Surface(color = MaterialTheme.colorScheme.background) { content() } } }
        compose.waitForIdle()
    }

    /** I testi disegnati che somigliano a [pattern], con la loro impaginazione. */
    private fun layouts(pattern: Regex): List<TextLayoutResult> =
        compose.onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true).fetchSemanticsNodes()
            .filter { n -> n.layoutInfo.isPlaced && n.config[SemanticsProperties.Text].any { pattern.matches(it.text) } }
            .map { n -> mutableListOf<TextLayoutResult>().also { n.config[SemanticsActions.GetTextLayoutResult].action!!(it) }.single() }

    /** Ognuno su una riga, con tutte le sue lettere e senza niente fuori in larghezza. */
    private fun whole(pattern: String, count: Int) {
        val all = layouts(Regex(pattern))
        assertEquals("testi trovati per $pattern", count, all.size)
        all.forEach { assertTrue("\"${it.layoutInput.text}\" non si legge intero (x$scale)", it.lineCount == 1 && it.getLineEnd(0) == it.layoutInput.text.length && it.getLineRight(0) - it.getLineLeft(0) <= it.size.width + 1) }
    }

    @Test fun `mese - tutti i numeri`() {
        show { MonthGrid(YearMonth.of(2026, 12), emptyList(), today, today, 0f, {}, {}) }
        whole("\\d{1,2}", 35 + 5) // cinque settimane, con i loro numeri
    }

    @Test fun `mese - i titoli degli eventi non sono tagliati in altezza`() {
        show { MonthGrid(YearMonth.of(2026, 12), listOf(event("Cena", 20)), today, today, 0f, {}, {}) }
        assertTrue(!layouts(Regex("Cena")).single().didOverflowHeight)
    }

    private fun week(clock12: Boolean = false) = show(clock12) {
        TimeGridPage(
            List(7) { today.minusDays(2).plusDays(it.toLong()) }, today, today, listOf(event("Palestra", 8)), ScrollState(0), 0.dp,
            onDayClick = {}, onOpenEvent = {}, onCreate = { _, _ -> },
        )
    }

    @Test fun `settimana - numeri, ore e parole intere`() {
        week()
        whole("\\d{2}", 7 + 23)
        whole("LUN|MAR|MER|GIO|VEN|SAB|DOM", 7)
        assertTrue("\"Palestra\" non si spezza", !layouts(Regex("Palestra")).single().breaksAWord())
    }

    @Test fun `settimana a 12 ore - le ore su una riga`() {
        week(clock12 = true)
        whole("\\d{1,2}\\s\\S+", 23)
    }

    @Test fun `anno - giorni e nomi dei mesi`() {
        show { YearGrid(2026, today, emptySet(), {}) }
        whole("SETTEMBRE|DICEMBRE", 2)
        whole("\\d{1,2}", layouts(Regex("\\d{1,2}")).size)
    }

    @Test fun `riepilogo e agenda - orario e giorno su una riga`() {
        show {
            androidx.compose.foundation.layout.Column {
                AgendaDay(DayGroup(today, listOf(event("Cena", 20)), isToday = true), {}, {})
                DaySummary(today, listOf(event("Cena", 20)), 0.dp, {}, {})
            }
        }
        whole("MER", 1)
        whole("20:00", 1)
    }

    /** Anche su uno schermo stretto, dove lo spazio finisce prima. */
    @Test
    @Config(qualifiers = "it-w360dp-h780dp-night-420dpi")
    fun `barre - niente esce dallo schermo stretto`() {
        show {
            androidx.compose.foundation.layout.Column {
                TopBar(YearMonth.of(2027, 9), today, {}, {}, {}, {})
                Box(Modifier.fillMaxWidth()) { Dock({ 0f }, {}, {}, {}, {}, {}) }
            }
        }
        val screen = compose.onRoot().fetchSemanticsNode().size.width
        for (name in listOf("Aggiorna", "Vai a oggi", "Nuovo evento")) {
            val node = compose.onNode(hasContentDescription(name)).fetchSemanticsNode()
            assertTrue("$name esce: ${node.positionInRoot.x + node.size.width} su $screen", node.positionInRoot.x + node.size.width <= screen && node.size.width > 0)
        }
        whole("23", 1)
        whole("MESE|SETT.|GIORNO|AGENDA", 4)
        whole("SETTEMBRE", 1)
        whole("2027", 1)
    }
}
