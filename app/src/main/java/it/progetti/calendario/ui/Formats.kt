package it.progetti.calendario.ui

import android.content.Context
import android.content.res.Resources
import android.icu.util.ULocale
import android.provider.CalendarContract.Reminders
import android.text.format.DateFormat
import androidx.core.text.util.LocalePreferences
import android.icu.util.Calendar as IcuCalendar
import it.progetti.calendario.R
import it.progetti.calendario.data.CalendarInfo
import it.progetti.calendario.data.EventColor
import it.progetti.calendario.data.EventInstance
import it.progetti.calendario.data.ReminderInfo
import it.progetti.calendario.data.Repeat
import it.progetti.calendario.data.RepeatFreq
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.format.TextStyle
import java.time.temporal.ChronoUnit
import java.time.temporal.WeekFields
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/*
 * Lingua e formati seguono il telefono (bibbia §10): lingua dell'app (o del sistema), primo giorno
 * della settimana della zona, orologio a 12 o 24 ore. Si leggono a ogni uso: se l'utente cambia
 * lingua o formato, l'app si adegua senza riavvii.
 */

/** Lingua attuale dell'app. */
val AppLocale: Locale get() = Locale.getDefault()

/** Primo giorno e numerazione delle settimane del telefono (vedi [AppClock.update]). */
val AppWeekFields: WeekFields get() = AppClock.weekFields

/**
 * Formati del telefono che dipendono dalle sue impostazioni, non dalla lingua dell'app: orologio a
 * 12/24 ore e settimana. Li legge chi ha un Context ([update]: all'avvio, al ritorno nell'app, nei widget).
 * Prima del primo [update] valgono i formati italiani (24 ore, settimana ISO dal lunedì).
 */
object AppClock {
    @Volatile
    var is24Hour: Boolean = true
        private set

    @Volatile
    var weekFields: WeekFields = WeekFields.ISO
        private set

    /**
     * Lingua per il calendarietto di Android (DatePicker): la lingua dell'app con il PAESE del telefono
     * e il primo giorno scelto, perché il calendarietto ricava dalla lingua il primo giorno della settimana
     * (con il solo "it" partirebbe di domenica, come succedeva all'app prima della 1.0.22).
     */
    @Volatile
    var pickerLocale: Locale = Locale.ITALY
        private set

    fun update(context: Context) {
        is24Hour = DateFormat.is24HourFormat(context)
        // La settimana dipende dal PAESE del telefono, non dalla lingua dell'app: scegliendo l'italiano
        // solo per cale(N)dar la lingua arriva senza paese ("it") e la settimana partirebbe di domenica.
        val system = Resources.getSystem().configuration.locales[0]
        // Senza paese anche Android risponde "domenica": completo con il paese tipico ("it" → Italia).
        // Se il paese c'è, lo tengo com'è: conserva la scelta delle impostazioni regionali (Android 14+).
        val regional = if (system.country.isNotEmpty()) system
        else ULocale.addLikelySubtags(ULocale.forLocale(system)).toLocale()
        val first = FIRST_DAYS[LocalePreferences.getFirstDayOfWeek(regional)] ?: DayOfWeek.MONDAY
        val minimalDays = IcuCalendar.getInstance(ULocale.forLocale(regional)).minimalDaysInFirstWeek
        weekFields = WeekFields.of(first, minimalDays)
        pickerLocale = Locale.Builder().setLanguage(AppLocale.language).apply {
            if (regional.country.isNotEmpty()) setRegion(regional.country)
            // "fw" = primo giorno della settimana (estensione Unicode), es. "mon"
            setUnicodeLocaleKeyword("fw", first.name.take(3).lowercase(Locale.ROOT))
        }.build()
    }

