package it.progetti.calendario.ui

import it.progetti.calendario.ui.event.rememberDotTimeState
import it.progetti.calendario.ui.components.UndoBar
import it.progetti.calendario.ui.event.DiscardDialog
import it.progetti.calendario.ui.event.DotTimePicker
import android.graphics.Bitmap
import android.graphics.Canvas
import android.provider.Settings
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.foundation.layout.Box
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import org.junit.Assert.assertTrue
import it.progetti.calendario.game.FourInRow
import it.progetti.calendario.game.BOARD_TAG
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.click
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.test.core.app.ApplicationProvider
import it.progetti.calendario.R
import it.progetti.calendario.data.CalendarInfo
import it.progetti.calendario.data.EventColor
import it.progetti.calendario.data.EventDetails
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.data.ReminderInfo
import it.progetti.calendario.data.Repeat
import it.progetti.calendario.data.RepeatFreq
import it.progetti.calendario.data.busyDays
import it.progetti.calendario.game.GameScreen
import it.progetti.calendario.ui.agenda.AgendaList
import it.progetti.calendario.ui.agenda.buildAgendaItems
import it.progetti.calendario.ui.event.DeleteDialog
import it.progetti.calendario.ui.event.ColorDialog
import it.progetti.calendario.ui.event.EditorErrorDialog
import it.progetti.calendario.ui.event.SeriesChoice
import it.progetti.calendario.ui.event.SeriesDialog
import it.progetti.calendario.ui.event.EventDetailContent
import it.progetti.calendario.ui.event.EventEditorContent
import it.progetti.calendario.ui.event.NothingDatePicker
import it.progetti.calendario.ui.event.NothingDatePickerDialog
import it.progetti.calendario.ui.event.NothingTimePickerDialog
import it.progetti.calendario.ui.event.newForm
import it.progetti.calendario.ui.event.rememberNothingDatePickerState
import it.progetti.calendario.ui.theme.MonthSizes
import it.progetti.calendario.ui.month.DaySummary
import it.progetti.calendario.ui.month.MonthGrid
import it.progetti.calendario.ui.search.SearchContent
import it.progetti.calendario.ui.theme.CalendarioTheme
import it.progetti.calendario.ui.theme.Spacing
import it.progetti.calendario.ui.theme.TimeGridSizes
import it.progetti.calendario.ui.timegrid.TimeGridPage
import it.progetti.calendario.ui.year.YearGrid
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowDialog
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * INVENTARIO DISEGNATO (piano, voce 0.1): tutte le schermate e i loro stati alla misura del CMF Phone (1)
 * dell'utente, in tema scuro e chiaro, più orologio a 12 ore e caratteri grandi. Serve a vedere sul PC
 * l'app intera prima di toccarne l'aspetto, e a confrontare il prima e il dopo di ogni voce del piano.
 * Immagini in app/build/screens/inventario/ (nome: schermata-variante-tema).
 */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "it-w461dp-h1026dp-night-374dpi")
class InventoryRenderTest(private val dark: Boolean, private val themeName: String) {

    companion object {
        /** Ogni disegno si ripete da zero per ciascun tema (un cambio di tema a metà disegno non sempre si ridisegna). */
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{1}")
        fun themes() = listOf(arrayOf<Any>(true, "scuro"), arrayOf<Any>(false, "chiaro"))
    }

    @get:Rule val compose = createComposeRule()

    private val zone = ZoneId.systemDefault()
    private val today = LocalDate.now()
    private val blue = 0xFF4986E7
    private val green = 0xFF16A765
    private val red = 0xFFD50000
    private val yellow = 0xFFFAD165

    // --- Dati di esempio ---

    private fun timed(id: Long, title: String, day: LocalDate, hour: Int, minute: Int, minutes: Int, color: Long, place: String? = null) =
        EventInstance(
            eventId = id, title = title, location = place, allDay = false, calendarId = 1, color = color.toInt(),
            calendarName = "Personale", recurring = false, writable = true,
            begin = day.atTime(hour, minute).atZone(zone).toInstant().toEpochMilli(),
            end = day.atTime(hour, minute).plusMinutes(minutes.toLong()).atZone(zone).toInstant().toEpochMilli(),
        )

