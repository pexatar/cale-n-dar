package it.progetti.calendario.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.runtime.Composable
import it.progetti.calendario.game.GameScreen
import it.progetti.calendario.R
import it.progetti.calendario.ui.event.EditorErrorDialog
import it.progetti.calendario.ui.event.EventDetailScreen
import it.progetti.calendario.ui.event.EventEditorScreen
import it.progetti.calendario.data.ViewMode
import it.progetti.calendario.ui.search.SearchScreen
import it.progetti.calendario.ui.year.YearScreen
import java.time.YearMonth

/** Navigazione dell'app: mostra la schermata in cima alla pila del ViewModel. */
@Composable
fun AppRoot(viewModel: CalendarViewModel) {
    BackHandler(enabled = viewModel.backStack.size > 1) { viewModel.back() }
    AnimatedContent(
        targetState = viewModel.currentScreen,
        transitionSpec = { fadeIn() togetherWith fadeOut() },
        label = "screen",
    ) { screen ->
        when (screen) {
            Screen.Calendar -> MainScreen(
                viewModel = viewModel,
                onOpenEvent = { e ->
                    viewModel.navigate(Screen.Detail(e.eventId, e.begin, e.end, e.allDay))
                },
                onCreate = { date, time -> viewModel.navigate(Screen.Editor(null, date, time)) },
            )
            is Screen.Detail -> EventDetailScreen(viewModel, screen)
            is Screen.Editor -> EventEditorScreen(viewModel, screen)
            Screen.Game -> GameScreen(onBack = viewModel::back)
            Screen.Year -> YearScreen(
                viewModel = viewModel,
                onOpenMonth = { month ->
                    viewModel.selectedDate = if (month == YearMonth.from(viewModel.today)) viewModel.today else month.atDay(1)
                    viewModel.changeViewMode(ViewMode.MONTH)
                    viewModel.backToCalendar()
                },
            )
            Screen.Search -> SearchScreen(
                viewModel = viewModel,
                onOpenEvent = { e -> viewModel.navigate(Screen.Detail(e.eventId, e.begin, e.end, e.allDay)) },
            )
        }
    }
    // Piano 2.3 + 2.4: l'eliminazione si scrive alla fine della barra ANNULLA, magari su un'altra schermata;
    // se non riesce l'evento ricompare e lo si dice dovunque ci si trovi
    if (viewModel.deleteFailed) {
        EditorErrorDialog(R.string.detail_error_delete, onDismiss = { viewModel.deleteFailed = false })
    }
}
