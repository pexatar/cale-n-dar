package it.progetti.calendario.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Typeface
import android.widget.RemoteViews
import androidx.core.content.res.ResourcesCompat
import androidx.core.graphics.createBitmap
import it.progetti.calendario.R
import it.progetti.calendario.ui.capitalized
import it.progetti.calendario.ui.longLabel
import it.progetti.calendario.ui.monthName
import it.progetti.calendario.ui.shortName
import java.time.LocalDate
import java.time.YearMonth

/**
 * Testi a puntini dei widget: la data del widget Agenda e il nome del mese del widget Mese.
 *
 * La data è un'immagine perché il launcher disegna i widget con le risorse dell'app "ristrette"
 * e in quel caso Android ignora i font personalizzati. Cambia una volta al giorno: la ridisegna
 * l'aggiornamento di mezzanotte. L'immagine è solo trasparenza (ALPHA_8): il colore lo dà il "tint",
 * così funziona sia con tema chiaro che scuro.
 */
object HeaderRenderer {
    private const val DATE_SP = 24f
    private const val MONTH_SP = 18f

    @Volatile private var typeface: Typeface? = null

    private fun dotTypeface(context: Context): Typeface =
        typeface ?: (ResourcesCompat.getFont(context, R.font.doto_round) ?: Typeface.DEFAULT).also { typeface = it }

    fun dateText(context: Context, date: LocalDate): String =
        context.getString(R.string.widget_date, date.dayOfWeek.shortName(), date.dayOfMonth, YearMonth.from(date).monthName())
            .uppercase()

    /** Testo a puntini come immagine (solo trasparenza: il colore lo dà il "tint" del layout). */
    fun renderDots(context: Context, text: String, sp: Float): Bitmap {
        val density = context.resources.displayMetrics.density
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = dotTypeface(context)
            textSize = sp * density
        }
        val cap = paint.textSize * 0.70f // altezza di maiuscole e cifre nel font (700/1000 dell'em)
        val pad = 2f * density
        val bitmap = createBitmap(
            (paint.measureText(text) + pad * 2).toInt().coerceAtLeast(1),
            (cap + pad * 2).toInt().coerceAtLeast(1),
            Bitmap.Config.ALPHA_8,
        )
        Canvas(bitmap).drawText(text, pad, pad + cap, paint)
        return bitmap
    }

    fun renderDate(context: Context, date: LocalDate): Bitmap = renderDots(context, dateText(context, date), DATE_SP)

    /** RemoteViews dell'intestazione del widget Agenda (la data a puntini). */
    fun views(context: Context, date: LocalDate): RemoteViews =
        RemoteViews(context.packageName, R.layout.widget_header).apply {
            setImageViewBitmap(R.id.widget_date_image, renderDate(context, date))
            // Letto da TalkBack al posto dell'immagine
            setContentDescription(R.id.widget_date_image, date.longLabel())
        }

    /** RemoteViews del titolo del widget Mese: il nome del mese a puntini. */
    fun monthViews(context: Context, month: YearMonth): RemoteViews =
        RemoteViews(context.packageName, R.layout.widget_month_title).apply {
            setImageViewBitmap(R.id.widget_month_image, renderDots(context, month.monthName().uppercase(), MONTH_SP))
            setContentDescription(R.id.widget_month_image, context.getString(R.string.common_month_year, month.monthName().capitalized(), month.year))
        }
}
