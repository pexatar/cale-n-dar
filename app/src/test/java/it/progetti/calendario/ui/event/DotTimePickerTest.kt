package it.progetti.calendario.ui.event

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.TouchInjectionScope
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.click
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import it.progetti.calendario.ui.theme.CalendarioTheme
import it.progetti.calendario.ui.theme.ClockSizes
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalTime
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.sin

/**
 * Orologio a puntini (piano 1.9): geometria del quadrante, tocchi e trascinamenti su ore e minuti,
 * 12 e 24 ore, lettura con TalkBack e conservazione della scelta quando il telefono ruota.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "it-w461dp-h1026dp-night-374dpi")
class DotTimePickerTest {

    @get:Rule val compose = createComposeRule()

    private lateinit var state: DotTimeState
    /** Vibrazioni chieste dal quadrante, nell'ordine. */
    private val haptics = mutableListOf<HapticFeedbackType>()
    private val ticks get() = haptics.count { it == HapticFeedbackType.SegmentTick }
    /** Soglia di Android (in pixel) oltre la quale un tocco diventa un trascinamento. */
    private var touchSlop = 0f

    private fun show(time: LocalTime, is24Hour: Boolean = true, minutes: Boolean = false) {
        state = DotTimeState(time.hour, time.minute, is24Hour, minutes)
        compose.setContent {
            touchSlop = LocalViewConfiguration.current.touchSlop
            val recorder = object : HapticFeedback {
                override fun performHapticFeedback(hapticFeedbackType: HapticFeedbackType) { haptics += hapticFeedbackType }
            }
            CompositionLocalProvider(LocalHapticFeedback provides recorder) {
                CalendarioTheme(dark = true) {
                    Surface(color = MaterialTheme.colorScheme.background) { DotTimePicker(state) }
                }
            }
        }
    }

    /** Punto del quadrante a [degrees] gradi (0 in alto, senso orario) e alla distanza [ring] dal centro. */
    private fun TouchInjectionScope.at(degrees: Double, ring: Dp): Offset {
        val a = degrees * PI / 180
        val r = ring.toPx()
        return Offset(center.x + (r * sin(a)).toFloat(), center.y - (r * cos(a)).toFloat())
    }

    private val dial get() = compose.onNodeWithTag(DIAL_TAG)

    // --- Geometria ---

    @Test
    fun `angoli e valori del quadrante`() {
        val eps = 1e-4f
        assertEquals(0f, DialMath.angle(0f, -1f), eps)               // in alto
        assertEquals((PI / 2).toFloat(), DialMath.angle(1f, 0f), eps) // a destra
        assertEquals(PI.toFloat(), DialMath.angle(0f, 1f), eps)       // in basso
        assertEquals((3 * PI / 2).toFloat(), DialMath.angle(-1f, 0f), eps)
        // Appena prima delle 12 si torna a 0, non a 12
        assertEquals(0, DialMath.position((2 * PI).toFloat() - 0.01f, 12))
        val right = (PI / 2).toFloat()
        assertEquals(3, DialMath.hourAt(right, inner = false, is24Hour = true, pm = false))
        assertEquals(15, DialMath.hourAt(right, inner = true, is24Hour = true, pm = false))
        assertEquals(15, DialMath.hourAt(right, inner = false, is24Hour = false, pm = true))
        assertEquals(3, DialMath.hourAt(right, inner = true, is24Hour = false, pm = false)) // a 12 ore l'anello non conta
        val thirteen = DialMath.minuteAngle(13)
        assertEquals(13, DialMath.minuteAt(thirteen, tap = false))
        assertEquals(15, DialMath.minuteAt(thirteen, tap = true))
        assertEquals(0, DialMath.minuteAt(DialMath.minuteAngle(58), tap = true)) // 58 col tocco va a 00, non a 60
    }

    // --- Ore ---

    @Test
    fun `toccando un'ora dell'anello interno la sceglie e passa ai minuti`() {
        show(LocalTime.of(21, 30))
        dial.performTouchInput { click(at(90.0, ClockSizes.InnerRing)) }
        compose.waitForIdle()
        assertEquals(15, state.hour)
        assertEquals(30, state.minute)
        assertTrue(state.editingMinutes)
        assertEquals(1, ticks)
    }

    @Test
    fun `toccando l'anello esterno a 24 ore si sceglie un'ora del mattino`() {
        show(LocalTime.of(21, 30))
        dial.performTouchInput { click(at(90.0, ClockSizes.OuterRing)) }
        compose.waitForIdle()
        assertEquals(3, state.hour)
    }

    @Test
    fun `trascinando sulle ore vibra a ogni ora e alla fine passa ai minuti`() {
        show(LocalTime.of(21, 30))
        dial.performTouchInput {
            down(at(270.0, ClockSizes.InnerRing))
            for (d in 271..330) moveTo(at(d.toDouble(), ClockSizes.InnerRing))
            assertFalse("durante il trascinamento resta sulle ore", state.editingMinutes)
            up()
        }
        compose.waitForIdle()
        assertEquals(23, state.hour)
        assertEquals(2, ticks) // 22 e 23
        assertTrue(state.editingMinutes)
    }

    // --- Minuti ---

    @Test
    fun `un tocco sui minuti va al multiplo di 5 piu vicino`() {
        show(LocalTime.of(21, 30), minutes = true)
        dial.performTouchInput { click(at(13 * 6.0, ClockSizes.OuterRing)) }
        compose.waitForIdle()
        assertEquals(15, state.minute)
        assertEquals(21, state.hour)
        assertTrue(state.editingMinutes)
        assertEquals(1, ticks)
    }

    @Test
    fun `trascinando sui minuti si sceglie minuto per minuto`() {
        show(LocalTime.of(21, 30), minutes = true)
        var firstMinute = 0
        dial.performTouchInput {
            val start = at(180.0, ClockSizes.OuterRing)
            down(start)
            for (d in 181..222) {
                val p = at(d.toDouble(), ClockSizes.OuterRing)
                // Il primo minuto scelto è quello dove il dito supera la soglia di Android
                if (firstMinute == 0 && (p - start).getDistance() > touchSlop) firstMinute = Math.round(d / 6.0).toInt()
                moveTo(p)
            }
            up()
        }
        compose.waitForIdle()
        assertEquals(37, state.minute)
        assertTrue("il trascinamento parte vicino al 30 ($firstMinute)", firstMinute in 31..33)
        assertEquals(37 - firstMinute + 1, ticks) // una vibrazione per ogni minuto, dal primo al 37
        assertEquals(21, state.hour)
    }

    // --- In alto: ore, minuti, AM/PM ---

    @Test
    fun `i riquadri in alto scelgono se cambiare ore o minuti`() {
        show(LocalTime.of(21, 30))
        compose.onNodeWithContentDescription("Minuti").assertIsNotSelected().performClick()
        assertTrue(state.editingMinutes)
        compose.onNodeWithContentDescription("Minuti").assertIsSelected()
        compose.onNodeWithContentDescription("Ore").performClick()
        assertFalse(state.editingMinutes)
    }

    @Test
    fun `a 12 ore AM e PM cambiano meta giornata e il quadrante la conserva`() {
        show(LocalTime.of(21, 30), is24Hour = false)
        compose.onNodeWithText("9").assertExists() // in alto l'ora è senza zero davanti
        compose.onNodeWithText("AM").performClick()
        assertEquals(9, state.hour)
        dial.performTouchInput { click(at(90.0, ClockSizes.OuterRing)) }
        compose.waitForIdle()
        assertEquals(3, state.hour)
        compose.onNodeWithText("PM").performClick()
        assertEquals(15, state.hour)
    }

    // --- TalkBack ---

    @Test
    fun `con TalkBack ogni numero si legge e si sceglie`() {
        show(LocalTime.of(21, 30))
        compose.onNodeWithContentDescription("21 ore").assertIsSelected()
        compose.onNodeWithContentDescription("15 ore").assertIsNotSelected().performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(15, state.hour)
        assertTrue(state.editingMinutes)
        compose.onNodeWithContentDescription("30 minuti").assertIsSelected()
        compose.onNodeWithContentDescription("45 minuti").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(45, state.minute)
    }

    // --- Rotazione ---

    @Test
    fun `la scelta resta se il telefono ruota`() {
        val restore = StateRestorationTester(compose)
        var current: DotTimeState? = null
        restore.setContent { current = rememberDotTimeState(LocalTime.of(21, 30), is24Hour = true) }
        current!!.hour = 15
        current!!.minute = 45
        current!!.editingMinutes = true
        current = null
        restore.emulateSavedInstanceStateRestore()
        assertEquals(LocalTime.of(15, 45), current!!.time)
        assertTrue(current!!.editingMinutes)
    }
}
