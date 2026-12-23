package it.progetti.calendario.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import it.progetti.calendario.data.ViewMode
import it.progetti.calendario.ui.theme.CalendarioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.math.roundToInt

/**
 * Barra in basso: trascinando il dito sulla pillola delle viste, la posizione segue il dito IN CONTINUO
 * (a metà strada tra due voci vale metà) e, alzandolo, si apre la vista più vicina (scelta A dell'utente,
 * resa fluida dopo il collaudo della 1.0.32). Il tocco semplice continua a funzionare.
 * Qui la "posizione" la tiene il test, come nell'app la tengono le schermate affiancate.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "it-w461dp-h1026dp-night-374dpi")
class DockGestureTest {

    @get:Rule val compose = createComposeRule()

    private var position by mutableFloatStateOf(0f)
    private var mode by mutableStateOf(ViewMode.MONTH)
    private var scrubbing by mutableStateOf(false)
    /** Soglia di Android (in pixel) oltre la quale un tocco diventa un trascinamento. */
    private var touchSlop = 0f
    /** Tempo di Android (ms) per una pressione lunga. */
    private var longPress = 0L
    /** Vibrazioni chieste dalla barra, nell'ordine. */
    private val haptics = mutableListOf<HapticFeedbackType>()
    private val activations get() = haptics.count { it == HapticFeedbackType.GestureThresholdActivate }

    private fun show(start: ViewMode) {
        mode = start
        position = start.ordinal.toFloat()
        compose.setContent {
            touchSlop = LocalViewConfiguration.current.touchSlop
            longPress = LocalViewConfiguration.current.longPressTimeoutMillis
            val recorder = object : HapticFeedback {
                override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) { haptics += hapticFeedbackType }
            }
            CompositionLocalProvider(LocalHapticFeedback provides recorder) {
            CalendarioTheme(dark = true) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Dock(
                        position = { position },
                        onScrub = { scrubbing = true; position = it },
                        onScrubEnd = {
                            scrubbing = false
                            position = position.roundToInt().toFloat()
                            mode = ViewMode.entries[position.toInt()]
                        },
                        onMode = { mode = it; position = it.ordinal.toFloat() },
                        onAdd = {},
                        onSearch = {},
                    )
                }
            }
            }
        }
        compose.waitForIdle()
    }

    private fun centerOf(label: String): Offset = compose.onNodeWithText(label).fetchSemanticsNode().boundsInRoot.center

    /** Il dito si appoggia su [from] e scorre a piccoli passi fino a [to] (senza alzarsi). */
    private fun slide(from: Offset, to: Offset) {
        compose.onRoot().performTouchInput {
            down(from)
            val steps = 12
            for (s in 1..steps) moveTo(from + (to - from) * (s / steps.toFloat()))
        }
        compose.waitForIdle()
    }

    private fun lift() {
        compose.onRoot().performTouchInput { up() }
        compose.waitForIdle()
    }

    @Test fun `trascinando da MESE ad AGENDA si apre l'Agenda`() {
        show(ViewMode.MONTH)
        slide(centerOf("MESE"), centerOf("AGENDA"))
        lift()
        assertEquals(ViewMode.AGENDA, mode)
    }

    @Test fun `trascinando all'indietro da AGENDA a SETT si apre la settimana`() {
        show(ViewMode.AGENDA)
        slide(centerOf("AGENDA"), centerOf("SETT."))
        lift()
        assertEquals(ViewMode.WEEK, mode)
    }

    @Test fun `a meta' strada la posizione e' a meta', senza scatti`() {
        show(ViewMode.MONTH)
        val mese = centerOf("MESE")
        val sett = centerOf("SETT.")
        slide(mese, sett)
        assertTrue("sta scorrendo (posizione $position, MESE $mese, SETT. $sett)", scrubbing)
        assertEquals("posizione con il dito su SETT.", 1f, position, 0.1f)
        // Senza alzare il dito, torna a metà strada: la posizione deve essere a metà, non su una delle due voci
        compose.onRoot().performTouchInput { moveTo(mese + (sett - mese) * 0.5f) }
        compose.waitForIdle()
        assertTrue("sta ancora scorrendo (posizione $position)", scrubbing)
        assertEquals("posizione con il dito a metà tra MESE e SETT.", 0.5f, position, 0.1f)
        lift()
    }

    @Test fun `basta un piccolo movimento per partire, senza tenere premuto`() {
        // Collaudo della 1.0.32: "bisogna tener premuto fino alla vibrazione". Ora la barra parte appena il dito
        // supera la soglia minima di Android (circa 2 mm), subito, senza nessuna attesa.
        show(ViewMode.MONTH)
        val mese = centerOf("MESE")
        slide(mese, mese + Offset(touchSlop * 1.5f, 0f))
        assertTrue("con ${touchSlop * 1.5f} px (soglia $touchSlop px) la barra deve già scorrere", scrubbing)
        assertTrue("la posizione si è già mossa ($position)", position > 0f)
        lift()
    }

    @Test fun `il tocco semplice funziona ancora`() {
        show(ViewMode.MONTH)
        compose.onNodeWithText("GIORNO").performClick()
        compose.waitForIdle()
        assertEquals(ViewMode.DAY, mode)
        assertEquals("un tocco non aggancia la barra: nessuna vibrazione d'aggancio", 0, activations)
    }

    // --- Aggancio (piano 1.8, variante C scelta dall'utente) ---

    @Test fun `tenendo fermo il dito la barra vibra e si aggancia, poi si scorre`() {
        show(ViewMode.MONTH)
        val mese = centerOf("MESE")
        compose.onRoot().performTouchInput { down(mese) }
        compose.mainClock.advanceTimeBy(longPress / 2)
        assertEquals("prima del tempo della pressione lunga: niente vibrazione", 0, activations)
        assertTrue("prima del tempo della pressione lunga non è agganciata", !scrubbing)
        compose.mainClock.advanceTimeBy(longPress)
        assertEquals("dopo il tempo della pressione lunga: una vibrazione d'aggancio", 1, activations)
        assertTrue("agganciata senza aver mosso il dito", scrubbing)
        // Ora si scorre fino ad AGENDA, anche a piccoli passi sotto la soglia
        val agenda = centerOf("AGENDA")
        compose.onRoot().performTouchInput { for (s in 1..12) moveTo(mese + (agenda - mese) * (s / 12f)) }
        compose.waitForIdle()
        lift()
        assertEquals(ViewMode.AGENDA, mode)
        assertEquals("la vibrazione d'aggancio arriva una volta sola", 1, activations)
        assertTrue("scatti tra le voci durante lo scorrimento", haptics.count { it == HapticFeedbackType.SegmentTick } >= 3)
    }

    @Test fun `trascinando subito vibra all'aggancio senza attese`() {
        show(ViewMode.MONTH)
        slide(centerOf("MESE"), centerOf("GIORNO"))
        assertTrue("agganciata subito", scrubbing)
        assertEquals("una vibrazione d'aggancio, subito", 1, activations)
        lift()
        assertEquals(ViewMode.DAY, mode)
        assertEquals(1, activations)
    }

    @Test fun `un tocco breve senza muoversi non aggancia`() {
        show(ViewMode.WEEK)
        compose.onRoot().performTouchInput { down(centerOf("SETT.")) }
        compose.mainClock.advanceTimeBy(longPress / 3)
        lift()
        assertEquals("niente vibrazione d'aggancio per un tocco breve", 0, activations)
        assertTrue("non sta scorrendo", !scrubbing)
        assertEquals(ViewMode.WEEK, mode)
    }
}
