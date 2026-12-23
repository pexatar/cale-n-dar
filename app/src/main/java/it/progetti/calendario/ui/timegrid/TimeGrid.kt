package it.progetti.calendario.ui.timegrid

import it.progetti.calendario.ui.theme.WholeWords
import androidx.compose.foundation.text.TextAutoSize
import it.progetti.calendario.ui.theme.TextGrowth
import it.progetti.calendario.ui.theme.LimitedText
import it.progetti.calendario.ui.spoken
import it.progetti.calendario.ui.silent
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.Placeable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.progetti.calendario.ui.theme.SundayRule
import it.progetti.calendario.ui.theme.TimeGridSizes
import it.progetti.calendario.R
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.ui.CalendarViewModel
import it.progetti.calendario.ui.TimeFormat
import it.progetti.calendario.ui.hourLabel
import it.progetti.calendario.ui.shortName
import it.progetti.calendario.ui.startOfWeek
import it.progetti.calendario.ui.theme.Alpha
import it.progetti.calendario.ui.theme.Palette
import it.progetti.calendario.ui.theme.CalendarType
import it.progetti.calendario.ui.theme.LocalExtraColors
import it.progetti.calendario.ui.theme.Radius
import it.progetti.calendario.ui.theme.Sizes
import it.progetti.calendario.ui.theme.Spacing
import it.progetti.calendario.ui.theme.readableTextColor
import kotlinx.coroutines.delay
import java.time.LocalDate
import java.time.LocalTime
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.roundToInt

private const val PAGE_COUNT = 20001
private const val CENTER_PAGE = 10000
/** Chip "tutto il giorno" mostrati per giorno; gli altri diventano "+N". */
private const val MAX_ALL_DAY_CHIPS = 3

/**
 * Vista a griglia oraria: settimana ([daysPerPage] = 7) o giorno singolo ([daysPerPage] = 1).
 * Scorrendo a destra/sinistra si cambia settimana/giorno. [onOpenDay]: tocco su un giorno in alto nella settimana (piano 5.1).
 */
