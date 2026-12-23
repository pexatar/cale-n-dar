package it.progetti.calendario.ui.month

import it.progetti.calendario.ui.theme.TextGrowth
import it.progetti.calendario.ui.theme.LimitedText
import it.progetti.calendario.ui.spokenDay
import it.progetti.calendario.ui.silent
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.lerp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.progetti.calendario.ui.theme.SundayRule
import it.progetti.calendario.ui.theme.MonthSizes
import it.progetti.calendario.R
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.ui.AppWeekFields
import it.progetti.calendario.ui.CalendarViewModel
import it.progetti.calendario.ui.Screen
import it.progetti.calendario.ui.gridRange
import it.progetti.calendario.ui.shortName
import it.progetti.calendario.ui.theme.Alpha
import it.progetti.calendario.ui.theme.CalendarType
import it.progetti.calendario.ui.theme.Palette
import it.progetti.calendario.ui.theme.LocalExtraColors
import it.progetti.calendario.ui.theme.Radius
import it.progetti.calendario.ui.theme.Sizes
import it.progetti.calendario.ui.theme.Spacing
import it.progetti.calendario.ui.theme.readableTextColor
import it.progetti.calendario.ui.weekNumber
import it.progetti.calendario.ui.weeksInGrid
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import kotlin.math.abs

private const val PAGE_COUNT = 2401
private const val CENTER_PAGE = 1200
/** Velocità (pixel al secondo) oltre la quale un colpo di dito compatta o espande la griglia. */
private const val FLING_THRESHOLD = 800f

/**
 * Vista mensile.
 * - progress = 0: griglia "espansa" a tutto schermo con i titoli degli eventi;
 * - progress = 1: griglia compatta (solo barrette) e, sotto, il riepilogo del giorno scelto.
 * Si passa da una all'altra trascinando in verticale: la griglia segue il dito.
 */
