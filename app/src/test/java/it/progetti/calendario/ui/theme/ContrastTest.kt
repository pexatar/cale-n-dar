package it.progetti.calendario.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.compositeOver
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Piano 4.1: i contrasti della bibbia (§2 e §11), misurati sui colori veri invece che a occhio. */
class ContrastTest {

    /** I colori degli eventi di Google, con i loro nomi. */
    private val google = mapOf(
        "Lavanda" to 0xFF7986CB, "Salvia" to 0xFF33B679, "Vinaccia" to 0xFF8E24AA, "Fenicottero" to 0xFFE67C73, "Banana" to 0xFFF6BF26,
        "Mandarino" to 0xFFF4511E, "Pavone" to 0xFF039BE5, "Grafite" to 0xFF616161, "Mirtillo" to 0xFF3F51B5, "Basilico" to 0xFF0B8043,
        "Pomodoro" to 0xFFD50000,
    ).mapValues { Color(it.value) }

    private fun atLeast(limit: Float, text: Color, background: Color, what: String) {
        val value = contrast(text, background)
        assertTrue("$what: contrasto $value, minimo $limit", value >= limit)
    }

    @Test fun `la misura e' quella delle linee guida`() {
        assertEquals(21f, contrast(Color.Black, Color.White), 0.01f)
        assertEquals(1f, contrast(Palette.Red, Palette.Red), 0f)
    }

    @Test fun `le scritte sui colori degli eventi si leggono su qualunque colore`() {
        google.forEach { (name, color) -> atLeast(4.5f, color.readableTextColor(), color, name) }
        for (r in 0..255 step 15) for (g in 0..255 step 15) for (b in 0..255 step 15) {
            val color = Color(r, g, b)
            atLeast(4.5f, color.readableTextColor(), color, "$r,$g,$b")
        }
    }

    @Test fun `orario e luogo nei riquadri si leggono in chiaro e in scuro`() {
        google.forEach { (name, color) ->
            val fill = color.copy(alpha = Alpha.EventFill)
            atLeast(4.5f, Palette.Light.TextOnFill, fill.compositeOver(Palette.Light.Background), "$name in chiaro")
            atLeast(4.5f, Palette.Dark.TextOnFill, fill.compositeOver(Palette.Dark.Background), "$name in scuro")
        }
    }

    @Test fun `testo secondario almeno 5 su ogni sfondo dove si usa`() {
        listOf(Palette.Light.Background, Palette.Light.Cell, Palette.Light.ContainerHigh).forEach { atLeast(5f, Palette.Light.TextSecondary, it, "chiaro") }
        listOf(Palette.Dark.Background, Palette.Dark.Cell, Palette.Dark.ContainerHigh, Palette.Dark.ContainerHighest)
            .forEach { atLeast(5f, Palette.Dark.TextSecondary, it, "scuro") }
    }

    @Test fun `le linee della griglia si vedono in chiaro quasi quanto in scuro`() {
        val dark = contrast(Palette.Dark.Divider, Palette.Dark.Background)
        assertEquals(dark, contrast(Palette.Light.Divider, Palette.Light.Background), 0.15f)
    }
}
