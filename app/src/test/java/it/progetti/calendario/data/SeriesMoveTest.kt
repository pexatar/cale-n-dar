package it.progetti.calendario.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

/** Piano 3.3b, i calcoli per spostare tutta una serie: ora da parete, fine della serie, giorni esclusi. */
class SeriesMoveTest {

    private val rome = ZoneId.of("Europe/Rome")
    private fun at(month: Int, day: Int, hour: Int, min: Int = 0, year: Int = 2026) = LocalDateTime.of(year, month, day, hour, min)
    private fun ms(t: LocalDateTime, zone: ZoneId = rome) = t.atZone(zone).toInstant().toEpochMilli()
    private fun local(ms: Long, zone: ZoneId = rome) = java.time.Instant.ofEpochMilli(ms).atZone(zone).toLocalDateTime()

    private fun draft(start: LocalDateTime, end: LocalDateTime = start.plusHours(1), allDay: Boolean = false) =
        EventDraft(1, "x", "", "", allDay, start, end, emptyList())

    /** Serie giornaliera dal 27 al 30 dicembre alle 15; si sposta partendo dalla volta del 29. */
    private fun move(to: LocalDateTime, rule: String = "FREQ=DAILY;UNTIL=20261230T225959Z", excluded: List<Long> = emptyList(), allDay: Boolean = false) =
        SeriesMove(SeriesTimes(ms(at(12, 27, 15)), false, rome, rule, excluded), draft(at(12, 29, 15)), draft(to, allDay = allDay), rome)

    @Test fun `cambia solo l'orario - stessi giorni e stessa fine`() {
        val m = move(at(12, 29, 18))
        assertEquals(at(12, 27, 18), local(m.start))
        assertEquals("FREQ=DAILY;UNTIL=20261230T225959Z", m.rule())
    }

    @Test fun `cambia il giorno - si sposta anche la fine, nessuna volta va persa`() {
        val m = move(at(12, 30, 15))
        assertEquals(at(12, 28, 15), local(m.start))
        assertEquals("FREQ=DAILY;UNTIL=20261231T225959Z", m.rule())
    }

    @Test fun `una fine scritta come istante - il giorno conta solo se la volta ci sta`() {
        // Google scrive spesso l'istante esatto dell'ultima volta: il 30 alle 15 (14 UTC) e compreso
        assertEquals("FREQ=DAILY;UNTIL=20261230T225959Z", move(at(12, 29, 18), "FREQ=DAILY;UNTIL=20261230T140000Z").rule())
        // Una serie divisa finisce un secondo prima: il 30 NON e compreso, e non deve tornare anticipando l'orario
        assertEquals("FREQ=DAILY;UNTIL=20261229T225959Z", move(at(12, 29, 9), "FREQ=DAILY;UNTIL=20261230T135959Z").rule())
    }

    @Test fun `dopo il cambio dell'ora legale l'orario e quello giusto`() {
        val m = SeriesMove(SeriesTimes(ms(at(3, 20, 9)), false, rome, "FREQ=WEEKLY"), draft(at(3, 20, 9)), draft(at(3, 20, 11)), rome)
        assertEquals(at(4, 3, 11), local(m.move(ms(at(4, 3, 9)))))
        // Spostando di un giorno si scavalca la notte del cambio (tra il 27 e il 28 marzo 2027): quel giorno dura 23 ore
        val day = SeriesMove(SeriesTimes(ms(at(3, 6, 9, year = 2027)), false, rome, "FREQ=WEEKLY"), draft(at(3, 6, 9, year = 2027)), draft(at(3, 7, 9, year = 2027)), rome)
        assertEquals(at(3, 28, 9, year = 2027), local(day.move(ms(at(3, 27, 9, year = 2027)))))
    }

