package it.progetti.calendario.ui.year

import it.progetti.calendario.ui.theme.TextGrowth
import it.progetti.calendario.ui.theme.LimitedText
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.progetti.calendario.ui.theme.SundayRule
import it.progetti.calendario.R
import it.progetti.calendario.ui.components.TopBarTitle
import it.progetti.calendario.ui.components.TopBarIcon
import it.progetti.calendario.ui.components.AppTopBar
import it.progetti.calendario.data.busyDays
import it.progetti.calendario.ui.AppWeekFields
import it.progetti.calendario.ui.CalendarViewModel
import it.progetti.calendario.ui.capitalized
import it.progetti.calendario.ui.gridRange
import it.progetti.calendario.ui.monthName
import it.progetti.calendario.ui.shortName
import it.progetti.calendario.ui.theme.CalendarType
import it.progetti.calendario.ui.theme.LocalExtraColors
import it.progetti.calendario.ui.theme.Palette
import it.progetti.calendario.ui.theme.Radius
import it.progetti.calendario.ui.theme.Sizes
import it.progetti.calendario.ui.theme.Spacing
import it.progetti.calendario.ui.weeksInGrid
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth

private const val PAGE_COUNT = 401
private const val CENTER_PAGE = 200
private const val MONTHS_PER_ROW = 3

/**
 * Vista Anno (bibbia §8): si apre toccando il nome del mese in alto. Dodici mesi in miniatura;
 * scorrendo si cambia anno; toccando un mese si torna alla vista mensile su quel mese.
 */
@Composable
fun YearScreen(viewModel: CalendarViewModel, onOpenMonth: (YearMonth) -> Unit) {
    val today = viewModel.today
    val startYear = remember { viewModel.selectedDate.year }
    val pager = rememberPagerState(initialPage = CENTER_PAGE + (startYear - today.year)) { PAGE_COUNT }
    fun yearOf(page: Int) = today.year + (page - CENTER_PAGE)

    Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()) {
        AppTopBar(navigation = { TopBarIcon(Icons.AutoMirrored.Filled.ArrowBack, stringResource(R.string.common_back), viewModel::back) }) {
            TopBarTitle(yearOf(pager.currentPage).toString(), MaterialTheme.typography.headlineMedium)
        }
        HorizontalPager(state = pager, modifier = Modifier.fillMaxWidth().weight(1f), beyondViewportPageCount = 1) { page ->
            val year = yearOf(page)
            val first = LocalDate.of(year, 1, 1)
            val last = LocalDate.of(year, 12, 31)
            val flow = remember(year) { viewModel.instances(first, last) }
            val events by flow.collectAsStateWithLifecycle(emptyList())
            val busy = remember(events, year) { events.busyDays(first, last) }
            YearGrid(year, today, busy, onOpenMonth)
        }
    }
}

/** I dodici mesi di [year], tre per riga. Solo disegno: i giorni con impegni arrivano da fuori. */
@Composable
fun YearGrid(year: Int, today: LocalDate, busy: Set<LocalDate>, onOpenMonth: (YearMonth) -> Unit) = LimitedText(TextGrowth.Year) {
    Column(
        Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = Spacing.XL, vertical = Spacing.S),
        verticalArrangement = Arrangement.spacedBy(Spacing.L),
    ) {
        (1..12).chunked(MONTHS_PER_ROW).forEach { row ->
            Row(horizontalArrangement = Arrangement.spacedBy(Spacing.M)) {
                row.forEach { m ->
                    val month = YearMonth.of(year, m)
                    MiniMonth(month, today, busy, onClick = { onOpenMonth(month) }, modifier = Modifier.weight(1f))
                }
            }
        }
    }
}

/**
 * Mese in miniatura: come i puntini di un display, i giorni con impegni sono "accesi" (bianchi),
 * quelli liberi "spenti" (grigi); OGGI nel quadratino in negativo; il mese in corso ha il titolo rosso.
 */
@Composable
private fun MiniMonth(month: YearMonth, today: LocalDate, busy: Set<LocalDate>, onClick: () -> Unit, modifier: Modifier) {
    val extra = LocalExtraColors.current
    val isCurrent = month == YearMonth.from(today)
    val label = stringResource(R.string.common_month_year, month.monthName().capitalized(), month.year)
    Column(
        modifier
            .clickable(role = Role.Button, onClick = onClick)
            .semantics(mergeDescendants = true) { contentDescription = label },
    ) {
        Text(
            month.monthName().uppercase(),
            style = CalendarType.MiniMonthTitle,
            color = if (isCurrent) Palette.Red else MaterialTheme.colorScheme.onBackground,
            maxLines = 1,
            modifier = Modifier.padding(bottom = Spacing.XS),
        )
        Row(Modifier.fillMaxWidth()) {
            for (i in 0 until 7) {
                val dow = AppWeekFields.firstDayOfWeek.plus(i.toLong())
                Text(
                    dow.shortName().first().uppercase(),
                    style = CalendarType.WeekNumber,
                    color = if (SundayRule.redHeader(dow)) Palette.Red else extra.secondaryText,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.weight(1f),
                )
            }
        }
        val start = month.gridRange().start
        repeat(month.weeksInGrid()) { w ->
            Row(Modifier.fillMaxWidth()) {
                for (i in 0 until 7) {
                    val day = start.plusDays(w * 7L + i)
                    Box(Modifier.weight(1f).height(Sizes.MiniCell), contentAlignment = Alignment.Center) {
                        if (YearMonth.from(day) == month) MiniDay(day, isToday = day == today, isBusy = day in busy)
                    }
                }
            }
        }
    }
}

@Composable
private fun MiniDay(day: LocalDate, isToday: Boolean, isBusy: Boolean) {
    val extra = LocalExtraColors.current
    if (isToday) {
        Box(Modifier.size(Sizes.MiniCell).background(extra.todayBackground, Radius.Today), contentAlignment = Alignment.Center) {
            Text(day.dayOfMonth.toString(), style = CalendarType.MiniNumberBusy, color = extra.todayText)
        }
    } else {
        Text(
            day.dayOfMonth.toString(),
            style = if (isBusy) CalendarType.MiniNumberBusy else CalendarType.MiniNumber,
            color = if (isBusy) MaterialTheme.colorScheme.onBackground else extra.secondaryText,
        )
    }
}
