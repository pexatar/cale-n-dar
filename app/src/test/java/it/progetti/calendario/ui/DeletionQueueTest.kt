package it.progetti.calendario.ui

import it.progetti.calendario.data.EventInstance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Piano 2.4, "Annulla" dopo un'eliminazione: nulla si scrive nel calendario finché c'è la barra; ANNULLA
 * non scrive nulla; allo spegnersi dell'ultimo puntino, o se l'app va in secondo piano, si scrive una volta sola.
 */
class DeletionQueueTest {

    private val written = mutableListOf<PendingDeletion>()
    private val queue = DeletionQueue { written += it }
    private val single = PendingDeletion(eventId = 7, occurrenceBegin = null)

    @Test
    fun `nulla si scrive finche ci sono puntini, poi una volta sola`() {
        queue.schedule(single)
        assertEquals(DeletionQueue.DOTS, queue.dotsLeft)
        repeat(DeletionQueue.DOTS - 1) {
            assertTrue(queue.tick())
            assertTrue("durante l'attesa il calendario non si tocca", written.isEmpty())
        }
        assertEquals(1, queue.dotsLeft)
        assertFalse("all'ultimo puntino l'attesa finisce", queue.tick())
        assertEquals(listOf(single), written)
        assertNull(queue.pending.value)
        assertFalse(queue.tick())
        assertEquals("niente doppioni", 1, written.size)
    }

    @Test
    fun `annulla non scrive nulla`() {
        queue.schedule(single)
        queue.tick()
        queue.undo()
        assertNull(queue.pending.value)
        repeat(10) { queue.tick() }
        queue.commitNow()
        assertTrue(written.isEmpty())
    }

    @Test
    fun `una seconda eliminazione scrive subito la prima`() {
        val other = PendingDeletion(eventId = 9, occurrenceBegin = 1_000L)
        queue.schedule(single)
        queue.schedule(other)
        assertEquals(listOf(single), written)
        assertEquals(other, queue.pending.value)
        assertEquals(DeletionQueue.DOTS, queue.dotsLeft)
    }

    @Test
    fun `uscendo dall'app si scrive subito`() {
        queue.schedule(single)
        queue.commitNow()
        assertEquals(listOf(single), written)
        queue.commitNow()
        assertEquals(1, written.size)
    }

    @Test
    fun `durante l'attesa si nasconde l'evento, o solo quella volta`() {
        fun at(id: Long, begin: Long) = EventInstance(
            eventId = id, title = "x", location = null, allDay = false, calendarId = 1, color = 0,
            calendarName = "", recurring = true, writable = true, begin = begin, end = begin + 1,
        )
        assertTrue(single.hides(at(7, 1_000)))
        assertTrue(single.hides(at(7, 2_000)))
        assertFalse(single.hides(at(8, 1_000)))
        val once = PendingDeletion(eventId = 7, occurrenceBegin = 1_000)
        assertTrue(once.hides(at(7, 1_000)))
        assertFalse("le altre volte restano", once.hides(at(7, 2_000)))
        // Da questa in poi (piano 3.3c), con una volta modificata da sola (evento 9)
        val onwards = PendingDeletion(eventId = 7, occurrenceBegin = 2_000, onwards = true, others = setOf(9))
        assertFalse("quelle prima restano", onwards.hides(at(7, 1_000)))
        assertTrue(onwards.hides(at(7, 2_000)) && onwards.hides(at(7, 3_000)) && onwards.hides(at(9, 2_500)))
        assertFalse(onwards.hides(at(8, 3_000)))
    }
}
