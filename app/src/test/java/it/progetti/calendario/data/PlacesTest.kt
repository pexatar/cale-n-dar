package it.progetti.calendario.data

import org.junit.Assert.assertEquals
import org.junit.Test

class PlacesTest {

    // Dal più recente al più vecchio
    private val places = listOf(
        "Piazza Duomo Milano", "Palestra", "Ufficio", "Via Milano 3, Garbello", "Città Studi", "Pizzeria da Mario", "Garage",
    )

    @Test fun `prima chi inizia con il testo, poi chi lo contiene`() {
        // "Garage" è il più vecchio ma comincia con "ga": viene prima di "…Garbello", che lo contiene soltanto
        assertEquals(listOf("Garage", "Via Milano 3, Garbello"), filterPlaces(places, "ga", 5))
    }

    @Test fun `a parita, dal piu recente`() {
        assertEquals(listOf("Piazza Duomo Milano", "Pizzeria da Mario"), filterPlaces(places, "pi", 5))
        assertEquals(listOf("Piazza Duomo Milano", "Via Milano 3, Garbello"), filterPlaces(places, "milano", 5))
    }

    @Test fun `senza maiuscole ne accenti`() {
        assertEquals(listOf("Città Studi"), filterPlaces(places, "citta", 5))
        assertEquals(listOf("Città Studi"), filterPlaces(places, "CITTÀ", 5))
    }

    @Test fun `il testo identico non si suggerisce e si rispetta il massimo`() {
        assertEquals(emptyList<String>(), filterPlaces(places, "Palestra", 5))
        assertEquals(1, filterPlaces(places, "a", 1).size)
        assertEquals(emptyList<String>(), filterPlaces(places, "   ", 5))
    }

    @Test fun `doppioni tolti tenendo la scrittura piu recente`() {
        assertEquals(listOf("Palestra", "Ufficio"), distinctPlaces(listOf("Palestra", " palestra ", "Ufficio", "", "PALESTRA")))
    }

    @Test fun `memoria dei luoghi salvati - l'ultimo va in cima, senza doppioni`() {
        val saved = listOf("Palestra", "Ufficio", "Casa")
        assertEquals(listOf("Ufficio", "Palestra", "Casa"), pushRecentPlace(saved, "Ufficio", 5))
        assertEquals(listOf("UFFICIO", "Palestra", "Casa"), pushRecentPlace(saved, " UFFICIO ", 5)) // vince la nuova scrittura
        assertEquals(listOf("Dentista", "Palestra"), pushRecentPlace(saved, "Dentista", 2))
        assertEquals(saved, pushRecentPlace(saved, "  ", 5))
    }

    @Test fun `prima i luoghi salvati con l'app, poi quelli del calendario`() {
        // Come li unisce il modulo: la memoria dell'app ha la precedenza, i doppioni spariscono
        val fromApp = listOf("Palestra", "Dentista")
        val fromCalendar = listOf("Ufficio", "palestra", "Casa")
        assertEquals(listOf("Palestra", "Dentista", "Ufficio", "Casa"), distinctPlaces(fromApp + fromCalendar))
    }

    @Test fun `campo vuoto - i luoghi piu recenti, anche senza scrivere`() {
        assertEquals(listOf("Piazza Duomo Milano", "Palestra", "Ufficio"), suggestedPlaces(places, "", typing = false, maxRecent = 3, maxMatching = 5))
        assertEquals(places.take(3), suggestedPlaces(places, "  ", typing = true, maxRecent = 3, maxMatching = 5))
        assertEquals(emptyList<String>(), suggestedPlaces(emptyList(), "", typing = false, maxRecent = 3, maxMatching = 5))
    }

    @Test fun `mentre si scrive - quelli che corrispondono`() {
        assertEquals(listOf("Garage", "Via Milano 3, Garbello"), suggestedPlaces(places, "ga", typing = true, maxRecent = 3, maxMatching = 5))
    }

    @Test fun `luogo gia scritto e non toccato - nessun suggerimento`() {
        // Es. si apre in modifica un evento che ha già il luogo: il pannello non deve comparire da solo
        assertEquals(emptyList<String>(), suggestedPlaces(places, "Palestra", typing = false, maxRecent = 3, maxMatching = 5))
    }

    @Test fun `gli indirizzi non ripetono il testo scritto ne i luoghi gia proposti`() {
        val addresses = listOf(
            "Via Milano 3, Garbello",          // già tra i luoghi usati (scritto uguale)
            "via milano 3, garbello",          // idem, con maiuscole diverse
            "Via Milano, 00000 Garbello MI",
            "Via Milano, 00000 Garbello MI",   // doppione del servizio
            "Via Milàno",                        // identico al testo scritto, a parte l'accento
            "Via Milano, 20121 Milano MI",
        )
        assertEquals(
            listOf("Via Milano, 00000 Garbello MI", "Via Milano, 20121 Milano MI"),
            otherAddresses(addresses, query = "via milano ", shown = listOf("Via Milano 3, Garbello"), max = 5),
        )
        assertEquals(1, otherAddresses(addresses, "via", emptyList(), max = 1).size)
    }
}
