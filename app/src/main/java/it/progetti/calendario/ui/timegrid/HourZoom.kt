package it.progetti.calendario.ui.timegrid

import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.PointerId
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Remeasurement
import androidx.compose.ui.layout.RemeasurementModifier
import it.progetti.calendario.ui.theme.TimeGridSizes

/**
 * Zoom con due dita della griglia oraria (piano 3.6): altezza e scorrimento cambiano INSIEME, prima che lo schermo si
 * disegni, così l'ora sotto le dita resta ferma. Cambiandoli in due tempi la griglia tremerebbe a ogni fotogramma.
 */
internal class HourZoom(private val scroll: ScrollState, private val hourHeight: () -> Float, private val onHourHeight: (Float) -> Unit) {

    private var remeasurement: Remeasurement? = null

    /** Da mettere sull'elemento che scorre, prima di verticalScroll: permette di rimisurarlo subito. */
    val modifier: Modifier = object : RemeasurementModifier {
        override fun onRemeasurementAvailable(remeasurement: Remeasurement) { this@HourZoom.remeasurement = remeasurement }
    }

    /** Ora (con la virgola) che sta all'altezza [y] dello schermo della griglia. */
    fun hourAt(y: Float, density: Float): Float = (scroll.value + y) / (hourHeight() * density)

    /** Porta l'altezza dell'ora a [height] punti (entro i limiti) tenendo l'ora [anchor] all'altezza [y]. */
    fun zoomTo(height: Float, anchor: Float, y: Float, density: Float) {
        val limited = height.coerceIn(TimeGridSizes.HourMin.value, TimeGridSizes.HourMax.value)
        if (limited != hourHeight()) {
            onHourHeight(limited)
            // Subito, non al prossimo fotogramma: lo scorrimento massimo deve essere già quello nuovo
            remeasurement?.forceRemeasure()
        }
        scroll.dispatchRawDelta(anchor * limited * density - y - scroll.value)
    }
}

/**
 * Due dita in qualunque punto della griglia: avvicinandole o allontanandole cambia l'altezza delle ore, spostandole
 * insieme si scorre. Con due dita giù nessun altro gesto riceve il tocco (scorrimento, cambio settimana, nuovo evento),
 * fino a quando tutte le dita sono alzate; con un dito solo non cambia niente. [onEnd]: zoom finito.
 */
internal fun Modifier.pinchHours(zoom: HourZoom, hourHeight: () -> Float, onEnd: () -> Unit): Modifier = pointerInput(zoom) {
    // Sotto questa distanza tra le dita un tremolio varrebbe un salto: si conta come se fossero a questa
    val minSpan = viewConfiguration.touchSlop
    awaitEachGesture {
        // Initial: si guarda il gesto PRIMA della griglia, dei riquadri e delle pagine
        awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        var event = currentEvent // le due dita possono arrivare insieme, già in questo primo evento
        var fingers = emptySet<PointerId>()
        var startSpan = minSpan
        var startHeight = 0f
        var anchor = 0f
        var zoomed = false
        while (true) {
            val pressed = event.changes.filter { it.pressed }
            if (pressed.size >= 2) {
                val center = pressed.fold(Offset.Zero) { sum, c -> sum + c.position } / pressed.size.toFloat()
                val span = pressed.map { (it.position - center).getDistance() }.average().toFloat().coerceAtLeast(minSpan)
                val now = pressed.map { it.id }.toSet()
                if (now != fingers) {
                    // Secondo dito appoggiato (o dita cambiate): si riparte da qui, senza salti
                    fingers = now
                    startSpan = span
                    startHeight = hourHeight()
                    anchor = zoom.hourAt(center.y, density)
                    zoomed = true
                } else zoom.zoomTo(startHeight * span / startSpan, anchor, center.y, density)
            } else fingers = emptySet()
            if (zoomed) event.changes.forEach { it.consume() }
            if (pressed.isEmpty()) break
            event = awaitPointerEvent(PointerEventPass.Initial)
        }
        if (zoomed) onEnd()
    }
}
