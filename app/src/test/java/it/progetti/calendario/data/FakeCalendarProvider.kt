package it.progetti.calendario.data

import android.content.ContentProvider
import android.content.ContentProviderOperation
import android.content.ContentProviderResult
import android.content.ContentUris
import android.content.ContentValues
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Reminders

/**
 * Calendario di sistema FINTO per i test delle scritture (piano 2.3): tiene eventi e promemoria in memoria e
 * si può far fallire a comando. Come quello vero di Android, esegue un gruppo di operazioni (applyBatch)
 * "tutto o niente": se una fallisce, le precedenti si annullano.
 */
class FakeCalendarProvider : ContentProvider() {

    data class Saved(val eventId: Long, val minutes: Int, val method: Int = Reminders.METHOD_ALERT)

    companion object {
        val events = mutableSetOf<Long>()
        /** Promemoria salvati: evento, minuti prima, modo di avvisare. */
        val reminders = mutableListOf<Saved>()
        /** Eccezioni create per le singole occorrenze annullate: id dell'evento. */
        val cancelled = mutableListOf<Long>()
        /** Dati di ogni evento, per rileggerli (anche ORIGINAL_ID delle volte modificate da sole). */
        val rows = mutableMapOf<Long, ContentValues>()
        /** Campi che Android rifiuta per una volta sola (AOSP, ALLOWED_IN_EXCEPTION: questi non ci sono). */
        private val FORBIDDEN_IN_EXCEPTION = listOf(Events.CALENDAR_ID, Events.DTEND)
        /** Colori degli account: nome, tipo di account, tipo di colore, codice, colore (piano 3.4). */
        val colors = mutableListOf<List<Any>>()
        /** Occorrenze da mostrare (elenchi e widget): i campi di Instances di ognuna. */
        val instances = mutableListOf<Map<String, Any?>>()
        /** Persone di ogni evento (l'utente compreso). */
        val attendees = mutableMapOf<Long, Int>()
        var nextId = 100L
        var failEventInsert = false
        var failReminderInsert = false
        var failUpdate = false
        var failDelete = false
        var batches = 0
        /** Ultimi dati scritti in un evento (creato o modificato). */
        var lastEvent: ContentValues? = null
        /** Calendari presenti: nome e tipo dell'account a cui appartengono (piano 2.8). */
        val calendarAccounts = mutableListOf<Pair<String, String>>()
        /** Promemoria per evento accettati dai calendari (null = il calendario non lo dice). */
        var maxReminders: Int? = 5

        fun reset() {
            events.clear(); reminders.clear(); cancelled.clear(); rows.clear(); attendees.clear(); colors.clear(); instances.clear()
            nextId = 100L
            failEventInsert = false; failReminderInsert = false; failUpdate = false; failDelete = false
            batches = 0
            calendarAccounts.clear()
            maxReminders = 5
            lastEvent = null
        }
    }

    override fun onCreate() = true

    // Il simulatore dei test chiama questa versione (quella con l'autorità arriva comunque qui)
    override fun applyBatch(operations: ArrayList<ContentProviderOperation>): Array<ContentProviderResult> {
        batches++
        val savedEvents = events.toSet()
        val savedReminders = reminders.toList()
        val savedRows = rows.mapValues { ContentValues(it.value) }
        return try {
            super.applyBatch(operations)
        } catch (e: Exception) {
            events.clear(); events += savedEvents
            reminders.clear(); reminders += savedReminders
            rows.clear(); rows += savedRows
            throw e
        }
    }

    private fun kind(uri: Uri) = uri.pathSegments.firstOrNull()