    @Test fun `il fuso della serie resta il suo`() {
        val ny = ZoneId.of("America/New_York")
        val start = ms(at(12, 27, 9), ny) // le 15 a Roma
        val m = SeriesMove(SeriesTimes(start, false, ny, "FREQ=DAILY"), draft(at(12, 27, 15)), draft(at(12, 27, 16)), rome)
        assertEquals(ny, m.zone)
        assertEquals(at(12, 27, 10), local(m.start, ny))
    }

    @Test fun `tutto il giorno acceso e spento`() {
        val on = move(at(12, 29, 15), allDay = true)
        assertEquals(at(12, 27, 0), local(on.start, ZoneOffset.UTC))
        assertEquals("FREQ=DAILY;UNTIL=20261230", on.rule())
        assertEquals("20261228", on.excluded(listOf(ms(at(12, 28, 15)))))
        val series = SeriesTimes(ms(at(12, 27, 0), ZoneOffset.UTC), true, ZoneOffset.UTC, "FREQ=DAILY;UNTIL=20261230")
        val off = SeriesMove(series, draft(at(12, 27, 0), allDay = true), draft(at(12, 27, 10)), rome)
        assertEquals(at(12, 27, 10), local(off.start))
        assertEquals("FREQ=DAILY;UNTIL=20261230T225959Z", off.rule())
        assertEquals("Europe/Rome;20261228T100000", off.excluded(listOf(ms(at(12, 28, 0), ZoneOffset.UTC))))
    }

    @Test fun `i giorni esclusi seguono il nuovo orario, vecchi e nuovi`() {
        val m = move(at(12, 29, 18), excluded = listOf(ms(at(12, 30, 15))))
        assertEquals("Europe/Rome;20261228T180000,20261230T180000", m.excluded(listOf(ms(at(12, 28, 15)))))
        assertNull(move(at(12, 29, 18)).excluded(emptyList()))
    }

    @Test fun `i giorni esclusi si rileggono in tutti i formati`() {
        val day = ms(at(12, 28, 15))
        assertEquals(listOf(day), SeriesMove.parseExcluded("Europe/Rome;20261228T150000", rome))
        assertEquals(listOf(day), SeriesMove.parseExcluded("20261228T140000Z", rome))
        assertEquals(listOf(ms(at(12, 28, 0), ZoneOffset.UTC)), SeriesMove.parseExcluded("20261228", ZoneOffset.UTC))
        assertEquals(emptyList<Long>(), SeriesMove.parseExcluded(null, rome))
        assertNull("se non si capiscono la serie non si sposta", SeriesMove.parseExcluded("boh", rome))
    }

    @Test fun `una volta modificata prende il nuovo orario e tiene il suo giorno`() {
        val m = move(at(12, 29, 18))
        val original = ms(at(12, 28, 15))
        assertEquals(at(12, 28, 18), local(m.moveModified(original, ms(at(12, 28, 17)), false)))
        assertEquals("spostata al 31: resta al 31", at(12, 31, 18), local(m.moveModified(original, ms(at(12, 31, 15)), false)))
    }

    @Test fun `regole semplici e regole in giorni precisi`() {
        val sunday = LocalDate.of(2026, 12, 27)
        for (rule in listOf("FREQ=DAILY", "FREQ=WEEKLY;INTERVAL=2;WKST=MO", "FREQ=WEEKLY;BYDAY=SU", "FREQ=MONTHLY;BYMONTHDAY=27", "FREQ=YEARLY;BYMONTH=12;BYMONTHDAY=27"))
            assertTrue(rule, isPlainRule(rule, sunday))
        for (rule in listOf("FREQ=WEEKLY;BYDAY=MO,WE", "FREQ=MONTHLY;BYDAY=2TU", "FREQ=WEEKLY;BYDAY=MO", "FREQ=DAILY;BYDAY=MO,TU,WE,TH,FR"))
            assertFalse(rule, isPlainRule(rule, sunday))
        assertEquals("il giorno lo da la nuova data", "FREQ=WEEKLY", move(at(12, 30, 15), "FREQ=WEEKLY;BYDAY=SU").rule())
        assertEquals("cambiando solo l'ora i giorni restano", "FREQ=WEEKLY;BYDAY=MO,WE", move(at(12, 29, 18), "FREQ=WEEKLY;BYDAY=MO,WE").rule())
    }

