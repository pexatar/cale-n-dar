package it.progetti.calendario.ui.timegrid

import android.app.Application
import android.provider.Settings
import androidx.compose.foundation.ScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.ui.AppClock
import it.progetti.calendario.ui.CalendarViewModel
import it.progetti.calendario.ui.theme.CalendarioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId

/** Piano 3.6: zoom con due dita nella Settimana e nel Giorno, con pizzichi veri sulla griglia. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // le scritte vere: serve sapere se ci stanno
@Config(sdk = [34], qualifiers = "it-w461dp-h1026dp-night-374dpi")
class HourZoomTest {

    @get:Rule val compose = createComposeRule()

    /** Orologio a 24 ore: un altro test nello stesso processo può averlo lasciato a 12. */
    @Before
    fun setUp() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, "24")
        AppClock.update(app)
    }

    private val zone = ZoneId.systemDefault()
    private val monday = LocalDate.of(2026, 12, 21)
    private var hour by mutableFloatStateOf(56f)
    private var density = 1f
    private val scroll = ScrollState(0)
    private val created = mutableListOf<LocalTime?>()
    private var opened = 0
    private var ended = 0

    private fun event(title: String, h: Int, m: Int, minutes: Long, place: String? = null) = EventInstance(
        eventId = title.hashCode().toLong(), title = title, location = place, allDay = false, calendarId = 1, color = 0xFF4986E7.toInt(),
        calendarName = "Personale", recurring = false,
        begin = monday.atTime(h, m).atZone(zone).toInstant().toEpochMilli(),
        end = monday.atTime(h, m).plusMinutes(minutes).atZone(zone).toInstant().toEpochMilli(),
    )

    private fun show(events: List<EventInstance> = emptyList(), days: Int = 1, startHour: Int = 7) {
        compose.setContent {
            density = LocalDensity.current.density
            CalendarioTheme(dark = true) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    TimeGridPage(
                        days = List(days) { monday.plusDays(it.toLong()) }, today = monday.minusDays(30), selected = monday, events = events,
                        scroll = scroll, bottomSpace = 80.dp, onDayClick = {}, onOpenEvent = { opened++ }, onCreate = { _, t -> created += t },
                        hourHeight = { hour }, onHourHeight = { hour = it }, onZoomEnd = { ended++ },
                    )
                }
            }
        }
        compose.runOnIdle { scroll.dispatchRawDelta(startHour * hour * density) }
        compose.waitForIdle()
    }

    private val grid get() = compose.onNodeWithTag(GRID_TAG)

    /** Due dita, una sopra e una sotto [center], da [from] a [to] pixel dal centro; il centro si sposta di [move]. */
    private fun TouchInjectionScope.pinch(center: Offset, from: Float, to: Float, move: Float = 0f, steps: Int = 10) {
        down(0, center - Offset(0f, from)); down(1, center + Offset(0f, from))
        for (i in 1..steps) {
            val f = i / steps.toFloat()
            val c = center + Offset(0f, move * f); val span = from + (to - from) * f
            updatePointerTo(0, c - Offset(0f, span)); updatePointerTo(1, c + Offset(0f, span))
            move()
        }
        up(0); up(1)
    }

    private fun hourAt(y: Float) = (scroll.value + y) / (hour * density)

    /**
     * Un evento alla volta, per guardare la griglia dopo OGNI passo: altezza e scorrimento devono cambiare insieme. Il caso
     * difficile e a fine giornata, dove lo scorrimento possibile cresce proprio mentre serve.
     */
    private fun staysStill(startHour: Int, from: Float, to: Float) {
        show(startHour = startHour)
        val y = 900f
        val before = hourAt(y)
        var worst = 0f
        grid.performTouchInput { down(0, Offset(centerX, y - from)); down(1, Offset(centerX, y + from)) }
        for (i in 1..10) {
            val span = from + (to - from) * i / 10
            grid.performTouchInput { updatePointerTo(0, Offset(centerX, y - span)); updatePointerTo(1, Offset(centerX, y + span)); move() }
            worst = maxOf(worst, kotlin.math.abs(hourAt(y) - before) * hour * density)
        }
        grid.performTouchInput { up(0); up(1) }
        compose.waitForIdle()
        assertEquals(56f * to / from, hour, 0.5f)
        assertTrue("spostamento massimo $worst pixel", worst <= 1.5f)
        assertEquals("si salva una volta sola, alla fine", 1, ended)
    }

    @Test
    fun `allontanando le dita le ore si alzano, e l'ora sotto le dita resta ferma a ogni passo`() = staysStill(startHour = 3, 100f, 200f)

    @Test
    fun `resta ferma anche in fondo alla giornata`() = staysStill(startHour = 24, 200f, 400f)

    @Test
    fun `avvicinandole si abbassano, e spostandole insieme si scorre`() {
        show(startHour = 3) // lontano dai due estremi della giornata
        val before = hourAt(600f)
        grid.performTouchInput { pinch(Offset(centerX, 600f), 200f, 160f, move = 90f) }
        compose.waitForIdle()
        assertEquals(44.8f, hour, 0.5f)
        assertEquals("l'ora segue le dita", before, hourAt(690f), 0.03f)
    }

    @Test
    fun `non si va oltre il minimo e il massimo`() {
        show()
        grid.performTouchInput { pinch(Offset(centerX, 900f), 60f, 800f) }
        compose.waitForIdle()
        assertEquals(150f, hour, 0f)
        grid.performTouchInput { pinch(Offset(centerX, 900f), 800f, 60f) }
        compose.waitForIdle()
        assertEquals(30f, hour, 0f)
    }

    /** Al minimo la giornata puo essere piu corta dello schermo: resta in alto, non al centro. */
    @Test
    fun `al minimo la giornata comincia in cima alla griglia`() {
        show(startHour = 0)
        compose.runOnIdle { hour = 30f }
        compose.waitForIdle()
        val top = grid.getUnclippedBoundsInRoot().top
        assertEquals(30f - 7f, (compose.onAllNodesWithText("01")[0].getUnclippedBoundsInRoot().top - top).value, 1f)
    }

    @Test
    fun `con due dita non si apre e non si crea nulla, nemmeno appoggiandole soltanto`() {
        show(listOf(event("Riunione", 8, 0, 600)))
        grid.performTouchInput { pinch(Offset(centerX, 900f), 100f, 150f) }
        grid.performTouchInput { down(0, Offset(300f, 60f)); down(1, Offset(600f, 60f)); up(0); up(1) } // sopra le 8: spazio vuoto
        grid.performTouchInput { down(0, Offset(300f, 900f)); down(1, Offset(600f, 900f)); up(1); up(0) } // sull'evento
        compose.waitForIdle()
        assertEquals(0, opened)
        assertEquals(emptyList<LocalTime?>(), created)
    }

    @Test
    fun `dita quasi unite - un tremolio non fa saltare lo zoom`() {
        show()
        grid.performTouchInput { pinch(Offset(centerX, 900f), 2f, 9f) }
        compose.waitForIdle()
        assertEquals(56f, hour, 0f)
    }

    @Test
    fun `con un dito tutto come prima - si scorre, e dopo lo zoom il tocco crea all'ora giusta`() {
        show(startHour = 3)
        val start = scroll.value
        grid.performTouchInput { down(Offset(centerX, 1200f)); repeat(10) { moveBy(Offset(0f, -40f)) }; up() }
        compose.waitForIdle()
        assertTrue("scorre", scroll.value > start + 200)
        assertEquals("con un dito l'altezza non cambia", 56f, hour, 0f)
        grid.performTouchInput { pinch(Offset(centerX, 900f), 100f, 200f) }
        compose.waitForIdle()
        val expected = hourAt(500f).toInt()
        grid.performTouchInput { click(Offset(centerX, 500f)) }
        compose.waitForIdle()
        assertEquals(listOf<LocalTime?>(LocalTime.of(expected, 0)), created)
    }

    /** Righe disegnate davvero: l'albero unito darebbe il testo di tutto il riquadro, anche di cio che non si vede. */
    private fun placed(text: String) = compose.onAllNodesWithText(text, useUnmergedTree = true).fetchSemanticsNodes().count { it.layoutInfo.isPlaced && it.size.height > 0 }

    @Test
    fun `il luogo compare solo quando ci sta`() {
        show(listOf(event("Cena", 9, 0, 60, "Milano")))
        compose.runOnIdle { hour = 30f }
        compose.waitForIdle()
        assertEquals("con le ore basse: titolo e orario", listOf(1, 1, 0), listOf(placed("Cena"), placed("09:00"), placed("Milano")))
        compose.runOnIdle { hour = 100f }
        compose.waitForIdle()
        assertEquals(listOf(1, 1, 1), listOf(placed("Cena"), placed("09:00"), placed("Milano")))
    }

    /** Difetto della 1.0.64: in mezz'ora la seconda riga di un titolo si vedeva tagliata a metà, invece di "Call with…". */
    @Test
    fun `evento breve con un titolo su due righe - solo righe intere, anche dopo lo zoom`() {
        show(listOf(event("Call with Sam", 9, 0, 30)), days = 7)
        for (h in listOf(56f, 150f, 48f, 30f, 80f, 56f)) {
            compose.runOnIdle { hour = h }
            compose.waitForIdle()
            val node = compose.onAllNodesWithText("Call with Sam", useUnmergedTree = true).fetchSemanticsNodes().first { it.layoutInfo.isPlaced }
            val layout = mutableListOf<TextLayoutResult>().also { node.config[SemanticsActions.GetTextLayoutResult].action!!(it) }.single()
            // Lo spazio per il titolo: mezz'ora (o l'altezza minima) meno i margini del riquadro, 1 sopra e sotto e 2 in alto
            val room = (maxOf(h / 2, 20.5f) - 4) * density
            assertTrue("con l'ora da $h: ${layout.lineCount} righe alte ${layout.getLineBottom(layout.lineCount - 1)} in $room", layout.getLineBottom(layout.lineCount - 1) <= room + 2)
        }
    }

    /** Prima, in due riquadri affiancati nella Settimana, si leggeva "09:0". */
    @Test
    fun `nei riquadri stretti l'orario o si legge intero o non c'e'`() {
        show(listOf(event("Riunione", 9, 0, 60), event("Dentista", 9, 0, 60), event("Pranzo", 12, 0, 60)), days = 7)
        assertEquals("affiancati: non ci sta", 0, placed("09:00"))
        assertEquals("da solo: ci sta", 1, placed("12:00"))
    }

    @Test
    fun `un evento breve resta alto abbastanza per il titolo a ogni zoom`() {
        for (h in listOf(30f, 56f, 150f)) assertTrue(minEventMinutes(h) * h / 60 >= 20f)
        assertEquals("con l'ora di sempre, come prima", 22, minEventMinutes(56f))
    }

    // --- La vista intera, con le pagine e la memoria dell'app ---

    @Test
    fun `l'altezza si ricorda, e la settimana accanto si apre alla stessa ora`() {
        val app = ApplicationProvider.getApplicationContext<Application>()
        val vm = CalendarViewModel(app)
        compose.setContent {
            density = LocalDensity.current.density
            CalendarioTheme(dark = true) {
                Surface(color = MaterialTheme.colorScheme.background) { TimeGridView(vm, 7, 80.dp, {}, { _, _ -> }) }
            }
        }
        compose.waitForIdle()
        fun visibleGrid() = compose.onAllNodesWithTag(GRID_TAG).fetchSemanticsNodes().indexOfFirst { it.boundsInRoot.width > 0 && it.boundsInRoot.left == 0f }
        /** Posizione sullo schermo dell'etichetta delle 12 nella pagina che si guarda. */
        fun noon() = compose.onAllNodesWithText("12").let { all ->
            all.fetchSemanticsNodes().indices.map { all[it].getUnclippedBoundsInRoot() }.first { it.left >= 0.dp && it.left < 40.dp }.top.value
        }
        compose.onAllNodesWithTag(GRID_TAG)[visibleGrid()].performTouchInput { pinch(Offset(centerX, 900f), 100f, 170f) }
        compose.waitForIdle()
        assertEquals(95.2f, vm.hourHeight, 0.5f)
        assertEquals("riaprendo l'app", vm.hourHeight, CalendarViewModel(app).hourHeight, 0f)
        compose.onAllNodesWithTag(GRID_TAG)[visibleGrid()].performTouchInput { down(Offset(centerX, 900f)); repeat(5) { moveBy(Offset(0f, -40f)) }; up() }
        compose.waitForIdle()
        val before = noon()
        val day = vm.selectedDate
        compose.onAllNodesWithTag(GRID_TAG)[visibleGrid()].performTouchInput { down(Offset(900f, 900f)); repeat(10) { moveBy(Offset(-60f, 0f)) }; up() }
        compose.waitForIdle()
        assertEquals("un dito in orizzontale cambia settimana", day.plusWeeks(1).let { it.minusDays(it.dayOfWeek.value - 1L) }, vm.selectedDate.let { it.minusDays(it.dayOfWeek.value - 1L) })
        assertEquals("stessa ora alla stessa altezza", before, noon(), 1f)
    }
}
