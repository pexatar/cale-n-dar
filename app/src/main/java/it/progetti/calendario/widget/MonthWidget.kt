package it.progetti.calendario.widget

import it.progetti.calendario.ui.theme.TextGrowth
import it.progetti.calendario.R
import it.progetti.calendario.ui.spoken
import androidx.glance.semantics.semantics
import androidx.glance.semantics.contentDescription
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.unit.dp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxHeight
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextAlign
import androidx.glance.text.TextStyle
import it.progetti.calendario.ui.theme.SundayRule
import it.progetti.calendario.ui.theme.WidgetType
import it.progetti.calendario.ui.theme.WidgetSizes
import it.progetti.calendario.MainActivity
import it.progetti.calendario.data.CalendarRepository
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.data.busyDays
import it.progetti.calendario.ui.AppClock
import it.progetti.calendario.ui.AppWeekFields
import it.progetti.calendario.ui.gridRange
import it.progetti.calendario.ui.shortName
import it.progetti.calendario.ui.theme.Radius
import it.progetti.calendario.ui.theme.Sizes
import it.progetti.calendario.ui.theme.Spacing
import it.progetti.calendario.ui.weeksInGrid
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.ZoneId

/** Una casella del widget Mese; [date] null = giorno di un altro mese (casella vuota). */
internal data class MonthCell(
    val date: LocalDate?,
    val isToday: Boolean = false,
    val hasEvents: Boolean = false,
)

private val EmptyCell = MonthCell(null)

/**
 * Settimane del mese di [today], dal primo giorno della settimana del telefono, con oggi e i giorni che hanno impegni.
 * [events] arrivano già senza calendari nascosti e senza doppioni. Funzione "pura": si collauda con i test.
 */
internal fun buildMonthWeeks(
    today: LocalDate,
    events: List<EventInstance>,
    zone: ZoneId = ZoneId.systemDefault(),
): List<List<MonthCell>> {
    val month = YearMonth.from(today)
    val range = month.gridRange()
    val busy = events.busyDays(range.start, range.endInclusive, zone)
    return List(month.weeksInGrid()) { w ->
        List(7) { i ->
            val day = range.start.plusDays(w * 7L + i)
            if (YearMonth.from(day) != month) EmptyCell
            else MonthCell(day, isToday = day == today, hasEvents = day in busy)
        }
    }
}

private data class MonthData(val month: YearMonth, val weeks: List<List<MonthCell>>)

// Quadratino di oggi (Sizes.TodayWidget 20) + spazio 1 + puntino 3 = 24: ci sta anche nei mesi da 6 settimane (righe da ~25 nel 3x3)

/** Widget "Mese": il mese corrente a colpo d'occhio; toccando un giorno l'app si apre su quel giorno. */
class MonthWidget : GlanceAppWidget() {

    override suspend fun provideGlance(context: Context, id: GlanceId) {
        val initial = withContext(Dispatchers.IO) { load(context) }
        provideContent {
            // Dati "vivi" finché il widget è attivo (vedi liveWidgetData)
            val data by remember { liveWidgetData(context) { load(context) } }.collectAsState(initial)
            Content(data)
        }
    }

    /** Anteprima per il selettore dei widget (piano 4.4): lo stesso disegno, con impegni di esempio. */
    override suspend fun providePreview(context: Context, widgetCategory: Int) {
        AppClock.update(context)
        provideContent { Preview(LocalDate.now()) }
    }

    @Composable
    internal fun Preview(today: LocalDate) =
        Content(MonthData(YearMonth.from(today), buildMonthWeeks(today, previewEvents(LocalContext.current, today))))

    private fun load(context: Context): MonthData {
        AppClock.update(context) // settimana del telefono (primo giorno e numerazione)
        val repo = CalendarRepository(context)
        val today = LocalDate.now()
        val month = YearMonth.from(today)
        // Senza permesso il mese si vede lo stesso, solo senza i puntini degli impegni
        val events = if (repo.hasPermissions()) {
            val range = month.gridRange()
            visibleInstances(context, repo, range.start, range.endInclusive)
        } else emptyList()
        return MonthData(month, buildMonthWeeks(today, events))
    }