@Composable
fun MonthView(
    viewModel: CalendarViewModel,
    bottomSpace: Dp,
    onOpenEvent: (EventInstance) -> Unit,
    onCreate: (LocalDate) -> Unit,
) {
    val today = viewModel.today
    val selected = viewModel.selectedDate
    val baseMonth = remember { YearMonth.now() }
    fun monthOf(page: Int): YearMonth = baseMonth.plusMonths((page - CENTER_PAGE).toLong())
    fun pageOf(month: YearMonth): Int =
        (CENTER_PAGE + ChronoUnit.MONTHS.between(baseMonth, month)).toInt().coerceIn(0, PAGE_COUNT - 1)

    val pagerState = rememberPagerState(initialPage = pageOf(YearMonth.from(selected))) { PAGE_COUNT }

    // Scorrendo a un altro mese, il giorno selezionato diventa "oggi" (se c'è) o il primo del mese
    LaunchedEffect(pagerState) {
        snapshotFlow { pagerState.settledPage }.collect { page ->
            val month = monthOf(page)
            if (YearMonth.from(viewModel.selectedDate) != month) {
                viewModel.selectedDate = if (YearMonth.from(viewModel.today) == month) viewModel.today else month.atDay(1)
            }
        }
    }
    // Se il giorno selezionato cambia da fuori (es. pulsante "oggi"), la griglia lo raggiunge
    LaunchedEffect(selected) {
        val target = pageOf(YearMonth.from(selected))
        if (pagerState.currentPage != target) {
            if (abs(pagerState.currentPage - target) > 2) pagerState.scrollToPage(target)
            else pagerState.animateScrollToPage(target)
        }
    }

    // Lo stato "espanso/compatto" vive nel ViewModel: tornando da un evento resta com'era
    var progress by viewModel::monthCollapse
    val scope = rememberCoroutineScope()
    val haptics = LocalHapticFeedback.current
    var settleJob by remember { mutableStateOf<Job?>(null) }

    val currentMonth = monthOf(pagerState.currentPage)
    val rows by animateFloatAsState(currentMonth.weeksInGrid().toFloat(), label = "rows")

    BoxWithConstraints(Modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val expandedGridHeight = (maxHeight - MonthSizes.WeekdayHeader - bottomSpace).coerceAtLeast(MonthSizes.MinExpandedGrid)
        val collapsedGridHeight = MonthSizes.CollapsedRow * rows
        val gridHeight = lerp(expandedGridHeight, collapsedGridHeight, progress)
        val rangePx = with(density) { (expandedGridHeight - collapsedGridHeight).toPx() }.coerceAtLeast(1f)

        /** Sposta la griglia del trascinamento [dy] (pixel) e restituisce quanto è stato usato. */
        fun dragBy(dy: Float): Float {
            settleJob?.cancel()
            val old = progress
            progress = (progress - dy / rangePx).coerceIn(0f, 1f)
            return -(progress - old) * rangePx
        }

        fun settle(velocity: Float, forceTarget: Float? = null) {
            val target = forceTarget ?: when {
                velocity < -FLING_THRESHOLD -> 1f
                velocity > FLING_THRESHOLD -> 0f
                else -> if (progress > 0.5f) 1f else 0f
            }
            settleJob?.cancel()
            settleJob = scope.launch {
                animate(progress, target, initialVelocity = -velocity / rangePx, animationSpec = spring(stiffness = 400f)) { v, _ ->
                    progress = v.coerceIn(0f, 1f)
                }
            }
        }

        val nestedScroll = remember(rangePx) {
            object : NestedScrollConnection {
                override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset =
                    // Trascinando verso l'alto, prima si compatta la griglia, poi scorre la lista
                    if (available.y < 0 && progress < 1f) Offset(0f, -dragBy(available.y)) else Offset.Zero

                override fun onPostScroll(consumed: Offset, available: Offset, source: NestedScrollSource): Offset =
                    // Lista già in cima e trascino verso il basso: la griglia si riespande
                    if (available.y > 0 && source == NestedScrollSource.UserInput) Offset(0f, -dragBy(available.y))
                    else Offset.Zero

                override suspend fun onPreFling(available: Velocity): Velocity {
                    if (progress > 0f && progress < 1f) {
                        settle(available.y)
                        return available
                    }
                    return Velocity.Zero
                }
            }
        }

        val compact = progress > 0.5f
        val resizeLabel = stringResource(if (compact) R.string.voice_month_expand else R.string.voice_month_collapse)
        val voiceActions = remember(compact, resizeLabel, rangePx) {
            listOf(CustomAccessibilityAction(resizeLabel) { settle(0f, forceTarget = if (compact) 0f else 1f); true })
        }

        Column(Modifier.fillMaxSize().nestedScroll(nestedScroll)) {
            WeekdayHeader()
            HorizontalPager(
                state = pagerState,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(gridHeight)
                    .draggable(
                        state = rememberDraggableState { dragBy(it) },
                        orientation = Orientation.Vertical,
                        onDragStopped = { velocity -> settle(velocity) },
                    ),
                beyondViewportPageCount = 1,
            ) { page ->
                val month = monthOf(page)
                val range = month.gridRange()
                val flow = remember(month) { viewModel.instances(range.start, range.endInclusive) }
                val events by flow.collectAsStateWithLifecycle(emptyList())
                MonthGrid(
                    month = month,
                    events = events,
                    today = today,
                    selected = selected,
                    progress = progress,
                    onDayClick = { date ->
                        viewModel.selectedDate = date
                        if (progress < 0.5f) settle(0f, forceTarget = 1f)
                    },
                    onDayLongClick = { date ->
                        // Easter egg: pressione lunga sul giorno di OGGI (data reale al momento del tocco)
                        if (date == LocalDate.now()) {
                            haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                            viewModel.navigate(Screen.Game)
                        } else onCreate(date)
                    },
                    voiceActions = voiceActions,
                )
            }
            if (progress > 0.01f) {
                val dayFlow = remember(selected) { viewModel.instances(selected, selected) }
                val dayEvents by dayFlow.collectAsStateWithLifecycle(emptyList())
                DaySummary(
                    date = selected,
                    events = dayEvents,
                    bottomSpace = bottomSpace,
                    onOpenEvent = onOpenEvent,
                    onCreate = { onCreate(selected) },
                    modifier = Modifier.weight(1f).alpha(progress),
                )
            }
        }
    }
}