    /** Primo giorno scelto nelle impostazioni regionali (Android 14+) o tipico del paese. */
    private val FIRST_DAYS = mapOf(
        LocalePreferences.FirstDayOfWeek.MONDAY to DayOfWeek.MONDAY,
        LocalePreferences.FirstDayOfWeek.TUESDAY to DayOfWeek.TUESDAY,
        LocalePreferences.FirstDayOfWeek.WEDNESDAY to DayOfWeek.WEDNESDAY,
        LocalePreferences.FirstDayOfWeek.THURSDAY to DayOfWeek.THURSDAY,
        LocalePreferences.FirstDayOfWeek.FRIDAY to DayOfWeek.FRIDAY,
        LocalePreferences.FirstDayOfWeek.SATURDAY to DayOfWeek.SATURDAY,
        LocalePreferences.FirstDayOfWeek.SUNDAY to DayOfWeek.SUNDAY,
    )
}

/** Formattatori creati una volta per lingua (e per formato dell'ora). */
private val formatters = ConcurrentHashMap<String, DateTimeFormatter>()

private fun formatter(key: String, make: (Locale) -> DateTimeFormatter): DateTimeFormatter =
    formatters.getOrPut("$key|${AppLocale.toLanguageTag()}") { make(AppLocale) }

/** Ora breve: "14:30" oppure "2:30 PM", secondo le impostazioni del telefono. */
val TimeFormat: DateTimeFormatter
    get() = if (AppClock.is24Hour) formatter("time24") { DateTimeFormatter.ofPattern("HH:mm", it) }
    else formatter("time12") { DateTimeFormatter.ofPattern("h:mm a", it) }

/** Ora piena per le etichette della griglia oraria: "14" oppure "2 PM". */
fun hourLabel(hour: Int): String =
    if (AppClock.is24Hour) "%02d".format(AppLocale, hour)
    else formatter("hour12") { DateTimeFormatter.ofPattern("h a", it) }.format(LocalTime.of(hour, 0))

fun String.capitalized() = replaceFirstChar { it.titlecase(AppLocale) }

fun YearMonth.monthName(): String = formatter("month") { DateTimeFormatter.ofPattern("LLLL", it) }.format(this)

/** Data completa nella forma della lingua, es. "Giovedì 17 dicembre 2026" / "Thursday, December 17, 2026". */
fun LocalDate.longLabel(): String =
    formatter("long") { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(it) }.format(this).capitalized()

/**
 * Data completa DENTRO una frase (piano 2.6): come [longLabel] ma senza maiuscola iniziale, perché in italiano il giorno
 * a metà frase è minuscolo: "da venerdì 18 dicembre 2026". In inglese resta "Friday, December 18, 2026".
 */
fun LocalDate.longLabelInSentence(): String =
    formatter("long") { DateTimeFormatter.ofLocalizedDate(FormatStyle.FULL).withLocale(it) }.format(this)

/** Come [longLabelInSentence] ma senza anno: "venerdì 18 dicembre" / "Friday, December 18". */
fun LocalDate.weekdayDayMonthInSentence(): String =
    formatter("weekdayDayMonth") { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(it, "EEEEdMMMM"), it) }
        .format(this)

/** Nome del giorno dentro una frase: "sabato" / "Saturday". */
fun LocalDate.weekdayInSentence(): String = dayOfWeek.fullName()

/** Data senza giorno della settimana, da usare dentro una frase: "17 dicembre 2031" / "December 17, 2031". */
fun LocalDate.dateLabel(): String =
    formatter("date") { DateTimeFormatter.ofLocalizedDate(FormatStyle.LONG).withLocale(it) }.format(this)

/**
 * [dateLabel] dopo un articolo: il primo del mese è "1º" dove la data comincia con il numero ("il 1º gennaio 2028");
 * in inglese ("January 1, 2028") resta com'è (piano 2.6).
 */
fun LocalDate.dateInSentence(res: Resources): String =
    dateLabel().let { if (dayOfMonth == 1 && it.startsWith("1 ")) res.getString(R.string.day_first) + it.drop(1) else it }

/** Davanti a 8 e 11 l'articolo italiano si elide: "l'8", "all'11" (le frasi elise stanno nei testi). */
val LocalDate.elidesArticle: Boolean get() = dayOfMonth == 8 || dayOfMonth == 11