    override fun insert(uri: Uri, values: ContentValues?): Uri? = when (kind(uri)) {
        "events" -> {
            if (failEventInsert) throw IllegalStateException("calendario non disponibile")
            val id = nextId++
            events += id
            lastEvent = values
            rows[id] = ContentValues(values)
            ContentUris.withAppendedId(Events.CONTENT_URI, id)
        }
        "reminders" -> {
            if (failReminderInsert) throw IllegalStateException("promemoria rifiutato")
            // Caso peggiore: accetta anche il promemoria di un evento che non c'è (tocca all'app non scriverlo)
            val eventId = values!!.getAsLong(Reminders.EVENT_ID)
            reminders += Saved(eventId, values.getAsInteger(Reminders.MINUTES), values.getAsInteger(Reminders.METHOD))
            ContentUris.withAppendedId(Reminders.CONTENT_URI, reminders.size.toLong())
        }
        "exception" -> {
            val eventId = ContentUris.parseId(uri)
            FORBIDDEN_IN_EXCEPTION.forEach { require(!values!!.containsKey(it)) { "Exceptions can't overwrite $it" } }
            requireNotNull(values!!.getAsLong(Events.ORIGINAL_INSTANCE_TIME))
            when {
                eventId !in events || rows[eventId]?.containsKey(Events.ORIGINAL_ID) == true -> null
                values.getAsInteger(Events.STATUS) == Events.STATUS_CANCELED -> {
                    cancelled += eventId
                    val id = nextId++
                    rows[id] = ContentValues(values).apply { put(Events.ORIGINAL_ID, eventId) }
                    ContentUris.withAppendedId(uri, id)
                }
                else -> {
                    // Come Android: copia della serie, con sopra i valori mandati, legata a lei; copia anche i promemoria
                    val id = nextId++
                    events += id
                    lastEvent = values
                    rows[id] = ContentValues(rows[eventId] ?: ContentValues()).apply {
                        remove(Events.RRULE)
                        if (!values.containsKey(Events.DTSTART)) put(Events.DTSTART, values.getAsLong(Events.ORIGINAL_INSTANCE_TIME))
                        putAll(values)
                        put(Events.ORIGINAL_ID, eventId)
                    }
                    reminders += reminders.filter { it.eventId == eventId }.map { it.copy(eventId = id) }
                    ContentUris.withAppendedId(uri, id)
                }
            }
        }
        else -> null
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, selectionArgs: Array<out String>?): Int {
        if (failUpdate) throw IllegalStateException("calendario non disponibile")
        if (kind(uri) == "events") {
            lastEvent = values
            rows[ContentUris.parseId(uri)]?.putAll(values)
        }
        return if (kind(uri) == "events" && ContentUris.parseId(uri) in events) 1 else 0
    }

    override fun delete(uri: Uri, selection: String?, selectionArgs: Array<out String>?): Int = when (kind(uri)) {
        "events" -> {
            if (failDelete) throw IllegalStateException("calendario non disponibile")
            if (events.remove(ContentUris.parseId(uri))) 1 else 0
        }
        "reminders" -> {
            val eventId = selectionArgs!![0].toLong()
            val before = reminders.size
            reminders.removeAll { it.eventId == eventId }
            before - reminders.size
        }
        else -> 0
    }

    override fun query(uri: Uri, projection: Array<out String>?, selection: String?, selectionArgs: Array<out String>?, sortOrder: String?): Cursor {
        if (kind(uri) == "calendars") {
            return MatrixCursor(projection!!).apply {
                calendarAccounts.forEachIndexed { i, (name, type) ->
                    addRow(
                        projection.map { column ->
                            when (column) {
                                Calendars._ID -> i + 1L
                                Calendars.ACCOUNT_NAME, Calendars.CALENDAR_DISPLAY_NAME -> name
                                Calendars.ACCOUNT_TYPE -> type
                                Calendars.CALENDAR_ACCESS_LEVEL -> Calendars.CAL_ACCESS_OWNER
                                Calendars.MAX_REMINDERS -> maxReminders
                                else -> 0
                            }
                        },
                    )
                }
            }
        }
        if (kind(uri) == "instances") return MatrixCursor(projection!!).apply {
            instances.forEach { row -> addRow(projection.map { row[it] }) }
        }
        if (kind(uri) == "reminders") return MatrixCursor(arrayOf(Reminders.MINUTES, Reminders.METHOD)).apply {
            reminders.filter { it.eventId.toString() == selectionArgs?.firstOrNull() }.forEach { addRow(arrayOf(it.minutes, it.method)) }
        }
        if (kind(uri) == "colors") return MatrixCursor(projection!!).apply {
            val type = selection!!.substringAfter("= ").toInt()
            colors.filter { it[2] == type }.forEach { addRow(arrayOf(it[0], it[1], it[3], it[4])) }
        }
        if (kind(uri) == "attendees") return MatrixCursor(projection!!).apply {
            attendees.forEach { (id, people) -> if (Regex("\\b$id\\b") in selection!!) repeat(people) { addRow(arrayOf(id)) } }
        }
        val cursor = MatrixCursor(projection ?: arrayOf(Events._ID))
        if (selection != null && Events.ORIGINAL_ID in selection) {
            // Le volte toccate di una serie
            rows.filterValues { it.getAsString(Events.ORIGINAL_ID) == selectionArgs!![0] }.forEach { (id, row) ->
                cursor.addRow(cursor.columnNames.map { if (it == Events._ID) id else row.get(it) })
            }
            return cursor
        }
        val id = selectionArgs?.firstOrNull()?.toLongOrNull() ?: uri.lastPathSegment?.toLongOrNull()
        if (kind(uri) == "events" && id != null && id in events) {
            cursor.addRow(cursor.columnNames.map { if (it == Events._ID) id else rows[id]?.get(it) })
        }
        return cursor
    }

    override fun getType(uri: Uri): String? = null
}