/** Iniziali dei giorni sopra la griglia del mese. */
@Composable
internal fun WeekdayHeader() = LimitedText(TextGrowth.Grid) {
    val extra = LocalExtraColors.current
    Row(Modifier.fillMaxWidth().height(MonthSizes.WeekdayHeader), verticalAlignment = Alignment.CenterVertically) {
        Spacer(Modifier.width(MonthSizes.WeekNumberWidth))
        val firstDay = AppWeekFields.firstDayOfWeek
        repeat(7) { i ->
            val dow = firstDay.plus(i.toLong())
            Text(
                text = dow.shortName().uppercase(),
                modifier = Modifier.weight(1f).silent(), // ogni giorno dice già il suo nome
                textAlign = TextAlign.Center,
                style = MaterialTheme.typography.labelSmall,
                color = if (SundayRule.redHeader(dow)) Palette.Red else extra.secondaryText,
            )
        }
    }
}

@Composable
internal fun MonthGrid(
    month: YearMonth,
    events: List<EventInstance>,
    today: LocalDate,
    selected: LocalDate,
    progress: Float,
    onDayClick: (LocalDate) -> Unit,
    onDayLongClick: (LocalDate) -> Unit,
    /** Azioni nel menu di TalkBack su ogni giorno, per ciò che si fa con un gesto. */
    voiceActions: List<CustomAccessibilityAction> = emptyList(),
) = LimitedText(TextGrowth.Grid) {
    val res = LocalResources.current
    val range = month.gridRange()
    val weeks = month.weeksInGrid()
    // Raggruppo gli eventi per giorno una volta sola, non per ogni cella
    val byDay = remember(events, range) {
        val map = HashMap<LocalDate, MutableList<EventInstance>>()
        for (e in events) {
            var d = maxOf(e.firstDay(), range.start)
            val last = minOf(e.lastDay(), range.endInclusive)
            while (!d.isAfter(last)) {
                map.getOrPut(d) { mutableListOf() } += e
                d = d.plusDays(1)
            }
        }
        map
    }
    val extra = LocalExtraColors.current
    Column(Modifier.fillMaxSize()) {
        repeat(weeks) { w ->
            val weekStart = range.start.plusWeeks(w.toLong())
            Row(Modifier.fillMaxWidth().weight(1f)) {
                Text(
                    text = weekStart.weekNumber().toString(),
                    modifier = Modifier.silent().width(MonthSizes.WeekNumberWidth).padding(top = Spacing.S),
                    textAlign = TextAlign.Center,
                    style = CalendarType.WeekNumber,
                    color = extra.secondaryText,
                )
                repeat(7) { d ->
                    val date = weekStart.plusDays(d.toLong())
                    DayCell(
                        date = date,
                        inMonth = YearMonth.from(date) == month,
                        isToday = date == today,
                        isSelected = date == selected,
                        events = byDay[date].orEmpty(),
                        progress = progress,
                        spoken = spokenDay(res, date, today, byDay[date].orEmpty()),
                        voiceActions = voiceActions,
                        onClick = { onDayClick(date) },
                        onLongClick = { onDayLongClick(date) },
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun DayCell(
    date: LocalDate,
    inMonth: Boolean,
    isToday: Boolean,
    isSelected: Boolean,
    events: List<EventInstance>,
    progress: Float,
    spoken: String,
    voiceActions: List<CustomAccessibilityAction>,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val extra = LocalExtraColors.current
    val shape = RoundedCornerShape(Radius.M)
    Box(
        modifier
            .padding(MonthSizes.CellInset)
            .clip(shape)
            .background(if (inMonth) extra.cell else extra.cellOutside)
            .then(
                // Oggi è già evidenziato dal quadratino sul numero: il bordo serve solo per gli altri giorni,
                // ed è grigio e sottile per restare discreto
                if (isSelected && !isToday) Modifier.border(Spacing.Hairline, extra.secondaryText, shape)
                else Modifier,
            )
            // La pressione lunga su oggi è una sorpresa: la voce non dice a cosa serve
            .combinedClickable(onLongClickLabel = if (isToday) null else stringResource(R.string.main_new_event), onClick = onClick, onLongClick = onLongClick)
            .semantics {
                contentDescription = spoken
                selected = isSelected
                customActions = voiceActions
            }
            .alpha(if (inMonth) 1f else Alpha.Disabled),
    ) {
        // Sotto basta un margine stretto (XXS): lo spazio serve alle barrette della vista compatta
        Column(Modifier.fillMaxSize().padding(start = Spacing.XXS, end = Spacing.XXS, top = Spacing.XS, bottom = Spacing.XXS)) {
            DayNumber(date, isToday)
            Spacer(Modifier.height(Spacing.XXS))
            Box(Modifier.fillMaxWidth().weight(1f)) {
                val chipsAlpha = (1f - progress * 2f).coerceIn(0f, 1f)
                val barsAlpha = (progress * 2f - 1f).coerceIn(0f, 1f)
                if (chipsAlpha > 0f) EventChips(events, Modifier.alpha(chipsAlpha))
                if (barsAlpha > 0f) EventBars(events, Modifier.alpha(barsAlpha))
            }
        }
    }
}

@Composable
private fun DayNumber(date: LocalDate, isToday: Boolean) {
    val extra = LocalExtraColors.current
    Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.TopCenter) {
        Box(
            modifier = Modifier
                .size(Sizes.TodayCell)
                .clip(Radius.Today)
                .background(if (isToday) extra.todayBackground else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = date.dayOfMonth.toString(),
                style = if (isToday) CalendarType.CellNumberToday else CalendarType.CellNumber,
                color = when {
                    isToday -> extra.todayText
                    else -> MaterialTheme.colorScheme.onBackground
                },
            )
        }
    }
}

private val CHIP_GAP = Spacing.XXS

/** Altezza di un chip: cresce con il testo, altrimenti con i caratteri grandi i titoli erano tagliati (piano 4.3). */
@Composable
private fun chipHeight(): Dp = with(LocalDensity.current) { MonthSizes.Chip.value.sp.toDp() }

/** Vista espansa: titoli degli eventi; se non ci stanno tutti, "+N". */
@Composable
private fun EventChips(events: List<EventInstance>, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val fit = ((maxHeight + CHIP_GAP) / (chipHeight() + CHIP_GAP)).toInt().coerceAtLeast(0)
        val shown = if (events.size > fit) (fit - 1).coerceAtLeast(0) else events.size
        Column(verticalArrangement = Arrangement.spacedBy(CHIP_GAP)) {
            events.take(shown).forEach { EventChip(it) }
            if (events.size > shown && fit > 0) {
                Text(
                    text = stringResource(R.string.common_more, events.size - shown),
                    modifier = Modifier.fillMaxWidth().height(chipHeight()),
                    style = CalendarType.Chip,
                    textAlign = TextAlign.Center,
                    color = LocalExtraColors.current.secondaryText,
                )
            }
        }
    }
}

@Composable
private fun EventChip(event: EventInstance) {
    val color = Color(event.color)
    val shape = RoundedCornerShape(Radius.S)
    if (event.isAllDayLike()) {
        // Eventi di giornata intera: rettangolo pieno del colore dell'evento
        Text(
            text = event.title,
            modifier = Modifier
                .fillMaxWidth()
                .height(chipHeight())
                .clip(shape)
                .background(color)
                .padding(horizontal = Spacing.XXS),
            style = CalendarType.Chip,
            lineHeight = MonthSizes.Chip.value.sp,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Clip,
            color = color.readableTextColor(),
        )
    } else {
        Row(Modifier.fillMaxWidth().height(chipHeight()), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.width(Sizes.EventBarThin).fillMaxHeight().background(color, shape))
            Text(
                text = event.title,
                modifier = Modifier.padding(start = Spacing.XXS),
                style = CalendarType.Chip,
                lineHeight = MonthSizes.Chip.value.sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip,
                color = MaterialTheme.colorScheme.onBackground,
            )
        }
    }
}

/** Barrette al massimo per giorno nella vista compatta. */
private const val MAX_BARS = 3

/**
 * Vista compatta: una barretta colorata per evento, al massimo [MAX_BARS], e solo quelle che ci stanno
 * INTERE (contate in pixel, come le disegna Android): mai una barretta schiacciata.
 */
@Composable
private fun EventBars(events: List<EventInstance>, modifier: Modifier = Modifier) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val density = LocalDensity.current
        val fit = if (!constraints.hasBoundedHeight) MAX_BARS else with(density) {
            val gap = Spacing.XXS.roundToPx()
            (constraints.maxHeight + gap) / (Sizes.EventBarMedium.roundToPx() + gap)
        }
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(Spacing.XXS)) {
            events.take(minOf(MAX_BARS, fit)).forEach {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(Sizes.EventBarMedium)
                        .clip(RoundedCornerShape(Radius.XS))
                        .background(Color(it.color)),
                )
            }
        }
    }
}