/** Data media nella forma della lingua, es. "Gio 17 dic 2026" / "Thu, Dec 17, 2026". */
fun LocalDate.mediumLabel(): String =
    formatter("medium") { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(it, "EEEdMMMyyyy"), it) }
        .format(this).capitalized()

/** Data breve senza anno, es. "Gio 17 dic" / "Thu, Dec 17" (sotto gli orari del modulo). */
fun LocalDate.shortLabel(): String =
    formatter("short") { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(it, "EEEdMMM"), it) }
        .format(this).capitalized()

/** Giorno e mese, es. "17 dic" / "Dec 17" (a puntini nel modulo, per gli eventi di tutto il giorno). */
fun LocalDate.dayMonthLabel(): String =
    formatter("dayMonth") { DateTimeFormatter.ofPattern(DateFormat.getBestDateTimePattern(it, "dMMM"), it) }.format(this)

fun DayOfWeek.shortName(): String = getDisplayName(TextStyle.SHORT, AppLocale).removeSuffix(".")
fun DayOfWeek.fullName(): String = getDisplayName(TextStyle.FULL, AppLocale)

fun LocalDate.startOfWeek(): LocalDate = with(AppWeekFields.dayOfWeek(), 1)
fun LocalDate.weekNumber(): Int = get(AppWeekFields.weekOfWeekBasedYear())

/** Primo e ultimo giorno mostrati nella griglia di un mese (settimane intere). */
fun YearMonth.gridRange(): ClosedRange<LocalDate> {
    val first = atDay(1).startOfWeek()
    val last = atEndOfMonth().startOfWeek().plusDays(6)
    return first..last
}

fun YearMonth.weeksInGrid(): Int {
    val r = gridRange()
    return (ChronoUnit.DAYS.between(r.start, r.endInclusive).toInt() + 1) / 7
}

private const val MINUTES_PER_HOUR = 60
private const val MINUTES_PER_DAY = 1440

/** Testo di un promemoria, es. "10 minuti prima"; null = nessun promemoria. */
fun reminderLabel(res: Resources, minutes: Int?): String = when {
    minutes == null -> res.getString(R.string.reminder_none)
    minutes == 0 -> res.getString(R.string.reminder_at_start)
    minutes % MINUTES_PER_DAY == 0 ->
        (minutes / MINUTES_PER_DAY).let { res.getQuantityString(R.plurals.reminder_days_before, it, it) }
    minutes % MINUTES_PER_HOUR == 0 ->
        (minutes / MINUTES_PER_HOUR).let { res.getQuantityString(R.plurals.reminder_hours_before, it, it) }
    else -> res.getQuantityString(R.plurals.reminder_minutes_before, minutes, minutes)
}

/** Un testo per ciascun promemoria; quelli via email lo dicono, perché non arrivano come notifica. */
fun remindersLabels(res: Resources, reminders: List<ReminderInfo>): List<String> =
    if (reminders.isEmpty()) listOf(reminderLabel(res, null))
    else reminders.map {
        val label = reminderLabel(res, it.minutes)
        if (it.method == Reminders.METHOD_EMAIL) res.getString(R.string.reminder_by_email, label) else label
    }

/** I nomi che Google dà ai suoi colori degli eventi, in ordine di codice (da "1" a "11"). */
private val GOOGLE_COLOR_NAMES = listOf(
    R.string.color_lavender, R.string.color_sage, R.string.color_grape, R.string.color_flamingo, R.string.color_banana,
    R.string.color_tangerine, R.string.color_peacock, R.string.color_graphite, R.string.color_blueberry, R.string.color_basil,
    R.string.color_tomato,
)

/** Nome del colore di un evento (piano 3.4); [color] null = quello del calendario. */
fun eventColorName(res: Resources, color: EventColor?, calendar: CalendarInfo): String {
    if (color == null) return res.getString(R.string.color_calendar)
    GOOGLE_COLOR_NAMES.getOrNull((color.key?.toIntOrNull() ?: 0) - 1)?.let { if (calendar.isGoogle) return res.getString(it) }
    val position = calendar.eventColors.indexOfFirst { it.key == color.key }
    return if (position < 0) res.getString(R.string.color_custom) else res.getString(R.string.color_number, position + 1)
}

