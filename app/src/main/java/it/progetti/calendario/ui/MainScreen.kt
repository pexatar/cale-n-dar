package it.progetti.calendario.ui

import androidx.activity.compose.BackHandler
import it.progetti.calendario.ui.theme.TextGrowth
import it.progetti.calendario.ui.theme.LimitedText
import androidx.compose.ui.semantics.selected
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.TextAutoSize
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import kotlin.math.abs
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.launch
import kotlin.math.roundToInt
import androidx.compose.ui.draw.clip
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onPlaced
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import it.progetti.calendario.R
import it.progetti.calendario.ui.components.TopBarIcon
import it.progetti.calendario.ui.components.AppTopBar
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.data.ViewMode
import it.progetti.calendario.ui.agenda.AgendaView
import it.progetti.calendario.ui.month.MonthView
import it.progetti.calendario.ui.theme.Palette
import it.progetti.calendario.ui.theme.CalendarType
import it.progetti.calendario.ui.theme.Radius
import it.progetti.calendario.ui.theme.Sizes
import it.progetti.calendario.ui.theme.Spacing
import it.progetti.calendario.ui.theme.LocalExtraColors
import it.progetti.calendario.ui.timegrid.TimeGridView
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth



/** Schermata principale: intestazione, vista scelta e barra flottante in basso. */
@Composable
fun MainScreen(
    viewModel: CalendarViewModel,
    onOpenEvent: (EventInstance) -> Unit,
    onCreate: (LocalDate, LocalTime?) -> Unit,
) {
    var showCalendars by remember { mutableStateOf(false) }
    // Aperto il Giorno dalla Settimana, "indietro" torna alla Settimana invece di uscire dall'app
    BackHandler(enabled = viewModel.dayFromWeek && viewModel.currentScreen == Screen.Calendar) { viewModel.changeViewMode(ViewMode.WEEK) }
    // Larghezza della barra in basso: la barra ANNULLA la copia, così i lati combaciano
    var dockWidth by remember { mutableIntStateOf(0) }
    val navBottom = WindowInsets.navigationBars.asPaddingValues().calculateBottomPadding()
    // Spazio da lasciare libero in fondo alle liste, per non finire sotto la barra flottante
    val bottomSpace = Sizes.Dock + Spacing.XXL + navBottom

    // Le quattro viste sono schermate affiancate (come le pagine della Home): le sposta solo la barra in basso,
    // perché il trascinamento sul calendario serve già a cambiare mese, settimana o giorno.
    val views = ViewMode.entries
    val viewsPager = rememberPagerState(initialPage = viewModel.viewMode.ordinal) { views.size }
    // Posizione sotto il dito mentre trascina sulla barra (null = dito alzato)
    var scrub by remember { mutableStateOf<Float?>(null) }
    val scope = rememberCoroutineScope()
    LaunchedEffect(viewsPager) {
        // Le schermate seguono il dito in continuo: a metà strada se ne vedono due, a metà
        snapshotFlow { scrub }.filterNotNull().collectLatest { position ->
            val page = position.roundToInt()
            viewsPager.scrollToPage(page, position - page)
        }
    }
    LaunchedEffect(viewModel.viewMode) {
        // Vista cambiata con un tocco (o da un'altra schermata): le viste scorrono fino a lei
        val target = viewModel.viewMode.ordinal
        if (scrub == null && viewsPager.targetPage != target) viewsPager.animateScrollToPage(target)
    }

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().statusBarsPadding()) {
            TopBar(
                month = YearMonth.from(viewModel.selectedDate),
                today = viewModel.today,
                onMenu = { showCalendars = true },
                onYear = { viewModel.navigate(Screen.Year) },
                onToday = viewModel::goToToday,
                onRefresh = viewModel::refresh,
            )
            HorizontalPager(
                state = viewsPager,
                modifier = Modifier.fillMaxWidth().weight(1f),
                userScrollEnabled = false,
                key = { views[it] },
            ) { page ->
                when (views[page]) {
                    ViewMode.MONTH -> MonthView(
                        viewModel = viewModel,
                        bottomSpace = bottomSpace,
                        onOpenEvent = onOpenEvent,
                        onCreate = { onCreate(it, null) },
                    )
                    ViewMode.WEEK -> TimeGridView(viewModel, 7, bottomSpace, onOpenEvent, onCreate, onOpenDay = viewModel::openDay)
                    ViewMode.DAY -> TimeGridView(viewModel, 1, bottomSpace, onOpenEvent, onCreate)
                    ViewMode.AGENDA -> AgendaView(
                        viewModel, bottomSpace, onOpenEvent, onCreate = { onCreate(it, null) },
                        // Mentre scorre di passaggio, l'Agenda non deve cambiare il giorno scelto
                        isCurrent = scrub == null && viewsPager.settledPage == page,
                    )
                }
            }
        }
        Dock(
            position = { viewsPager.currentPage + viewsPager.currentPageOffsetFraction },
            onScrub = { scrub = it },
            onScrubEnd = {
                // Dito alzato: ci si assesta sulla vista più vicina
                val target = (scrub ?: viewsPager.currentPage.toFloat()).roundToInt().coerceIn(views.indices)
                scrub = null
                viewModel.changeViewMode(views[target])
                scope.launch { viewsPager.animateScrollToPage(target) }
            },
            onMode = viewModel::changeViewMode,
            onAdd = { onCreate(viewModel.selectedDate, null) },
            onSearch = {
                viewModel.searchQuery = "" // ogni ricerca dalla barra parte da zero
                viewModel.navigate(Screen.Search)
            },
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = Spacing.L)
                .onSizeChanged { dockWidth = it.width },
        )
        // Piano 2.4: "Evento eliminato · ANNULLA" sopra la barra in basso, con gli stessi lati
        UndoDeletionBar(
            viewModel,
            Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(bottom = Spacing.L + Sizes.Dock + Spacing.S)
                .then(if (dockWidth > 0) Modifier.width(with(LocalDensity.current) { dockWidth.toDp() }) else Modifier),
        )
    }
    if (showCalendars) {
        CalendarsSheet(viewModel, onDismiss = { showCalendars = false })
    }
}

