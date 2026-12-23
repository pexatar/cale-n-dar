package it.progetti.calendario.ui.event

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Piano 2.5: nelle note si riconoscono i link (siti, videochiamate, email), anche quelli dell'HTML di Google. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class NotesTextTest {

    private fun Notes.linked() = links.map { text.substring(it.start, it.end) to it.url }

    @Test
    fun `testo semplice - siti, videochiamate ed email diventano link`() {
        val notes = parseNotes(
            "Videochiamata: https://meet.google.com/abc-defg-hij\nMateriale su www.nothing.tech\nScrivere a mario.rossi@gmail.com",
        )
        val linked = notes.linked()
        assertEquals("https://meet.google.com/abc-defg-hij", linked[0].first)
        assertEquals("https://meet.google.com/abc-defg-hij", linked[0].second)
        assertEquals("www.nothing.tech", linked[1].first)
        assertTrue("senza http si apre comunque", linked[1].second.startsWith("http"))
        assertEquals("mario.rossi@gmail.com", linked[2].first)
        assertEquals("mailto:mario.rossi@gmail.com", linked[2].second)
        assertEquals(3, linked.size)
    }

    @Test
    fun `il resto del testo non e un link`() {
        val notes = parseNotes("Portare il dolce.\nPrenotato a nome Rossi.")
        assertTrue(notes.links.isEmpty())
        assertEquals("Portare il dolce.\nPrenotato a nome Rossi.", notes.text)
    }

    @Test
    fun `note HTML di Google - il link resta anche se si vede solo la scritta`() {
        val notes = parseNotes("Ordine del giorno<br><a href=\"https://zoom.us/j/123\">Entra nella riunione</a><br><br>")
        assertEquals("Ordine del giorno\nEntra nella riunione", notes.text)
        assertEquals(listOf("Entra nella riunione" to "https://zoom.us/j/123"), notes.linked())
    }

    @Test
    fun `note HTML con un indirizzo scritto in chiaro`() {
        val notes = parseNotes("<p>Dettagli su www.nothing.tech e <a href=\"https://meet.google.com/x\">Meet</a></p>")
        val linked = notes.linked()
        assertEquals(2, linked.size)
        assertEquals("www.nothing.tech", linked[0].first)
        assertEquals("Meet" to "https://meet.google.com/x", linked[1])
    }
}
