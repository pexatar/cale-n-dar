package it.progetti.calendario.game

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class FourInRowTest {

    /** Costruisce una griglia da righe di testo ('.' vuota, 'X' = 1, 'O' = 2), riga 0 in alto. */
    private fun board(vararg rows: String): IntArray {
        require(rows.size == FourInRow.ROWS)
        return IntArray(FourInRow.ROWS * FourInRow.COLS) { i ->
            when (rows[i / FourInRow.COLS][i % FourInRow.COLS]) {
                'X' -> 1
                'O' -> 2
                else -> 0
            }
        }
    }

    @Test fun `la pedina cade in fondo alla colonna`() {
        val b = FourInRow.emptyBoard()
        assertEquals(5, FourInRow.dropRow(b, 3))
        b[5 * 7 + 3] = 1
        assertEquals(4, FourInRow.dropRow(b, 3))
    }

    @Test fun `colonna piena non accetta pedine`() {
        val b = board("X......", "O......", "X......", "O......", "X......", "O......")
        assertEquals(-1, FourInRow.dropRow(b, 0))
    }

    @Test fun `riconosce le quattro direzioni di vittoria`() {
        assertEquals(1, FourInRow.winner(board(".......", ".......", ".......", ".......", ".......", "XXXX...")))
        assertEquals(2, FourInRow.winner(board(".......", ".......", "O......", "O......", "O......", "O......")))
        assertEquals(1, FourInRow.winner(board(".......", ".......", "...X...", "..XO...", ".XOO...", "XOOO...")))
        assertEquals(2, FourInRow.winner(board(".......", ".......", "O......", "XO.....", "XXO....", "XXXO...")))
        assertEquals(0, FourInRow.winner(board(".......", ".......", ".......", ".......", ".......", "XXX.XXX")))
    }

    @Test fun `celle vincenti evidenziate`() {
        val cells = FourInRow.winningCells(board(".......", ".......", ".......", ".......", ".......", ".OOOO.."))
        assertNotNull(cells)
        assertEquals(setOf(36, 37, 38, 39), cells)
        assertNull(FourInRow.winningCells(FourInRow.emptyBoard()))
    }

    @Test fun `il computer vince subito se puo`() {
        val b = board(".......", ".......", ".......", ".......", "XX.....", "OOO.XX.")
        assertEquals(3, FourInRow.bestMove(b, 2, depth = 4))
    }

    @Test fun `il computer blocca la vittoria immediata dell'avversario`() {
        val b = board(".......", ".......", ".......", ".......", ".......", "XXX.O..")
        assertEquals(3, FourInRow.bestMove(b, 2, depth = 4))
    }

    @Test fun `livello difficile risponde in tempi ragionevoli`() {
        val start = System.nanoTime()
        val col = FourInRow.bestMove(FourInRow.emptyBoard(), 2, depth = 7, random = Random(1))
        val ms = (System.nanoTime() - start) / 1_000_000
        assertTrue(col in 0 until 7)
        assertTrue("troppo lento: $ms ms", ms < 3_000)
    }

    @Test fun `partita intera computer contro computer termina sempre`() {
        val b = FourInRow.emptyBoard()
        var player = 1
        var moves = 0
        while (FourInRow.winner(b) == 0 && !FourInRow.isFull(b)) {
            val col = FourInRow.bestMove(b, player, depth = 3, random = Random(moves))
            b[FourInRow.dropRow(b, col) * 7 + col] = player
            player = 3 - player
            moves++
        }
        assertTrue(moves <= 42)
    }
}
