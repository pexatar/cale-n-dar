package it.progetti.calendario.ui

import org.junit.Assert.assertEquals
import org.junit.Test

class DockMathTest {

    // Quattro voci di larghezza diversa (come MESE, SETT., GIORNO, AGENDA), in pixel
    private val starts = floatArrayOf(0f, 100f, 180f, 300f)
    private val widths = floatArrayOf(100f, 80f, 120f, 110f)
    private val centers = FloatArray(4) { starts[it] + widths[it] / 2 } // 50, 140, 240, 355

    @Test fun `sul centro di una voce la posizione e' quella voce`() {
        assertEquals(0f, fingerToPosition(50f, centers), 0.001f)
        assertEquals(2f, fingerToPosition(240f, centers), 0.001f)
        assertEquals(3f, fingerToPosition(355f, centers), 0.001f)
    }

    @Test fun `tra due voci la posizione cresce in continuo, senza scatti`() {
        assertEquals(0.5f, fingerToPosition(95f, centers), 0.001f)   // a metà tra MESE e SETT.
        assertEquals(1.25f, fingerToPosition(165f, centers), 0.001f) // un quarto tra SETT. e GIORNO
        // Spostando il dito di poco, la posizione cambia di poco (nessun salto)
        assertEquals(fingerToPosition(120f, centers), fingerToPosition(121f, centers), 0.05f)
    }

    @Test fun `oltre i bordi resta sulla prima o sull'ultima voce`() {
        assertEquals(0f, fingerToPosition(-30f, centers), 0.001f)
        assertEquals(3f, fingerToPosition(999f, centers), 0.001f)
    }

    @Test fun `la pillola bianca scivola e cambia larghezza a meta' strada`() {
        assertEquals(0f to 100f, indicatorAt(0f, starts, widths))
        assertEquals(50f to 90f, indicatorAt(0.5f, starts, widths))   // a metà tra MESE (0, 100) e SETT. (100, 80)
        assertEquals(300f to 110f, indicatorAt(3f, starts, widths))
        assertEquals(300f to 110f, indicatorAt(7f, starts, widths))   // fuori scala: l'ultima voce
    }
}
