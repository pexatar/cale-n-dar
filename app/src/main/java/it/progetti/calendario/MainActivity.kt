package it.progetti.calendario

import android.content.Intent
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import it.progetti.calendario.ui.AppClock
import it.progetti.calendario.ui.AppRoot
import it.progetti.calendario.ui.CalendarViewModel
import it.progetti.calendario.ui.PermissionScreen
import it.progetti.calendario.ui.Screen
import it.progetti.calendario.ui.theme.CalendarioTheme
import it.progetti.calendario.widget.WidgetUpdater
import java.time.LocalDate

class MainActivity : ComponentActivity() {

    private val viewModel: CalendarViewModel by viewModels()

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        super.onCreate(savedInstanceState)
        AppClock.update(this) // orologio 12/24 ore del telefono
        if (savedInstanceState == null) handleIntent(intent)
        setContent {
            CalendarioTheme {
                Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                    val granted by viewModel.hasPermission.collectAsStateWithLifecycle()
                    if (granted) AppRoot(viewModel)
                    else PermissionScreen(onResult = {
                        viewModel.onResume()
                        WidgetUpdater.requestUpdate(this)
                    })
                }
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleIntent(intent)
    }

    override fun onResume() {
        super.onResume()
        AppClock.update(this) // l'utente può averlo cambiato nel frattempo
        viewModel.onResume()
        WidgetUpdater.ensureWatcher(this)
        WidgetUpdater.publishPreviews(this)
    }

    override fun onStop() {
        super.onStop()
        // Piano 2.4: in secondo piano l'eliminazione in attesa si scrive subito (non se si sta solo ruotando)
        if (!isChangingConfigurations) viewModel.commitPendingDeletion()
    }

    /**
     * Tocchi sul widget: il "biglietto" allegato dice cosa aprire.
     * - "+"            → modulo per un nuovo evento (oggi)
     * - un evento      → il suo dettaglio; tornando indietro si vede il riepilogo del suo giorno
     * - un giorno      → il calendario su quel giorno, con il riepilogo visibile
     */
    private fun handleIntent(intent: Intent?) {
        val open = intent?.getStringExtra(EXTRA_OPEN) ?: return
        intent.removeExtra(EXTRA_OPEN) // letto una volta sola: non si ripete ruotando lo schermo
        val day = intent.getLongExtra(EXTRA_DAY, Long.MIN_VALUE)
            .takeIf { it != Long.MIN_VALUE }?.let(LocalDate::ofEpochDay)
        when (open) {
            OPEN_NEW_EVENT -> {
                viewModel.backToCalendar()
                viewModel.navigate(Screen.Editor(null, viewModel.today, null))
            }
            OPEN_EVENT -> {
                val eventId = intent.getLongExtra(EXTRA_EVENT_ID, -1)
                viewModel.backToCalendar(showDate = day)
                viewModel.monthCollapse = 1f // sotto la griglia, il riepilogo del giorno dell'evento
                if (eventId >= 0) {
                    viewModel.navigate(
                        Screen.Detail(
                            eventId = eventId,
                            begin = intent.getLongExtra(EXTRA_BEGIN, 0),
                            end = intent.getLongExtra(EXTRA_END, 0),
                            allDay = intent.getBooleanExtra(EXTRA_ALL_DAY, false),
                        ),
                    )
                }
            }
            OPEN_DAY -> {
                viewModel.backToCalendar(showDate = day)
                viewModel.monthCollapse = 1f
            }
        }
    }

    companion object {
        const val EXTRA_OPEN = "open"
        const val OPEN_NEW_EVENT = "new_event"
        const val OPEN_EVENT = "event"
        const val OPEN_DAY = "day"
        const val EXTRA_EVENT_ID = "event_id"
        const val EXTRA_BEGIN = "begin"
        const val EXTRA_END = "end"
        const val EXTRA_ALL_DAY = "all_day"
        const val EXTRA_DAY = "day_epoch"
    }
}
