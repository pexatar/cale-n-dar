package it.progetti.calendario.widget

import android.content.Context
import android.provider.CalendarContract
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import androidx.glance.appwidget.updateAll
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.Duration
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime

/** Punto unico per aggiornare il widget e per "ascoltare" le modifiche ai calendari. */
object WidgetUpdater {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private const val WATCHER_WORK = "calendar-change-watcher"
    private const val MIDNIGHT_WORK = "midnight-refresh"

    private val refresh = MutableStateFlow(0L)

    /** Cresce a ogni richiesta di aggiornamento: il widget, mentre è attivo, lo ascolta e rilegge i dati. */
    val refreshSignal: StateFlow<Long> = refresh.asStateFlow()

    /** Aggiorna subito tutti i widget presenti sulla Home. */
    fun requestUpdate(context: Context) {
        val app = context.applicationContext
        scope.launch { refreshNow(app) }
    }

    /**
     * Ricarica i dati del widget. Servono entrambi i passi:
     * 1. il segnale: dopo ogni disegno il widget resta "sveglio" per circa 45 secondi e in quel tempo
     *    updateAll NON rilegge i dati (regola della libreria Glance); li rilegge il widget stesso,
     *    che ascolta questo segnale;
     * 2. updateAll: se il widget è "addormentato", lo risveglia e i dati vengono letti da capo.
     */
    suspend fun refreshNow(context: Context) {
        refresh.update { it + 1 }
        CalendarWidget().updateAll(context)
        MonthWidget().updateAll(context)
    }

    /**
     * Chiede ad Android (tramite WorkManager) di svegliare l'app quando cambia un calendario,
     * es. un evento aggiunto dal PC e sincronizzato: così il widget resta aggiornato ad app chiusa.
     * [policy] REPLACE dall'app; APPEND_OR_REPLACE dal lavoro stesso, per riprogrammarsi dopo l'esecuzione.
     */
    fun scheduleChangeWatcher(context: Context, policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE) {
        val constraints = Constraints.Builder()
            .addContentUriTrigger(CalendarContract.CONTENT_URI, true)
            .setTriggerContentUpdateDelay(Duration.ofSeconds(2))
            .setTriggerContentMaxDelay(Duration.ofSeconds(30))
            .build()
        val request = OneTimeWorkRequestBuilder<CalendarChangeWorker>()
            .setConstraints(constraints)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WATCHER_WORK, policy, request)
    }

    fun cancelChangeWatcher(context: Context) {
        WorkManager.getInstance(context).cancelUniqueWork(WATCHER_WORK)
        WorkManager.getInstance(context).cancelUniqueWork(MIDNIGHT_WORK)
    }

    /**
     * Aggiorna i widget poco dopo la mezzanotte: la data, "OGGI" e il giorno evidenziato
     * nel widget Mese devono passare al giorno nuovo.
     */
    fun scheduleMidnightRefresh(context: Context, policy: ExistingWorkPolicy = ExistingWorkPolicy.REPLACE) {
        val zone = ZoneId.systemDefault()
        val nextMidnight = LocalDate.now(zone).plusDays(1).atStartOfDay(zone)
        val delay = Duration.between(ZonedDateTime.now(zone), nextMidnight).plusSeconds(5)
        val request = OneTimeWorkRequestBuilder<MidnightWorker>().setInitialDelay(delay).build()
        WorkManager.getInstance(context).enqueueUniqueWork(MIDNIGHT_WORK, policy, request)
    }

    /** true se sulla Home c'è almeno un widget dell'app (Agenda o Mese). */
    suspend fun hasWidgets(context: Context): Boolean {
        val manager = GlanceAppWidgetManager(context)
        return manager.getGlanceIds(CalendarWidget::class.java).isNotEmpty() ||
            manager.getGlanceIds(MonthWidget::class.java).isNotEmpty()
    }

    /** Ferma gli osservatori solo se sulla Home non resta nessun widget dell'app. */
    fun cancelIfNoWidgets(context: Context) {
        val app = context.applicationContext
        scope.launch { if (!hasWidgets(app)) cancelChangeWatcher(app) }
    }

    /** All'apertura dell'app: anteprime aggiornate nel selettore dei widget (piano 4.4). */
    fun publishPreviews(context: Context) {
        val app = context.applicationContext
        scope.launch { WidgetPreviews.publishIfNeeded(app) }
    }

    /** All'apertura dell'app: se c'è un widget, mi assicuro che l'osservatore sia attivo. */
    fun ensureWatcher(context: Context) {
        val app = context.applicationContext
        scope.launch {
            if (hasWidgets(app)) {
                scheduleChangeWatcher(app)
                scheduleMidnightRefresh(app)
            }
        }
    }
}

/**
 * Ricevitore di sistema comune ai widget: alla prima copia sulla Home avvia gli osservatori
 * (modifiche ai calendari e mezzanotte), all'ultima li ferma.
 */
abstract class BaseWidgetReceiver : GlanceAppWidgetReceiver() {
    override fun onEnabled(context: Context) {
        super.onEnabled(context)
        WidgetUpdater.scheduleChangeWatcher(context)
        WidgetUpdater.scheduleMidnightRefresh(context)
    }

    override fun onDisabled(context: Context) {
        super.onDisabled(context)
        // Arriva quando sparisce l'ultimo widget di QUESTO tipo: se c'è ancora l'altro, gli osservatori restano
        WidgetUpdater.cancelIfNoWidgets(context)
    }
}

/** Ricevitore del widget "Agenda". */
class CalendarWidgetReceiver : BaseWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = CalendarWidget()
}

/** Ricevitore del widget "Mese". */
class MonthWidgetReceiver : BaseWidgetReceiver() {
    override val glanceAppWidget: GlanceAppWidget = MonthWidget()
}

/** Lavoro avviato quando cambiano i calendari: aggiorna il widget e si riprogramma (vale una volta sola). */
class CalendarChangeWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        WidgetUpdater.refreshNow(applicationContext)
        if (WidgetUpdater.hasWidgets(applicationContext)) {
            WidgetUpdater.scheduleChangeWatcher(applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
        }
        return Result.success()
    }
}

/** Lavoro di mezzanotte: aggiorna il widget e si riprogramma per la notte successiva. */
class MidnightWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result {
        WidgetUpdater.refreshNow(applicationContext)
        if (WidgetUpdater.hasWidgets(applicationContext)) {
            WidgetUpdater.scheduleMidnightRefresh(applicationContext, ExistingWorkPolicy.APPEND_OR_REPLACE)
        }
        return Result.success()
    }
}
