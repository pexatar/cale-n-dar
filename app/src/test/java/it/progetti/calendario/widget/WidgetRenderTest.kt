package it.progetti.calendario.widget

import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.ColorDrawable
import android.graphics.Outline
import android.Manifest
import android.app.Application
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Looper
import android.os.Parcel
import android.provider.CalendarContract
import android.provider.CalendarContract.Instances
import android.view.View
import android.view.ViewGroup
import android.widget.ImageView
import android.widget.ListView
import android.widget.RemoteViews
import android.widget.TextClock
import android.widget.TextView
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.glance.ExperimentalGlanceApi
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.compose
import androidx.test.core.app.ApplicationProvider
import it.progetti.calendario.data.FakeCalendarProvider
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Disegna i widget VERI (quelli che Glance manda al telefono) in un Android simulato, alla misura
 * e densità del CMF Phone (1) in tema scuro, e scrive l'elenco degli elementi in app/build/widget-render/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE) // disegno vero (font e misure reali), non simulato
@Config(sdk = [34], qualifiers = "it-w411dp-h914dp-night-420dpi")
class WidgetRenderTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @OptIn(ExperimentalGlanceApi::class)
    private fun render(widget: GlanceAppWidget, size: DpSize, name: String): View {
        val host = widgetHost(context, widget, size)
        val view = host.getChildAt(0)
        val (w, h) = host.width to host.height
        val out = StringBuilder("$name  ${size.width.value}x${size.height.value} dp = ${w}x$h px\n")
        dump(view, 0, out)
        File("build/widget-render").mkdirs()
        File("build/widget-render/$name.txt").writeText(out.toString())
        // Immagine del widget su sfondo nero (come la Home dell'utente), per controllarlo a occhio
        val bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        Canvas(bitmap).apply { drawColor(Color.BLACK); host.draw(this) }
        FileOutputStream("build/widget-render/$name.png").use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        return view
    }

    private fun dump(v: View, depth: Int, out: StringBuilder) {
        val text = (v as? TextView)?.text?.toString()?.let { " \"$it\"" } ?: ""
        val hidden = if (v.visibility != View.VISIBLE) " NASCOSTO(${v.visibility})" else ""
        out.append("  ".repeat(depth)).append(v.javaClass.simpleName)
            .append(" ${v.width}x${v.height} @${v.left},${v.top}").append(hidden).append(text).append('\n')
        if (v is ViewGroup) for (i in 0 until v.childCount) dump(v.getChildAt(i), depth + 1, out)
    }

    /** Bordo inferiore di [v] misurato dalla cima del widget. */
    private fun bottomInWidget(v: View, root: View): Int {
        var y = v.bottom
        var p = v.parent as? View
        while (p != null && p !== root.parent) {
            y += p.top
            p = p.parent as? View
        }
        return y
    }

    @Test fun `widget Mese 3x3 mostra tutti i giorni dentro il riquadro`() {
        val size = DpSize(213.dp, 213.dp)
        val root = render(MonthWidget(), size, "mese")
        val heightPx = (size.height.value * context.resources.displayMetrics.density).toInt()
        val days = all(root).filterIsInstance<TextView>().filter { it.text.toString().toIntOrNull() in 1..31 }
        val month = java.time.YearMonth.now()
        assertEquals("giorni nel widget", month.lengthOfMonth(), days.size)
        days.forEach { tv ->
            assertTrue("il giorno ${tv.text} ha altezza zero", tv.height > 0)
            assertTrue("il giorno ${tv.text} esce dal widget", bottomInWidget(tv, root) <= heightPx)
        }
        // Le iniziali dei giorni della settimana si vedono (nella 1.0.17 erano schiacciate a zero)
        val initials = all(root).filterIsInstance<TextView>().filter { it.text.length == 1 && it.text[0].isLetter() }
        assertEquals(7, initials.size)
        initials.forEach { assertTrue("iniziale ${it.text} alta zero", it.height > 0) }
    }

    @Test
    @Config(qualifiers = "en-w411dp-h914dp-night-420dpi")
    fun `widget Mese in inglese`() {
        val root = render(MonthWidget(), DpSize(213.dp, 213.dp), "mese-en")
        val initials = all(root).filterIsInstance<TextView>().filter { it.text.length == 1 && it.text[0].isLetter() }
        // In inglese la settimana inizia dalla domenica (S M T W T F S)
        assertEquals("SMTWTFS", initials.joinToString("") { it.text })
    }

    @Test fun `widget Agenda senza orologio`() {
        val root = render(CalendarWidget(), DpSize(340.dp, 160.dp), "agenda")
        assertTrue("l'orologio è stato tolto su richiesta dell'utente", all(root).none { it is TextClock })
        assertTrue("manca la data a puntini", all(root).any { it is ImageView && it.height > 0 })
    }

    // Tema chiaro (inventario del piano, voce 0.1): stessi widget con il telefono in modalità chiara

    /** Calendario finto con qualche impegno: così si vedono righe, barrette e puntini veri. */
    private fun withEvents() {
        val fake = FakeCalendarProvider
        fake.reset()
        Robolectric.setupContentProvider(FakeCalendarProvider::class.java, CalendarContract.AUTHORITY)
        shadowOf(context as Application).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        val today = LocalDate.now()
        fun add(id: Long, title: String, day: LocalDate, hour: Int?, color: Long, place: String? = null) {
            val zone = if (hour == null) ZoneOffset.UTC else ZoneId.systemDefault()
            val begin = day.atTime(hour ?: 0, 0).atZone(zone).toInstant().toEpochMilli()
            fake.instances += mapOf(
                Instances.EVENT_ID to id, Instances.BEGIN to begin, Instances.END to begin + (if (hour == null) 24 else 1) * 3_600_000L,
                Instances.TITLE to title, Instances.EVENT_LOCATION to place, Instances.ALL_DAY to (if (hour == null) 1 else 0),
                Instances.CALENDAR_ID to 1L, Instances.DISPLAY_COLOR to color.toInt(), Instances.CALENDAR_DISPLAY_NAME to "Personale",
                Instances.CALENDAR_ACCESS_LEVEL to 700,
            )
        }
        add(1, "Compleanno di Anna", today, null, 0xFFF6BF26)
        add(2, "Dentista", today.plusDays(1), 9, 0xFFD50000, "Via Roma 12")
        add(3, "Cena con gli amici", today.plusDays(1), 20, 0xFF039BE5, "Milano")
    }

    /** Piano 4.1: i widget con degli impegni, in chiaro e in scuro. */
    @Test
    @Config(qualifiers = "it-w411dp-h914dp-notnight-420dpi")
    fun `widget con impegni in tema chiaro`() {
        withEvents()
        render(CalendarWidget(), DpSize(340.dp, 260.dp), "agenda-impegni-chiaro")
        render(MonthWidget(), DpSize(213.dp, 213.dp), "mese-impegni-chiaro")
    }

    /** Piano 4.3: con i caratteri al massimo i numeri del Mese restano interi. */
    @Test
    fun `widget con i caratteri al massimo`() {
        RuntimeEnvironment.setFontScale(2f)
        withEvents()
        render(CalendarWidget(), DpSize(340.dp, 260.dp), "agenda-max")
        val month = render(MonthWidget(), DpSize(213.dp, 213.dp), "mese-max")
        all(month).filterIsInstance<TextView>().filter { it.text.toString().toIntOrNull() != null }.forEach {
            assertEquals("il ${it.text} va a capo", 1, it.lineCount)
            assertTrue("il ${it.text} è tagliato: ${it.textSize} in ${it.width}x${it.height}", it.textSize <= it.height && it.layout.getLineWidth(0) <= it.width)
        }
    }

    @Test
    fun `widget con impegni in tema scuro`() {
        withEvents()
        val root = render(CalendarWidget(), DpSize(340.dp, 260.dp), "agenda-impegni")
        val month = render(MonthWidget(), DpSize(213.dp, 213.dp), "mese-impegni")
        // Piano 4.2: cosa legge TalkBack
        assertTrue(all(root).any { it.contentDescription == "Nuovo evento" })
        val days = all(month).mapNotNull { it.contentDescription?.toString() }
        assertEquals("solo oggi, con i suoi impegni", 1, days.count { it.endsWith(", oggi, con impegni") })
        assertTrue("$days", days.size >= java.time.YearMonth.now().lengthOfMonth())
        assertTrue(all(root).filterIsInstance<TextView>().any { it.text.toString() == "Compleanno di Anna" })
    }

    @Test
    @Config(qualifiers = "it-w411dp-h914dp-notnight-420dpi")
    fun `widget Mese in tema chiaro`() {
        render(MonthWidget(), DpSize(213.dp, 213.dp), "mese-chiaro")
    }

    @Test
    @Config(qualifiers = "it-w411dp-h914dp-notnight-420dpi")
    fun `widget Agenda in tema chiaro`() {
        render(CalendarWidget(), DpSize(340.dp, 160.dp), "agenda-chiaro")
    }
}