/** "Ogni settimana", "Ogni mese"… (piano 3.2, scelte del modulo). */
fun repeatLabel(res: Resources, freq: RepeatFreq, interval: Int = 1): String = res.getQuantityString(
    when (freq) {
        RepeatFreq.DAILY -> R.plurals.recurrence_days
        RepeatFreq.WEEKLY -> R.plurals.recurrence_weeks
        RepeatFreq.MONTHLY -> R.plurals.recurrence_months
        RepeatFreq.YEARLY -> R.plurals.recurrence_years
    },
    interval, interval,
)

/** "lun, mer" se la regola elenca più giorni della settimana; "giorni precisi" per le altre particolari; null se non serve dirlo. */
private fun preciseDays(res: Resources, parts: Map<String, String>): String? {
    val days = parts["BYDAY"]?.split(',').orEmpty()
    val weekdays = days.mapNotNull { code -> DayOfWeek.entries.firstOrNull { it.name.take(2) == code } }
    val single = parts.filterKeys { it.startsWith("BY") }.values.all { ',' !in it }
    return when {
        days.size > 1 && weekdays.size == days.size -> weekdays.joinToString(", ") { it.shortName() }
        single && weekdays.size == days.size && "BYSETPOS" !in parts -> null
        else -> res.getString(R.string.recurrence_precise)
    }
}

/**
 * Descrizione delle regole di ripetizione più comuni (RFC 5545), es. "Ogni 2 settimane, 5 volte" oppure
 * "Ogni settimana, fino al 20 marzo 2027" (piano 3.2: prima la data di fine non si vedeva).
 */
fun describeRecurrence(res: Resources, rule: String, allDay: Boolean = false): String {
    val parts = rule.split(';').mapNotNull {
        val kv = it.split('=', limit = 2)
        if (kv.size == 2) kv[0].uppercase() to kv[1] else null
    }.toMap()
    val interval = parts["INTERVAL"]?.toIntOrNull() ?: 1
    val pace = RepeatFreq.entries.firstOrNull { it.name == parts["FREQ"] }?.let { repeatLabel(res, it, interval) }
        ?: res.getString(R.string.recurrence_generic)
    val base = preciseDays(res, parts)?.let { res.getString(R.string.recurrence_on_days, pace, it) } ?: pace
    Repeat.parseUntil(parts["UNTIL"], allDay)?.let { until ->
        return res.getString(if (until.elidesArticle) R.string.recurrence_until_elided else R.string.recurrence_until, base, until.dateInSentence(res))
    }
    val count = parts["COUNT"]?.toIntOrNull() ?: return base
    return res.getQuantityString(R.plurals.recurrence_count, count, base, count)
}

/** Testo dell'orario di un evento visto da un certo giorno, es. "10:30 – 11:30". */
fun EventInstance.timeLabel(res: Resources, day: LocalDate): String {
    if (allDay) return res.getString(R.string.time_all_day)
    val start = startLocal()
    val end = endLocal()
    val startsToday = start.toLocalDate() == day
    val endsToday = end.toLocalDate() == day || (end.toLocalDate() == day.plusDays(1) && end.toLocalTime().toSecondOfDay() == 0)
    return when {
        // Piano 2.7: un evento breve che passa la mezzanotte, nel suo primo giorno, si legge per intero ("23:30 – 00:30")
        startsToday && (endsToday || crossesMidnightBriefly()) ->
            res.getString(R.string.time_range, TimeFormat.format(start), TimeFormat.format(end))
        startsToday -> res.getString(R.string.time_from, TimeFormat.format(start))
        endsToday -> res.getString(R.string.time_until, TimeFormat.format(end))
        else -> res.getString(R.string.time_all_day)
    }
}