    private fun allDay(id: Long, title: String, first: LocalDate, days: Long, color: Long) = EventInstance(
        eventId = id, title = title, location = null, allDay = true, calendarId = 2, color = color.toInt(),
        calendarName = "Festività", recurring = false,
        begin = first.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
        end = first.plusDays(days).atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli(),
    )

    /** Settimana di oggi piena: sovrapposizioni, eventi brevi, "tutto il giorno" di più giorni, titoli lunghi. */
    private val week: List<EventInstance> by lazy {
        val monday = today.startOfWeek()
        listOf(
            allDay(1, "Ferie", monday.plusDays(1), 3, green),
            allDay(2, "Compleanno di Anna", today, 1, yellow),
            timed(3, "Riunione di progetto", monday, 9, 0, 60, blue, "Ufficio"),
            timed(4, "Dentista", monday, 9, 30, 30, red, "Via Roma 12, Garbello"),
            timed(5, "Pranzo", today, 12, 30, 60, blue, "Milano"),
            timed(6, "FORMULA 1 ETIHAD AIRWAYS ABU DHABI GRAND PRIX - Practice 1", today, 10, 0, 60, red, "United Arab Emirates"),
            timed(7, "Telefonata", today, 10, 0, 30, green),
            timed(8, "Palestra", monday.plusDays(4), 18, 0, 90, blue),
            timed(9, "Cena con gli amici", monday.plusDays(5), 20, 0, 150, blue, "Milano"),
        ).sortedWith(compareBy({ !it.allDay }, { it.begin }))
    }

    private val month: List<EventInstance> by lazy {
        week + listOf(
            timed(20, "Corso di inglese", today.withDayOfMonth(3), 18, 0, 60, green),
            timed(21, "Commercialista", today.withDayOfMonth(10), 11, 0, 60, blue),
            allDay(22, "Natale", LocalDate.of(today.year, 12, 25), 1, green),
        ).filter { YearMonth.from(it.startLocal()) == YearMonth.from(today) || it.allDay }
            .sortedWith(compareBy({ !it.allDay }, { it.begin }))
    }

    private val calendars = listOf(
        CalendarInfo(1, "mario.rossi@gmail.com", "mario.rossi@gmail.com", blue.toInt(), writable = true, isPrimary = true),
        CalendarInfo(2, "Famiglia", "mario.rossi@gmail.com", green.toInt(), writable = true, isPrimary = false),
        CalendarInfo(3, "Compleanni", "mario.rossi@gmail.com", yellow.toInt(), writable = false, isPrimary = false),
        CalendarInfo(4, "Formula 1", "lavoro@azienda.it", red.toInt(), writable = true, isPrimary = false),
        CalendarInfo(5, "Festività in Italia", "lavoro@azienda.it", green.toInt(), writable = false, isPrimary = false),
    )

    /** I colori degli eventi di Google come li dà il telefono (piano 3.4). */
    private val palette = listOf(
        0xFF7986CB, 0xFF33B679, 0xFF8E24AA, 0xFFE67C73, 0xFFF6BF26, 0xFFF4511E, 0xFF039BE5, 0xFF616161, 0xFF3F51B5, 0xFF0B8043, 0xFFD50000,
    ).mapIndexed { i, c -> EventColor("${i + 1}", c.toInt()) }

    private val details = EventDetails(
        id = 5, calendarId = 1, title = "Cena con gli amici", description = "Portare il dolce.\nPrenotato a nome Rossi.",
        location = "Via Giuseppe Verdi, 10, 00000 Garbello MI", allDay = false,
        start = today.atTime(20, 0), end = today.atTime(22, 30), rrule = null, color = blue.toInt(),
        calendarName = "mario.rossi@gmail.com", writable = true, reminders = listOf(ReminderInfo(10, 1)),
    )

    private val recurringReadOnly = details.copy(
        title = "Corso di inglese", location = "", description = "",
        start = today.atTime(18, 0), end = today.atTime(19, 0), rrule = "FREQ=WEEKLY;COUNT=10",
        color = green.toInt(), calendarName = "Famiglia", writable = false,
        reminders = listOf(ReminderInfo(1440, 2), ReminderInfo(30, 1)),
    )

