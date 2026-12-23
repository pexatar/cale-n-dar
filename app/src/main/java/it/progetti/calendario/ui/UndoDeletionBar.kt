package it.progetti.calendario.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.progetti.calendario.R
import it.progetti.calendario.ui.components.UndoBar

/**
 * "Evento eliminato · ANNULLA" (piano 2.4) finché c'è un'eliminazione in attesa: nel calendario sopra la barra in
 * basso, nella ricerca in fondo alla schermata (il dettaglio si apre da tutte e due).
 */
@Composable
internal fun UndoDeletionBar(viewModel: CalendarViewModel, modifier: Modifier = Modifier) {
    val pending by viewModel.deletions.pending.collectAsStateWithLifecycle()
    if (pending == null) return
    UndoBar(
        text = stringResource(R.string.undo_event_deleted),
        action = stringResource(R.string.common_undo),
        onAction = viewModel::undoDeletion,
        dotsLeft = viewModel.deletions.dotsLeft,
        totalDots = DeletionQueue.DOTS,
        modifier = modifier,
    )
}
