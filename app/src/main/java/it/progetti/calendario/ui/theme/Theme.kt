package it.progetti.calendario.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontSynthesis
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import it.progetti.calendario.R

/**
 * Font a puntini: copia fissa di Doto (SIL OFL 1.1) con puntini tondi e pieni,
 * generata da tools/font/make_dot_font.py. Sostituisce NDot di Nothing, che non ha una licenza d'uso libera.
 */
val DotFont = FontFamily(Font(R.font.doto_round, FontWeight.Normal))

/** Colori del calendario non previsti da Material (bibbia §2). */
@Immutable
data class ExtraColors(
    val cell: Color,
    val cellOutside: Color,
    val secondaryText: Color,
    /** Testo secondario sopra il colore di un evento (griglia oraria). */
    val textOnFill: Color,
    val todayBackground: Color,
    val todayText: Color,
    val divider: Color,
    val outline: Color,
)

private val DarkExtra = ExtraColors(
    cell = Palette.Dark.Cell,
    cellOutside = Palette.Dark.CellOutside,
    secondaryText = Palette.Dark.TextSecondary,
    textOnFill = Palette.Dark.TextOnFill,
    todayBackground = Palette.Dark.TextPrimary,
    todayText = Palette.Dark.Background,
    divider = Palette.Dark.Divider,
    outline = Palette.Dark.Outline,
)

private val LightExtra = ExtraColors(
    cell = Palette.Light.Cell,
    cellOutside = Palette.Light.CellOutside,
    secondaryText = Palette.Light.TextSecondary,
    textOnFill = Palette.Light.TextOnFill,
    todayBackground = Palette.Light.TextPrimary,
    todayText = Palette.Light.Background,
    divider = Palette.Light.Divider,
    outline = Palette.Light.Outline,
)

val LocalExtraColors = staticCompositionLocalOf { DarkExtra }

private val DarkScheme = darkColorScheme(
    primary = Palette.Red,
    onPrimary = Palette.OnRed,
    secondary = Palette.Dark.TextPrimary,
    onSecondary = Palette.Dark.Background,
    background = Palette.Dark.Background,
    onBackground = Palette.Dark.TextPrimary,
    surface = Palette.Dark.Background,
    onSurface = Palette.Dark.TextPrimary,
    surfaceVariant = Palette.Dark.Cell,
    onSurfaceVariant = Palette.Dark.TextSecondary,
    surfaceContainerLow = Palette.Dark.CellOutside,
    surfaceContainer = Palette.Dark.Container,
    surfaceContainerHigh = Palette.Dark.ContainerHigh,
    surfaceContainerHighest = Palette.Dark.ContainerHighest,
    outline = Palette.Dark.Outline,
    outlineVariant = Palette.Dark.Divider,
    error = Palette.Red,
)

private val LightScheme = lightColorScheme(
    primary = Palette.Red,
    onPrimary = Palette.OnRed,
    secondary = Palette.Light.TextPrimary,
    onSecondary = Palette.Light.Background,
    background = Palette.Light.Background,
    onBackground = Palette.Light.TextPrimary,
    surface = Palette.Light.Background,
    onSurface = Palette.Light.TextPrimary,
    surfaceVariant = Palette.Light.Cell,
    onSurfaceVariant = Palette.Light.TextSecondary,
    surfaceContainerLow = Palette.Light.CellOutside,
    surfaceContainer = Palette.Light.Container,
    surfaceContainerHigh = Palette.Light.ContainerHigh,
    surfaceContainerHighest = Palette.Light.ContainerHighest,
    outline = Palette.Light.Outline,
    outlineVariant = Palette.Light.Divider,
    error = Palette.Red,
)

/**
 * Tipografia (bibbia §3): titoli e numeri grandi a puntini, MAIUSCOLI; tutto il resto nel font di
 * sistema, più leggibile. I testi piccoli delle griglie sono in [CalendarType].
 */
private val AppTypography = Typography().let { base ->
    // Peso "normale" (quello del file) e nessuna "sintesi": Android non altera i puntini
    fun dotStyle(size: Int) = TextStyle(
        fontFamily = DotFont,
        fontWeight = FontWeight.Normal,
        fontSynthesis = FontSynthesis.None,
        fontSize = size.sp,
        letterSpacing = 1.sp,
    )
    base.copy(
        displayMedium = dotStyle(44),
        headlineLarge = dotStyle(34),
        headlineMedium = dotStyle(28),
        headlineSmall = dotStyle(22),
        labelSmall = base.labelSmall.copy(letterSpacing = 1.sp),
    )
}

@Composable
fun CalendarioTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    CompositionLocalProvider(LocalExtraColors provides if (dark) DarkExtra else LightExtra) {
        MaterialTheme(
            colorScheme = if (dark) DarkScheme else LightScheme,
            typography = AppTypography,
            content = content,
        )
    }
}
