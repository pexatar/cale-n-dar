package it.progetti.calendario.ui.event

import android.text.SpannableString
import android.text.Spanned
import android.text.style.URLSpan
import android.text.util.Linkify
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.LinkInteractionListener
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.core.text.HtmlCompat
import androidx.core.text.util.LinkifyCompat

/** Un link trovato nelle note: posizione nel testo e indirizzo da aprire. */
internal data class NoteLink(val start: Int, val end: Int, val url: String)

/** Note pronte da mostrare: testo semplice e link (piano 2.5). */
internal data class Notes(val text: String, val links: List<NoteLink>)

/**
 * Note dell'evento con i loro link (piano 2.5). Le note scritte su Google Calendar dal web sono spesso HTML: il
 * testo si mostra semplice, ma i suoi link (<a href>) restano; in più si riconoscono gli indirizzi scritti a mano
 * (siti, videochiamate come meet.google.com o zoom.us, email). Prima i link dell'HTML andavano persi.
 */
internal fun parseNotes(description: String): Notes {
    val html = '<' in description && '>' in description
    val source: Spanned = if (html) {
        HtmlCompat.fromHtml(description, HtmlCompat.FROM_HTML_MODE_COMPACT)
    } else SpannableString(description)
    // Testo senza spazi in fondo (l'HTML lascia righe vuote), con i link che restano dentro
    val text = source.toString().trimEnd()
    val fromHtml = source.getSpans(0, source.length, URLSpan::class.java)
        .map { NoteLink(source.getSpanStart(it), source.getSpanEnd(it).coerceAtMost(text.length), it.url) }
        .filter { it.start < it.end }
    // Gli indirizzi scritti nel testo; su una copia, perché Linkify toglie i link che c'erano già
    val plain = SpannableString(text)
    LinkifyCompat.addLinks(plain, Linkify.WEB_URLS or Linkify.EMAIL_ADDRESSES)
    val written = plain.getSpans(0, plain.length, URLSpan::class.java)
        .map { NoteLink(plain.getSpanStart(it), plain.getSpanEnd(it), it.url) }
        .filter { link -> fromHtml.none { it.start < link.end && link.start < it.end } } // l'HTML ha la precedenza
    return Notes(text, (fromHtml + written).sortedBy { it.start })
}

/** Testo da mostrare, con i link toccabili nello stile [linkStyles]; il resto del testo non reagisce al tocco. */
internal fun Notes.annotated(linkStyles: TextLinkStyles, onOpen: LinkInteractionListener): AnnotatedString =
    buildAnnotatedString {
        append(text)
        links.forEach { addLink(LinkAnnotation.Url(it.url, linkStyles, onOpen), it.start, it.end) }
    }