    // --- Ripetizione di una serie (piano 3.3d) ---

    private fun daily(rule: String) = SeriesTimes(ms(at(12, 27, 15)), false, rome, rule)
    private val day30 = LocalDate.of(2026, 12, 30)

    @Test fun `la regola si legge come la mostra il modulo`() {
        assertEquals(Repeat(RepeatFreq.DAILY, day30), daily("FREQ=DAILY;UNTIL=20261230T225959Z").repeat())
        assertEquals("il giorno d'inizio e sottinteso", Repeat(RepeatFreq.WEEKLY), daily("FREQ=WEEKLY;WKST=MO;BYDAY=SU").repeat())
        assertEquals(Repeat(RepeatFreq.DAILY, count = 10), daily("FREQ=DAILY;COUNT=10").repeat())
        assertEquals(Repeat(RepeatFreq.WEEKLY, day30, base = "FREQ=WEEKLY;INTERVAL=2"), daily("FREQ=WEEKLY;INTERVAL=2;UNTIL=20261230T140000Z").repeat())
        assertEquals(Repeat(RepeatFreq.WEEKLY, base = "FREQ=WEEKLY;BYDAY=MO,WE"), daily("FREQ=WEEKLY;BYDAY=MO,WE").repeat())
        assertNull(daily("FREQ=HOURLY").repeat())
    }

    /** La serie [rule] con la ripetizione cambiata da [change], ed eventualmente spostata a [to]. */
    private fun changed(rule: String, to: LocalDateTime = at(12, 29, 15), change: (Repeat) -> Repeat): String {
        val series = daily(rule)
        val before = draft(at(12, 29, 15)).copy(repeat = series.repeat())
        return SeriesMove(series, before, draft(to).copy(repeat = change(series.repeat()!!)), rome).rule()
    }

    @Test fun `cambiando solo la fine il resto della regola resta parola per parola`() {
        assertEquals("FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,WE;UNTIL=20261230T225959Z", changed("FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,WE") { it.copy(until = day30) })
        assertEquals("FREQ=DAILY", changed("FREQ=DAILY;COUNT=10") { it.copy(count = null) })
        assertEquals("FREQ=DAILY;UNTIL=20261230T225959Z", changed("FREQ=DAILY;COUNT=10") { it.copy(count = null, until = day30) })
    }

    @Test fun `cambiando ogni quanto la fine resta`() {
        assertEquals("FREQ=WEEKLY;UNTIL=20261230T225959Z", changed("FREQ=DAILY;UNTIL=20261230T225959Z") { it.copy(freq = RepeatFreq.WEEKLY) })
        assertEquals("FREQ=WEEKLY;COUNT=10", changed("FREQ=DAILY;COUNT=10") { it.copy(freq = RepeatFreq.WEEKLY) })
        assertEquals("spostata di un giorno: anche la fine", "FREQ=WEEKLY;UNTIL=20261231T225959Z", changed("FREQ=DAILY;UNTIL=20261230T225959Z", to = at(12, 30, 15)) { it.copy(freq = RepeatFreq.WEEKLY) })
        assertEquals("la fine scelta adesso no", "FREQ=DAILY;UNTIL=20261230T225959Z", changed("FREQ=DAILY", to = at(12, 30, 15)) { it.copy(until = day30) })
    }

    @Test fun `una volta oltre la nuova fine`() {
        val series = daily("FREQ=DAILY")
        val move = SeriesMove(series, draft(at(12, 27, 15)).copy(repeat = series.repeat()), draft(at(12, 27, 15)).copy(repeat = Repeat(RepeatFreq.DAILY, day30)), rome)
        assertFalse(move.isPastEnd(ms(at(12, 30, 15))))
        assertTrue(move.isPastEnd(ms(at(12, 31, 15))))
    }