@Composable
fun TimeGridView(
    viewModel: CalendarViewModel,
    daysPerPage: Int,
    bottomSpace: Dp,
    onOpenEvent: (EventInstance) -> Unit,
    onCreate: (LocalDate, LocalTime?) -> Unit,
    onOpenDay: (LocalDate) -> Unit = {},
) {
    val week = daysPerPage == 7
    val anchor = remember(week) { if (week) LocalDate.now().startOfWeek() else LocalDate.now() }
    fun firstDayOf(page: Int): LocalDate =
        if (week) anchor.plusWeeks((page - CENTER_PAGE).toLong()) else anchor.plusDays((page - CENTER_PAGE).toLong())
    fun pageOf(date: LocalDate): Int {
        val diff = if (week) ChronoUnit.WEEKS.between(anchor, date.startOfWeek()) else ChronoUnit.DAYS.between(anchor, date)
        return (CENTER_PAGE + diff).toInt().coerceIn(0, PAGE_COUNT - 1)
    }

    val selected = viewModel.selectedDate
    val pagerState = rememberPagerState(initialPage = pageOf(selected)) { PAGE_COUNT }

    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            if (pageOf(viewModel.selectedDate) != page) {
                val first = firstDayOf(page)
                // In settimana mantengo lo stesso giorno della settimana; se c'è "oggi", scelgo oggi
                viewModel.selectedDate = when {
                    !week -> first
                    viewModel.today.startOfWeek() == first -> viewModel.today
                    else -> first.plusDays((viewModel.selectedDate.dayOfWeek.value - 1).toLong())
                }
            }
        }
    }
    LaunchedEffect(selected) {
        val target = pageOf(selected)
        if (pagerState.currentPage != target) {
            if (abs(pagerState.currentPage - target) > 2) pagerState.scrollToPage(target)
            else pagerState.animateScrollToPage(target)
        }
    }

    // Posizione verticale condivisa tra le pagine: cambiando settimana resto alla stessa ora
    val density = LocalDensity.current
    if (viewModel.timeGridScroll < 0) {
        // Parto dalle 7 (o prima, se è notte), con un piccolo margine così l'etichetta dell'ora non è tagliata
        val startHour = minOf(7, LocalTime.now().hour)
        viewModel.timeGridScroll = with(density) { (viewModel.hourHeight.dp * startHour - Spacing.L).coerceAtLeast(0.dp).roundToPx() }
    }
    var sharedScroll by viewModel::timeGridScroll
    // Altezza delle ore a zoom finito: durante il gesto le pagine nascoste restano a questa, per non rallentare quella che si guarda
    var settledHour by remember { mutableFloatStateOf(viewModel.hourHeight) }

    HorizontalPager(state = pagerState, modifier = Modifier.fillMaxSize(), beyondViewportPageCount = 1) { page ->
        val first = firstDayOf(page)
        val days = remember(first) { List(daysPerPage) { first.plusDays(it.toLong()) } }
        val flow = remember(first) { viewModel.instances(days.first(), days.last()) }
        val events by flow.collectAsStateWithLifecycle(emptyList())
        val scroll = remember { ScrollState(sharedScroll) }
        // La pagina che si guarda decide la posizione; quelle accanto, già pronte, la seguono (anche dopo uno zoom,
        // quando diventano più alte: per questo si osserva pure maxValue)
        val isCurrent = pagerState.currentPage == page
        LaunchedEffect(scroll, isCurrent) {
            if (isCurrent) snapshotFlow { scroll.value }.collect { sharedScroll = it }
            else snapshotFlow { sharedScroll to scroll.maxValue }.collect { (target, _) -> scroll.scrollTo(target) }
        }
        val hour = remember(page) {
            derivedStateOf {
                val visible = page == pagerState.currentPage || pagerState.currentPageOffsetFraction != 0f
                if (visible) viewModel.hourHeight else settledHour
            }
        }
        TimeGridPage(
            days = days,
            today = viewModel.today,
            selected = selected,
            events = events,
            scroll = scroll,
            bottomSpace = bottomSpace,
            onDayClick = { if (week) onOpenDay(it) else viewModel.selectedDate = it },
            onOpenEvent = onOpenEvent,
            onCreate = onCreate,
            hourHeight = { hour.value },
            onHourHeight = { viewModel.hourHeight = it },
            onZoomEnd = {
                settledHour = viewModel.hourHeight
                viewModel.prefs.hourHeight = viewModel.hourHeight
            },
        )
    }
}

/**
 * Una pagina della griglia oraria (una settimana o un giorno). Solo disegno: i dati arrivano da fuori.
 * [hourHeight]: altezza di un'ora in punti. È una funzione perché si legge solo misurando e disegnando: durante lo zoom
 * con due dita niente si ricostruisce, i pezzi già pronti si spostano (piano 3.6).
 */