@Composable
internal fun TopBar(
    month: YearMonth,
    today: LocalDate,
    onMenu: () -> Unit,
    onYear: () -> Unit,
    onToday: () -> Unit,
    onRefresh: () -> Unit,
) = LimitedText(TextGrowth.Bars) {
    val extra = LocalExtraColors.current
    val goToToday = stringResource(R.string.main_go_today)
    AppTopBar(navigation = { TopBarIcon(Icons.Filled.Menu, stringResource(R.string.main_calendars), onMenu) }) {
        // Nome del mese: toccandolo si "allontana lo zoom" sulla vista Anno. Prende lo spazio che resta: se è poco (schermo stretto,
        // caratteri grandi, mese lungo con l'anno) si rimpicciolisce lui, non i pulsanti (piano 4.3)
        Box(Modifier.weight(1f)) { Row(
            Modifier
                .clip(RoundedCornerShape(Radius.L))
                .clickable(onClickLabel = stringResource(R.string.year_view), role = Role.Button, onClick = onYear)
                .padding(horizontal = Spacing.XS),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                month.monthName().uppercase(),
                style = MaterialTheme.typography.headlineMedium,
                maxLines = 1,
                autoSize = TextAutoSize.StepBased(minFontSize = CalendarType.MonthTitleMin, maxFontSize = MaterialTheme.typography.headlineMedium.fontSize),
                modifier = Modifier.weight(1f, fill = false),
            )
            if (month.year != today.year) {
                Spacer(Modifier.width(Spacing.S))
                Text(month.year.toString(), style = MaterialTheme.typography.titleMedium, color = extra.secondaryText, maxLines = 1)
            }
        } }
        RefreshButton(onRefresh)
        Spacer(Modifier.width(Spacing.XS))
        // Pulsante "oggi": riquadro con il numero del giorno
        Box(
            Modifier
                .size(Sizes.TodayButton)
                .clip(Radius.Today)
                .border(Sizes.TodayButtonBorder, MaterialTheme.colorScheme.onBackground, Radius.Today)
                .clickable(role = Role.Button, onClick = onToday)
                .semantics { contentDescription = goToToday },
            contentAlignment = Alignment.Center,
        ) {
            Text(today.dayOfMonth.toString(), style = CalendarType.TodayButtonNumber)
        }
    }
}

/** Durata del giro dell'icona "Aggiorna": conferma che la richiesta è partita. */
private const val REFRESH_SPIN_MS = 600

/**
 * Tasto "Aggiorna" (piano 2.8, posizione A scelta dall'utente il 21/12/2026: nella barra in alto, accanto a "oggi").
 * L'icona fa un giro a ogni tocco; gli eventi cambiano da soli quando Android ha sincronizzato.
 */
