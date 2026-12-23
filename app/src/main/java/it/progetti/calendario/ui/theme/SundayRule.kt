package it.progetti.calendario.ui.theme

import java.time.DayOfWeek

/**
 * REGOLA DELLA DOMENICA (bibbia §1, piano 1.1; variante B scelta dall'utente il 18/12/2026 tra tre anteprime):
 * è rossa SOLO l'iniziale (o il nome) della domenica nell'intestazione delle colonne — Mese, Settimana, Anno,
 * widget Mese. I numeri dei giorni non sono mai rossi: restano leggibili e mostrano gli impegni come gli altri.
 * Negli elenchi (Agenda, ricerca, widget Agenda) la domenica non è segnata: lì il rosso vuol già dire OGGI.
 * Unica eccezione nota: il calendarietto di Android usa un solo colore per tutte le iniziali.
 * Prima la regola era decisa in 6 punti diversi, in 4 modi diversi.
 */
internal object SundayRule {
    /** Iniziale o nome del giorno nell'intestazione delle colonne: rossa se è domenica. */
    fun redHeader(day: DayOfWeek): Boolean = day == DayOfWeek.SUNDAY
}
