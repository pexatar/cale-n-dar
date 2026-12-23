package it.progetti.calendario.game

import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.annotation.StringRes
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextAlign
import it.progetti.calendario.ui.components.PillButton
import it.progetti.calendario.ui.components.PillKind
import it.progetti.calendario.R
import it.progetti.calendario.ui.components.TopBarTitle
import it.progetti.calendario.ui.components.TopBarIcon
import it.progetti.calendario.ui.components.AppTopBar
import it.progetti.calendario.ui.theme.Alpha
import it.progetti.calendario.ui.theme.Palette
import it.progetti.calendario.ui.theme.LocalExtraColors
import it.progetti.calendario.ui.theme.Radius
import it.progetti.calendario.ui.theme.Spacing
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.hypot

private enum class Mode(@StringRes val label: Int) { CPU(R.string.game_mode_cpu), TWO(R.string.game_mode_two) }

private enum class Level(@StringRes val label: Int, val depth: Int, val randomness: Double) {
    EASY(R.string.game_level_easy, 2, 0.35),
    MEDIUM(R.string.game_level_medium, 4, 0.0),
    HARD(R.string.game_level_hard, 8, 0.0),
}

/** Nome del tabellone per i test di disegno (che vi "toccano" le colonne). */
internal const val BOARD_TAG = "tabellone"

private const val HUMAN = 1
private const val CPU = 2

