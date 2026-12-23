package it.progetti.calendario.ui.event

import it.progetti.calendario.ui.theme.TextGrowth
import it.progetti.calendario.ui.theme.LimitedText
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import it.progetti.calendario.R
import it.progetti.calendario.ui.AppClock
import it.progetti.calendario.ui.AppLocale
import it.progetti.calendario.ui.theme.CalendarType
import it.progetti.calendario.ui.theme.ClockSizes
import it.progetti.calendario.ui.theme.LocalExtraColors
import it.progetti.calendario.ui.theme.Radius
import it.progetti.calendario.ui.theme.Sizes
import it.progetti.calendario.ui.theme.Spacing
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

/*
 * Orologio a puntini (piano 1.9, scelta A dell'utente): sostituisce il quadrante standard di Android, che
 * "cozzava" con la grafica a puntini ed era invisibile nel tema chiaro (bianco su bianco).
 * In alto ore e minuti a puntini (la parte che si sta scegliendo in negativo), sotto il quadrante rotondo con
 * numeri, lancetta e tacche a puntini. Come l'orologio di Android: si sceglie l'ora, poi si passa da soli ai
 * minuti; a 24 ore le ore 12-23 stanno sull'anello interno, a 12 ore c'è AM/PM.
 */

/** Ora scelta nell'orologio. [hour] va da 0 a 23 anche a 12 ore; [editingMinutes]: si stanno scegliendo i minuti. */
@Stable
internal class DotTimeState(hour: Int, minute: Int, val is24Hour: Boolean, editingMinutes: Boolean = false) {
    var hour by mutableIntStateOf(hour)
    var minute by mutableIntStateOf(minute)
    var editingMinutes by mutableStateOf(editingMinutes)

    val isPm: Boolean get() = hour >= 12
    val time: LocalTime get() = LocalTime.of(hour, minute)

    /** Passa al mattino o al pomeriggio tenendo la stessa ora sul quadrante (solo a 12 ore). */
    fun setPm(pm: Boolean) {
        if (pm != isPm) hour = (hour + 12) % 24
    }

    companion object {
        /** Conserva la scelta se il telefono ruota o l'app va in secondo piano. */
        val Saver = listSaver<DotTimeState, Any>(
            save = { listOf(it.hour, it.minute, it.is24Hour, it.editingMinutes) },
            restore = { DotTimeState(it[0] as Int, it[1] as Int, it[2] as Boolean, it[3] as Boolean) },
        )
    }
}

@Composable
internal fun rememberDotTimeState(initial: LocalTime, is24Hour: Boolean = AppClock.is24Hour): DotTimeState =
    rememberSaveable(initial, is24Hour, saver = DotTimeState.Saver) { DotTimeState(initial.hour, initial.minute, is24Hour) }

/**
 * Geometria del quadrante, separata dal disegno per poterla provare nei test.
 * Gli angoli sono in radianti, in senso orario, con lo 0 in alto (le 12).
 */
internal object DialMath {
    private const val FULL = (2 * PI).toFloat()

    /** Angolo del punto (dx, dy) rispetto al centro (y verso il basso, come sullo schermo). */
    fun angle(dx: Float, dy: Float): Float {
        val a = atan2(dx, -dy)
        return if (a < 0f) a + FULL else a
    }

    /** Tacca più vicina all'angolo, su [steps] tacche (0 in alto). */
    fun position(angle: Float, steps: Int): Int = (angle / (FULL / steps)).roundToInt() % steps

    /** Ora indicata: a 24 ore l'anello interno vale 12-23; a 12 ore resta il mattino o il pomeriggio di [pm]. */
    fun hourAt(angle: Float, inner: Boolean, is24Hour: Boolean, pm: Boolean): Int {
        val p = position(angle, 12)
        return if (is24Hour) (if (inner) p + 12 else p) else p + if (pm) 12 else 0
    }

    /** Minuto indicato: trascinando, minuto per minuto; con un tocco, il multiplo di 5 più vicino. */
    fun minuteAt(angle: Float, tap: Boolean): Int = if (tap) position(angle, 12) * 5 else position(angle, 60)