    private fun detailScreen(d: EventDetails) = Screen.Detail(
        eventId = d.id, allDay = false,
        begin = d.start.atZone(zone).toInstant().toEpochMilli(), end = d.end.atZone(zone).toInstant().toEpochMilli(),
    )

    // --- Disegno ---

    /**
     * Disegna [content] nel tema di questa esecuzione e salva l'immagine. [darkOnly]: solo in scuro (varianti
     * di formato, dove conta la misura e non il colore). Con [dialog] fotografa la finestra in primo piano
     * (finestre e pannelli di Android stanno in una "finestra" separata, che va disegnata a parte).
     */
    private fun shot(
        name: String,
        darkOnly: Boolean = false,
        fontScale: Float? = null,
        /** Caratteri al massimo di Android (2,0), ingranditi dal sistema: i piccoli raddoppiano, i grandi meno (piano 4.3). */
        largest: Boolean = false,
        clock12: Boolean = false,
        dialog: Boolean = false,
        act: () -> Unit = {},
        content: @Composable () -> Unit,
    ) {
        if (darkOnly && !dark) return
        RuntimeEnvironment.setFontScale(if (largest) 2f else 1f)
        val context = ApplicationProvider.getApplicationContext<android.app.Application>()
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, if (clock12) "12" else "24")
        AppClock.update(context) // come fa MainActivity
        compose.mainClock.autoAdvance = false
        compose.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale ?: density.fontScale)) {
                CalendarioTheme(dark = dark) { Surface(color = MaterialTheme.colorScheme.background) { content() } }
            }
        }
        compose.mainClock.advanceTimeBy(1_000)
        act()
        everythingHasAName(name)
        val bitmap = if (dialog) {
            val view = ShadowDialog.getLatestDialog().window!!.decorView
            createBitmap(view.width, view.height).also { view.draw(Canvas(it)) }
        } else {
            compose.onAllNodes(isRoot())[0].captureToImage().asAndroidBitmap()
        }
        File("build/screens/inventario").mkdirs()
        FileOutputStream("build/screens/inventario/$name-$themeName.png").use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Piano 4.2: tutto ciò che si può toccare deve avere un nome per TalkBack, in ogni schermata dell'inventario. */
    private fun everythingHasAName(screen: String) {
        val nameless = compose.onAllNodes(hasClickAction()).fetchSemanticsNodes().filter { node ->
            val c = node.config
            // I link stanno dentro un testo: TalkBack li legge e li apre da lì
            val link = node.parent?.config?.getOrNull(SemanticsProperties.Text).orEmpty().any { it.hasLinkAnnotations(0, it.length) }
            !link && SemanticsProperties.HideFromAccessibility !in c && c.getOrNull(SemanticsProperties.ContentDescription).orEmpty().all { it.isBlank() } &&
                c.getOrNull(SemanticsProperties.Text).orEmpty().all { it.text.isBlank() } && c.getOrNull(SemanticsProperties.HintText).isNullOrBlank()
        }
        assertTrue("$screen: ${nameless.size} elementi senza nome, a ${nameless.map { it.boundsInRoot }}", nameless.isEmpty())
    }

    // --- Schermate ---

    @Composable
    private fun MonthExpanded() {
        MonthGrid(YearMonth.from(today), month, today, today, progress = 0f, onDayClick = {}, onDayLongClick = {})
    }

    @Composable
    private fun MonthCompactWithDay(events: List<EventInstance>, day: LocalDate) {
        val m = YearMonth.from(today)
        Column {
            Column(Modifier.fillMaxWidth().height(MonthSizes.CollapsedRow * m.weeksInGrid())) {
                MonthGrid(m, month, today, day, progress = 1f, onDayClick = {}, onDayLongClick = {})
            }
            DaySummary(day, events, bottomSpace = 0.dp, onOpenEvent = {}, onCreate = {})
        }
    }

    @Composable
    private fun TimeGrid(days: Int, start: LocalDate, hour: Float = TimeGridSizes.Hour.value) {
        val list = List(days) { start.plusDays(it.toLong()) }
        val scroll = rememberScrollState(with(LocalDensity.current) { (hour.dp * 8).roundToPx() })
        TimeGridPage(
            days = list, today = today, selected = today, events = week.filter { e -> list.any { e.occursOn(it) } },
            scroll = scroll, bottomSpace = 0.dp, onDayClick = {}, onOpenEvent = {}, onCreate = { _, _ -> }, hourHeight = { hour },
        )
    }

    /** Piano 2.7: due giorni scorsi fino a sera, con un concerto 23:30-00:30 a cavallo della mezzanotte. */
    @Composable
    private fun LateEvening() {
        val days = listOf(today, today.plusDays(1))
        val concert = timed(20, "Concerto", today, 23, 30, 60, red, "Milano")
        val scroll = rememberScrollState(with(LocalDensity.current) { (TimeGridSizes.Hour * 18).roundToPx() })
        TimeGridPage(
            days = days, today = today, selected = today, events = listOf(concert),
            scroll = scroll, bottomSpace = 0.dp, onDayClick = {}, onOpenEvent = {}, onCreate = { _, _ -> },
        )
    }

    @Composable
    private fun Agenda() {
        val items = buildAgendaItems(month, today.minusDays(3), today.plusDays(40), today)
        AgendaList(items, rememberLazyListState(), today, bottomSpace = 0.dp, onOpenEvent = {}, onOpenDay = {})
    }

    @Composable
    private fun Search() {
        val items = buildAgendaItems(month.filter { "Cena" in it.title || "Pranzo" in it.title }, today.minusDays(365), today.plusDays(730), today, keepToday = false)
        SearchContent("cena", {}, "cena", items, today, onBack = {}, onOpenEvent = {}, onOpenDay = {}, autoFocus = false)
    }

    @Composable
    private fun Year() {
        val busy = month.busyDays(LocalDate.of(today.year, 1, 1), LocalDate.of(today.year, 12, 31))
        YearGrid(today.year, today, busy, onOpenMonth = {})
    }

    @Composable
    private fun Editor(reminders: List<ReminderInfo> = listOf(ReminderInfo(10, 1)), repeat: Repeat? = null, recurring: Boolean = false, exception: Boolean = false, color: EventColor? = null) {
        val form = newForm(today, LocalTime.of(20, 0), LocalDateTime.now()).copy(
            calendarId = 1, title = details.title, location = details.location, description = details.description, reminders = reminders, repeat = repeat,
            recurring = recurring, exception = exception, color = color,
        ).withEnd(today.atTime(22, 30))
        EventEditorContent(
            form = form, calendars = calendars.filter { it.writable }.map { it.copy(accountType = "com.google", eventColors = palette) }, isNew = !recurring && !exception, usedPlaces = emptyList(), addresses = emptyList(),
            onForm = {}, onLocationTyped = {}, onPlacePicked = {}, onLocationFocus = {}, onSave = {}, onClose = {},
        )
    }

    @Test fun `01 mese espanso`() { shot("01-mese-espanso") { MonthExpanded() } }

    @Test fun `02 mese compatto con il giorno`() {
        val events = week.filter { it.occursOn(today) }
        shot("02-mese-compatto-giorno") { MonthCompactWithDay(events, today) }
    }

    @Test fun `03 mese compatto con il giorno libero`() {
        val free = generateSequence(today.withDayOfMonth(1)) { it.plusDays(1) }.first { d -> month.none { it.occursOn(d) } }
        shot("03-mese-giorno-libero") { MonthCompactWithDay(emptyList(), free) }
    }

    @Test fun `04 settimana`() { shot("04-settimana") { TimeGrid(7, today.startOfWeek()) } }

    // Piano 3.6: lo zoom ai due estremi (con le ore alte compare anche il luogo)
    @Test fun `04b settimana zoom minimo`() { shot("04b-settimana-zoom-minimo") { TimeGrid(7, today.startOfWeek(), TimeGridSizes.HourMin.value) } }
    @Test fun `04c settimana zoom massimo`() { shot("04c-settimana-zoom-massimo") { TimeGrid(7, today.startOfWeek(), TimeGridSizes.HourMax.value) } }
    @Test fun `05c giorno zoom massimo`() { shot("05c-giorno-zoom-massimo") { TimeGrid(1, today, TimeGridSizes.HourMax.value) } }

    @Test fun `05 giorno`() { shot("05-giorno") { TimeGrid(1, today) } }

    @Test fun `06 agenda`() { shot("06-agenda") { Agenda() } }

    @Test fun `07 ricerca`() { shot("07-ricerca") { Search() } }

    @Test fun `08 anno`() { shot("08-anno") { Year() } }

    @Test fun `05b due giorni a cavallo della mezzanotte`() { shot("05b-mezzanotte") { LateEvening() } }

    @Test fun `09 dettaglio`() {
        val content: @Composable () -> Unit = { EventDetailContent(details, detailScreen(details), {}, {}, {}, {}, {}) }
        shot("09-dettaglio", content = content)
    }

    // Piano 2.5: note con link (videochiamata, sito, email e link dentro l'HTML di Google)
    @Test fun `09b dettaglio con link nelle note`() {
        val withLinks = details.copy(
            title = "Riunione di progetto", location = "",
            description = "Ordine del giorno: avanzamento e date.<br>Videochiamata: https://meet.google.com/abc-defg-hij<br>" +
                "Materiale su www.nothing.tech<br><a href=\"https://zoom.us/j/123\">Entra nella riunione</a><br>" +
                "Per info scrivere a mario.rossi@gmail.com",
        )
        val content: @Composable () -> Unit = { EventDetailContent(withLinks, detailScreen(withLinks), {}, {}, {}, {}, {}) }
        shot("09b-dettaglio-link-nelle-note", content = content)
    }

    // Piano 2.6: date dentro una frase ("Da venerdì… a sabato…") e forma breve oltre la mezzanotte
    @Test fun `09c dettaglio su piu giorni`() {
        val trip = details.copy(title = "Weekend in montagna", start = today.atTime(10, 0), end = today.plusDays(2).atTime(18, 0))
        val content: @Composable () -> Unit = { EventDetailContent(trip, detailScreen(trip), {}, {}, {}, {}, {}) }
        shot("09c-dettaglio-piu-giorni", content = content)
    }

    @Test fun `09d dettaglio oltre la mezzanotte`() {
        val late = details.copy(title = "Concerto", start = today.atTime(23, 35), end = today.plusDays(1).atTime(0, 35))
        val content: @Composable () -> Unit = { EventDetailContent(late, detailScreen(late), {}, {}, {}, {}, {}) }
        shot("09d-dettaglio-oltre-mezzanotte", content = content)
    }

    @Test fun `10 dettaglio ricorrente di sola lettura`() {
        val content: @Composable () -> Unit = { EventDetailContent(recurringReadOnly, detailScreen(recurringReadOnly), {}, {}, {}, {}, {}) }
        shot("10-dettaglio-ricorrente-sola-lettura", content = content)
    }

    @Test fun `11 modulo`() { shot("11-modulo") { Editor() } }

    // Piano 3.1: tre promemoria (uno via email), e il massimo raggiunto senza "Aggiungi promemoria"
    @Test fun `11b modulo con piu promemoria`() {
        shot("11b-modulo-promemoria") { Editor(listOf(ReminderInfo(10, 1), ReminderInfo(60, 1), ReminderInfo(1440, 2))) }
    }

    // Piano 3.2: modulo di un evento che si ripete fino a una data, e il dettaglio di una serie che finisce
    @Test fun `11d modulo con la ripetizione`() {
        shot("11d-modulo-ripetizione") { Editor(repeat = Repeat(RepeatFreq.WEEKLY, LocalDate.of(2027, 3, 20))) }
    }

    // Piano 3.3a: modulo di una serie e di una sua volta già modificata, e le finestre dopo SALVA
    @Test fun `11e modulo di una serie`() { shot("11e-modulo-serie") { Editor(recurring = true, repeat = Repeat(RepeatFreq.WEEKLY, LocalDate.of(2027, 3, 20))) } }

    // Piano 3.3d: una regola che il modulo non sa creare, e la finestra dopo aver cambiato la ripetizione
    @Test fun `11g modulo di una serie particolare`() {
        shot("11g-modulo-serie-particolare") { Editor(recurring = true, repeat = Repeat(RepeatFreq.WEEKLY, count = 10, base = "FREQ=WEEKLY;INTERVAL=2;BYDAY=MO,WE")) }
    }

    @Test fun `15n finestra ripetizione cambiata`() {
        shot("15n-finestra-serie-ripetizione", dialog = true) { SeriesDialog(setOf(SeriesChoice.NEXT, SeriesChoice.ALL), {}, {}, question = R.string.series_text_repeat) }
    }

    @Test fun `11f modulo di una volta gia modificata`() { shot("11f-modulo-volta-modificata") { Editor(exception = true) } }

    @Test fun `15b finestra cosa modificare`() {
        shot("15b-finestra-serie", dialog = true) { SeriesDialog(SeriesChoice.entries.toSet(), {}, {}) } // le tre scelte (piano 3.3c)
    }

    @Test fun `15c finestra solo questa volta`() {
        shot("15c-finestra-serie-solo-questa", dialog = true) { SeriesDialog(setOf(SeriesChoice.ONE), {}, {}) }
    }

    @Test fun `15d finestra tutte le volte`() {
        shot("15d-finestra-serie-tutte", dialog = true) { SeriesDialog(setOf(SeriesChoice.ALL), {}, {}) }
    }

    // Piano 3.3b, variante B: avvisi sotto "Tutte le ripetizioni" e i casi in cui vale solo per una volta
    @Test fun `15f finestra serie con volte modificate, orario`() {
        shot("15f-finestra-serie-avviso-orario", dialog = true) {
            SeriesDialog(SeriesChoice.entries.toSet(), {}, {}, note = R.string.series_note_split, nextNote = R.string.series_note_split)
        }
    }

    @Test fun `15g finestra serie con volte modificate, testi`() {
        shot("15g-finestra-serie-avviso-testi", dialog = true) {
            SeriesDialog(SeriesChoice.entries.toSet(), {}, {}, note = R.string.series_note_texts, nextNote = R.string.series_note_split)
        }
    }

    @Test fun `15l finestra serie, prima volta`() {
        shot("15l-finestra-serie-prima-volta", dialog = true) { SeriesDialog(setOf(SeriesChoice.ONE, SeriesChoice.ALL), {}, {}) }
    }

    @Test fun `15m finestra elimina da questa in poi`() {
        shot("15m-finestra-elimina-da-questa", dialog = true) { DeleteDialog(recurring = true, {}, {}, {}, onDeleteNext = {}) }
    }

    @Test fun `15h finestra serie con invitati`() {
        shot("15h-finestra-serie-invitati", dialog = true) { SeriesDialog(setOf(SeriesChoice.ONE), {}, {}, onlyOneReason = R.string.series_only_one_guests) }
    }

    @Test fun `15i finestra serie in giorni precisi`() {
        shot("15i-finestra-serie-giorni", dialog = true) { SeriesDialog(setOf(SeriesChoice.ONE), {}, {}, onlyOneReason = R.string.series_only_one_days) }
    }

    @Test fun `15e finestra calendario e orario insieme`() {
        shot("15e-finestra-serie-errore", dialog = true) { EditorErrorDialog(R.string.editor_error_series_mix) {} }
    }

    @Test fun `10b dettaglio di una serie che finisce`() {
        val course = recurringReadOnly.copy(rrule = "FREQ=WEEKLY;UNTIL=20270320T225959Z", writable = true)
        val content: @Composable () -> Unit = { EventDetailContent(course, detailScreen(course), {}, {}, {}, {}, {}) }
        shot("10b-dettaglio-serie-con-fine", content = content)
    }

    @Test fun `11c modulo con il massimo dei promemoria`() {
        shot("11c-modulo-promemoria-massimo", darkOnly = true) { Editor(listOf(5, 10, 30, 60, 1440).map { ReminderInfo(it, 1) }) }
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun `12 calendarietto`() {
        val content: @Composable () -> Unit = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh) { NothingDatePicker(rememberNothingDatePickerState(today.plusDays(3))) }
        }
        shot("12-calendarietto", content = content)
    }

    @OptIn(ExperimentalMaterial3Api::class)
    @Test fun `13 orologio`() {
        val content: @Composable () -> Unit = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.padding(Spacing.XXL)) {
                DotTimePicker(rememberDotTimeState(LocalTime.of(21, 30)))
            }
        }
        shot("13-orologio", content = content)
    }

    @Test fun `12b calendarietto nella sua finestra`() {
        shot("12b-calendarietto-finestra", dialog = true) { NothingDatePickerDialog(today.plusDays(3), onDismiss = {}, onPick = {}) }
    }

    @Test fun `13b orologio nella sua finestra`() {
        shot("13b-orologio-finestra", dialog = true) { NothingTimePickerDialog(LocalTime.of(21, 30), onDismiss = {}, onPick = {}) }
    }

    @Test fun `13c orologio sui minuti`() {
        val content: @Composable () -> Unit = {
            Surface(color = MaterialTheme.colorScheme.surfaceContainerHigh, modifier = Modifier.padding(Spacing.XXL)) {
                // 37: un minuto fuori dai numeri, con il cerchio a cavallo di "35"
                DotTimePicker(rememberDotTimeState(LocalTime.of(21, 37)).also { it.editingMinutes = true })
            }
        }
        shot("13c-orologio-minuti", content = content)
    }

    @Test fun `13d orologio a 12 ore`() {
        shot("13d-orologio-12ore", clock12 = true, dialog = true) { NothingTimePickerDialog(LocalTime.of(21, 30), onDismiss = {}, onPick = {}) }
    }

    @Test fun `14c finestra esci senza salvare`() {
        shot("14c-finestra-esci-senza-salvare", dialog = true) { DiscardDialog(onDismiss = {}, onDiscard = {}) }
    }

    // Piano 3.4, variante B: colore dell'evento
    @Test fun `14d finestra dei colori`() {
        shot("14d-finestra-colori", dialog = true) {
            ColorDialog(palette[5], calendars.first().copy(accountType = "com.google", eventColors = palette), onDismiss = {}, onPick = {})
        }
    }

    @Test fun `11h modulo con un colore`() { shot("11h-modulo-colore") { Editor(color = palette[5]) } }

    @Test fun `14 finestra elimina`() {
        shot("14-finestra-elimina", dialog = true) { DeleteDialog(recurring = false, {}, {}, {}) }
    }

    @Test fun `15 finestra elimina ricorrente`() {
        shot("15-finestra-elimina-ricorrente", dialog = true) { DeleteDialog(recurring = true, {}, {}, {}) }
    }

    @Test fun `16 finestra errore`() {
        shot("16-finestra-errore", dialog = true) { EditorErrorDialog(R.string.editor_error_title) {} }
    }

    // Piano 2.3: scritture non riuscite (il testo più lungo è quello dell'evento che non esiste più)
    @Test fun `16b finestra salvataggio non riuscito`() {
        shot("16b-finestra-salvataggio-non-riuscito", dialog = true) { EditorErrorDialog(R.string.editor_error_save) {} }
    }

    @Test fun `16c finestra evento non esiste piu`() {
        shot("16c-finestra-evento-sparito", dialog = true) { EditorErrorDialog(R.string.editor_error_gone) {} }
    }

    @Test fun `16d finestra eliminazione non riuscita`() {
        shot("16d-finestra-eliminazione-non-riuscita", dialog = true) { EditorErrorDialog(R.string.detail_error_delete) {} }
    }

    // Piano 2.4: barra "Evento eliminato · ANNULLA" con due puntini già spenti
    @Test fun `16e barra annulla`() {
        shot("16e-barra-annulla") {
            Box(Modifier.padding(Spacing.XL)) {
                UndoBar(
                    text = stringResource(R.string.undo_event_deleted), action = stringResource(R.string.common_undo),
                    onAction = {}, dotsLeft = 3, totalDots = DeletionQueue.DOTS,
                )
            }
        }
    }

    @Test fun `17 pannello calendari`() {
        shot("17-pannello-calendari", dialog = true) { CalendarsSheet(calendars, hidden = setOf(4L), onToggle = { _, _ -> }, onDismiss = {}) }
    }

    @Test fun `18 permesso`() { shot("18-permesso") { PermissionScreen {} } }

    @Test fun `18b permesso dopo due rifiuti`() { shot("18b-permesso-impostazioni") { PermissionContent(showSettings = true, onAllow = {}, onSettings = {}) } }

    @Test fun `19 gioco`() { shot("19-gioco") { GameScreen {} } }

    /** Fine partita in 2 giocatori: il bianco fa quattro in colonna (si vede "Nuova partita"). */
    @Test fun `19b gioco a fine partita`() = shot("19b-gioco-vittoria", act = {
        compose.onNodeWithText("2 GIOCATORI").performClick()
        compose.mainClock.advanceTimeBy(1_000)
        listOf(0, 1, 0, 1, 0, 1, 0).forEach { col ->
            compose.onNodeWithTag(BOARD_TAG).performTouchInput {
                click(Offset(width * (col + 0.5f) / FourInRow.COLS, height / 2f))
            }
            compose.mainClock.advanceTimeBy(1_000)
        }
    }) { GameScreen {} }

    // --- Orologio a 12 ore (impostazione del telefono) ---

    @Test fun `20 settimana a 12 ore`() = shot("20-settimana-12ore", darkOnly = true, clock12 = true) { TimeGrid(7, today.startOfWeek()) }

    @Test fun `21 agenda a 12 ore`() = shot("21-agenda-12ore", darkOnly = true, clock12 = true) { Agenda() }

    @Test fun `22 modulo a 12 ore`() = shot("22-modulo-12ore", darkOnly = true, clock12 = true) { Editor() }

    // --- Caratteri grandi (impostazione del telefono, scala 1,3) ---

    @Test fun `23 mese a caratteri grandi`() = shot("23-mese-caratteri-grandi", darkOnly = true, fontScale = 1.3f) { MonthCompactWithDay(week.filter { it.occursOn(today) }, today) }

    @Test fun `24 settimana a caratteri grandi`() = shot("24-settimana-caratteri-grandi", darkOnly = true, fontScale = 1.3f) { TimeGrid(7, today.startOfWeek()) }

    @Test fun `25 agenda a caratteri grandi`() = shot("25-agenda-caratteri-grandi", darkOnly = true, fontScale = 1.3f) { Agenda() }

    @Test fun `26 dettaglio a caratteri grandi`() = shot("26-dettaglio-caratteri-grandi", darkOnly = true, fontScale = 1.3f) {
        EventDetailContent(details, detailScreen(details), {}, {}, {}, {}, {})
    }

    @Test fun `27 modulo a caratteri grandi`() = shot("27-modulo-caratteri-grandi", darkOnly = true, fontScale = 1.3f) { Editor() }

    // --- Piano 4.3: caratteri al massimo di Android ---

    @Composable
    private fun Bars(month: YearMonth) {
        Column {
            TopBar(month, today, onMenu = {}, onYear = {}, onToday = {}, onRefresh = {})
            Box(Modifier.fillMaxWidth(), contentAlignment = androidx.compose.ui.Alignment.Center) {
                Dock(position = { 0f }, onScrub = {}, onScrubEnd = {}, onMode = {}, onAdd = {}, onSearch = {})
            }
        }
    }

    @Test fun `30 mese al massimo`() = shot("30-max-mese", darkOnly = true, largest = true) { MonthExpanded() }
    @Test fun `30b riepilogo al massimo`() = shot("30b-max-riepilogo", darkOnly = true, largest = true) { MonthCompactWithDay(week.filter { it.occursOn(today) }, today) }
    @Test fun `31 settimana al massimo`() = shot("31-max-settimana", darkOnly = true, largest = true) { TimeGrid(7, today.startOfWeek()) }
    @Test fun `31b settimana a 12 ore al massimo`() = shot("31b-max-settimana-12ore", darkOnly = true, largest = true, clock12 = true) { TimeGrid(7, today.startOfWeek()) }
    @Test fun `31c giorno al massimo`() = shot("31c-max-giorno", darkOnly = true, largest = true) { TimeGrid(1, today) }
    @Test fun `32 agenda al massimo`() = shot("32-max-agenda", darkOnly = true, largest = true) { Agenda() }
    @Test fun `33 anno al massimo`() = shot("33-max-anno", darkOnly = true, largest = true) { Year() }
    @Test fun `34 modulo al massimo`() = shot("34-max-modulo", darkOnly = true, largest = true) { Editor() }
    @Test fun `35 orologio al massimo`() = shot("35-max-orologio", darkOnly = true, largest = true) { DotTimePicker(rememberDotTimeState(LocalTime.of(21, 30))) }
    @Test fun `36 barre al massimo`() = shot("36-max-barre", darkOnly = true, largest = true) { Bars(YearMonth.of(today.year + 1, 9)) }
}