/** Easter egg: "4 in fila" a puntini, contro il telefono o in due. */
@Composable
fun GameScreen(onBack: () -> Unit) {
    var mode by remember { mutableStateOf(Mode.CPU) }
    var level by remember { mutableStateOf(Level.MEDIUM) }
    var board by remember { mutableStateOf(FourInRow.emptyBoard()) }
    var turn by remember { mutableIntStateOf(1) }
    var starter by remember { mutableIntStateOf(1) }
    var winCells by remember { mutableStateOf<Set<Int>?>(null) }
    var draw by remember { mutableStateOf(false) }
    var thinking by remember { mutableStateOf(false) }
    var score by remember { mutableStateOf(0 to 0) }
    // Ultima mossa (giocatore e colonna), detta dalla voce insieme a chi tocca
    var lastMove by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    // Pedina in caduta: cella di arrivo + posizione animata (in righe)
    var falling by remember { mutableStateOf<Int?>(null) }
    val fallY = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    val gameOver = winCells != null || draw

    fun newGame(changeStarter: Boolean = true) {
        board = FourInRow.emptyBoard()
        winCells = null
        draw = false
        falling = null
        lastMove = null
        // In 2 giocatori si alterna chi comincia; contro il telefono comincia sempre l'umano
        if (mode == Mode.TWO && changeStarter) starter = 3 - starter else if (mode == Mode.CPU) starter = HUMAN
        turn = starter
    }

    suspend fun drop(col: Int) {
        val row = FourInRow.dropRow(board, col)
        if (row < 0) return
        val cell = row * FourInRow.COLS + col
        falling = cell
        fallY.snapTo(-1f)
        fallY.animateTo(row.toFloat(), tween(durationMillis = 120 + row * 45))
        board = board.copyOf().also { it[cell] = turn }
        falling = null
        lastMove = turn to col
        haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val win = FourInRow.winningCells(board)
        when {
            win != null -> {
                winCells = win
                haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                score = if (turn == 1) score.copy(first = score.first + 1) else score.copy(second = score.second + 1)
            }
            FourInRow.isFull(board) -> draw = true
            else -> turn = 3 - turn
        }
    }

    // Turno del telefono: calcola la mossa in sottofondo, senza bloccare lo schermo
    LaunchedEffect(turn, mode, gameOver) {
        if (mode == Mode.CPU && turn == CPU && !gameOver) {
            thinking = true
            delay(300)
            val snapshot = board.copyOf()
            val col = withContext(Dispatchers.Default) {
                FourInRow.bestMove(snapshot, CPU, level.depth, level.randomness)
            }
            thinking = false
            drop(col)
        }
    }

    val extra = LocalExtraColors.current
    // Le pedine del primo giocatore hanno il colore del testo: bianche in scuro, nere in chiaro (piano 4.1)
    val darkPieces = MaterialTheme.colorScheme.onBackground.luminance() < 0.5f
    val white = stringResource(if (darkPieces) R.string.game_black else R.string.game_white)
    val red = stringResource(R.string.game_red)
    val p1Name = if (mode == Mode.CPU) stringResource(R.string.game_you) else white
    val p2Name = if (mode == Mode.CPU) stringResource(R.string.game_phone) else red
    val current = if (turn == 1) white else red
    val status = when {
        winCells != null && mode == Mode.CPU ->
            stringResource(if (turn == HUMAN) R.string.game_you_won else R.string.game_phone_won)
        winCells != null -> stringResource(R.string.game_player_won, current)
        draw -> stringResource(R.string.game_draw)
        mode == Mode.CPU && turn == CPU ->
            stringResource(if (thinking) R.string.game_phone_thinking else R.string.game_phone_turn)
        mode == Mode.CPU -> stringResource(R.string.game_your_turn)
        else -> stringResource(R.string.game_player_turn, current)
    }

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        AppTopBar(navigation = { TopBarIcon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.game_exit), onBack) }) {
            TopBarTitle(stringResource(R.string.game_title).uppercase(), MaterialTheme.typography.headlineMedium)
        }
        Column(
            Modifier.fillMaxWidth().weight(1f).padding(horizontal = Spacing.L),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Segmented(Mode.entries.map { stringResource(it.label).uppercase() }, Mode.entries.indexOf(mode)) {
                mode = Mode.entries[it]
                score = 0 to 0
                newGame(changeStarter = false)
            }
            if (mode == Mode.CPU) {
                Spacer(Modifier.height(Spacing.S))
                Segmented(Level.entries.map { stringResource(it.label).uppercase() }, Level.entries.indexOf(level)) {
                    level = Level.entries[it]
                    score = 0 to 0
                    newGame(changeStarter = false)
                }
            }
            Spacer(Modifier.height(Spacing.L))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("$p1Name ", style = MaterialTheme.typography.titleMedium)
                Text(stringResource(R.string.game_score, score.first, score.second), style = MaterialTheme.typography.headlineSmall)
                Text(" $p2Name", style = MaterialTheme.typography.titleMedium, color = Palette.Red)
            }
            Spacer(Modifier.height(Spacing.XS))
            val spoken = lastMove?.let { (player, col) -> stringResource(R.string.voice_move, if (player == 1) p1Name else p2Name, col + 1, status) } ?: status
            Text(
                status, style = MaterialTheme.typography.bodyLarge, color = extra.secondaryText, textAlign = TextAlign.Center,
                modifier = Modifier.semantics { contentDescription = spoken; liveRegion = LiveRegionMode.Polite },
            )
            Spacer(Modifier.height(Spacing.L))

            val canPlay = !gameOver && falling == null && !(mode == Mode.CPU && turn == CPU)
            Board(
                board = board,
                winCells = winCells,
                falling = falling,
                fallingPlayer = turn,
                fallY = fallY.value,
                names = p1Name to p2Name,
                modifier = Modifier.fillMaxWidth(),
                onColumn = { col -> if (canPlay) scope.launch { drop(col) } },
            )

            Spacer(Modifier.weight(1f))
            if (gameOver) {
                PillButton(stringResource(R.string.game_new), PillKind.Primary, onClick = { newGame() }, modifier = Modifier.fillMaxWidth())
                Spacer(Modifier.height(Spacing.XXL))
            }
        }
    }
}

