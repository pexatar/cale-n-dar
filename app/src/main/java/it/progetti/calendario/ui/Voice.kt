package it.progetti.calendario.ui

import android.content.res.Resources
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.hideFromAccessibility
import androidx.compose.ui.semantics.semantics
import it.progetti.calendario.R
import it.progetti.calendario.data.EventInstance
import java.time.LocalDate

/*
 * COSA LEGGE LA VOCE (TalkBack, bibbia §11, piano 4.2): le frasi che sostituiscono sigle e numeri delle griglie. Sullo schermo
 * "23" si capisce da dove sta; a voce serve "Mercoledì 23 dicembre, oggi".
 */

/** Nasconde alla voce un elemento già detto altrove (le ore della griglia, i numeri delle settimane): sullo schermo resta. */
internal fun Modifier.silent(): Modifier = semantics { hideFromAccessibility() }

/** "Mercoledì 23 dicembre", con l'anno se non è quello di [today]; "oggi" se lo è. */
internal fun LocalDate.spoken(res: Resources, today: LocalDate): String {
    val date = if (year == today.year) weekdayDayMonthInSentence().capitalized() else longLabel()
    return if (this == today) res.getString(R.string.voice_pair, date, res.getString(R.string.voice_today)) else date
}

/** Un giorno del Mese: la data, quanti eventi e i loro titoli ("Giovedì 3 dicembre, 1 evento: Corso di inglese"). */
internal fun spokenDay(res: Resources, day: LocalDate, today: LocalDate, events: List<EventInstance>): String {
    val count = if (events.isEmpty()) res.getString(R.string.voice_no_events)
    else res.getQuantityString(R.plurals.voice_events, events.size, events.size, events.take(MAX_SPOKEN_TITLES).joinToString(", ") { it.title })
    return res.getString(R.string.voice_pair, day.spoken(res, today), count)
}

/** Titoli letti per ogni giorno del Mese: gli altri si sentono aprendolo. */
private const val MAX_SPOKEN_TITLES = 5

/** Un evento: titolo, giorno (se [withDay]: nella griglia oraria si vede solo dalla colonna), orario e luogo. */
internal fun EventInstance.spoken(res: Resources, day: LocalDate, withDay: Boolean = false): String =
    listOfNotNull(title, if (withDay) day.weekdayDayMonthInSentence() else null, timeLabel(res, day), location).joinToString(", ")
