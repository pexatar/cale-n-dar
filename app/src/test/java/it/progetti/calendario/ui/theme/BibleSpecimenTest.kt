package it.progetti.calendario.ui.theme

import android.graphics.Bitmap
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.ui.components.DotSmiley
import it.progetti.calendario.ui.AppClock
import it.progetti.calendario.ui.month.DaySummary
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
 * Disegna il campionario della bibbia grafica (docs/bibbia-grafica.md) con i colori, i caratteri,
 * le misure e i componenti VERI dell'app, in tema scuro e chiaro. Le immagini finiscono in
 * app/build/bibbia/ e si copiano in docs/bibbia/ quando la bibbia cambia.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "it-w411dp-h1600dp-night-420dpi")
class BibleSpecimenTest {

    @get:Rule val compose = createComposeRule()

    private fun save(name: String) {
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File("build/bibbia").mkdirs()
        FileOutputStream("build/bibbia/$name.png").use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    private fun page(dark: Boolean, content: @Composable () -> Unit) {
        AppClock.update(androidx.test.core.app.ApplicationProvider.getApplicationContext()) // come fa MainActivity
        compose.mainClock.autoAdvance = false // la faccina fa l'occhiolino all'infinito: fermo il tempo
        compose.setContent {
            CalendarioTheme(dark = dark) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    Column(Modifier.fillMaxWidth().padding(Spacing.XL), verticalArrangement = Arrangement.spacedBy(Spacing.L)) {
                        content()
                    }
                }
            }
        }
        compose.mainClock.advanceTimeByFrame()
    }

    @Test fun `fondamenta scuro`() { page(dark = true) { Foundations(dark = true) }; save("1-fondamenta-scuro") }
    @Test fun `fondamenta chiaro`() { page(dark = false) { Foundations(dark = false) }; save("2-fondamenta-chiaro") }
    @Test fun `componenti scuro`() { page(dark = true) { Components() }; save("3-componenti-scuro") }
    @Test fun `componenti chiaro`() { page(dark = false) { Components() }; save("4-componenti-chiaro") }
}

@Composable
private fun SectionTitle(text: String) {
    Text(text, style = MaterialTheme.typography.headlineSmall, modifier = Modifier.padding(top = Spacing.S))
}

@Composable
private fun Caption(text: String) {
    Text(text, style = MaterialTheme.typography.labelSmall, color = LocalExtraColors.current.secondaryText)
}

private fun hex(c: Color) = "#%06X".format(c.toArgb() and 0xFFFFFF)

@Composable
private fun Foundations(dark: Boolean) {
    Text("BIBBIA GRAFICA", style = MaterialTheme.typography.headlineMedium)
    Caption(if (dark) "TEMA SCURO  ·  FONDAMENTA" else "TEMA CHIARO  ·  FONDAMENTA")

    SectionTitle("PALETTE")
    val colors = if (dark) listOf(
        "Background" to Palette.Dark.Background, "CellOutside" to Palette.Dark.CellOutside,
        "Container" to Palette.Dark.Container, "Cell" to Palette.Dark.Cell,
        "ContainerHigh" to Palette.Dark.ContainerHigh, "ContainerHighest" to Palette.Dark.ContainerHighest,
        "Outline" to Palette.Dark.Outline, "Divider" to Palette.Dark.Divider,
        "TextPrimary" to Palette.Dark.TextPrimary, "TextSecondary" to Palette.Dark.TextSecondary,
        "Red" to Palette.Red,
    ) else listOf(
        "Background" to Palette.Light.Background, "CellOutside" to Palette.Light.CellOutside,
        "Container" to Palette.Light.Container, "Cell" to Palette.Light.Cell,
        "ContainerHigh" to Palette.Light.ContainerHigh, "ContainerHighest" to Palette.Light.ContainerHighest,
        "Outline" to Palette.Light.Outline, "Divider" to Palette.Light.Divider,
        "TextPrimary" to Palette.Light.TextPrimary, "TextSecondary" to Palette.Light.TextSecondary,
        "Red" to Palette.Red,
    )
    colors.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth()) {
            pair.forEach { (name, color) ->
                Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        Modifier.size(Sizes.TouchTarget).background(color, RoundedCornerShape(Radius.M))
                            .border(Spacing.Hairline, LocalExtraColors.current.outline, RoundedCornerShape(Radius.M)),
                    )
                    Column(Modifier.padding(start = Spacing.S)) {
                        Text(name, style = MaterialTheme.typography.labelLarge)
                        Caption(hex(color))
                    }
                }
            }
            if (pair.size == 1) Box(Modifier.weight(1f))
        }
    }

    SectionTitle("PUNTINI")
    Text("DICEMBRE  34", style = MaterialTheme.typography.headlineLarge)
    Text("DICEMBRE  28", style = MaterialTheme.typography.headlineMedium)
    Text("NUOVO EVENTO  22", style = MaterialTheme.typography.headlineSmall)

    SectionTitle("SISTEMA")
    listOf<Pair<String, TextStyle>>(
        "Giocatori, anno in alto · titleMedium 16" to MaterialTheme.typography.titleMedium,
        "Titolo evento in elenco · bodyLarge 16" to MaterialTheme.typography.bodyLarge,
        "Nome del calendario · bodyMedium 14" to MaterialTheme.typography.bodyMedium,
        "10:30 – 11:30 · Milano · bodySmall 12" to MaterialTheme.typography.bodySmall,
        "MESE  SETT.  GIORNO · labelLarge 14" to MaterialTheme.typography.labelLarge,
        "LUN MAR MER · labelSmall 11" to MaterialTheme.typography.labelSmall,
        "Titolo nel dettaglio · 26" to CalendarType.EventTitle,
        "Numero cella 13 · chip 10 · ore 11" to CalendarType.CellNumber,
    ).forEach { (sample, style) -> Text(sample, style = style) }

    SectionTitle("SPAZIATURE")
    listOf(
        "XXS" to Spacing.XXS, "XS" to Spacing.XS, "S" to Spacing.S, "M" to Spacing.M, "L" to Spacing.L,
        "XL" to Spacing.XL, "XXL" to Spacing.XXL, "XXXL" to Spacing.XXXL,
    ).forEach { (name, value) -> Bar(name, value) }

    SectionTitle("RAGGI")
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.M)) {
        listOf("XS" to Radius.XS, "S" to Radius.S, "M" to Radius.M, "L" to Radius.L, "XL" to Radius.XL, "XXL" to Radius.XXL)
            .forEach { (name, r) ->
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Box(Modifier.size(Sizes.TouchTarget).background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(r)))
                    Caption("$name ${r.value.toInt()}")
                }
            }
    }
}

