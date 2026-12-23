package it.progetti.calendario.widget

import androidx.glance.semantics.semantics
import androidx.glance.semantics.contentDescription
import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.glance.GlanceId
import androidx.glance.GlanceModifier
import androidx.glance.LocalContext
import androidx.glance.action.actionStartActivity
import androidx.glance.action.clickable
import androidx.glance.appwidget.AndroidRemoteViews
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.cornerRadius
import androidx.glance.appwidget.lazy.LazyColumn
import androidx.glance.appwidget.lazy.items
import androidx.glance.appwidget.provideContent
import androidx.glance.background
import androidx.glance.color.ColorProvider
import androidx.glance.layout.Alignment
import androidx.glance.layout.Box
import androidx.glance.layout.Column
import androidx.glance.layout.Row
import androidx.glance.layout.Spacer
import androidx.glance.layout.fillMaxSize
import androidx.glance.layout.fillMaxWidth
import androidx.glance.layout.height
import androidx.glance.layout.padding
import androidx.glance.layout.size
import androidx.glance.layout.width
import androidx.glance.text.FontWeight
import androidx.glance.text.Text
import androidx.glance.text.TextStyle
import it.progetti.calendario.ui.theme.WidgetType
import it.progetti.calendario.ui.theme.WidgetSizes
import it.progetti.calendario.MainActivity
import it.progetti.calendario.data.CalendarRepository
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.R
import it.progetti.calendario.ui.AppClock
import it.progetti.calendario.ui.components.DETAIL_SEPARATOR
import it.progetti.calendario.ui.shortName
import it.progetti.calendario.ui.theme.Radius
import it.progetti.calendario.ui.theme.Sizes
import it.progetti.calendario.ui.theme.Spacing
import it.progetti.calendario.ui.timeLabel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.ZoneId

internal const val DAYS_AHEAD = 14L

private const val MAX_ROWS = 25

/** Righe della lista del widget. Ogni riga ha un id UNICO: senza, il sistema confonde le righe e ne nasconde alcune. */
internal sealed interface WidgetRow { val id: Long }
internal data class DayRow(override val id: Long, val day: LocalDate) : WidgetRow
internal data class EventRowData(override val id: Long, val event: EventInstance, val day: LocalDate) : WidgetRow
/** Nessun impegno in tutto il periodo: il testo lo sceglie chi disegna (R.string.widget_no_events). */
internal data class FreeRow(override val id: Long) : WidgetRow

/**
 * Righe della lista per i prossimi [DAYS_AHEAD] giorni da [today]. [events] arrivano già senza
 * calendari nascosti e senza doppioni. Funzione "pura" (niente telefono): si collauda con i test.
 */
internal fun buildWidgetRows(
    events: List<EventInstance>,
    today: LocalDate,
    nowMs: Long,
    zone: ZoneId = ZoneId.systemDefault(),
): List<WidgetRow> {
    val rows = mutableListOf<WidgetRow>()
    fun nextId() = rows.size.toLong()
    for (i in 0 until DAYS_AHEAD) {
        val day = today.plusDays(i)
        // Oggi: nascondo gli eventi già terminati
        val list = events.filter { it.occursOn(day, zone) && (i > 0 || it.allDay || it.end > nowMs) }
        // Solo i giorni con impegni (anche "OGGI"): così, anche con il widget basso,
        // il primo elemento visibile è sempre un evento intero
        if (list.isEmpty()) continue
        rows += DayRow(nextId(), day)
        list.forEach { rows += EventRowData(nextId(), it, day) }
        if (rows.size >= MAX_ROWS) break
    }
    // Nessun impegno in tutto il periodo: una riga discreta, altrimenti il widget sembrerebbe vuoto per errore
    if (rows.isEmpty()) rows += FreeRow(0)
    return rows
}

private data class WidgetData(
    val today: LocalDate,
    val hasPermission: Boolean,
    val rows: List<WidgetRow>,
)

/** Widget "Agenda" per la schermata Home: data a puntini e prossimi appuntamenti. */
class CalendarWidget : GlanceAppWidget() {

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
    internal fun Preview(today: LocalDate) {
        val soon = previewEvents(LocalContext.current, today).filter { it.firstDay() == today }
        // Come fosse l'inizio del giorno: così gli esempi ci sono a qualunque ora
        val rows = buildWidgetRows(soon, today, nowMs = today.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli())
        Content(WidgetData(today, true, rows), preview = true)
    }

    private fun load(context: Context): WidgetData {
        AppClock.update(context)
        val repo = CalendarRepository(context)
        val today = LocalDate.now()
        if (!repo.hasPermissions()) return WidgetData(today, false, emptyList())
        val all = visibleInstances(context, repo, today, today.plusDays(DAYS_AHEAD - 1))
        return WidgetData(today, true, buildWidgetRows(all, today, System.currentTimeMillis()))
    }