    fun hourAngle(hour: Int): Float = (hour % 12) * FULL / 12
    fun minuteAngle(minute: Int): Float = minute * FULL / 60

    /** Punto a distanza [radius] dal centro, nella direzione [angle]. */
    fun point(center: Offset, radius: Float, angle: Float) = Offset(center.x + radius * sin(angle), center.y - radius * cos(angle))
}

/** Etichetta del quadrante per i test. */
internal const val DIAL_TAG = "quadrante"

/** Orologio completo: ore e minuti in alto, quadrante sotto. */
@Composable
internal fun DotTimePicker(state: DotTimeState) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        TimeFields(state)
        Spacer(Modifier.height(Spacing.XXXL))
        Dial(state)
    }
}

/* ---------- In alto: ore : minuti (e AM/PM) ---------- */

@Composable
private fun TimeFields(state: DotTimeState) {
    val hourText = if (state.is24Hour) "%02d".format(Locale.ROOT, state.hour) else twelveHour(state.hour).toString()
    Row(verticalAlignment = Alignment.CenterVertically) {
        TimeField(hourText, stringResource(R.string.clock_hours), selected = !state.editingMinutes) { state.editingMinutes = false }
        Box(Modifier.width(Spacing.XXL), contentAlignment = Alignment.Center) {
            Text(":", style = CalendarType.PickerTime, color = MaterialTheme.colorScheme.onBackground)
        }
        TimeField("%02d".format(Locale.ROOT, state.minute), stringResource(R.string.clock_minutes), selected = state.editingMinutes) {
            state.editingMinutes = true
        }
        if (!state.is24Hour) {
            Spacer(Modifier.width(Spacing.M))
            PeriodSelector(state)
        }
    }
}

/** Riquadro delle ore o dei minuti: quello che si sta scegliendo è in negativo, l'altro come le pillole neutre. */
@Composable
private fun TimeField(text: String, label: String, selected: Boolean, onClick: () -> Unit) {
    val extra = LocalExtraColors.current
    val fg = MaterialTheme.colorScheme.onBackground
    val shape = RoundedCornerShape(Radius.L)
    Box(
        Modifier
            .size(ClockSizes.FieldWidth, ClockSizes.FieldHeight)
            .clip(shape)
            .background(if (selected) fg else MaterialTheme.colorScheme.surfaceContainerHighest)
            .then(if (selected) Modifier else Modifier.border(Spacing.Hairline, extra.outline, shape))
            .selectable(selected, role = Role.Tab, onClick = onClick)
            .semantics { contentDescription = label },
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = CalendarType.PickerTime, color = if (selected) MaterialTheme.colorScheme.background else fg)
    }
}

/** AM/PM (solo a 12 ore), con i nomi della lingua dell'app; la scelta attiva in negativo. */
@Composable
private fun PeriodSelector(state: DotTimeState) {
    val extra = LocalExtraColors.current
    val shape = RoundedCornerShape(Radius.L)
    val names = remember(AppLocale) {
        val f = DateTimeFormatter.ofPattern("a", AppLocale)
        f.format(LocalTime.MIDNIGHT) to f.format(LocalTime.NOON)
    }
    Column(
        Modifier
            .size(ClockSizes.PeriodWidth, ClockSizes.FieldHeight)
            .clip(shape)
            .border(Spacing.Hairline, extra.outline, shape),
    ) {
        PeriodOption(names.first, selected = !state.isPm) { state.setPm(false) }
        Box(Modifier.fillMaxWidth().height(Spacing.Hairline).background(extra.outline))
        PeriodOption(names.second, selected = state.isPm) { state.setPm(true) }
    }
}

@Composable
private fun ColumnScope.PeriodOption(text: String, selected: Boolean, onClick: () -> Unit) {
    val fg = MaterialTheme.colorScheme.onBackground
    Box(
        Modifier
            .fillMaxWidth()
            .weight(1f)
            .background(if (selected) fg else Color.Transparent)
            .selectable(selected, role = Role.RadioButton, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            color = if (selected) MaterialTheme.colorScheme.background else LocalExtraColors.current.secondaryText,
        )
    }
}