@Composable
internal fun TimeGridPage(
    days: List<LocalDate>,
    today: LocalDate,
    selected: LocalDate,
    events: List<EventInstance>,
    scroll: ScrollState,
    bottomSpace: Dp,
    onDayClick: (LocalDate) -> Unit,
    onOpenEvent: (EventInstance) -> Unit,
    onCreate: (LocalDate, LocalTime?) -> Unit,
    hourHeight: () -> Float = { TimeGridSizes.Hour.value },
    onHourHeight: (Float) -> Unit = {},
    onZoomEnd: () -> Unit = {},
) = LimitedText(TextGrowth.Grid) {
    val extra = LocalExtraColors.current
    val res = LocalResources.current
    val zoom = remember(scroll) { HourZoom(scroll, hourHeight, onHourHeight) }
    val allDay = events.filter { it.isAllDayLike() }
    val timed = events.filterNot { it.isAllDayLike() }
    // Per la voce: ciò che si fa con due dita o toccando uno spazio vuoto sta nel menu delle azioni di ogni giorno
    val density = LocalDensity.current.density
    val zoomIn = stringResource(R.string.voice_zoom_in)
    val zoomOut = stringResource(R.string.voice_zoom_out)
    val newEvent = stringResource(R.string.main_new_event)
    val openDay = stringResource(R.string.voice_open_day)
    fun zoomBy(factor: Float): Boolean {
        val middle = scroll.viewportSize / 2f
        zoom.zoomTo(hourHeight() * factor, zoom.hourAt(middle, density), middle, density)
        onZoomEnd()
        return true
    }
    Column(Modifier.fillMaxSize()) {
        // Intestazione con i giorni
        Row(Modifier.fillMaxWidth().padding(vertical = Spacing.XS)) {
            Spacer(Modifier.width(TimeGridSizes.HourLabelWidth))
            days.forEach { day ->
                DayHeader(
                    day = day,
                    isToday = day == today,
                    isSelected = day == selected && days.size > 1,
                    modifier = Modifier.weight(1f).clickable(onClickLabel = openDay.takeIf { days.size > 1 }) { onDayClick(day) }.semantics {
                        contentDescription = day.spoken(res, today)
                        this.selected = day == selected
                        customActions = listOf(
                            CustomAccessibilityAction(newEvent) { onCreate(day, null); true },
                            CustomAccessibilityAction(zoomIn) { zoomBy(VOICE_ZOOM) },
                            CustomAccessibilityAction(zoomOut) { zoomBy(1 / VOICE_ZOOM) },
                        )
                    },
                )
            }
        }
        // Fascia "tutto il giorno"
        if (allDay.isNotEmpty()) {
            Row(Modifier.fillMaxWidth().padding(bottom = Spacing.XS)) {
                Text(
                    stringResource(R.string.grid_all_day),
                    modifier = Modifier.width(TimeGridSizes.HourLabelWidth).silent(), // ogni evento lo dice già
                    style = CalendarType.AllDayLabel,
                    textAlign = TextAlign.Center,
                    color = extra.secondaryText,
                )
                days.forEach { day ->
                    val list = allDay.filter { it.occursOn(day) }
                    Column(Modifier.weight(1f).padding(horizontal = Spacing.Hairline), verticalArrangement = Arrangement.spacedBy(Spacing.XXS)) {
                        list.take(MAX_ALL_DAY_CHIPS).forEach { AllDayChip(it, day, onClick = { onOpenEvent(it) }) }
                        if (list.size > MAX_ALL_DAY_CHIPS) {
                            val more = list.size - MAX_ALL_DAY_CHIPS
                            val spoken = stringResource(R.string.voice_pair, pluralStringResource(R.plurals.voice_more_events, more, more), day.spoken(res, today))
                            Text(
                                stringResource(R.string.common_more, more),
                                modifier = Modifier.fillMaxWidth().semantics { contentDescription = spoken },
                                style = CalendarType.Chip,
                                textAlign = TextAlign.Center,
                                color = extra.secondaryText,
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        // Griglia oraria scorrevole: scorrimento e altezza sullo STESSO elemento, che lo zoom rimisura in un colpo solo
        Row(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .testTag(GRID_TAG)
                .pinchHours(zoom, hourHeight, onZoomEnd)
                .then(zoom.modifier)
                .verticalScroll(scroll)
                .layout { measurable, constraints ->
                    // Almeno quanto lo schermo: più bassa, Android la metterebbe al centro invece che in alto
                    val height = (hourHeight().dp * 24 + bottomSpace).roundToPx().coerceAtLeast(constraints.minHeight)
                    val placeable = measurable.measure(constraints.copy(minHeight = height, maxHeight = height))
                    layout(placeable.width, height) { placeable.place(0, 0) }
                },
        ) {
            HourLabels(hourHeight)
            days.forEach { day ->
                DayColumn(
                    day = day,
                    isToday = day == today,
                    events = timed.filter { it.occursOn(day) },
                    hourHeight = hourHeight,
                    onOpenEvent = onOpenEvent,
                    onCreate = onCreate,
                    modifier = Modifier.weight(1f),
                )
            }
        }
    }
}

/** Di quanto cambiano le ore con le azioni di TalkBack. */
private const val VOICE_ZOOM = 1.5f

/** Nome della griglia per i test (che vi appoggiano le dita). */
internal const val GRID_TAG = "griglia oraria"

@Composable
private fun DayHeader(day: LocalDate, isToday: Boolean, isSelected: Boolean, modifier: Modifier) {
    val extra = LocalExtraColors.current
    Column(modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            day.dayOfWeek.shortName().uppercase(),
            style = MaterialTheme.typography.labelSmall,
            color = if (SundayRule.redHeader(day.dayOfWeek)) Palette.Red else extra.secondaryText,
        )
        Box(
            Modifier
                .padding(top = Spacing.XXS)
                .size(Sizes.TodayHeader)
                .clip(Radius.Today)
                .background(
                    when {
                        isToday -> extra.todayBackground
                        isSelected -> MaterialTheme.colorScheme.surfaceContainerHighest
                        else -> Color.Transparent
                    },
                ),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                day.dayOfMonth.toString(),
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = if (isToday) extra.todayText else MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

@Composable
private fun AllDayChip(event: EventInstance, day: LocalDate, onClick: () -> Unit) {
    val spoken = event.spoken(LocalResources.current, day, withDay = true)
    val color = Color(event.color)
    Text(
        event.title,
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.S))
            .background(color)
            .clickable(onClick = onClick)
            .semantics { contentDescription = spoken }
            .padding(horizontal = Spacing.XS, vertical = Spacing.Hairline),
        style = CalendarType.Chip,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Ellipsis,
        color = color.readableTextColor(),
    )
}

/** A 12 ore e con i caratteri grandi "10 AM" si rimpicciolisce per stare su una riga. */
private val HourLabelSize = TextAutoSize.StepBased(minFontSize = CalendarType.HourLabelMin, maxFontSize = CalendarType.HourLabel.fontSize)

/** Le ore a sinistra, ognuna a cavallo della sua riga. */
@Composable
private fun HourLabels(hourHeight: () -> Float) {
    val extra = LocalExtraColors.current
    Layout(
        content = { for (h in 1 until 24) Text(hourLabel(h), Modifier.silent(), style = CalendarType.HourLabel, color = extra.secondaryText, maxLines = 1, autoSize = HourLabelSize) },
        modifier = Modifier.width(TimeGridSizes.HourLabelWidth),
    ) { measurables, constraints ->
        val labels = measurables.map { it.measure(Constraints(maxWidth = constraints.maxWidth)) }
        val hour = hourHeight().dp
        layout(constraints.maxWidth, constraints.maxHeight) {
            labels.forEachIndexed { i, label ->
                label.place((constraints.maxWidth - label.width) / 2, (hour * (i + 1) + TimeGridSizes.HourLabelOffset).roundToPx())
            }
        }
    }
}

/** Evento posizionato nella colonna: [column] su [columns] colonne affiancate. */
private class Placed(val event: EventInstance, val startMin: Int, val endMin: Int) {
    var column = 0
    var columns = 1
    /** Fine disegnata: un evento breve occupa almeno [minMinutes], altrimenti il titolo non ci starebbe. */
    fun visualEnd(minMinutes: Int) = maxOf(endMin, startMin + minMinutes)
}

/** Eventi del giorno in ordine di orario, con inizio e fine in minuti (non dipende dallo zoom). */
private fun placeDay(day: LocalDate, events: List<EventInstance>): List<Placed> =
    events.map { e ->
        val start = e.startLocal()
        val end = e.endLocal()
        val startMin = if (start.toLocalDate().isBefore(day)) 0 else start.hour * 60 + start.minute
        val endMin = if (end.toLocalDate().isAfter(day)) 24 * 60 else end.hour * 60 + end.minute
        Placed(e, startMin, maxOf(endMin, startMin))
    }.sortedWith(compareBy({ it.startMin }, { -it.endMin }))

/** Minuti che corrispondono all'altezza minima di un riquadro: di più quando le ore sono basse. */
internal fun minEventMinutes(hourHeight: Float): Int = (TimeGridSizes.MinEvent.value * 60 / hourHeight).roundToInt()

/**
 * Mette gli eventi sovrapposti uno accanto all'altro (come fanno i calendari "veri"). Dipende dallo zoom: due eventi brevi
 * vicini, con le ore basse, si toccherebbero.
 */
private fun arrange(placed: List<Placed>, minMinutes: Int) {
    val cluster = mutableListOf<Placed>()
    val columnEnds = mutableListOf<Int>()
    var clusterEnd = -1
    fun closeCluster() {
        cluster.forEach { it.columns = columnEnds.size }
        cluster.clear()
        columnEnds.clear()
    }
    for (p in placed) {
        if (cluster.isNotEmpty() && p.startMin >= clusterEnd) closeCluster()
        val free = columnEnds.indexOfFirst { it <= p.startMin }
        if (free == -1) {
            columnEnds += p.visualEnd(minMinutes)
            p.column = columnEnds.lastIndex
        } else {
            columnEnds[free] = p.visualEnd(minMinutes)
            p.column = free
        }
        cluster += p
        clusterEnd = maxOf(clusterEnd, p.visualEnd(minMinutes))
    }
    closeCluster()
}

@Composable
private fun DayColumn(
    day: LocalDate,
    isToday: Boolean,
    events: List<EventInstance>,
    hourHeight: () -> Float,
    onOpenEvent: (EventInstance) -> Unit,
    onCreate: (LocalDate, LocalTime?) -> Unit,
    modifier: Modifier,
) {
    val lineColor = MaterialTheme.colorScheme.outlineVariant
    val placed = remember(events, day) { placeDay(day, events) }
    val create by rememberUpdatedState(onCreate)
    Box(
        modifier
            .fillMaxHeight()
            .drawBehind {
                val hourPx = hourHeight().dp.toPx()
                drawLine(lineColor, Offset(0f, 0f), Offset(0f, hourPx * 24), strokeWidth = 1f)
                for (h in 1 until 24) {
                    drawLine(lineColor, Offset(0f, h * hourPx), Offset(size.width, h * hourPx), strokeWidth = 1f)
                }
            }
            .pointerInput(day) {
                // Tocco su uno spazio vuoto: nuovo evento a quell'ora
                detectTapGestures { offset ->
                    val hour = (offset.y / hourHeight().dp.toPx()).toInt()
                    if (hour in 0..23) create(day, LocalTime.of(hour, 0))
                }
            },
    ) {
        Layout(content = { placed.forEach { p -> TimedEvent(p.event, day, onClick = { onOpenEvent(p.event) }) } }) { measurables, constraints ->
            val hour = hourHeight().dp
            val minMinutes = minEventMinutes(hour.value)
            arrange(placed, minMinutes)
            val blocks = measurables.mapIndexed { i, m ->
                val p = placed[i]
                val width = constraints.maxWidth.toDp() / p.columns
                val height = hour * ((p.visualEnd(minMinutes) - p.startMin) / 60f)
                m.measure(Constraints.fixed(width.roundToPx(), height.roundToPx())) to
                    IntOffset((width * p.column).roundToPx(), (hour * (p.startMin / 60f)).roundToPx())
            }
            layout(constraints.maxWidth, constraints.maxHeight) { blocks.forEach { (block, at) -> block.place(at) } }
        }
        if (isToday) NowLine(hourHeight)
    }
}

@Composable
private fun TimedEvent(event: EventInstance, day: LocalDate, onClick: () -> Unit) {
    val spoken = event.spoken(LocalResources.current, day, withDay = true)
    val color = Color(event.color)
    val density = LocalDensity.current
    Box(
        Modifier
            .padding(Spacing.Hairline)
            .clip(RoundedCornerShape(Radius.S))
            .background(color.copy(alpha = Alpha.EventFill))
            .clickable(onClick = onClick)
            .semantics { contentDescription = spoken },
    ) {
        Box(Modifier.width(Sizes.EventBarMedium).fillMaxHeight().background(color))
        WholeLinesColumn(Modifier.padding(start = Sizes.EventBarMedium + Spacing.XXS, end = Spacing.XXS, top = Spacing.XXS)) {
            // Il titolo si accorcia da solo con "…" in base all'altezza disponibile
            Text(
                event.title,
                style = CalendarType.BlockTitle,
                autoSize = remember(event.title, density) { WholeWords(CalendarType.BlockTitle.fontSize, CalendarType.BlockTitleMin) },
                maxLines = 3,
                overflow = TextOverflow.Ellipsis,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Text(
                TimeFormat.format(event.startLocal()),
                style = CalendarType.BlockTime,
                maxLines = 1,
                color = LocalExtraColors.current.textOnFill,
            )
            // Con le ore alte c'è posto anche per il luogo (piano 3.6): tante righe quante ci stanno intere
            event.location?.let {
                Text(it, style = CalendarType.BlockTime, maxLines = 3, overflow = TextOverflow.Ellipsis, color = LocalExtraColors.current.textOnFill)
            }
        }
    }
}

/**
 * Colonna per i riquadri degli eventi: il primo elemento (il titolo) c'è sempre, i successivi
 * (orario, luogo) compaiono solo se almeno una loro riga ci sta INTERA. Prima, negli eventi da 30 minuti, l'orario
 * restava tagliato a metà in fondo al riquadro; e nei riquadri stretti si leggeva "09:0": se l'orario non ci sta
 * tutto in larghezza ci si ferma al titolo (piano 3.6).
 */
@Composable
private fun WholeLinesColumn(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    Layout(content, modifier) { measurables, constraints ->
        val maxHeight = constraints.maxHeight
        val placed = mutableListOf<Pair<Placeable, Int>>()
        var y = 0
        for ((index, measurable) in measurables.withIndex()) {
            // Ognuno riceve lo spazio rimasto e si accorcia da solo; dopo il titolo, solo se ci sta almeno una riga
            val left = (maxHeight - y).coerceAtLeast(0)
            if (index == TIME_LINE && measurable.maxIntrinsicWidth(Constraints.Infinity) > constraints.maxWidth) break
            if (index > 0 && measurable.minIntrinsicHeight(Constraints.Infinity) > left) break
            val placeable = measurable.measure(constraints.copy(minHeight = 0, maxHeight = left))
            placed += placeable to y
            y += placeable.height
        }
        layout(constraints.maxWidth, y.coerceAtMost(maxHeight)) {
            placed.forEach { (placeable, top) -> placeable.placeRelative(0, top) }
        }
    }
}

/** Posto dell'orario tra le righe di un riquadro, dopo il titolo. */
private const val TIME_LINE = 1

/** Linea rossa dell'ora attuale, aggiornata ogni minuto. */
@Composable
private fun NowLine(hourHeight: () -> Float) {
    val now by produceState(LocalTime.now()) {
        while (true) {
            delay(60_000L - (System.currentTimeMillis() % 60_000L))
            value = LocalTime.now()
        }
    }
    val hours = (now.hour * 60 + now.minute) / 60f
    Box(
        Modifier
            .offset { IntOffset(0, (hourHeight().dp * hours - TimeGridSizes.NowLine / 2).roundToPx()) }
            .fillMaxWidth()
            .height(TimeGridSizes.NowLine)
            .background(Palette.Red),
    )
    Box(
        Modifier
            .offset { IntOffset((-TimeGridSizes.NowDot / 2).roundToPx(), (hourHeight().dp * hours - TimeGridSizes.NowDot / 2).roundToPx()) }
            .size(TimeGridSizes.NowDot)
            .background(Palette.Red, CircleShape),
    )
}