    @Composable
    private fun Content(data: WidgetData, preview: Boolean = false) {
        val context = LocalContext.current
        val newEvent = context.getString(R.string.main_new_event)
        Column(
            GlanceModifier
                .fillMaxSize()
                .background(WidgetBg)
                .cornerRadius(Radius.XXL)
                .padding(Spacing.M)
                .clickable(actionStartActivity<MainActivity>()),
        ) {
            // Allineamento in alto: il "+" sta sulla riga della data, non a metà tra data e ora
            Row(GlanceModifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                // Data grande a puntini
                // fillMaxWidth: senza, il riquadro si stringe e la data diventa minuscola (errore della 1.0.3)
                Box(GlanceModifier.defaultWeight()) {
                    AndroidRemoteViews(HeaderRenderer.views(context, data.today), GlanceModifier.fillMaxWidth())
                }
                // Area di tocco ampia (44x32 punti, invisibile) con dentro il cerchio rosso piccolo.
                // Misure prese da uno screenshot a grandezza reale (1080 px): il centro della data sta a
                // 10 punti dal bordo superiore. Cerchio da 16 punti (alto come la data) + spazio vuoto
                // di 2 punti sopra → centro a 10 punti. Uno spazio VERO: il "padding" nei widget non
                // sposta lo sfondo del cerchio (errore della 1.0.7).
                // Alta 32 e non 44: senza l'orologio è lei a decidere l'altezza dell'intestazione,
                // e 44 lasciava un vuoto ampio tra la data e la lista.
                Box(
                    GlanceModifier
                        .width(WidgetSizes.PlusTouchWidth)
                        .height(WidgetSizes.PlusTouchHeight)
                        .clickable(openNewEvent())
                        .semantics { contentDescription = newEvent },
                    contentAlignment = Alignment.TopEnd,
                ) {
                    Column(horizontalAlignment = Alignment.End) {
                        Spacer(GlanceModifier.height(WidgetSizes.PlusTop))
                        Box(
                            GlanceModifier
                                .size(WidgetSizes.Plus)
                                .background(WidgetRed)
                                .cornerRadius(WidgetSizes.Plus / 2),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                "+",
                                style = TextStyle(color = WidgetOnRed, fontSize = WidgetType.Plus.limited(context, 1f), fontWeight = FontWeight.Bold),
                            )
                        }
                    }
                }
            }
            Spacer(GlanceModifier.height(Spacing.XS))
            when {
                !data.hasPermission -> Message(context.getString(R.string.widget_no_permission))
                // Nell'anteprima niente lista: le sue righe si collegano a parte, e nel selettore potrebbero mancare
                preview -> Column(GlanceModifier.fillMaxSize()) { data.rows.forEach { ListRow(it, data.today) } }
                else -> LazyColumn(GlanceModifier.fillMaxSize()) {
                    items(data.rows, itemId = { it.id }) { row -> ListRow(row, data.today) }
                }
            }
        }
    }

    @Composable
    private fun ListRow(row: WidgetRow, today: LocalDate) {
        when (row) {
            is DayRow -> DayLabel(row.day, today)
            is EventRowData -> EventRow(row.event, row.day)
            is FreeRow -> Message(LocalContext.current.getString(R.string.widget_no_events))
        }
    }

    @Composable
    private fun Message(text: String) {
        Text(text, style = TextStyle(color = WidgetSecondary, fontSize = WidgetType.Title))
    }

    @Composable
    private fun DayLabel(day: LocalDate, today: LocalDate) {
        val context = LocalContext.current
        val label = when (day) {
            today -> context.getString(R.string.widget_today)
            today.plusDays(1) -> context.getString(R.string.widget_tomorrow)
            else -> context.getString(R.string.widget_day, day.dayOfWeek.shortName(), day.dayOfMonth)
        }.uppercase()
        Text(
            label,
            modifier = GlanceModifier.fillMaxWidth().padding(top = Spacing.S, bottom = Spacing.XXS).clickable(openDay(day)),
            style = TextStyle(
                color = if (day == today) WidgetRed else WidgetSecondary,
                fontSize = WidgetType.DayLabel,
                fontWeight = FontWeight.Bold,
            ),
        )
    }

    @Composable
    private fun EventRow(event: EventInstance, day: LocalDate) {
        val color = Color(event.color)
        // Alta quanto titolo + orario, anche con i caratteri grandi
        val barHeight = WidgetSizes.EventBarHeight * WidgetType.Title.growth(LocalContext.current)
        Row(
            GlanceModifier.fillMaxWidth().padding(vertical = Spacing.XS).clickable(openEvent(event, day)),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                GlanceModifier.width(Sizes.EventBarMedium).height(barHeight)
                    .background(ColorProvider(day = color, night = color)).cornerRadius(Radius.XS),
            ) {}
            Spacer(GlanceModifier.width(Spacing.S))
            Column {
                Text(event.title, style = TextStyle(color = WidgetFg, fontSize = WidgetType.Title, fontWeight = FontWeight.Medium), maxLines = 1)
                val time = listOfNotNull(event.timeLabel(LocalContext.current.resources, day), event.location)
                    .joinToString(DETAIL_SEPARATOR)
                Text(time, style = TextStyle(color = WidgetSecondary, fontSize = WidgetType.Detail), maxLines = 1)
            }
        }
    }
}
