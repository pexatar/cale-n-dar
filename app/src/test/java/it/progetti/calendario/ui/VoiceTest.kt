package it.progetti.calendario.ui

import android.app.Application
import android.provider.Settings
import androidx.compose.foundation.ScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ApplicationProvider
import it.progetti.calendario.data.CalendarInfo
import it.progetti.calendario.data.EventDetails
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.data.ReminderInfo
import it.progetti.calendario.game.GameScreen
import it.progetti.calendario.ui.agenda.AgendaMonthHeader
import it.progetti.calendario.ui.components.UndoBar
import it.progetti.calendario.ui.event.EventDetailContent
import it.progetti.calendario.ui.event.EventEditorContent
import it.progetti.calendario.ui.event.newForm
import it.progetti.calendario.ui.month.MonthGrid
import it.progetti.calendario.ui.theme.CalendarioTheme
import it.progetti.calendario.ui.timegrid.TimeGridPage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId

/** Piano 4.2: cosa legge TalkBack, schermata per schermata. Che nessun tocco resti senza nome lo controlla InventoryRenderTest. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "it-w461dp-h1026dp-night-374dpi")
class VoiceTest {

    @get:Rule val compose = createComposeRule()

    private val today = LocalDate.of(2026, 12, 23)
    private val zone = ZoneId.systemDefault()

    private fun event(title: String, day: LocalDate, h: Int, m: Int, place: String? = null) = EventInstance(
        eventId = title.hashCode().toLong(), title = title, location = place, allDay = false, calendarId = 1, color = 0xFF4986E7.toInt(),
        calendarName = "Personale", recurring = false,
        begin = day.atTime(h, m).atZone(zone).toInstant().toEpochMilli(), end = day.atTime(h + 1, m).atZone(zone).toInstant().toEpochMilli(),
    )

    private fun show(content: @Composable () -> Unit) {
        val app = ApplicationProvider.getApplicationContext<Application>()
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, "24")
        AppClock.update(app)
        compose.setContent { CalendarioTheme(dark = true) { Surface(color = MaterialTheme.colorScheme.background) { content() } } }
        compose.waitForIdle()
    }

    private fun named(name: String) = compose.onNodeWithContentDescription(name)
    private fun config(name: String) = named(name).fetchSemanticsNode().config
    private fun act(name: String, action: String) = compose.runOnIdle {
        config(name)[SemanticsActions.CustomActions].single { it.label == action }.action()
    }
    private val heading = SemanticsMatcher.keyIsDefined(SemanticsProperties.Heading)

    private fun month(progress: Float, actions: List<CustomAccessibilityAction> = emptyList()) = show {
        MonthGrid(
            YearMonth.of(2026, 12), listOf(event("Corso di inglese", today.withDayOfMonth(3), 18, 0)), today, today, progress,
            onDayClick = {}, onDayLongClick = {}, voiceActions = actions,
        )
    }

    @Test fun `mese - data intera, impegni, oggi e scelto`() {
        var resized = false
        month(progress = 0f, listOf(CustomAccessibilityAction("Riduci il mese") { resized = true; true }))
        named("Giovedì 3 dicembre, 1 evento: Corso di inglese").assertIsNotSelected()
        named("Mercoledì 23 dicembre, oggi, nessun evento").assertIsSelected()
        act("Venerdì 4 dicembre, nessun evento", "Riduci il mese")
        assertTrue(resized)
        assertEquals("Nuovo evento", config("Venerdì 4 dicembre, nessun evento")[SemanticsActions.OnLongClick].label)
        assertNull("la sorpresa resta tale", config("Mercoledì 23 dicembre, oggi, nessun evento")[SemanticsActions.OnLongClick].label)
        assertTrue("numero della settimana in silenzio", SemanticsProperties.HideFromAccessibility in compose.onNodeWithText("49").fetchSemanticsNode().config)
    }

    @Test fun `mese compatto - le barrette si sentono`() {
        month(progress = 1f)
        named("Giovedì 3 dicembre, 1 evento: Corso di inglese").assertExists()
    }

    @Test
    @Config(qualifiers = "en-rUS-w461dp-h1026dp-night-374dpi")
    fun `mese in inglese`() {
        month(progress = 0f)
        named("Thursday, December 3, 1 event: Corso di inglese").assertExists()
        named("Wednesday, December 23, today, no events").assertExists()
    }

    private var hour by mutableFloatStateOf(56f)

    @Test fun `settimana - ogni evento dice il giorno, e i gesti hanno un'azione`() {
        val created = mutableListOf<Pair<LocalDate, LocalTime?>>()
        val monday = today.minusDays(2)
        show {
            TimeGridPage(
                days = List(7) { monday.plusDays(it.toLong()) }, today = today, selected = today, events = listOf(event("Pranzo", today, 12, 30, "Milano")),
                scroll = ScrollState(0), bottomSpace = 0.dp, onDayClick = {}, onOpenEvent = {}, onCreate = { d, t -> created += d to t },
                hourHeight = { hour }, onHourHeight = { hour = it },
            )
        }
        named("Pranzo, mercoledì 23 dicembre, 12:30 – 13:30, Milano").assertExists()
        named("Mercoledì 23 dicembre, oggi").assertIsSelected()
        act("Giovedì 24 dicembre", "Ingrandisci le ore")
        assertEquals(84f, hour, 0.1f)
        act("Giovedì 24 dicembre", "Rimpicciolisci le ore")
        assertEquals(56f, hour, 0.1f)
        act("Giovedì 24 dicembre", "Nuovo evento")
        assertEquals(listOf<Pair<LocalDate, LocalTime?>>(today.plusDays(1) to null), created)
        assertTrue("le ore non si leggono", SemanticsProperties.HideFromAccessibility in compose.onNodeWithText("12").fetchSemanticsNode().config)
    }

    @Test fun `barra in basso - nomi interi e vista scelta`() {
        show { Dock(position = { 1f }, onScrub = {}, onScrubEnd = {}, onMode = {}, onAdd = {}, onSearch = {}) }
        named("Settimana").assertIsSelected()
        compose.onNodeWithText("MESE").assertIsNotSelected()
    }

    @Test fun `modulo - inizio e fine si distinguono, i campi hanno un nome, la riga accende Tutto il giorno`() {
        var form by mutableStateOf(newForm(today, LocalTime.of(20, 0), today.atTime(10, 0)).copy(calendarId = 1, title = "Cena", location = "Milano", description = "Dolce"))
        show {
            EventEditorContent(
                form = form, calendars = listOf(CalendarInfo(1, "Personale", "a", 1, writable = true, isPrimary = true)), isNew = true, usedPlaces = emptyList(),
                addresses = emptyList(), onForm = { form = it }, onLocationTyped = {}, onPlacePicked = {}, onLocationFocus = {}, onSave = {}, onClose = {},
            )
        }
        for (name in listOf("Inizio, 20:00", "Fine, 21:00", "Inizio, mercoledì 23 dicembre 2026", "Fine, mercoledì 23 dicembre 2026")) named(name).assertExists()
        fun hint(text: String) = compose.onNodeWithText(text).fetchSemanticsNode().config.getOrNull(SemanticsProperties.HintText)
        assertEquals(listOf("Titolo", "Luogo", "Note"), listOf(hint("Cena"), hint("Milano"), hint("Dolce")))
        compose.onNode(heading).assertExists()
        compose.onNodeWithText("Tutto il giorno").performClick()
        compose.waitForIdle()
        assertTrue(form.allDay)
        assertEquals(androidx.compose.ui.state.ToggleableState.On, compose.onNodeWithText("Tutto il giorno").fetchSemanticsNode().config[SemanticsProperties.ToggleableState])
    }

    @Test fun `dettaglio - ogni riga dice cos'e'`() {
        val d = EventDetails(
            id = 1, calendarId = 1, title = "Cena", description = "", location = "Milano", allDay = false, start = today.atTime(20, 0), end = today.atTime(22, 0),
            rrule = null, color = 1, calendarName = "Personale", writable = true, reminders = listOf(ReminderInfo(10, 1)),
        )
        show { EventDetailContent(d, Screen.Detail(1, 0, 0, false), {}, {}, {}, {}, {}) }
        for ((name, text) in listOf("Data" to "20:00 – 22:00", "Luogo" to "Milano", "Promemoria" to "10 minuti prima"))
            assertTrue(name, text in config(name)[SemanticsProperties.Text].map { it.text })
        assertEquals("Apri nelle mappe", config("Luogo")[SemanticsActions.OnClick].label)
        compose.onNode(heading).assertExists()
    }

    @Test fun `barra Annulla - comparendo si annuncia`() {
        show { UndoBar("Evento eliminato", "Annulla", {}, dotsLeft = 5, totalDots = 5) }
        compose.onNode(SemanticsMatcher.expectValue(SemanticsProperties.PaneTitle, "Evento eliminato")).assertExists()
    }

    @Test fun `agenda - i mesi sono titoli`() {
        show { AgendaMonthHeader(YearMonth.of(2026, 12), today) }
        compose.onNode(heading).assertExists()
    }

    @Test fun `gioco - una partita in due solo con la voce`() {
        show { GameScreen(onBack = {}) }
        compose.onNodeWithText("2 GIOCATORI").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("2 GIOCATORI").assertIsSelected()
        fun play(column: String) {
            named(column).performSemanticsAction(SemanticsActions.OnClick)
            compose.waitForIdle()
        }
        play("Colonna 1, vuota")
        named("Colonna 1, 1 pedina: Bianco").assertExists()
        named("Bianco, colonna 1. Tocca al Rosso").assertExists()
        play("Colonna 1, 1 pedina: Bianco")
        named("Colonna 1, 2 pedine, dal basso: Bianco, Rosso").assertExists()
        play("Colonna 2, vuota"); play("Colonna 7, vuota"); play("Colonna 3, vuota"); play("Colonna 7, 1 pedina: Rosso"); play("Colonna 4, vuota")
        named("Bianco, colonna 4. Vince il Bianco!").assertExists()
    }
}
