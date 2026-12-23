package it.progetti.calendario.ui.month

import android.graphics.Bitmap
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.ui.AppClock
import it.progetti.calendario.ui.theme.CalendarioTheme
import it.progetti.calendario.ui.theme.MonthSizes
import it.progetti.calendario.ui.theme.Sizes
import it.progetti.calendario.ui.weeksInGrid
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId
import kotlin.math.roundToInt

/**
 * Griglia del mese COMPATTA: le barrette degli impegni devono essere tutte intere (difetto della 1.0.27:
 * con 3 impegni la terza era alta 1 pixel). Disegna la griglia vera e misura le barrette in pixel.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "it-w461dp-h1026dp-night-374dpi")
class MonthCompactRenderTest {

    @get:Rule val compose = createComposeRule()

    private val zone = ZoneId.systemDefault()
    private val month = YearMonth.of(2026, 12)
    private val day = LocalDate.of(2026, 12, 17)
    private val crowded = LocalDate.of(2026, 12, 9)

    /** Colori unici, per ritrovare nell'immagine le barrette di ciascun giorno. */
    private val threeColor = 0xFF01C7FC.toInt()
    private val fourColor = 0xFFE67C73.toInt()

    private fun event(id: Long, d: LocalDate, hour: Int, color: Int) = EventInstance(
        eventId = id, title = "e$id", location = null, allDay = false, calendarId = 1, color = color,
        calendarName = "c", recurring = false,
        begin = d.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli(),
        end = d.atTime(hour + 1, 0).atZone(zone).toInstant().toEpochMilli(),
    )

    /** Altezze (in pixel) delle strisce orizzontali di colore [color] nell'immagine, dall'alto in basso. */
    private fun bars(bitmap: Bitmap, color: Int): List<Int> {
        val runs = mutableListOf<Int>()
        var current = 0
        for (y in 0 until bitmap.height) {
            val found = (0 until bitmap.width).any { x -> bitmap.getPixel(x, y) == color }
            if (found) current++ else if (current > 0) { runs += current; current = 0 }
        }
        if (current > 0) runs += current
        return runs
    }

    private fun check(name: String) {
        AppClock.update(ApplicationProvider.getApplicationContext()) // settimana del telefono
        val events = (1..3L).map { event(it, day, 8 + it.toInt(), threeColor) } +
            (4..7L).map { event(it, crowded, 4 + it.toInt(), fourColor) }
        compose.setContent {
            CalendarioTheme(dark = true) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Box(Modifier.fillMaxWidth().height(MonthSizes.CollapsedRow * month.weeksInGrid())) {
                        MonthGrid(month, events, today = day, selected = day, progress = 1f, onDayClick = {}, onDayLongClick = {})
                    }
                }
            }
        }
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File("build/screens").mkdirs()
        FileOutputStream("build/screens/$name.png").use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }

        val density = ApplicationProvider.getApplicationContext<android.content.Context>().resources.displayMetrics.density
        val barPx = (Sizes.EventBarMedium.value * density).roundToInt()
        listOf(threeColor, fourColor).forEach { color ->
            val heights = bars(bitmap, color)
            assertEquals("barrette del giorno (colore ${Integer.toHexString(color)}): $heights", 3, heights.size)
            heights.forEach { assertTrue("barretta schiacciata: $it px invece di $barPx ($heights)", it >= barPx - 1) }
        }
    }

    @Test fun `tre barrette intere sul telefono dell'utente`() = check("month-compact-utente")

    @Test
    @Config(qualifiers = "it-w411dp-h914dp-night-420dpi")
    fun `tre barrette intere con la densita piu comune`() = check("month-compact-420")
}