/* ---------- Il quadrante ---------- */

/** Un numero del quadrante: [value] è l'ora (0-23) o il minuto; [inner]: anello interno (ore 12-23 a 24 ore). */
private class DialLabel(val text: String, val value: Int, val angle: Float, val inner: Boolean)

private fun twelveHour(hour: Int): Int = (hour % 12).let { if (it == 0) 12 else it }

private fun dialLabels(minutes: Boolean, is24Hour: Boolean): List<DialLabel> = when {
    minutes -> (0 until 12).map { DialLabel("%02d".format(Locale.ROOT, it * 5), it * 5, DialMath.minuteAngle(it * 5), inner = false) }
    is24Hour -> (0 until 24).map { DialLabel(it.toString(), it, DialMath.hourAngle(it), inner = it >= 12) }
    else -> (0 until 12).map { DialLabel(twelveHour(it).toString(), it, DialMath.hourAngle(it), inner = false) }
}

@Composable
private fun Dial(state: DotTimeState) = LimitedText(TextGrowth.Dial) {
    val fg = MaterialTheme.colorScheme.onBackground
    val inverse = MaterialTheme.colorScheme.background
    val disc = MaterialTheme.colorScheme.surfaceContainerHighest
    val extra = LocalExtraColors.current
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val minutes = state.editingMinutes
    val labels = remember(minutes, state.is24Hour) { dialLabels(minutes, state.is24Hour) }
    val layouts = remember(labels, measurer) { labels.map { measurer.measure(it.text, CalendarType.DialNumber) } }

    // Dove punta la lancetta: anello interno solo per le ore 12-23 a 24 ore
    val handAngle = if (minutes) DialMath.minuteAngle(state.minute) else DialMath.hourAngle(state.hour)
    val handOnInner = !minutes && state.is24Hour && state.hour >= 12
    val selectedValue = when {
        minutes -> state.minute
        state.is24Hour -> state.hour
        else -> state.hour % 12
    }

    /** Sceglie il valore indicato dal dito; vibra a ogni scatto, come la barra in basso. */
    fun pick(position: Offset, center: Offset, split: Float, tap: Boolean) {
        val d = position - center
        val angle = DialMath.angle(d.x, d.y)
        val changed = if (state.editingMinutes) {
            val m = DialMath.minuteAt(angle, tap)
            (m != state.minute).also { state.minute = m }
        } else {
            val h = DialMath.hourAt(angle, inner = d.getDistance() < split, is24Hour = state.is24Hour, pm = state.isPm)
            (h != state.hour).also { state.hour = h }
        }
        if (changed) haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
    }

    Box(
        Modifier
            .size(ClockSizes.Dial)
            .testTag(DIAL_TAG)
            .pointerInput(state) {
                awaitEachGesture {
                    val down = awaitFirstDown()
                    val center = Offset(size.width / 2f, size.height / 2f)
                    val split = ((ClockSizes.OuterRing + ClockSizes.InnerRing) / 2).toPx()
                    // Le ore si scelgono subito; i minuti solo quando si capisce se è un tocco o un trascinamento
                    if (!state.editingMinutes) pick(down.position, center, split, tap = false)
                    down.consume()
                    var dragging = false
                    var lifted = false
                    while (true) {
                        val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                        if (!change.pressed) { lifted = true; break }
                        if (!dragging && (change.position - down.position).getDistance() > viewConfiguration.touchSlop) dragging = true
                        if (dragging) pick(change.position, center, split, tap = false)
                        change.consume()
                    }
                    if (!lifted) return@awaitEachGesture
                    if (state.editingMinutes) {
                        if (!dragging) pick(down.position, center, split, tap = true)
                    } else {
                        state.editingMinutes = true // scelta l'ora, si passa ai minuti (come l'orologio di Android)
                    }
                }
            },
    ) {
        Canvas(Modifier.fillMaxSize()) {
            val c = center
            val r = size.minDimension / 2f
            // Disco con bordo sottile (visibile anche in chiaro, dove il disco è bianco come il pannello)
            drawCircle(disc, r, c)
            val hair = Spacing.Hairline.toPx()
            drawCircle(extra.outline, r - hair / 2f, c, style = Stroke(hair))
            // 60 tacche dei minuti, più grandi ogni 5 (variante "disco con tacche" scelta dall'utente il 20/12/2026)
            val ring = ClockSizes.TickRing.toPx()
            for (i in 0 until 60) {
                val major = i % 5 == 0
                drawCircle(
                    if (major) extra.secondaryText else extra.outline,
                    (if (major) ClockSizes.TickMajor else ClockSizes.Tick).toPx() / 2f,
                    DialMath.point(c, ring, DialMath.minuteAngle(i)),
                )
            }

            // Lancetta a puntini dal perno al cerchio della scelta
            val handRadius = (if (handOnInner) ClockSizes.InnerRing else ClockSizes.OuterRing).toPx()
            val selRadius = ClockSizes.Selector.toPx() / 2f
            val end = DialMath.point(c, handRadius, handAngle)
            drawCircle(fg, ClockSizes.Pivot.toPx() / 2f, c)
            val step = ClockSizes.HandStep.toPx()
            val dot = ClockSizes.HandDot.toPx() / 2f
            var dist = step
            while (dist < handRadius - selRadius - dot) {
                drawCircle(fg, dot, DialMath.point(c, dist, handAngle))
                dist += step
            }
            drawCircle(fg, selRadius, end)
            // Minuto fuori dai numeri (es. 13): un puntino in negativo al centro del cerchio
            if (minutes && state.minute % 5 != 0) drawCircle(inverse, dot, end)

            // Numeri: tutti normali, poi di nuovo in negativo ma solo dentro il cerchio della scelta
            drawLabels(labels, layouts, c, fg)
            clipPath(Path().apply { addOval(Rect(end, selRadius)) }) { drawLabels(labels, layouts, c, inverse) }
        }

        // Per TalkBack: ogni numero è una scelta che si legge e si può toccare (il disegno sta nel Canvas)
        val half = Sizes.TouchTarget / 2
        labels.forEach { label ->
            val description = if (minutes) pluralStringResource(R.plurals.clock_minute_value, label.value, label.value)
            else pluralStringResource(R.plurals.clock_hour_value, twelveOrSame(label.value, state.is24Hour), twelveOrSame(label.value, state.is24Hour))
            val ring = if (label.inner) ClockSizes.InnerRing else ClockSizes.OuterRing
            val center = with(density) {
                DialMath.point(Offset((ClockSizes.Dial / 2).toPx(), (ClockSizes.Dial / 2).toPx()), ring.toPx(), label.angle)
            }
            Box(
                Modifier
                    .offset { IntOffset((center.x - half.toPx()).roundToInt(), (center.y - half.toPx()).roundToInt()) }
                    .size(Sizes.TouchTarget)
                    .semantics {
                        contentDescription = description
                        role = Role.RadioButton
                        selected = label.value == selectedValue
                        onClick {
                            if (minutes) state.minute = label.value
                            else {
                                state.hour = if (state.is24Hour) label.value else label.value + if (state.isPm) 12 else 0
                                state.editingMinutes = true
                            }
                            true
                        }
                    },
            )
        }
    }
}

private fun twelveOrSame(hour: Int, is24Hour: Boolean): Int = if (is24Hour) hour else twelveHour(hour)

private fun DrawScope.drawLabels(labels: List<DialLabel>, layouts: List<TextLayoutResult>, c: Offset, color: Color) {
    labels.forEachIndexed { i, label ->
        val layout = layouts[i]
        val ring = (if (label.inner) ClockSizes.InnerRing else ClockSizes.OuterRing).toPx()
        val p = DialMath.point(c, ring, label.angle)
        drawText(layout, color, Offset(p.x - layout.size.width / 2f, p.y - layout.size.height / 2f))
    }
}
