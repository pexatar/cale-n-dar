package it.progetti.calendario.ui

import android.content.Context
import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import it.progetti.calendario.data.EventInstance
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Un'eliminazione confermata ma non ancora scritta nel calendario (piano 2.4). [occurrenceBegin]: solo quella
 * volta di un evento ricorrente ("Solo questa volta"), o da quella in poi se [onwards] (piano 3.3c); null = tutto l'evento.
 * [others]: eventi delle volte modificate da sole che spariscono insieme alla serie.
 */
data class PendingDeletion(
    val eventId: Long,
    val occurrenceBegin: Long?,
    val onwards: Boolean = false,
    val others: Set<Long> = emptySet(),
)

/** true se l'occorrenza è nascosta perché in attesa di eliminazione. */
fun PendingDeletion.hides(instance: EventInstance): Boolean =
    instance.eventId in others || instance.eventId == eventId &&
        (occurrenceBegin == null || instance.begin == occurrenceBegin || onwards && instance.begin > occurrenceBegin)

/**
 * Le REGOLE di "Annulla" dopo un'eliminazione (piano 2.4), separate dal cronometro per poterle provare:
 * l'evento sparisce subito dalle schermate ma nel calendario non si tocca nulla finché c'è la barra con ANNULLA;
 * così ANNULLA lo rimette esattamente com'era (non lo ricrea: non è mai stato cancellato).
 * - [schedule]: nuova eliminazione in attesa; se ce n'era già una, quella si scrive subito.
 * - [tick]: un puntino si spegne; all'ultimo l'eliminazione si scrive ([commit]).
 * - [undo]: ANNULLA, non si scrive nulla.
 * - [commitNow]: si scrive subito (es. l'app va in secondo piano).
 */
class DeletionQueue(private val commit: (PendingDeletion) -> Unit) {

    private val _pending = MutableStateFlow<PendingDeletion?>(null)
    val pending: StateFlow<PendingDeletion?> get() = _pending

    /** Puntini ancora accesi nella barra (da [DOTS] a 1). */
    var dotsLeft by mutableIntStateOf(0)
        private set

    fun schedule(deletion: PendingDeletion) {
        commitNow()
        _pending.value = deletion
        dotsLeft = DOTS
    }

    /** Un passo del conto alla rovescia. Restituisce true se l'attesa continua. */
    fun tick(): Boolean {
        if (_pending.value == null) return false
        dotsLeft--
        if (dotsLeft <= 0) commitNow()
        return _pending.value != null
    }

    fun undo() {
        _pending.value = null
        dotsLeft = 0
    }

    fun commitNow() {
        val deletion = _pending.value ?: return
        _pending.value = null
        dotsLeft = 0
        commit(deletion)
    }

    companion object {
        /** Puntini del conto alla rovescia: uno per passo (di norma un secondo, di più con TalkBack). */
        const val DOTS = 5

        /** Durata della barra ANNULLA senza TalkBack. */
        const val UNDO_MS = 5_000

        /**
         * Durata di ogni puntino: [UNDO_MS] in tutto, oppure il tempo più lungo che Android consiglia per i messaggi
         * con un'azione (es. con TalkBack o con l'impostazione "Tempo per intervenire").
         */
        fun stepMs(context: Context): Long {
            val manager = context.getSystemService(AccessibilityManager::class.java)
            val total = manager?.getRecommendedTimeoutMillis(
                UNDO_MS, AccessibilityManager.FLAG_CONTENT_TEXT or AccessibilityManager.FLAG_CONTENT_CONTROLS,
            ) ?: UNDO_MS
            return total.toLong() / DOTS
        }
    }
}
