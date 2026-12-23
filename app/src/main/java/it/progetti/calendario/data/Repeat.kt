package it.progetti.calendario.data

import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter

/** Ogni quanto si ripete un evento creato nel modulo (piano 3.2). I nomi sono quelli delle regole RFC 5545. */
enum class RepeatFreq { DAILY, WEEKLY, MONTHLY, YEARLY }

/**
 * Ripetizione nel modulo: [until] è l'ultimo giorno possibile, compreso; null = per sempre, o [count] volte.
 * [base]: di una serie che esiste già, la sua regola (senza la fine) se è una che il modulo non sa creare, come "ogni 2
 * settimane"; si conserva parola per parola finché non si sceglie una voce del menu (piano 3.3d).
 */
data class Repeat(val freq: RepeatFreq, val until: LocalDate? = null, val count: Int? = null, val base: String? = null) : java.io.Serializable {

    /**
     * Regola RFC 5545, quella che capiscono Android e Google. La fine degli eventi con orario va scritta in ora UTC
     * (l'ultimo istante del giorno nel fuso [zone]); quella degli eventi di tutto il giorno è solo una data.
     */
    fun toRule(allDay: Boolean, zone: ZoneId = ZoneId.systemDefault()): String {
        val rule = base ?: "FREQ=$freq"
        val end = until ?: return if (count != null) "$rule;COUNT=$count" else rule
        val text = if (allDay) DATE.format(end)
        else UTC_TIME.format(end.atTime(23, 59, 59).atZone(zone).withZoneSameInstant(ZoneOffset.UTC))
        return "$rule;UNTIL=$text"
    }

    companion object {
        private val DATE = DateTimeFormatter.BASIC_ISO_DATE
        private val UTC_TIME = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
        private val LOCAL_TIME = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss")

        /** Ultimo giorno scritto in una regola (parte UNTIL), visto dal telefono; null se manca o non si capisce. */
        fun parseUntil(value: String?, allDay: Boolean, zone: ZoneId = ZoneId.systemDefault()): LocalDate? = runCatching {
            when {
                value == null -> null
                value.length == 8 -> LocalDate.parse(value, DATE)
                value.endsWith("Z") -> {
                    val instant: Instant = LocalDateTime.parse(value, UTC_TIME).toInstant(ZoneOffset.UTC)
                    instant.atZone(if (allDay) ZoneOffset.UTC else zone).toLocalDate()
                }
                else -> LocalDateTime.parse(value, LOCAL_TIME).toLocalDate()
            }
        }.getOrNull()
    }
}