    // --- Da questa in poi (piano 3.3c) ---

    @Test fun `tagliando, la prima meta finisce il giorno prima e la seconda parte da li`() {
        val excluded = listOf(ms(at(12, 28, 15)), ms(at(12, 30, 15)))
        val series = SeriesTimes(ms(at(12, 27, 15)), false, rome, "FREQ=DAILY;UNTIL=20261231T225959Z", excluded)
        val head = series.before(ms(at(12, 29, 15)))
        assertEquals("FREQ=DAILY;UNTIL=20261228T225959Z", head.rule)
        assertEquals(excluded.take(1), head.excluded)
        val tail = series.from(ms(at(12, 29, 15)))!!
        assertEquals(at(12, 29, 15), local(tail.start))
        assertEquals("FREQ=DAILY;UNTIL=20261231T225959Z", tail.rule)
        assertEquals(excluded.drop(1), tail.excluded)
    }

    @Test fun `per sempre e tutto il giorno`() {
        val forever = SeriesTimes(ms(at(12, 27, 15)), false, rome, "FREQ=WEEKLY;BYDAY=SU")
        assertEquals("FREQ=WEEKLY;BYDAY=SU;UNTIL=20270102T225959Z", forever.before(ms(at(1, 3, 15, year = 2027))).rule)
        assertEquals("FREQ=WEEKLY;BYDAY=SU", forever.from(ms(at(1, 3, 15, year = 2027)))!!.rule)
        val allDay = SeriesTimes(ms(at(12, 27, 0), ZoneOffset.UTC), true, ZoneOffset.UTC, "FREQ=DAILY;UNTIL=20261230")
        assertEquals("FREQ=DAILY;UNTIL=20261228", allDay.before(ms(at(12, 29, 0), ZoneOffset.UTC)).rule)
    }

    @Test fun `per N volte - finisce lo stesso giorno di prima`() {
        val series = SeriesTimes(ms(at(12, 27, 15)), false, rome, "FREQ=DAILY;COUNT=5", last = LocalDate.of(2026, 12, 31))
        assertEquals("FREQ=DAILY;UNTIL=20261228T225959Z", series.before(ms(at(12, 29, 15))).rule)
        assertEquals("FREQ=DAILY;UNTIL=20261231T225959Z", series.from(ms(at(12, 29, 15)))!!.rule)
        assertNull("senza sapere l'ultimo giorno non si taglia", SeriesTimes(0, false, rome, "FREQ=DAILY;COUNT=5").from(1))
    }

    @Test fun `quando si puo scegliere da questa in poi`() {
        val info = SeriesInfo(start = 100, modified = true, touched = true, onces = listOf(SeriesOnce(5, 200, true), SeriesOnce(6, 300, false)))
        assertFalse("dalla prima e uguale a tutte", info.allowsSplit(100))
        assertTrue(info.allowsSplit(200))
        assertFalse("mai con invitati", info.copy(guests = true).allowsSplit(200))
        assertTrue(info.splitDetaches(300))
        assertFalse("dopo il taglio niente di toccato: nessun avviso", info.splitDetaches(400))
        assertEquals(setOf(5L), info.modifiedEvents())
        assertEquals(emptySet<Long>(), info.modifiedEvents(from = 300))
    }

    @Test fun `quando una serie si puo spostare tutta`() {
        assertTrue(SeriesInfo(touched = true).allowsMove(dayChanged = true))
        assertTrue(SeriesInfo(plain = false).allowsMove(dayChanged = false))
        assertFalse(SeriesInfo(plain = false).allowsMove(dayChanged = true))
        assertTrue("invitati ma nessuna volta toccata", SeriesInfo(guests = true).allowsMove(dayChanged = true))
        assertFalse(SeriesInfo(guests = true, touched = true).allowsMove(dayChanged = false))
        assertFalse(SeriesInfo(movable = false).allowsMove(dayChanged = false))
    }
}
