package it.progetti.calendario.data

import android.content.Context
import androidx.core.content.edit
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import org.json.JSONArray

enum class ViewMode { MONTH, WEEK, DAY, AGENDA }

/** Preferenze dell'app salvate sul telefono (calendari nascosti, vista preferita...). */
class Prefs(context: Context) {
    private val sp = context.applicationContext.getSharedPreferences("prefs", Context.MODE_PRIVATE)

    private val _hiddenCalendars = MutableStateFlow(
        sp.getStringSet(KEY_HIDDEN, emptySet())!!.mapNotNull { it.toLongOrNull() }.toSet()
    )
    val hiddenCalendars: StateFlow<Set<Long>> = _hiddenCalendars.asStateFlow()

    fun setCalendarHidden(id: Long, hidden: Boolean) {
        val updated = if (hidden) _hiddenCalendars.value + id else _hiddenCalendars.value - id
        _hiddenCalendars.value = updated
        sp.edit { putStringSet(KEY_HIDDEN, updated.map { it.toString() }.toSet()) }
    }

    var viewMode: ViewMode
        get() = runCatching { ViewMode.valueOf(sp.getString(KEY_VIEW, null)!!) }.getOrDefault(ViewMode.MONTH)
        set(value) = sp.edit { putString(KEY_VIEW, value.name) }

    /** Ultimo calendario usato per creare un evento. */
    var lastCalendarId: Long
        get() = sp.getLong(KEY_LAST_CAL, -1)
        set(value) = sp.edit { putLong(KEY_LAST_CAL, value) }

    /** Altezza di un'ora nella Settimana e nel Giorno, in punti (zoom con due dita, piano 3.6); null = mai cambiata. */
    var hourHeight: Float?
        get() = sp.getFloat(KEY_HOUR, 0f).takeIf { it > 0f }
        set(value) = sp.edit { putFloat(KEY_HOUR, value ?: 0f) }

    /** Ultima anteprima del widget [name] consegnata ad Android (piano 4.4); null = mai. */
    fun previewStamp(name: String): String? = sp.getString(KEY_PREVIEW + name, null)
    fun setPreviewStamp(name: String, stamp: String) = sp.edit { putString(KEY_PREVIEW + name, stamp) }

    /**
     * Luoghi salvati con l'app, dal più recente: la fonte più affidabile per i suggerimenti (sono davvero
     * dell'utente). Lista ordinata, salvata come JSON (un insieme di testi perderebbe l'ordine).
     */
    val savedPlaces: List<String>
        get() = runCatching {
            val array = JSONArray(sp.getString(KEY_PLACES, null) ?: return emptyList())
            List(array.length()) { array.getString(it) }
        }.getOrDefault(emptyList())

    /** Ricorda [place] come luogo appena usato (in cima alla lista). */
    fun rememberPlace(place: String) {
        val updated = pushRecentPlace(savedPlaces, place, MAX_SAVED_PLACES)
        sp.edit { putString(KEY_PLACES, JSONArray(updated).toString()) }
    }

    private companion object {
        const val KEY_HIDDEN = "hidden_calendars"
        const val KEY_VIEW = "view_mode"
        const val KEY_LAST_CAL = "last_calendar"
        const val KEY_HOUR = "hour_height"
        const val KEY_PREVIEW = "widget_preview_"
        const val KEY_PLACES = "saved_places"
        const val MAX_SAVED_PLACES = 30
    }
}