    @Composable
    private fun Content(data: MonthData) {
        val context = LocalContext.current
        // Al massimo 10 elementi per colonna (limite di Glance): titolo + giorni della settimana + 6 settimane = 8
        Column(
            GlanceModifier
                .fillMaxSize()
                .background(WidgetBg)
                .cornerRadius(Radius.XXL)
                .padding(Spacing.M)
                .clickable(actionStartActivity<MainActivity>()),
        ) {
            // Nome del mese a puntini (immagine: il launcher non usa i font delle app).
            // Va dentro un Box: messo da solo nella colonna, Glance ne allarga il contenitore a tutta
            // l'altezza e spinge fuori giorni e settimane (difetto della 1.0.17, riprodotto in WidgetRenderTest)
            Box(GlanceModifier.fillMaxWidth().padding(bottom = Spacing.S)) {
                AndroidRemoteViews(HeaderRenderer.monthViews(context, data.month), GlanceModifier.fillMaxWidth())
            }
            WeekdayHeader()
            data.weeks.forEach { week ->
                Row(GlanceModifier.fillMaxWidth().defaultWeight(), verticalAlignment = Alignment.CenterVertically) {
                    week.forEach { cell -> DayCell(cell, GlanceModifier.defaultWeight().fillMaxHeight()) }
                }
            }
        }
    }

    /** Iniziali dei giorni (L M M G V S D), la domenica in rosso come nell'app. */
    @Composable
    private fun WeekdayHeader() {
        val size = WidgetType.Weekday.limited(LocalContext.current, TextGrowth.WidgetWeekday)
        Row(GlanceModifier.fillMaxWidth().padding(bottom = Spacing.XXS)) {
            for (i in 0 until 7) {
                val dow = AppWeekFields.firstDayOfWeek.plus(i.toLong())
                Text(
                    dow.shortName().first().uppercase(),
                    modifier = GlanceModifier.defaultWeight(),
                    style = TextStyle(
                        color = if (SundayRule.redHeader(dow)) WidgetRed else WidgetSecondary,
                        fontSize = size,
                        fontWeight = FontWeight.Bold,
                        textAlign = TextAlign.Center,
                    ),
                )
            }
        }
    }

    @Composable
    private fun DayCell(cell: MonthCell, modifier: GlanceModifier) {
        val date = cell.date
        if (date == null) {
            Box(modifier) {}
            return
        }
        // Tutta la casella è toccabile (area ampia), non solo il numero
        val context = LocalContext.current
        val size = WidgetType.Number.limited(context, TextGrowth.WidgetNumber)
        val spoken = listOfNotNull(date.spoken(context.resources, today = if (cell.isToday) date else LocalDate.now()), context.getString(R.string.voice_busy).takeIf { cell.hasEvents }).joinToString(", ")
        Box(modifier.clickable(openDay(date)).semantics { contentDescription = spoken }, contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                val number = date.dayOfMonth.toString()
                if (cell.isToday) {
                    // Oggi: quadratino pieno con il numero in negativo, come nell'app
                    Box(
                        // Stessa proporzione del quadratino di oggi nell'app (Radius.TODAY_PERCENT)
                        GlanceModifier.size(Sizes.TodayWidget).background(WidgetFg).cornerRadius(Sizes.TodayWidget * Radius.TODAY_PERCENT / 100f),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(number, style = TextStyle(color = WidgetBg, fontSize = size, fontWeight = FontWeight.Bold))
                    }
                } else {
                    Text(number, style = TextStyle(color = WidgetFg, fontSize = size))
                }
                Spacer(GlanceModifier.height(Spacing.Hairline))
                // Puntino degli impegni; lo spazio resta anche senza, così i numeri stanno tutti alla stessa altezza
                val dot = GlanceModifier.size(WidgetSizes.EventDot)
                Box(if (cell.hasEvents) dot.background(WidgetSecondary).cornerRadius(WidgetSizes.EventDot / 2) else dot) {}
            }
        }
    }
}