@Composable
private fun Bar(name: String, value: Dp) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(name, style = MaterialTheme.typography.labelLarge, modifier = Modifier.width(56.dp))
        Box(Modifier.width(value * 4).height(Spacing.M).background(Palette.Red))
        Caption("  ${value.value.toInt()} punti")
    }
}

private val sampleDay: LocalDate = LocalDate.of(2026, 12, 4)

private fun sample(title: String, hour: Int, minutes: Int, color: Long, location: String? = null): EventInstance {
    val zone = ZoneId.of("Europe/Rome")
    val begin = sampleDay.atTime(hour, 0).atZone(zone).toInstant().toEpochMilli()
    return EventInstance(
        eventId = hour.toLong(), begin = begin, end = begin + minutes * 60_000L, title = title, location = location,
        allDay = false, calendarId = 1, color = color.toInt(), calendarName = "c", recurring = false,
    )
}

@Composable
private fun Components() {
    Text("COMPONENTI", style = MaterialTheme.typography.headlineMedium)
    val extra = LocalExtraColors.current

    SectionTitle("OGGI")
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.L), verticalAlignment = Alignment.CenterVertically) {
        listOf(Sizes.TodayWidget, Sizes.TodayCell, Sizes.TodayHeader).forEach { size ->
            Box(Modifier.size(size).background(extra.todayBackground, Radius.Today), contentAlignment = Alignment.Center) {
                Text("17", style = CalendarType.CellNumberToday, color = extra.todayText)
            }
        }
        Box(
            Modifier.size(Sizes.TodayButton).border(Sizes.TodayButtonBorder, MaterialTheme.colorScheme.onBackground, Radius.Today),
            contentAlignment = Alignment.Center,
        ) { Text("17", style = CalendarType.TodayButtonNumber) }
        Caption("20 · 22 · 30 · 38  (27%)")
    }

    SectionTitle("CHIP E BARRETTE")
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.S), verticalAlignment = Alignment.CenterVertically) {
        val green = Color(0xFF16A765)
        Text(
            "Natale", style = CalendarType.Chip, color = green.readableTextColor(),
            modifier = Modifier.background(green, RoundedCornerShape(Radius.S)).padding(horizontal = Spacing.XS, vertical = Spacing.Hairline),
        )
        Box(Modifier.width(Sizes.EventBarThin).height(15.dp).background(Palette.Red))
        Text("FORMULA 1", style = CalendarType.Chip)
        Box(Modifier.width(Sizes.EventBar * 6).height(Sizes.EventBarMedium).background(Color(0xFF4986E7), RoundedCornerShape(Radius.XS)))
        Box(Modifier.size(Sizes.ColorDot).background(Color(0xFF4986E7), CircleShape))
        Box(Modifier.size(Sizes.ColorMarker).background(Color(0xFF4986E7), RoundedCornerShape(Radius.S)))
    }

    SectionTitle("RIEPILOGO DEL GIORNO")
    Box(Modifier.fillMaxWidth().height(260.dp)) {
        DaySummary(
            date = sampleDay,
            events = listOf(
                sample("FORMULA 1 ABU DHABI GRAND PRIX 2026 - Practice 1", 10, 60, 0xFFD50000, "United Arab Emirates"),
                sample("Cena", 20, 120, 0xFF16A765, "Milano"),
            ),
            bottomSpace = 0.dp,
            onOpenEvent = {},
            onCreate = {},
        )
    }

    SectionTitle("STATO VUOTO")
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
        it.progetti.calendario.ui.month.EmptyDay(date = sampleDay, onCreate = {})
    }

    SectionTitle("PUNTINI 11x11")
    Row(horizontalArrangement = Arrangement.spacedBy(Spacing.L), verticalAlignment = Alignment.CenterVertically) {
        DotSmiley(size = Sizes.SmileySmall)
        Caption("faccina: griglia 11×11, occhio rosso")
    }
}
