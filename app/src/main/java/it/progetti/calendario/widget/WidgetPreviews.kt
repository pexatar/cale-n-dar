package it.progetti.calendario.widget

import android.content.Context
import android.os.Build
import android.util.Log
import androidx.annotation.RequiresApi
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.GlanceAppWidgetReceiver
import it.progetti.calendario.BuildConfig
import it.progetti.calendario.R
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.data.Prefs
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZoneOffset
import kotlin.reflect.KClass

/**
 * ANTEPRIME nel selettore dei widget (piano 4.4), con impegni di esempio (scelta dell'utente del 24/12/2026: belle anche con l'agenda
 * vuota, e niente di suo in mostra). Da Android 15 l'app consegna quella vera; altrimenti il selettore mostra le immagini fisse di
 * `drawable…/widget_preview_*`, disegnate da `WidgetPreviewTest`.
 */
object WidgetPreviews {
    private const val TAG = "WidgetPreviews"

    /**
     * Consegna le anteprime ad Android, se non sono già quelle di oggi: cambiano con il giorno, la lingua e la versione dell'app.
     * Android accetta circa due consegne all'ora: se rifiuta, si riprova alla prossima apertura.
     */
    suspend fun publishIfNeeded(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.VANILLA_ICE_CREAM) return
        val stamp = stamp(context, LocalDate.now())
        publish(context, "agenda", stamp, CalendarWidgetReceiver::class)
        publish(context, "month", stamp, MonthWidgetReceiver::class)
    }

    internal fun stamp(context: Context, today: LocalDate): String =
        "${BuildConfig.VERSION_CODE}|$today|${context.resources.configuration.locales[0].toLanguageTag()}"

    @RequiresApi(Build.VERSION_CODES.VANILLA_ICE_CREAM)
    private suspend fun publish(context: Context, name: String, stamp: String, receiver: KClass<out GlanceAppWidgetReceiver>) =
        deliver(Prefs(context), name, stamp) {
            GlanceAppWidgetManager(context).setWidgetPreviews(receiver) == GlanceAppWidgetManager.SET_WIDGET_PREVIEWS_RESULT_SUCCESS
        }

    /** La regola, separata da Android per poterla provare: [send] solo se serve, e si ricorda solo se è riuscita. */
    internal suspend fun deliver(prefs: Prefs, name: String, stamp: String, send: suspend () -> Boolean) {
        if (prefs.previewStamp(name) == stamp) return
        // Un'anteprima mancata non deve mai fermare l'app: resta l'immagine fissa
        val done = try { send() } catch (e: kotlinx.coroutines.CancellationException) { throw e } catch (e: Exception) { Log.w(TAG, "Anteprima non consegnata", e); false }
        if (done) prefs.setPreviewStamp(name, stamp)
    }
}

/** Impegni di esempio attorno a [today]: due oggi per l'Agenda (ci stanno interi anche nel widget basso), gli altri per i puntini del Mese. */
internal fun previewEvents(context: Context, today: LocalDate): List<EventInstance> {
    fun event(id: Long, title: String, day: LocalDate, hour: Int?, color: Long): EventInstance {
        val zone = if (hour == null) ZoneOffset.UTC else ZoneId.systemDefault()
        val begin = day.atTime(LocalTime.of(hour ?: 0, 0)).atZone(zone)
        val end = if (hour == null) begin.plusDays(1) else begin.plusHours(1)
        return EventInstance(
            eventId = id, begin = begin.toInstant().toEpochMilli(), end = end.toInstant().toEpochMilli(), title = title, location = null,
            allDay = hour == null, calendarId = 0, color = color.toInt(), calendarName = "", recurring = false,
        )
    }
    return listOf(
        event(1, context.getString(R.string.widget_preview_birthday), today, null, 0xFFF6BF26),
        event(2, context.getString(R.string.widget_preview_gym), today, 18, 0xFF33B679),
    ) + listOf(-14L, -9L, -6L, -2L, 3L, 6L).map { event(20 + it, "", today.plusDays(it), 10, 0xFF039BE5) }
}
