package it.progetti.calendario.data

import android.Manifest
import android.accounts.Account
import android.content.ContentResolver
import android.content.ContentProviderOperation
import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.content.pm.PackageManager
import android.database.ContentObserver
import android.database.Cursor
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Colors
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import android.provider.CalendarContract.Reminders
import android.provider.CalendarContract
import androidx.core.content.ContextCompat
import it.progetti.calendario.R
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.conflate
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Accesso ai calendari di sistema di Android (CalendarContract).
 * Non tiene copie proprie: legge e scrive direttamente nell'archivio del telefono,
 * che poi si sincronizza da solo con Google.
 */
class CalendarRepository(context: Context) {

    private val appContext = context.applicationContext
    private val resolver = appContext.contentResolver

    fun hasPermissions(): Boolean = listOf(
        Manifest.permission.READ_CALENDAR,
        Manifest.permission.WRITE_CALENDAR,
    ).all { ContextCompat.checkSelfPermission(appContext, it) == PackageManager.PERMISSION_GRANTED }

    /** Emette un segnale subito e poi a ogni modifica dei calendari (anche fatta da altre app). */
    fun changes(): Flow<Unit> = callbackFlow {
        val observer = object : ContentObserver(Handler(Looper.getMainLooper())) {
            override fun onChange(selfChange: Boolean) {
                trySend(Unit)
            }
        }
        trySend(Unit)
        resolver.registerContentObserver(CalendarContract.CONTENT_URI, true, observer)
        awaitClose { resolver.unregisterContentObserver(observer) }
    }.conflate()

    fun calendarsFlow(): Flow<List<CalendarInfo>> =
        changes().map { loadCalendars() }.flowOn(Dispatchers.IO)

    /** Occorrenze che toccano i giorni da [from] a [to] inclusi, aggiornate in automatico. */
    fun instancesFlow(from: LocalDate, to: LocalDate): Flow<List<EventInstance>> =
        changes().map { loadInstances(from, to) }.flowOn(Dispatchers.IO)

    /**
     * Tasto "Aggiorna" (piano 2.8): chiede ad Android di sincronizzare SUBITO ogni account che ha dei calendari
     * sul telefono (es. Google), come "Sincronizza ora" nelle impostazioni. L'app non scarica nulla da sé: quando
     * la sincronizzazione cambia il calendario del telefono, [changes] lo segnala e le schermate si aggiornano.
     * Per una richiesta singola Android non chiede permessi speciali (verificato sul telefono dell'utente nella
     * 1.0.46: la accetta). Restituisce quanti account sono stati chiamati.
     */
    suspend fun requestSync(): Int = withContext(Dispatchers.IO) {
        if (!hasPermissions()) return@withContext 0
        val accounts = mutableSetOf<Account>()
        try {
            resolver.query(
                Calendars.CONTENT_URI, arrayOf(Calendars.ACCOUNT_NAME, Calendars.ACCOUNT_TYPE), null, null, null,
            )?.use { c ->
                while (c.moveToNext()) {
                    val name = c.getString(0) ?: continue
                    val type = c.getString(1) ?: continue
                    // I calendari "solo sul telefono" non hanno nulla da sincronizzare
                    if (type != CalendarContract.ACCOUNT_TYPE_LOCAL) accounts += Account(name, type)
                }
            }
            // Come "Sincronizza ora" delle impostazioni: ignora attese e impostazioni. NON "urgente" (SYNC_EXTRAS_EXPEDITED):
            // Android interromperebbe la sincronizzazione già in corso, magari mentre invia una modifica appena fatta (piano 2.9)
            val extras = Bundle().apply { putBoolean(ContentResolver.SYNC_EXTRAS_MANUAL, true) }
            accounts.forEach { ContentResolver.requestSync(it, CalendarContract.AUTHORITY, extras) }
            accounts.size
        } catch (e: Exception) {
            Log.w(TAG, "Richiesta di sincronizzazione non riuscita", e)
            0
        }
    }

