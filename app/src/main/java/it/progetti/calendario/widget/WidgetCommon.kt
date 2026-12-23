package it.progetti.calendario.widget

import androidx.compose.ui.unit.sp
import androidx.compose.ui.unit.TextUnit
import android.util.TypedValue
import android.content.Context
import it.progetti.calendario.ui.theme.Palette
import androidx.glance.action.ActionParameters
import androidx.glance.action.actionParametersOf
import androidx.glance.action.actionStartActivity
import androidx.glance.color.ColorProvider
import it.progetti.calendario.MainActivity
import it.progetti.calendario.data.CalendarRepository
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.data.Prefs
import it.progetti.calendario.data.withoutDuplicates
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import java.time.LocalDate

// --- Parti comuni ai widget "Agenda" (CalendarWidget) e "Mese" (MonthWidget) ---

/** Parametro passato all'app dai tocchi sui widget: dice cosa aprire. */
val OpenActionKey = ActionParameters.Key<String>(MainActivity.EXTRA_OPEN)

// "Biglietti" allegati ai tocchi sui widget: dicono all'app quale evento o giorno aprire
private val EventIdKey = ActionParameters.Key<Long>(MainActivity.EXTRA_EVENT_ID)
private val BeginKey = ActionParameters.Key<Long>(MainActivity.EXTRA_BEGIN)
private val EndKey = ActionParameters.Key<Long>(MainActivity.EXTRA_END)
private val AllDayKey = ActionParameters.Key<Boolean>(MainActivity.EXTRA_ALL_DAY)
private val DayKey = ActionParameters.Key<Long>(MainActivity.EXTRA_DAY)

/** Apre l'app sul dettaglio dell'evento (tornando indietro si vede il suo giorno). */
internal fun openEvent(event: EventInstance, day: LocalDate) = actionStartActivity<MainActivity>(
    actionParametersOf(
        OpenActionKey to MainActivity.OPEN_EVENT,
        EventIdKey to event.eventId,
        BeginKey to event.begin,
        EndKey to event.end,
        AllDayKey to event.allDay,
        DayKey to day.toEpochDay(),
    ),
)

/** Apre l'app sul giorno indicato, con il suo riepilogo. */
internal fun openDay(day: LocalDate) = actionStartActivity<MainActivity>(
    actionParametersOf(OpenActionKey to MainActivity.OPEN_DAY, DayKey to day.toEpochDay()),
)

/** Apre il modulo per un nuovo evento. */
internal fun openNewEvent() = actionStartActivity<MainActivity>(
    actionParametersOf(OpenActionKey to MainActivity.OPEN_NEW_EVENT),
)

// Colori dei widget: gli stessi dell'app, dalla palette della bibbia (giorno = chiaro, notte = scuro).
// Lo sfondo del widget è bianco pieno in chiaro (come le celle), nero in scuro (come lo sfondo).
internal val WidgetBg = ColorProvider(day = Palette.Light.Cell, night = Palette.Dark.Background)
internal val WidgetFg = ColorProvider(day = Palette.Light.TextPrimary, night = Palette.Dark.TextPrimary)
internal val WidgetSecondary = ColorProvider(day = Palette.Light.TextSecondary, night = Palette.Dark.TextSecondary)
internal val WidgetRed = ColorProvider(day = Palette.Red, night = Palette.Red)
internal val WidgetOnRed = ColorProvider(day = Palette.OnRed, night = Palette.OnRed)

/**
 * Grandezza di un testo dei widget che non cresce oltre [max] volte con i caratteri grandi (piano 4.3). Il launcher ingrandisce da sé i
 * testi: qui si dà la grandezza che, ingrandita, arriva al limite.
 */
internal fun TextUnit.limited(context: Context, max: Float): TextUnit {
    val metrics = context.resources.displayMetrics
    val limit = value * max * metrics.density
    if (TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, metrics) <= limit) return this
    return TypedValue.deriveDimension(TypedValue.COMPLEX_UNIT_SP, limit, metrics).sp
}

/** Quanto cresce davvero questo testo con l'impostazione del telefono (1 = grandezza normale). */
internal fun TextUnit.growth(context: Context): Float {
    val metrics = context.resources.displayMetrics
    return TypedValue.applyDimension(TypedValue.COMPLEX_UNIT_SP, value, metrics) / (value * metrics.density)
}

/** Occorrenze tra due date (incluse) come le vede l'app: senza calendari nascosti e senza doppioni. */
internal fun visibleInstances(context: Context, repo: CalendarRepository, from: LocalDate, to: LocalDate): List<EventInstance> {
    val hidden = Prefs(context).hiddenCalendars.value
    return repo.loadInstances(from, to).filter { it.calendarId !in hidden }.withoutDuplicates()
}

/**
 * Dati "vivi" di un widget: [load] si ripete a ogni modifica dei calendari e a ogni richiesta
 * dell'app (calendari nascosti, mezzanotte...). Serve perché, dopo ogni disegno, il widget resta
 * sveglio ~45 secondi e in quel tempo un aggiornamento NON rilancia provideGlance (regola di Glance):
 * senza, due modifiche ravvicinate mostrerebbero solo la prima.
 */
internal fun <T> liveWidgetData(context: Context, load: () -> T): Flow<T> =
    combine(CalendarRepository(context).changes(), WidgetUpdater.refreshSignal) { _, _ -> }
        .map { load() }
        .flowOn(Dispatchers.IO)
