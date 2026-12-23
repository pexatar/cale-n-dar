package it.progetti.calendario.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.unit.Dp
import it.progetti.calendario.ui.theme.Palette
import it.progetti.calendario.ui.theme.Sizes
import kotlinx.coroutines.delay

/**
 * Faccina disegnata a puntini (stile display a matrice), che ogni tanto fa l'occhiolino.
 * X = puntino normale, R = puntino rosso (occhio), . = vuoto.
 */
private val FACE = listOf(
    "...XXXXX...",
    ".XX.....XX.",
    ".X.......X.",
    "X..R...R..X",
    "X.........X",
    "X.........X",
    "X..X...X..X",
    "X...XXX...X",
    ".X.......X.",
    ".XX.....XX.",
    "...XXXXX...",
)

/** Riga dell'occhio destro quando fa l'occhiolino: un trattino al posto del puntino. */
private const val WINK_ROW = 3
private val WINK_COLUMNS = listOf(6, 7, 8)

@Composable
fun DotSmiley(modifier: Modifier = Modifier, size: Dp = Sizes.SmileyLarge) {
    var winking by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        while (true) {
            delay(3_500)
            winking = true
            delay(350)
            winking = false
        }
    }
    val dotColor = MaterialTheme.colorScheme.onBackground
    Canvas(modifier.size(size)) {
        val cells = FACE.size
        val step = this.size.minDimension / cells
        val radius = step * 0.36f
        FACE.forEachIndexed { row, line ->
            line.forEachIndexed { col, ch ->
                val center = Offset(step * (col + 0.5f), step * (row + 0.5f))
                val isRightEye = row == WINK_ROW && col == 7
                when {
                    winking && row == WINK_ROW && col in WINK_COLUMNS ->
                        drawCircle(Palette.Red, radius, center)
                    winking && isRightEye -> Unit
                    ch == 'X' -> drawCircle(dotColor, radius, center)
                    ch == 'R' -> drawCircle(Palette.Red, radius, center)
                }
            }
        }
    }
}
