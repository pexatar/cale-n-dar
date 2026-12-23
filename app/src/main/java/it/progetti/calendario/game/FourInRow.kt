package it.progetti.calendario.game

import kotlin.random.Random

/**
 * Logica del gioco "4 in fila" (griglia 6x7 con gravità).
 * Celle: 0 = vuota, 1 = giocatore 1, 2 = giocatore 2. Indice = riga * COLS + colonna, riga 0 in alto.
 */
object FourInRow {
    const val ROWS = 6
    const val COLS = 7
    private const val WIN_SCORE = 1_000_000

    /** Ordine di esplorazione: prima il centro, che è quasi sempre la mossa migliore. */
    private val COLUMN_ORDER = intArrayOf(3, 2, 4, 1, 5, 0, 6)

    /** Tutte le possibili "finestre" di 4 celle allineate (orizzontali, verticali, diagonali). */
    private val WINDOWS: List<IntArray> = buildList {
        for (r in 0 until ROWS) for (c in 0 until COLS) {
            val dirs = listOf(0 to 1, 1 to 0, 1 to 1, 1 to -1)
            for ((dr, dc) in dirs) {
                val endR = r + 3 * dr
                val endC = c + 3 * dc
                if (endR in 0 until ROWS && endC in 0 until COLS) {
                    add(IntArray(4) { i -> (r + i * dr) * COLS + (c + i * dc) })
                }
            }
        }
    }

    fun emptyBoard() = IntArray(ROWS * COLS)

    /** Riga in cui cadrebbe una pedina nella colonna, oppure -1 se la colonna è piena. */
    fun dropRow(board: IntArray, col: Int): Int {
        for (r in ROWS - 1 downTo 0) if (board[r * COLS + col] == 0) return r
        return -1
    }

    fun isFull(board: IntArray) = (0 until COLS).none { board[it] == 0 }

    /** Le 4 (o più) celle vincenti, oppure null se nessuno ha vinto. */
    fun winningCells(board: IntArray): Set<Int>? {
        val cells = mutableSetOf<Int>()
        for (w in WINDOWS) {
            val p = board[w[0]]
            if (p != 0 && board[w[1]] == p && board[w[2]] == p && board[w[3]] == p) cells += w.toList()
        }
        return cells.ifEmpty { null }
    }

    fun winner(board: IntArray): Int {
        for (w in WINDOWS) {
            val p = board[w[0]]
            if (p != 0 && board[w[1]] == p && board[w[2]] == p && board[w[3]] == p) return p
        }
        return 0
    }

    /**
     * Sceglie la mossa del computer.
     * [depth] = quante mosse "vede" in avanti; [randomness] = probabilità di una mossa a caso (livello facile).
     */
    fun bestMove(board: IntArray, player: Int, depth: Int, randomness: Double = 0.0, random: Random = Random.Default): Int {
        val legal = COLUMN_ORDER.filter { dropRow(board, it) >= 0 }
        require(legal.isNotEmpty()) { "Nessuna mossa possibile" }
        val opponent = 3 - player
        // Sempre: vinci subito se puoi, altrimenti blocca la vittoria immediata dell'avversario
        legal.firstOrNull { wins(board, it, player) }?.let { return it }
        if (randomness > 0 && random.nextDouble() < randomness) return legal.random(random)
        legal.firstOrNull { wins(board, it, opponent) }?.let { return it }

        val work = board.copyOf()
        var bestScore = Int.MIN_VALUE
        val best = mutableListOf<Int>()
        for (col in legal) {
            val row = dropRow(work, col)
            work[row * COLS + col] = player
            val score = -negamax(work, depth - 1, -WIN_SCORE * 2, WIN_SCORE * 2, opponent)
            work[row * COLS + col] = 0
            if (score > bestScore) {
                bestScore = score
                best.clear()
                best += col
            } else if (score == bestScore) {
                best += col
            }
        }
        // A parità di punteggio, un pizzico di varietà per non giocare sempre uguale
        return best.random(random)
    }

    private fun wins(board: IntArray, col: Int, player: Int): Boolean {
        val row = dropRow(board, col)
        if (row < 0) return false
        val copy = board.copyOf()
        copy[row * COLS + col] = player
        return winner(copy) == player
    }

    /** Ricerca minimax (forma "negamax") con potatura alfa-beta, modificando la griglia sul posto. */
    private fun negamax(board: IntArray, depth: Int, alphaIn: Int, beta: Int, player: Int): Int {
        val w = winner(board)
        if (w != 0) return if (w == player) WIN_SCORE + depth else -(WIN_SCORE + depth)
        if (isFull(board)) return 0
        if (depth == 0) return evaluate(board, player)
        var alpha = alphaIn
        var best = Int.MIN_VALUE
        for (col in COLUMN_ORDER) {
            val row = dropRow(board, col)
            if (row < 0) continue
            board[row * COLS + col] = player
            val score = -negamax(board, depth - 1, -beta, -alpha, 3 - player)
            board[row * COLS + col] = 0
            if (score > best) best = score
            if (score > alpha) alpha = score
            if (alpha >= beta) break
        }
        return best
    }

    /** Valutazione euristica della posizione dal punto di vista di [player]. */
    private fun evaluate(board: IntArray, player: Int): Int {
        val opponent = 3 - player
        var score = 0
        // La colonna centrale partecipa a più allineamenti possibili
        for (r in 0 until ROWS) {
            when (board[r * COLS + 3]) {
                player -> score += 3
                opponent -> score -= 3
            }
        }
        for (w in WINDOWS) {
            var mine = 0
            var theirs = 0
            for (i in w) {
                when (board[i]) {
                    player -> mine++
                    opponent -> theirs++
                }
            }
            if (mine > 0 && theirs > 0) continue
            score += when {
                mine == 3 -> 50
                mine == 2 -> 10
                theirs == 3 -> -60
                theirs == 2 -> -10
                else -> 0
            }
        }
        return score
    }
}
