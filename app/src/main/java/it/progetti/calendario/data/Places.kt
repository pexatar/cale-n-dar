package it.progetti.calendario.data

import android.content.Context
import android.location.Address
import android.location.Geocoder
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import java.text.Normalizer
import java.util.Locale
import kotlin.coroutines.resume

/** Testo per confronti "alla buona": minuscolo e senza accenti ("Città" = "citta"). */
private fun String.plain(): String =
    Normalizer.normalize(lowercase(Locale.ROOT), Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")

/**
 * Luoghi già usati che corrispondono a [query]: prima quelli che INIZIANO con il testo scritto,
 * poi quelli che lo contengono; senza maiuscole né accenti; escluso il testo identico; al massimo [max].
 * [places] arriva già dal più recente al più vecchio, senza doppioni. Funzione "pura": si collauda.
 */
fun filterPlaces(places: List<String>, query: String, max: Int): List<String> {
    val q = query.trim().plain()
    if (q.isEmpty()) return emptyList()
    val candidates = places.filter { it.plain() != q }
    val starting = candidates.filter { it.plain().startsWith(q) }
    val containing = candidates.filter { !it.plain().startsWith(q) && it.plain().contains(q) }
    return (starting + containing).take(max)
}

/**
 * Luoghi già usati da proporre sotto il campo, dal più recente: a campo VUOTO i primi [maxRecent]
 * (i "recenti", senza scrivere niente); mentre l'utente scrive ([typing]) quelli che corrispondono al
 * testo ([filterPlaces], al massimo [maxMatching]); con un luogo già scritto e non toccato, nessuno.
 */
fun suggestedPlaces(places: List<String>, query: String, typing: Boolean, maxRecent: Int, maxMatching: Int): List<String> = when {
    query.isBlank() -> places.take(maxRecent)
    typing -> filterPlaces(places, query, maxMatching)
    else -> emptyList()
}

/**
 * Memoria dei luoghi salvati con l'app: [place] va in cima, senza doppioni (vince la nuova scrittura),
 * al massimo [max]. Un luogo vuoto non cambia nulla. Funzione "pura": si collauda.
 */
fun pushRecentPlace(saved: List<String>, place: String, max: Int): List<String> =
    if (place.isBlank()) saved else distinctPlaces(listOf(place) + saved).take(max)

/** Toglie i doppioni senza badare a maiuscole e spazi, tenendo la prima scrittura (la più recente). */
fun distinctPlaces(places: List<String>): List<String> {
    val seen = HashSet<String>()
    return places.map { it.trim() }.filter { it.isNotEmpty() && seen.add(it.plain()) }
}

/**
 * Indirizzi da proporre sotto i luoghi già usati: senza doppioni e senza quelli uguali al testo scritto
 * o a un luogo già in elenco ([shown]), sempre senza badare a maiuscole e accenti; al massimo [max].
 * Funzione "pura": si collauda.
 */
fun otherAddresses(addresses: List<String>, query: String, shown: List<String>, max: Int): List<String> {
    val excluded = (shown + query).map { it.trim().plain() }.toSet()
    return distinctPlaces(addresses).filter { it.plain() !in excluded }.take(max)
}

/**
 * Indirizzi dal servizio di Android (Geocoder): gratuito, senza account. La ricerca la fa il sistema
 * per conto dell'app. Se il servizio manca, va in errore o non risponde in tempo: nessun indirizzo.
 */
class PlaceGeocoder(context: Context) {
    private val appContext = context.applicationContext

    suspend fun addresses(query: String, max: Int, locale: Locale): List<String> {
        if (!Geocoder.isPresent()) return emptyList()
        return withTimeoutOrNull(GEOCODER_TIMEOUT_MS) {
            suspendCancellableCoroutine { cont ->
                Geocoder(appContext, locale).getFromLocationName(query, max, object : Geocoder.GeocodeListener {
                    override fun onGeocode(addresses: MutableList<Address>) {
                        if (cont.isActive) cont.resume(addresses.mapNotNull { it.getAddressLine(0) }.distinct())
                    }

                    override fun onError(errorMessage: String?) {
                        if (cont.isActive) cont.resume(emptyList())
                    }
                })
            }
        } ?: emptyList()
    }

    private companion object {
        const val GEOCODER_TIMEOUT_MS = 4_000L
    }
}
