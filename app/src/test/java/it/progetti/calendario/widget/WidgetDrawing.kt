package it.progetti.calendario.widget

import android.appwidget.AppWidgetHostView
import android.content.Context
import android.graphics.Outline
import android.graphics.drawable.ColorDrawable
import android.graphics.drawable.GradientDrawable
import android.os.Looper
import android.os.Parcel
import android.view.View
import android.view.ViewGroup
import android.widget.ListView
import android.widget.RemoteViews
import androidx.compose.ui.unit.DpSize
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.compose
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.robolectric.Shadows.shadowOf

/* Disegno dei widget veri sul PC, comune a WidgetRenderTest e WidgetPreviewTest. */

/** Il widget come lo manda Glance, dentro un contenitore della Home, alla misura [size] e pronto da disegnare. */
@OptIn(ExperimentalGlanceApi::class)
internal fun widgetHost(context: Context, widget: GlanceAppWidget, size: DpSize): AppWidgetHostView {
    val rv: RemoteViews = runBlocking { withTimeout(30_000) { widget.compose(context, size = size) } }
    // Andata e ritorno in "busta" (Parcel), come quando il widget viaggia verso il launcher
    val parcel = Parcel.obtain()
    rv.writeToParcel(parcel, 0)
    parcel.setDataPosition(0)
    val received = RemoteViews(parcel)
    parcel.recycle()

    // Il contenitore dei widget della Home: le righe di una lista si collegano solo dentro uno di questi
    val host = AppWidgetHostView(context)
    val view = received.apply(context, host)
    host.addView(view)
    val density = context.resources.displayMetrics.density
    val w = (size.width.value * density).toInt()
    val h = (size.height.value * density).toInt()
    host.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
    host.layout(0, 0, w, h)
    // Le righe di una lista arrivano solo quando il filo principale ha tempo: poi si ridispone
    shadowOf(Looper.getMainLooper()).idle()
    all(view).filterIsInstance<ListView>().forEach { it.requestLayout() }
    host.measure(View.MeasureSpec.makeMeasureSpec(w, View.MeasureSpec.EXACTLY), View.MeasureSpec.makeMeasureSpec(h, View.MeasureSpec.EXACTLY))
    host.layout(0, 0, w, h)
    all(view).forEach(::roundCorners)
    return host
}

/** [v] e tutto ciò che contiene. */
internal fun all(v: View): List<View> =
    listOf(v) + if (v is ViewGroup) (0 until v.childCount).flatMap { all(v.getChildAt(it)) } else emptyList()

/**
 * Angoli tondi: il telefono ritaglia i riquadri, il disegno sul PC no. Si arrotonda lo sfondo, che è un colore pieno: sta sul riquadro
 * ritagliato o su un elemento dentro di lui grande uguale (così Glance fa per tutto il widget).
 */
private fun roundCorners(v: View) {
    if (!v.clipToOutline) return
    val radius = Outline().also { v.outlineProvider.getOutline(v, it) }.radius
    val filled = all(v).firstOrNull { it.width == v.width && it.height == v.height && it.background is ColorDrawable } ?: return
    if (radius > 0f) filled.background = GradientDrawable().apply { setColor((filled.background as ColorDrawable).color); cornerRadius = radius }
}