@Composable
private fun RefreshButton(onRefresh: () -> Unit) {
    val spin = remember { Animatable(0f) }
    val scope = rememberCoroutineScope()
    IconButton(onClick = {
        onRefresh()
        scope.launch {
            spin.snapTo(0f)
            spin.animateTo(360f, tween(REFRESH_SPIN_MS))
        }
    }) {
        Icon(
            Icons.Filled.Refresh,
            contentDescription = stringResource(R.string.refresh),
            modifier = Modifier.graphicsLayer { rotationZ = spin.value },
        )
    }
}

/**
 * Barra in basso: lente · pillola delle viste · "+".
 * [position] = dove stanno le viste (0 = Mese … 3 = Agenda; frazionaria mentre scorrono): la pillola bianca la
 * segue in continuo. Trascinando sulla pillola, [onScrub] riceve la posizione sotto il dito e [onScrubEnd]
 * arriva quando il dito si alza; un tocco su una voce chiama [onMode].
 */
@Composable
internal fun Dock(
    position: () -> Float,
    onScrub: (Float) -> Unit,
    onScrubEnd: () -> Unit,
    onMode: (ViewMode) -> Unit,
    onAdd: () -> Unit,
    onSearch: () -> Unit,
    modifier: Modifier = Modifier,
) = LimitedText(TextGrowth.Bars) {
    val newEvent = stringResource(R.string.main_new_event)
    val search = stringResource(R.string.search_open)
    val week = stringResource(R.string.voice_week)
    val views = listOf(
        ViewMode.MONTH to R.string.main_view_month,
        ViewMode.WEEK to R.string.main_view_week,
        ViewMode.DAY to R.string.main_view_day,
        ViewMode.AGENDA to R.string.main_view_agenda,
    ).map { (m, id) -> m to stringResource(id).uppercase() }
    // La barra non deve mai uscire dallo schermo: misuro le scritte vere (nella lingua attiva) e scelgo
    // il margine interno più comodo che ci sta; solo se non basta neanche il minimo, testo più piccolo.
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelLarge
    val screenWidth = with(density) { LocalWindowInfo.current.containerSize.width.toDp() }
    val (itemPadding, itemStyle) = remember(views, screenWidth, labelStyle) {
        fun textWidth(style: TextStyle) = with(density) { views.sumOf { measurer.measure(it.second, style).size.width }.toDp() }
        val available = screenWidth - Spacing.L * 2 - Sizes.DockSecondary - Sizes.Dock - Spacing.S * 2 - Sizes.DockInset * 2
        val padding = listOf(Spacing.M, Spacing.S, Spacing.XS).firstOrNull { textWidth(labelStyle) + it * 2 * views.size <= available }
        if (padding != null) padding to labelStyle else Spacing.XS to labelStyle.copy(fontSize = CalendarType.DockSmall)
    }
    // Trascinando il dito sulla pillola delle viste (scelta A dell'utente, 18/12/2026) pillola bianca e schermate
    // scivolano insieme al dito, con una piccola vibrazione a ogni voce; alzandolo ci si assesta sulla vista più
    // vicina. Il calendario sopra continua a cambiare mese, settimana o giorno con il suo trascinamento.
    val starts = remember(views.size) { FloatArray(views.size) } // inizio di ogni voce, in pixel
    val widths = remember(views.size) { FloatArray(views.size) } // larghezza di ogni voce, in pixel
    var measured by remember { mutableStateOf(false) }
    // Voce con la scritta in negativo: la più vicina alla pillola bianca (cambia quando la pillola passa a metà)
    val nearest by remember { derivedStateOf { position().roundToInt().coerceIn(views.indices) } }
    val currentOnScrub by rememberUpdatedState(onScrub)
    val currentOnScrubEnd by rememberUpdatedState(onScrubEnd)
    val haptics = LocalHapticFeedback.current
    val fg = MaterialTheme.colorScheme.onBackground
    val bg = MaterialTheme.colorScheme.background
    // Lente · pillola delle viste · "+": la ricerca sta in basso, a portata di pollice (variante B scelta dall'utente)
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(Spacing.S)) {
        Box(
            Modifier
                .size(Sizes.DockSecondary)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .border(Spacing.Hairline, LocalExtraColors.current.outline, CircleShape)
                .clickable(role = Role.Button, onClick = onSearch)
                .semantics { contentDescription = search },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Search, contentDescription = null, tint = MaterialTheme.colorScheme.onBackground)
        }
        // Niente ombre (regola Nothing): la barra si stacca dal contenuto con un bordo sottile
        Box(
            Modifier
                .height(Sizes.Dock)
                .clip(CircleShape)
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
                .border(Spacing.Hairline, LocalExtraColors.current.outline, CircleShape)
                .padding(Sizes.DockInset)
                .pointerInput(Unit) {
                    // Posizione sotto il dito, in continuo tra i centri delle voci (vedi DockMath.kt)
                    fun at(x: Float) = fingerToPosition(x, FloatArray(views.size) { starts[it] + widths[it] / 2 })
                    // AGGANCIO (piano 1.8, variante C scelta dall'utente il 18/12/2026): la barra si aggancia in due modi,
                    // segnalati dalla stessa vibrazione, una volta sola:
                    // - il dito resta fermo per il tempo di una pressione lunga del telefono → vibra, poi si scorre;
                    // - il dito si muove subito oltre la soglia minima di Android → vibra e scorre (come dalla 1.0.33).
                    // Un tocco breve resta un tocco sulla voce (lo gestisce la voce stessa).
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val slop = viewConfiguration.touchSlop
                        var lifted = false
                        withTimeoutOrNull(viewConfiguration.longPressTimeoutMillis) {
                            while (true) {
                                val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id }
                                if (change == null || !change.pressed) { lifted = true; break }
                                if (abs(change.position.x - down.position.x) > slop) break // trascinamento: aggancio subito
                            }
                        }
                        if (lifted) return@awaitEachGesture // tocco breve: niente aggancio
                        // Agganciata (per pressione lunga o per movimento): vibrazione d'aggancio e posizione sotto il dito
                        haptics.performHapticFeedback(HapticFeedbackType.GestureThresholdActivate)
                        var lastVoice = at(down.position.x).roundToInt()
                        currentOnScrub(at(down.position.x))
                        while (true) {
                            val change = awaitPointerEvent().changes.firstOrNull { it.id == down.id } ?: break
                            if (!change.pressed) break
                            val p = at(change.position.x)
                            // Una piccola vibrazione ogni volta che la pillola arriva su un'altra voce
                            if (p.roundToInt() != lastVoice) {
                                lastVoice = p.roundToInt()
                                haptics.performHapticFeedback(HapticFeedbackType.SegmentTick)
                            }
                            currentOnScrub(p)
                            // Consumato: la voce sotto il dito non riceve un "tocco" quando lo si alza
                            change.consume()
                        }
                        currentOnScrubEnd()
                    }
                },
            contentAlignment = Alignment.CenterStart,
        ) {
            // Pillola bianca: scivola sotto le scritte. La posizione si legge solo mentre la si dispone,
            // così durante lo scorrimento non si ridisegna tutta la barra a ogni fotogramma.
            if (measured) {
                Box(
                    Modifier
                        .layout { measurable, constraints ->
                            val (start, width) = indicatorAt(position(), starts, widths)
                            val w = width.roundToInt()
                            val placeable = measurable.measure(Constraints.fixedWidth(w).copy(maxHeight = constraints.maxHeight))
                            layout(w, placeable.height) { placeable.place(start.roundToInt(), 0) }
                        }
                        .fillMaxHeightDock()
                        .clip(CircleShape)
                        .background(fg),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                views.forEachIndexed { i, (m, label) ->
                    Box(
                        Modifier
                            .fillMaxHeightDock()
                            .onPlaced {
                                starts[i] = it.positionInParent().x
                                widths[i] = it.size.width.toFloat()
                                if (i == views.lastIndex) measured = true
                            }
                            .clip(CircleShape)
                            .clickable(role = Role.Tab) { onMode(m) }
                            .semantics {
                                selected = i == nearest
                                if (m == ViewMode.WEEK) contentDescription = week // non "SETT."
                            }
                            .padding(horizontal = itemPadding),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(label, style = itemStyle, maxLines = 1, color = if (i == nearest) bg else fg)
                    }
                }
            }
        }
        Box(
            Modifier
                .size(Sizes.Dock)
                .clip(CircleShape)
                .background(Palette.Red)
                .clickable(role = Role.Button, onClick = onAdd)
                .semantics { contentDescription = newEvent },
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Filled.Add, contentDescription = null, tint = Palette.OnRed)
        }
    }
}

private fun Modifier.fillMaxHeightDock() = this.height(Sizes.Dock - Sizes.DockInset * 2)