    fun loadCalendars(): List<CalendarInfo> {
        if (!hasPermissions()) return emptyList()
        val projection = arrayOf(
            Calendars._ID,
            Calendars.CALENDAR_DISPLAY_NAME,
            Calendars.ACCOUNT_NAME,
            Calendars.CALENDAR_COLOR,
            Calendars.CALENDAR_ACCESS_LEVEL,
            Calendars.IS_PRIMARY,
            Calendars.MAX_REMINDERS,
            Calendars.ACCOUNT_TYPE,
        )
        val palettes = loadEventColors()
        val result = mutableListOf<CalendarInfo>()
        resolver.query(
            Calendars.CONTENT_URI, projection,
            "${Calendars.VISIBLE} = 1", null,
            "${Calendars.ACCOUNT_NAME} ASC, ${Calendars.CALENDAR_DISPLAY_NAME} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                result += CalendarInfo(
                    id = c.getLong(0),
                    name = c.getString(1) ?: "",
                    accountName = c.getString(2) ?: "",
                    color = c.getInt(3),
                    writable = c.getInt(4) >= Calendars.CAL_ACCESS_CONTRIBUTOR,
                    isPrimary = c.getInt(5) == 1,
                    maxReminders = if (c.isNull(6)) DEFAULT_MAX_REMINDERS else c.getInt(6),
                    accountType = c.getString(7) ?: "",
                    eventColors = palettes[c.getString(2) to c.getString(7)].orEmpty(),
                )
            }
        }
        return result
    }

    /** Le tavolozze degli eventi, una per account (nome e tipo), nell'ordine di Google. */
    private fun loadEventColors(): Map<Pair<String?, String?>, List<EventColor>> {
        val palettes = mutableMapOf<Pair<String?, String?>, MutableList<EventColor>>()
        resolver.query(
            Colors.CONTENT_URI, arrayOf(Colors.ACCOUNT_NAME, Colors.ACCOUNT_TYPE, Colors.COLOR_KEY, Colors.COLOR),
            "${Colors.COLOR_TYPE} = ${Colors.TYPE_EVENT}", null, null,
        )?.use { c ->
            while (c.moveToNext()) {
                palettes.getOrPut(c.getString(0) to c.getString(1)) { mutableListOf() } += EventColor(c.getString(2) ?: continue, c.getInt(3))
            }
        }
        // I codici sono numeri scritti come testo: "10" viene dopo "9"
        return palettes.mapValues { (_, colors) -> colors.sortedWith(compareBy({ it.key!!.toIntOrNull() ?: Int.MAX_VALUE }, { it.key })) }
    }

    fun loadInstances(from: LocalDate, to: LocalDate): List<EventInstance> =
        queryInstances(Instances.CONTENT_URI, from, to, search = null)

    /** Ricerca negli eventi da [from] a [to]: titoli, luoghi, note e partecipanti (ricerca di Android). */
    fun searchFlow(query: String, from: LocalDate, to: LocalDate): Flow<List<EventInstance>> =
        changes().map { queryInstances(Instances.CONTENT_SEARCH_URI, from, to, query) }.flowOn(Dispatchers.IO)

    /**
     * Occorrenze da [base] (elenco normale o ricerca), tra i giorni [from] e [to] inclusi.
     * Allargo il periodo di un giorno per lato: gli eventi "tutto il giorno" sono salvati in UTC
     * e senza margine potrebbero sfuggire ai bordi. Poi filtro con precisione.
     */
    private fun queryInstances(base: android.net.Uri, from: LocalDate, to: LocalDate, search: String?): List<EventInstance> {
        if (!hasPermissions()) return emptyList()
        val zone = ZoneId.systemDefault()
        val startMs = from.minusDays(1).atStartOfDay(zone).toInstant().toEpochMilli()
        val endMs = to.plusDays(2).atStartOfDay(zone).toInstant().toEpochMilli()
        val uri = base.buildUpon().also {
            ContentUris.appendId(it, startMs)
            ContentUris.appendId(it, endMs)
            if (search != null) it.appendPath(search)
        }.build()
        val projection = arrayOf(
            Instances.EVENT_ID,
            Instances.BEGIN,
            Instances.END,
            Instances.TITLE,
            Instances.EVENT_LOCATION,
            Instances.ALL_DAY,
            Instances.CALENDAR_ID,
            Instances.DISPLAY_COLOR,
            Instances.CALENDAR_DISPLAY_NAME,
            Instances.RRULE,
            Instances.RDATE,
            Instances.CALENDAR_ACCESS_LEVEL,
        )
        val result = mutableListOf<EventInstance>()
        resolver.query(
            uri, projection,
            "${Instances.VISIBLE} = 1 AND ${Instances.STATUS} IS NOT ${Events.STATUS_CANCELED}",
            null,
            "${Instances.BEGIN} ASC",
        )?.use { c ->
            while (c.moveToNext()) {
                val instance = EventInstance(
                    eventId = c.getLong(0),
                    begin = c.getLong(1),
                    end = c.getLong(2),
                    title = c.getString(3)?.takeIf { it.isNotBlank() } ?: appContext.getString(R.string.common_untitled),
                    location = c.getString(4)?.takeIf { it.isNotBlank() },
                    allDay = c.getInt(5) == 1,
                    calendarId = c.getLong(6),
                    color = c.getInt(7),
                    calendarName = c.getString(8) ?: "",
                    recurring = !c.getString(9).isNullOrEmpty() || !c.getString(10).isNullOrEmpty(),
                    writable = c.getInt(11) >= Calendars.CAL_ACCESS_CONTRIBUTOR,
                )
                if (!instance.lastDay(zone).isBefore(from) && !instance.firstDay(zone).isAfter(to)) {
                    result += instance
                }
            }
        }
        return result.sortedWith(compareBy({ !it.allDay }, { it.begin }, { it.title }))
    }

    suspend fun loadEvent(eventId: Long): EventDetails? = withContext(Dispatchers.IO) { loadEventNow(eventId) }

    private fun loadEventNow(eventId: Long): EventDetails? {
        if (!hasPermissions()) return null
        val projection = arrayOf(
            Events._ID,
            Events.CALENDAR_ID,
            Events.TITLE,
            Events.DESCRIPTION,
            Events.EVENT_LOCATION,
            Events.ALL_DAY,
            Events.DTSTART,
            Events.DTEND,
            Events.DURATION,
            Events.RRULE,
            Events.DISPLAY_COLOR,
            Events.CALENDAR_DISPLAY_NAME,
            Events.CALENDAR_ACCESS_LEVEL,
            Events.RDATE,
            Events.ORIGINAL_ID,
            Events.ORIGINAL_SYNC_ID,
            Events.EVENT_COLOR,
            Events.EVENT_COLOR_KEY,
        )
        return resolver.query(
            ContentUris.withAppendedId(Events.CONTENT_URI, eventId),
            projection, null, null, null,
        )?.use { c ->
            if (!c.moveToFirst()) return null
            val allDay = c.getInt(5) == 1
            val startMs = c.getLong(6)
            val endMs = if (!c.isNull(7) && c.getLong(7) > 0) c.getLong(7)
            else startMs + parseDurationMs(c.getString(8))
            val (start, end) = localTimes(startMs, endMs, allDay)
            val rrule = c.getString(9)?.takeIf { it.isNotBlank() }
            val row = if (rrule != null) loadSeries(eventId) else null
            EventDetails(
                id = c.getLong(0),
                calendarId = c.getLong(1),
                title = c.getString(2) ?: "",
                description = c.getString(3) ?: "",
                location = c.getString(4) ?: "",
                allDay = allDay,
                start = start,
                end = end,
                rrule = rrule,
                color = c.getInt(10),
                calendarName = c.getString(11) ?: "",
                writable = c.getInt(12) >= Calendars.CAL_ACCESS_CONTRIBUTOR,
                reminders = loadReminders(eventId),
                series = if (row != null) row.info else SeriesInfo(movable = rrule == null),
                repeat = row?.times?.repeat(),
                ownColor = c.eventColor(from = 16),
                repeats = rrule != null || !c.getString(13).isNullOrBlank(),
                exception = !c.getString(14).isNullOrBlank() || !c.getString(15).isNullOrBlank(),
            )
        }
    }

    /**
     * Luoghi già scritti negli eventi, per i suggerimenti del modulo: dal più recente al più vecchio,
     * senza doppioni, al massimo [max].
     * - Solo dal calendario PRINCIPALE dell'account (quello dell'utente). "Modificabile" non bastava: sul
     *   telefono dell'utente anche le copie dei calendari delle gare (F1, MotoGP) lo sono, e i RECENTI
     *   della 1.0.29 erano tutti circuiti. Se non c'è un principale, i calendari modificabili.
     * - Solo eventi già cominciati: le gare o gli eventi lontani nel futuro non sono "usati di recente".
     */
    suspend fun loadPlaces(max: Int = MAX_PLACES): List<String> = withContext(Dispatchers.IO) {
        if (!hasPermissions()) return@withContext emptyList()
        val writable = loadCalendars().filter { it.writable }
        val own = writable.filter { it.isPrimary }.ifEmpty { writable }
        if (own.isEmpty()) return@withContext emptyList()
        val raw = mutableListOf<String>()
        resolver.query(
            Events.CONTENT_URI, arrayOf(Events.EVENT_LOCATION),
            // Numeri (ora e id dei calendari) scritti direttamente: confronto numerico garantito, nessun testo esterno
            "${Events.EVENT_LOCATION} IS NOT NULL AND ${Events.EVENT_LOCATION} != '' AND ${Events.DELETED} = 0 AND " +
                "${Events.DTSTART} <= ${System.currentTimeMillis()} AND ${Events.CALENDAR_ID} IN (${own.joinToString(",") { it.id.toString() }})",
            null,
            "${Events.DTSTART} DESC",
        )?.use { c ->
            while (c.moveToNext()) c.getString(0)?.let { raw += it }
        }
        distinctPlaces(raw).take(max)
    }

    private fun loadReminders(eventId: Long): List<ReminderInfo> {
        val result = mutableListOf<ReminderInfo>()
        resolver.query(
            Reminders.CONTENT_URI, arrayOf(Reminders.MINUTES, Reminders.METHOD),
            "${Reminders.EVENT_ID} = ?", arrayOf(eventId.toString()),
            "${Reminders.MINUTES} ASC",
        )?.use { c ->
            while (c.moveToNext()) result += ReminderInfo(minutes = c.getInt(0), method = c.getInt(1))
        }
        return result
    }

    /*
     * SCRITTURE (piano 2.3). Ognuna restituisce un esito invece di lasciar cadere gli errori: prima un errore
     * del calendario di sistema (es. account tolto) faceva chiudere l'app, e un salvataggio non riuscito
     * passava inosservato. Evento e promemoria si scrivono in un'unica operazione ("tutto o niente"):
     * il calendario di Android la esegue in una transazione, così non resta mai un evento a metà.
     * Di un evento che esiste si scrive SOLO ciò che è cambiato rispetto all'apertura del modulo (piano 2.9): riscrivere
     * tutto cambiava il fuso degli eventi creati altrove e faceva riscrivere a Google anche le volte già modificate.
     */

    /** Crea un nuovo evento con i suoi promemoria. */
    suspend fun insertEvent(draft: EventDraft): WriteResult = write(eventId = null) {
        val ops = arrayListOf(
            ContentProviderOperation.newInsert(Events.CONTENT_URI).withValues(newEventValues(draft)).build(),
        )
        // I promemoria si agganciano all'evento appena creato (primo risultato dell'operazione)
        draft.reminders.forEach { ops += reminderInsert(it).withValueBackReference(Reminders.EVENT_ID, 0).build() }
        val results = resolver.applyBatch(CalendarContract.AUTHORITY, ops)
        if (results.firstOrNull()?.uri != null) WriteResult.DONE else WriteResult.FAILED
    }

    /**
     * Aggiorna un evento: [original] è com'era all'apertura del modulo, [draft] com'è adesso; si scrivono solo le
     * differenze. Con [recurring] cambia tutta la serie, ma non date e orari (per quelli c'è [moveSeries]); per
     * cambiare una volta sola c'è [updateOccurrence]. I promemoria non toccati restano com'erano, anche quelli via email.
     * [WriteResult.GONE] se l'evento non c'è più (es. eliminato da un altro dispositivo).
     */
    suspend fun updateEvent(eventId: Long, draft: EventDraft, original: EventDraft, recurring: Boolean): WriteResult =
        write(eventId) {
            val event = ContentUris.withAppendedId(Events.CONTENT_URI, eventId)
            val values = ContentValues().apply {
                if (draft.calendarId != original.calendarId) put(Events.CALENDAR_ID, draft.calendarId)
                putChangedTexts(draft, original)
                putChangedColor(draft, original)
                if (!recurring && draft.whenDiffers(original)) putTimes(draft, newZone = draft.allDay != original.allDay || draft.repeat != null)
            }
            // withExpectedCount(1): se l'evento non c'è, l'operazione si ferma qui e non scrive promemoria orfani
            val ops = arrayListOf(
                if (values.isEmpty) ContentProviderOperation.newAssertQuery(event).withExpectedCount(1).build()
                else ContentProviderOperation.newUpdate(event).withValues(values).withExpectedCount(1).build(),
            )
            ops += reminderChanges(eventId, draft, original)
            resolver.applyBatch(CalendarContract.AUTHORITY, ops)
            WriteResult.DONE
        }

    /**
     * Modifica SOLO la volta che comincia a [occurrenceBegin] della serie [seriesId] (piano 3.3a): Android crea un
     * evento a parte, legato alla serie, che prende il posto di quella volta; la serie non si tocca. Si mandano solo le
     * differenze tra [original] (quella volta all'apertura del modulo) e [draft]: il resto Android lo copia dalla serie,
     * promemoria compresi; se sono cambiati, le copie si sostituiscono nella stessa operazione.
     * Il calendario non si può cambiare: Android lo rifiuta per una volta sola. [onCreated] riceve il nuovo evento.
     */
    suspend fun updateOccurrence(
        seriesId: Long,
        occurrenceBegin: Long,
        draft: EventDraft,
        original: EventDraft,
        onCreated: (Long) -> Unit = {},
    ): WriteResult = write(seriesId) {
        val replaceReminders = draft.reminders != original.reminders
        val values = ContentValues().apply {
            put(Events.ORIGINAL_INSTANCE_TIME, occurrenceBegin)
            put(Events.STATUS, Events.STATUS_CONFIRMED) // senza, Android la segna "provvisoria"
            putChangedTexts(draft, original)
            putChangedColor(draft, original)
            if (draft.whenDiffers(original)) {
                val (from, to) = putStart(draft, newZone = draft.allDay != original.allDay)
                put(Events.DURATION, durationRule(from, to, draft.allDay)) // la fine la calcola Android dalla durata
            }
            if (replaceReminders) put(Events.HAS_ALARM, if (draft.reminders.isEmpty()) 0 else 1)
        }
        val ops = arrayListOf(
            ContentProviderOperation.newInsert(ContentUris.withAppendedId(Events.CONTENT_EXCEPTION_URI, seriesId)).withValues(values).build(),
        )
        if (replaceReminders) {
            // L'evento nuovo è il primo risultato dell'operazione
            ops += ContentProviderOperation.newDelete(Reminders.CONTENT_URI)
                .withSelection("${Reminders.EVENT_ID} = ?", arrayOf("")).withSelectionBackReference(0, 0).build()
            draft.reminders.forEach { ops += reminderInsert(it).withValueBackReference(Reminders.EVENT_ID, 0).build() }
        }
        val created = resolver.applyBatch(CalendarContract.AUTHORITY, ops).firstOrNull()?.uri
        if (created == null) WriteResult.FAILED
        else {
            onCreated(ContentUris.parseId(created))
            WriteResult.DONE
        }
    }

    /**
     * "Tutte le ripetizioni" con date, orari (piano 3.3b) o ripetizione (piano 3.3d) cambiati: la serie si sposta come la volta aperta nel modulo, da
     * [original] a [draft]. Se nessuna volta è mai stata toccata, o cambia solo la fine, si aggiorna la serie; altrimenti si RIFÀ, in una sola
     * operazione: le volte toccate sono legate al vecchio orario, e spostando la serie sotto di loro le eliminate
     * ricomparirebbero e le modificate resterebbero orfane. [onCreated] riceve la serie nuova, se è stata rifatta.
     */
    suspend fun moveSeries(seriesId: Long, draft: EventDraft, original: EventDraft, onCreated: (Long) -> Unit = {}): WriteResult =
        write(seriesId) {
            val row = loadSeries(seriesId)
            val move = row?.let { SeriesMove(it.times, original, draft) }
            when {
                row == null -> WriteResult.GONE
                move == null || !row.info.allowsMove(dayChanged = move.days != 0L && draft.keepsRule(original)) -> WriteResult.FAILED
                // Cambiando solo la fine i legami restano buoni, tranne quelli delle volte che finirebbero fuori (piano 3.3d)
                row.touched.isEmpty() || !draft.timesDiffer(original) && !draft.paceDiffers(original) && row.touched.none { move.isPastEnd(it.original) } -> { shiftSeries(row, move, draft, original); WriteResult.DONE }
                else -> { onCreated(rebuildSeries(row, move, draft, original)); WriteResult.DONE }
            }
        }

    /** Resta la stessa serie, con inizio, durata e regola nuovi. */
    private fun shiftSeries(row: SeriesRow, move: SeriesMove, draft: EventDraft, original: EventDraft) {
        val values = ContentValues().apply {
            if (draft.calendarId != original.calendarId) put(Events.CALENDAR_ID, draft.calendarId)
            putChangedTexts(draft, original)
            putChangedColor(draft, original)
            if (draft.timesDiffer(original)) putSeriesTimes(move, draft, excluded = emptyList()) else put(Events.RRULE, move.rule())
            if (draft.allDay != row.times.allDay) put(Events.EVENT_TIMEZONE, move.zoneName())
        }
        val event = ContentUris.withAppendedId(Events.CONTENT_URI, row.id)
        val ops = arrayListOf(ContentProviderOperation.newUpdate(event).withValues(values).withExpectedCount(1).build())
        ops += reminderChanges(row.id, draft, original)
        resolver.applyBatch(CalendarContract.AUTHORITY, ops)
    }

    /**
     * Serie con volte toccate: una serie nuova al posto della vecchia. Le volte eliminate e quelle modificate diventano giorni
     * esclusi; le modificate rinascono come eventi a sé, con i loro testi e il nuovo orario. Restituisce la serie nuova.
     */
    private fun rebuildSeries(row: SeriesRow, move: SeriesMove, draft: EventDraft, original: EventDraft): Long {
        val ops = arrayListOf<ContentProviderOperation>()
        ops.addSeries(row.look, row.touched, move, draft, original, moveOnces = draft.timesDiffer(original))
        ops += deleteSeries(row.id)
        return ContentUris.parseId(resolver.applyBatch(CalendarContract.AUTHORITY, ops).first().uri!!)
    }

    // La vecchia serie per ultima: se non c'è più, si annulla tutto. Alle sue volte toccate pensa Android.
    private fun deleteSeries(seriesId: Long) =
        ContentProviderOperation.newDelete(ContentUris.withAppendedId(Events.CONTENT_URI, seriesId)).withExpectedCount(1).build()

    /**
     * Aggiunge una serie nuova e, come eventi a sé, le sue volte modificate da sole. [moveOnces]: queste prendono il nuovo
     * orario; altrimenti tengono il loro, perché quello della serie non è cambiato.
     */
    private fun ArrayList<ContentProviderOperation>.addSeries(
        look: ContentValues, touched: List<TouchedOnce>, move: SeriesMove, draft: EventDraft, original: EventDraft, moveOnces: Boolean,
    ) {
        val sameCalendar = draft.calendarId == original.calendarId
        val duration = draft.beginEnd().let { (from, to) -> to - from }
        val seriesIndex = size
        this += ContentProviderOperation.newInsert(Events.CONTENT_URI).withValues(
            ContentValues().apply {
                putNewEvent(draft)
                putSeriesTimes(move, draft, excluded = touched.map { it.original })
                put(Events.EVENT_TIMEZONE, move.zoneName())
                putLook(look)
            },
        ).build()
        draft.reminders.forEach { this += reminderInsert(it).withValueBackReference(Reminders.EVENT_ID, seriesIndex).build() }
        touched.filterNot { it.cancelled }.forEach { once ->
            // I testi cambiati apposta per quella volta restano; gli altri seguono la serie
            fun own(mine: String, series: String, new: String) = if (mine.trim() == series.trim()) new else mine
            val texts = draft.copy(
                title = own(once.title, original.title, draft.title),
                description = own(once.description, original.description, draft.description),
                location = own(once.location, original.location, draft.location),
                // Il colore scelto vale nella tavolozza del suo account: non segue un altro calendario
                color = if (once.color == original.color || !sameCalendar) draft.color else once.color,
            )
            val allDay = if (moveOnces) draft.allDay else once.allDay
            val begin = if (moveOnces) move.moveModified(once.original, once.start, once.allDay) else once.start
            val index = size
            this += ContentProviderOperation.newInsert(Events.CONTENT_URI).withValues(
                ContentValues().apply {
                    putNewEvent(texts)
                    put(Events.ALL_DAY, if (allDay) 1 else 0)
                    put(Events.EVENT_TIMEZONE, if (moveOnces) move.zoneName() else if (allDay) "UTC" else once.zone ?: move.zoneName())
                    put(Events.DTSTART, begin)
                    put(Events.DTEND, if (moveOnces) begin + duration else once.end)
                    putLook(once.look)
                },
            ).build()
            val reminders = if (once.reminders.toSet() == original.reminders.toSet()) draft.reminders else once.reminders
            reminders.forEach { this += reminderInsert(it).withValueBackReference(Reminders.EVENT_ID, index).build() }
        }
    }

    /**
     * "Da questa in poi" (piano 3.3c): dalla volta che comincia a [begin] parte una serie nuova, con le modifiche da [original] a
     * [draft]; la vecchia finisce il giorno prima. Tutto in una sola operazione. [onCreated] riceve la serie nuova.
     */
    suspend fun splitSeries(seriesId: Long, begin: Long, draft: EventDraft, original: EventDraft, onCreated: (Long) -> Unit = {}): WriteResult =
        write(seriesId) {
            val row = loadSeries(seriesId) ?: return@write WriteResult.GONE
            val move = row.times.from(begin)?.let { SeriesMove(it, original, draft) }
            if (move == null || !row.info.allowsSplit(begin) || !row.info.allowsMove(dayChanged = move.days != 0L && draft.keepsRule(original))) return@write WriteResult.FAILED
            val ops = arrayListOf<ContentProviderOperation>()
            ops.addSeries(row.look, row.touched.filter { it.original >= begin }, move, draft, original, moveOnces = draft.timesDiffer(original))
            ops.endBefore(row, begin, original)
            onCreated(ContentUris.parseId(resolver.applyBatch(CalendarContract.AUTHORITY, ops).first().uri!!))
            WriteResult.DONE
        }

    /** Elimina le volte da [begin] in poi (piano 3.3c), comprese quelle modificate da sole. Dalla prima: tutta la serie. */
    suspend fun deleteFrom(seriesId: Long, begin: Long): WriteResult {
        val row = withContext(Dispatchers.IO) { runCatching { loadSeries(seriesId) }.getOrNull() }
        if (row != null && begin <= row.times.start) return deleteEvent(seriesId)
        return write(seriesId) {
            when {
                row == null -> WriteResult.GONE
                !row.info.allowsSplit(begin) -> WriteResult.FAILED
                else -> {
                    val event = loadEventNow(seriesId) ?: return@write WriteResult.GONE
                    val now = EventDraft(event.calendarId, event.title, event.description, event.location, event.allDay, event.start, event.end, event.reminders, color = event.ownColor)
                    resolver.applyBatch(CalendarContract.AUTHORITY, arrayListOf<ContentProviderOperation>().apply { endBefore(row, begin, now) })
                    WriteResult.DONE
                }
            }
        }
    }

    /**
     * La serie finisce il giorno prima di [begin]. Se dopo il taglio ci sono volte toccate, anche questa metà si rifà: legate a
     * giorni che la serie non ha più, resterebbero orfane (vedi [moveSeries]). [now]: la serie com'è, senza modifiche.
     */
    private fun ArrayList<ContentProviderOperation>.endBefore(row: SeriesRow, begin: Long, now: EventDraft) {
        val head = row.times.before(begin)
        if (row.touched.none { it.original >= begin }) {
            this += ContentProviderOperation.newUpdate(ContentUris.withAppendedId(Events.CONTENT_URI, row.id))
                .withValue(Events.RRULE, head.rule).withExpectedCount(1).build()
        } else {
            addSeries(row.look, row.touched.filter { it.original < begin }, SeriesMove(head, now, now), now, now, moveOnces = false)
            this += deleteSeries(row.id)
        }
    }

    private fun SeriesMove.zoneName() = if (zone == ZoneOffset.UTC) "UTC" else zone.id

    private fun ContentValues.putSeriesTimes(move: SeriesMove, draft: EventDraft, excluded: List<Long>) {
        val (from, to) = draft.beginEnd()
        put(Events.ALL_DAY, if (draft.allDay) 1 else 0)
        put(Events.DTSTART, move.start)
        putNull(Events.DTEND)
        put(Events.DURATION, durationRule(from, to, draft.allDay))
        put(Events.RRULE, move.rule())
        move.excluded(excluded)?.let { put(Events.EXDATE, it) }
    }

    private fun ContentValues.putLook(look: ContentValues) {
        for (key in LOOK) look.getAsInteger(key)?.let { put(key, it) }
    }

    private class SeriesRow(val id: Long, val times: SeriesTimes, val info: SeriesInfo, val touched: List<TouchedOnce>, val look: ContentValues)

    /** Una volta modificata o eliminata da sola: [original] è quando doveva cominciare. */
    private class TouchedOnce(
        val id: Long, val original: Long, val cancelled: Boolean, val start: Long, val end: Long, val allDay: Boolean, val zone: String?,
        val title: String, val description: String, val location: String, val look: ContentValues, val color: EventColor?,
        val reminders: List<ReminderInfo>,
    )

    private fun loadSeries(seriesId: Long): SeriesRow? {
        val projection = arrayOf(
            Events.DTSTART, Events.ALL_DAY, Events.EVENT_TIMEZONE, Events.RRULE, Events.EXDATE, Events.RDATE, Events.EXRULE,
            Events._SYNC_ID, Events.CALENDAR_ID, Events.LAST_DATE, Events.DURATION, *LOOK,
        )
        return resolver.query(ContentUris.withAppendedId(Events.CONTENT_URI, seriesId), projection, null, null, null)?.use { c ->
            if (!c.moveToFirst()) return null
            val rule = c.getString(3)?.takeIf { it.isNotBlank() } ?: return null
            val allDay = c.getInt(1) == 1
            val zone = if (allDay) ZoneOffset.UTC else runCatching { ZoneId.of(c.getString(2)) }.getOrDefault(ZoneId.systemDefault())
            val excluded = SeriesMove.parseExcluded(c.getString(4), zone)
            // LAST_DATE è la fine dell'ultima volta: tolta la durata, il suo inizio
            val last = if (c.isNull(9)) null
            else Instant.ofEpochMilli(c.getLong(9) - parseDurationMs(c.getString(10))).atZone(zone).toLocalDate()
            val times = SeriesTimes(c.getLong(0), allDay, zone, rule, excluded.orEmpty(), last)
            val touched = loadTouched(seriesId, c.getString(7), c.getLong(8))
            SeriesRow(
                id = seriesId, times = times, touched = touched, look = c.look(from = 11),
                info = SeriesInfo(
                    modified = touched.any { !it.cancelled },
                    touched = touched.isNotEmpty(),
                    guests = hasGuests(touched.map { it.id } + seriesId),
                    plain = isPlainRule(rule, times.first.toLocalDate()),
                    movable = excluded != null && times.repeat() != null && c.getString(5).isNullOrBlank() && c.getString(6).isNullOrBlank() && '\n' !in rule,
                    start = times.start,
                    onces = touched.map { SeriesOnce(it.id, it.original, modified = !it.cancelled) },
                ),
            )
        }
    }

    /** Le volte legate alla serie, sul telefono (id) o da Google (id di Google, unico solo nel suo calendario). */
    private fun loadTouched(seriesId: Long, syncId: String?, calendarId: Long): List<TouchedOnce> {
        val projection = arrayOf(
            Events._ID, Events.ORIGINAL_INSTANCE_TIME, Events.STATUS, Events.DELETED, Events.DTSTART, Events.ALL_DAY,
            Events.TITLE, Events.DESCRIPTION, Events.EVENT_LOCATION, Events.DTEND, Events.EVENT_TIMEZONE, *LOOK,
            Events.EVENT_COLOR, Events.EVENT_COLOR_KEY,
        )
        val result = mutableListOf<TouchedOnce>()
        resolver.query(
            Events.CONTENT_URI, projection,
            "(${Events.ORIGINAL_ID} = ? OR (${Events.ORIGINAL_SYNC_ID} = ? AND ${Events.CALENDAR_ID} = ?))",
            arrayOf(seriesId.toString(), syncId.orEmpty(), calendarId.toString()), null,
        )?.use { c ->
            while (c.moveToNext()) {
                if (c.isNull(1)) continue
                val cancelled = (!c.isNull(2) && c.getInt(2) == Events.STATUS_CANCELED) || c.getInt(3) == 1
                result += TouchedOnce(
                    id = c.getLong(0), original = c.getLong(1), cancelled = cancelled, start = c.getLong(4),
                    end = if (c.isNull(9)) c.getLong(4) else c.getLong(9), allDay = c.getInt(5) == 1, zone = c.getString(10),
                    title = c.getString(6).orEmpty(), description = c.getString(7).orEmpty(), location = c.getString(8).orEmpty(),
                    look = c.look(from = 11), color = c.eventColor(from = 11 + LOOK.size), reminders = if (cancelled) emptyList() else loadReminders(c.getLong(0)),
                )
            }
        }
        return result
    }

    private fun Cursor.look(from: Int) = ContentValues().apply {
        LOOK.forEachIndexed { i, key -> if (!isNull(from + i)) put(key, getString(from + i)) }
    }

    /** Colore proprio dell'evento, dalle colonne EVENT_COLOR ed EVENT_COLOR_KEY; null = quello del calendario. */
    private fun Cursor.eventColor(from: Int): EventColor? =
        if (isNull(from)) null else EventColor(getString(from + 1)?.takeIf { it.isNotEmpty() }, getInt(from))

    /** true se uno di questi eventi ha altre persone oltre all'utente. */
    private fun hasGuests(eventIds: List<Long>): Boolean {
        val people = mutableMapOf<Long, Int>()
        resolver.query(
            Attendees.CONTENT_URI, arrayOf(Attendees.EVENT_ID), "${Attendees.EVENT_ID} IN (${eventIds.joinToString(",")})", null, null,
        )?.use { c -> while (c.moveToNext()) people.merge(c.getLong(0), 1, Int::plus) }
        return people.values.any { it > 1 }
    }

    /**
     * Elimina l'evento (se ricorrente: tutta la serie). [WriteResult.GONE] se era già sparito.
     * Una volta già modificata da sola si ANNULLA invece di cancellarla: cancellandola prima della sincronizzazione,
     * Android rimetterebbe al suo posto quella originale della serie.
     */
    suspend fun deleteEvent(eventId: Long): WriteResult = write(eventId) {
        val event = ContentUris.withAppendedId(Events.CONTENT_URI, eventId)
        val rows = if (isException(eventId)) {
            resolver.update(event, ContentValues().apply { put(Events.STATUS, Events.STATUS_CANCELED) }, null, null)
        } else resolver.delete(event, null, null)
        if (rows > 0) WriteResult.DONE else if (exists(eventId)) WriteResult.FAILED else WriteResult.GONE
    }

    /** Elimina una sola occorrenza di un evento ricorrente creando un'"eccezione" annullata. */
    suspend fun deleteOccurrence(eventId: Long, occurrenceBegin: Long): WriteResult = write(eventId) {
        val values = ContentValues().apply {
            put(Events.ORIGINAL_INSTANCE_TIME, occurrenceBegin)
            put(Events.STATUS, Events.STATUS_CANCELED)
        }
        val uri = ContentUris.withAppendedId(Events.CONTENT_EXCEPTION_URI, eventId)
        if (resolver.insert(uri, values) != null) WriteResult.DONE
        else if (exists(eventId)) WriteResult.FAILED else WriteResult.GONE
    }

    /** Operazioni per i promemoria di un evento che esiste; nessuna se non sono cambiati. */
    private fun reminderChanges(eventId: Long, draft: EventDraft, original: EventDraft): List<ContentProviderOperation> = buildList {
        if (draft.reminders == original.reminders) return@buildList
        add(
            ContentProviderOperation.newDelete(Reminders.CONTENT_URI)
                .withSelection("${Reminders.EVENT_ID} = ?", arrayOf(eventId.toString())).build(),
        )
        draft.reminders.forEach { add(reminderInsert(it).withValue(Reminders.EVENT_ID, eventId).build()) }
        if (draft.reminders.isEmpty()) {
            val event = ContentUris.withAppendedId(Events.CONTENT_URI, eventId)
            add(ContentProviderOperation.newUpdate(event).withValue(Events.HAS_ALARM, 0).build())
        }
    }

    /** Il promemoria conserva il suo modo di avvisare: quelli via email restano email (piano 3.1). */
    private fun reminderInsert(reminder: ReminderInfo): ContentProviderOperation.Builder =
        ContentProviderOperation.newInsert(Reminders.CONTENT_URI)
            .withValue(Reminders.MINUTES, reminder.minutes)
            .withValue(Reminders.METHOD, reminder.method)

    /** true se è una volta di una serie modificata da sola (legata alla serie sul telefono o da Google). */
    private fun isException(eventId: Long): Boolean =
        resolver.query(
            ContentUris.withAppendedId(Events.CONTENT_URI, eventId),
            arrayOf(Events.ORIGINAL_ID, Events.ORIGINAL_SYNC_ID), null, null, null,
        )?.use { it.moveToFirst() && (!it.getString(0).isNullOrBlank() || !it.getString(1).isNullOrBlank()) } ?: false

    /** true se l'evento c'è ancora (gli eliminati restano marcati DELETED finché non si sincronizzano). */
    private fun exists(eventId: Long): Boolean =
        resolver.query(
            Events.CONTENT_URI, arrayOf(Events._ID),
            "${Events._ID} = ? AND ${Events.DELETED} = 0", arrayOf(eventId.toString()), null,
        )?.use { it.count > 0 } ?: false

    /**
     * Esegue una scrittura in sottofondo raccogliendo qualunque errore: se l'evento [eventId] non c'è più
     * l'esito è [WriteResult.GONE], altrimenti [WriteResult.FAILED].
     */
    private suspend fun write(eventId: Long?, block: () -> WriteResult): WriteResult = withContext(Dispatchers.IO) {
        try {
            block()
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.w(TAG, "Scrittura nel calendario non riuscita", e)
            val gone = eventId != null && runCatching { !exists(eventId) }.getOrDefault(false)
            if (gone) WriteResult.GONE else WriteResult.FAILED
        }
    }

    /** Tutti i dati di un evento nuovo, con quelli che scrive sempre anche il calendario di Android (piano 2.9). */
    private fun newEventValues(draft: EventDraft) = ContentValues().apply {
        putNewEvent(draft)
        putTimes(draft, newZone = true)
    }

    /** Tutto di un evento nuovo, tranne quando. */
    private fun ContentValues.putNewEvent(draft: EventDraft) {
        put(Events.CALENDAR_ID, draft.calendarId)
        put(Events.TITLE, draft.title.trim())
        put(Events.DESCRIPTION, draft.description.trim())
        put(Events.EVENT_LOCATION, draft.location.trim())
        put(Events.STATUS, Events.STATUS_CONFIRMED)
        put(Events.HAS_ATTENDEE_DATA, 1) // l'elenco degli invitati (vuoto) è completo
        if (draft.color != null) putColor(draft.color)
    }

    /**
     * Codice e colore insieme (piano 3.4): Android ricava il colore dal codice nelle modifiche, ma non quando crea una volta
     * modificata da sola; e per tornare al colore del calendario vanno azzerati tutti e due.
     */
    private fun ContentValues.putColor(color: EventColor?) {
        put(Events.EVENT_COLOR_KEY, color?.key)
        put(Events.EVENT_COLOR, color?.color)
    }

    private fun ContentValues.putChangedColor(draft: EventDraft, original: EventDraft) {
        if (draft.color != original.color) putColor(draft.color)
    }

    /** Solo i testi cambiati rispetto a [original]. */
    private fun ContentValues.putChangedTexts(draft: EventDraft, original: EventDraft) {
        if (draft.title.trim() != original.title.trim()) put(Events.TITLE, draft.title.trim())
        if (draft.description.trim() != original.description.trim()) put(Events.DESCRIPTION, draft.description.trim())
        if (draft.location.trim() != original.location.trim()) put(Events.EVENT_LOCATION, draft.location.trim())
    }

    /** true se è cambiato quando: data, orari, "Tutto il giorno" o ripetizione. */
    private fun EventDraft.whenDiffers(original: EventDraft) = timesDiffer(original) || repeat != original.repeat

    /** Inizio, fine (o durata) e ripetizione; per [newZone] vedi [putStart]. */
    private fun ContentValues.putTimes(draft: EventDraft, newZone: Boolean) {
        val (from, to) = putStart(draft, newZone)
        val repeat = draft.repeat
        if (repeat == null) put(Events.DTEND, to)
        else {
            // Regola di Android: un evento che si ripete ha la durata al posto della fine (piano 3.2)
            putNull(Events.DTEND)
            put(Events.DURATION, durationRule(from, to, draft.allDay))
            put(Events.RRULE, repeat.toRule(draft.allDay))
        }
    }

    /**
     * Inizio e "tutto il giorno"; restituisce inizio e fine in millisecondi (vedi [EventDraft.beginEnd]). Il fuso si scrive
     * solo se [newZone]: spostando un evento creato in un altro fuso (es. un volo) resta il suo (piano 2.9).
     */
    private fun ContentValues.putStart(draft: EventDraft, newZone: Boolean): Pair<Long, Long> = draft.beginEnd().also { (from, _) ->
        put(Events.ALL_DAY, if (draft.allDay) 1 else 0)
        if (newZone) put(Events.EVENT_TIMEZONE, if (draft.allDay) "UTC" else ZoneId.systemDefault().id)
        put(Events.DTSTART, from)
    }

    private fun durationRule(from: Long, to: Long, allDay: Boolean): String =
        if (allDay) "P${(to - from) / DAY_MS}D" else "PT${(to - from) / 1000}S"

    companion object {
        private const val TAG = "CalendarRepository"

        /** Disponibilità e riservatezza di un evento, da conservare rifacendo una serie. */
        private val LOOK = arrayOf(Events.AVAILABILITY, Events.ACCESS_LEVEL)

        /** Luoghi diversi tenuti in memoria per i suggerimenti: bastano e avanzano per filtrarli a ogni lettera. */
        const val MAX_PLACES = 300

        /** Interpreta le durate RFC 5545 usate da Android (es. "P1D", "PT3600S", "P1W"). */
        fun parseDurationMs(value: String?): Long {
            if (value.isNullOrBlank()) return 0
            val match = Regex("""([+-])?P(?:(\d+)W)?(?:(\d+)D)?(?:T(?:(\d+)H)?(?:(\d+)M)?(?:(\d+)S)?)?""")
                .matchEntire(value.trim()) ?: return 0
            val g = match.groupValues
            fun n(i: Int) = g[i].toLongOrNull() ?: 0L
            val seconds = n(2) * 7 * 86400 + n(3) * 86400 + n(4) * 3600 + n(5) * 60 + n(6)
            return (if (g[1] == "-") -seconds else seconds) * 1000
        }
    }
}