@Composable
private fun Segmented(options: List<String>, selected: Int, onSelect: (Int) -> Unit) {
    Row(
        Modifier.clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHighest).padding(Spacing.XS),
        horizontalArrangement = Arrangement.spacedBy(Spacing.XS),
    ) {
        options.forEachIndexed { i, label ->
            val active = i == selected
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(if (active) MaterialTheme.colorScheme.onBackground else Color.Transparent)
                    .clickable(role = Role.Tab) { onSelect(i) }
                    .semantics { this.selected = active }
                    .padding(horizontal = Spacing.M, vertical = Spacing.S),
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelMedium,
                    color = if (active) MaterialTheme.colorScheme.background else MaterialTheme.colorScheme.onBackground,
                )
            }
        }
    }
}

@Composable
private fun Board(
    board: IntArray,
    winCells: Set<Int>?,
    falling: Int?,
    fallingPlayer: Int,
    fallY: Float,
    names: Pair<String, String>,
    modifier: Modifier,
    onColumn: (Int) -> Unit,
) = Box {
    val pulse by rememberInfiniteTransition(label = "win").animateFloat(
        initialValue = Alpha.Dimmed,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(500), RepeatMode.Reverse),
        label = "pulse",
    )
    val white = MaterialTheme.colorScheme.onBackground
    val hole = LocalExtraColors.current.secondaryText.copy(alpha = Alpha.Dimmed)
    Canvas(
        modifier
            .aspectRatio(FourInRow.COLS / FourInRow.ROWS.toFloat())
            .clip(RoundedCornerShape(Radius.XL))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .testTag(BOARD_TAG)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val col = (offset.x / (size.width / FourInRow.COLS.toFloat())).toInt()
                    onColumn(col.coerceIn(0, FourInRow.COLS - 1))
                }
            },
    ) {
        val cell = size.width / FourInRow.COLS
        fun center(row: Float, col: Int) = Offset(cell * (col + 0.5f), cell * (row + 0.5f))
        for (r in 0 until FourInRow.ROWS) for (c in 0 until FourInRow.COLS) {
            val i = r * FourInRow.COLS + c
            val p = board[i]
            val alpha = if (winCells != null && i !in winCells && p != 0) Alpha.Dimmed
            else if (winCells != null && i in winCells) pulse else 1f
            when (p) {
                0 -> drawCircle(hole, cell * 0.06f, center(r.toFloat(), c))
                1 -> dottedDisc(center(r.toFloat(), c), cell * 0.42f, white.copy(alpha = alpha))
                2 -> dottedDisc(center(r.toFloat(), c), cell * 0.42f, Palette.Red.copy(alpha = alpha))
            }
        }
        falling?.let { target ->
            val col = target % FourInRow.COLS
            dottedDisc(center(fallY, col), cell * 0.42f, if (fallingPlayer == 1) white else Palette.Red)
        }
    }
    // Il tabellone è un disegno: per la voce sopra ci sono sette colonne, invisibili e trasparenti al dito
    val res = LocalResources.current
    val dropLabel = stringResource(R.string.voice_drop)
    Row(Modifier.matchParentSize()) {
        repeat(FourInRow.COLS) { col ->
            val pieces = (FourInRow.ROWS - 1 downTo 0).map { board[it * FourInRow.COLS + col] }.filter { it != 0 }
            val spoken = if (pieces.isEmpty()) res.getString(R.string.voice_column_empty, col + 1)
            else res.getQuantityString(R.plurals.voice_column, pieces.size, col + 1, pieces.size, pieces.joinToString(", ") { if (it == 1) names.first else names.second })
            Box(
                Modifier.weight(1f).fillMaxHeight().semantics {
                    role = Role.Button
                    contentDescription = spoken
                    onClick(dropLabel) { onColumn(col); true }
                },
            )
        }
    }
}

/** Pedina disegnata come un disco di puntini (effetto display a matrice). */
private fun DrawScope.dottedDisc(center: Offset, radius: Float, color: Color) {
    val n = 7
    val step = radius * 2 / n
    for (i in 0 until n) for (j in 0 until n) {
        val x = center.x - radius + step * (i + 0.5f)
        val y = center.y - radius + step * (j + 0.5f)
        if (hypot(x - center.x, y - center.y) <= radius - step * 0.2f) {
            drawCircle(color, step * 0.38f, Offset(x, y))
        }
    }
}
