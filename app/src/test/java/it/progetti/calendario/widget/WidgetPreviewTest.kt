package it.progetti.calendario.widget

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.provider.Settings
import android.widget.ListView
import android.widget.TextView
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.core.graphics.createBitmap
import androidx.glance.GlanceId
import androidx.glance.appwidget.GlanceAppWidget
import androidx.glance.appwidget.GlanceAppWidgetManager
import androidx.glance.appwidget.provideContent
import androidx.test.core.app.ApplicationProvider
import it.progetti.calendario.R
import it.progetti.calendario.data.Prefs
import it.progetti.calendario.ui.AppClock
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate

/**
 * Piano 4.4: anteprime nel selettore dei widget. Disegna quella vera con un giorno fisso e controlla che le immagini di riserva in
 * `res/drawable…/widget_preview_*.png` siano ancora uguali: se un widget cambia aspetto, si ricopiano da app/build/widget-preview/.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class WidgetPreviewTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val day = LocalDate.of(2026, 12, 17)

    /** Il widget che mostra solo l'anteprima, per poterla disegnare. */
    private class Only(val content: @Composable () -> Unit) : GlanceAppWidget() {
        override suspend fun provideGlance(context: Context, id: GlanceId) = provideContent(content)
    }

    private fun agenda() = widgetHost(context, Only { CalendarWidget().Preview(day) }, DpSize(231.dp, 170.dp))
    private fun month() = widgetHost(context, Only { MonthWidget().Preview(day) }, DpSize(213.dp, 213.dp))

    /** [clock]: orologio e settimana si fissano qui, un altro test può averli lasciati diversi. */
    private fun check(folder: String, clock: String) {
        Settings.System.putString(context.contentResolver, Settings.System.TIME_12_24, clock)
        AppClock.update(context)
        val old = listOf("agenda" to agenda(), "month" to month()).filterNot { (name, host) ->
            val bitmap = createBitmap(host.width, host.height)
            host.draw(Canvas(bitmap))
            val path = "$folder/widget_preview_$name.png"
            File("build/widget-preview/$folder").mkdirs()
            FileOutputStream("build/widget-preview/$path").use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            // Riletta dal file: anche l'altra ci è passata
            val fresh = BitmapFactory.decodeFile("build/widget-preview/$path")
            BitmapFactory.decodeFile("src/main/res/$path")?.sameAs(fresh) == true
        }.map { it.first }
        assertTrue("$folder: immagini di riserva da ricopiare da app/build/widget-preview: $old", old.isEmpty())
    }

    @Test @Config(sdk = [34], qualifiers = "en-rUS-w461dp-h1026dp-notnight-xxhdpi") fun `riserva in inglese chiaro`() = check("drawable-nodpi", "12")
    @Test @Config(sdk = [34], qualifiers = "en-rUS-w461dp-h1026dp-night-xxhdpi") fun `riserva in inglese scuro`() = check("drawable-night-nodpi", "12")
    @Test @Config(sdk = [34], qualifiers = "it-rIT-w461dp-h1026dp-notnight-xxhdpi") fun `riserva in italiano chiaro`() = check("drawable-it-nodpi", "24")
    @Test @Config(sdk = [34], qualifiers = "it-rIT-w461dp-h1026dp-night-xxhdpi") fun `riserva in italiano scuro`() = check("drawable-it-night-nodpi", "24")

    @Test @Config(sdk = [34], qualifiers = "it-rIT-w461dp-h1026dp-night-xxhdpi")
    fun `l'anteprima mostra gli esempi, senza liste da collegare`() {
        val views = all(agenda())
        val texts = views.filterIsInstance<TextView>().map { it.text.toString() }
        assertTrue("$texts", texts.containsAll(listOf("OGGI", "Compleanno di Anna", "Tutto il giorno", "Palestra")))
        assertTrue(views.none { it is ListView })
    }

    @Test @Config(sdk = [34])
    fun `i due widget indicano l'immagine di riserva`() {
        for ((info, image) in listOf(R.xml.calendar_widget_info to R.drawable.widget_preview_agenda, R.xml.month_widget_info to R.drawable.widget_preview_month)) {
            val xml = context.resources.getXml(info)
            while (xml.eventType != org.xmlpull.v1.XmlPullParser.START_TAG) xml.next()
            assertEquals(image, xml.getAttributeResourceValue("http://schemas.android.com/apk/res/android", "previewImage", 0))
        }
    }

    @Test @Config(sdk = [34])
    fun `si consegna solo se serve, e se Android rifiuta si riprova`() = runBlocking {
        val prefs = Prefs(context)
        var sent = 0
        var accepted = false
        suspend fun open(stamp: String) = WidgetPreviews.deliver(prefs, "agenda", stamp) { sent++; accepted }
        open("a")
        open("a")
        assertEquals("rifiutata: si riprova", 2, sent)
        accepted = true
        open("a"); open("a"); open("a")
        assertEquals("riuscita: basta una volta", 3, sent)
        open("b")
        assertEquals("giorno nuovo: si rifà", 4, sent)
        WidgetPreviews.deliver(prefs, "agenda", "c") { error("Android in errore") } // non deve fermare l'app
        assertEquals("b", prefs.previewStamp("agenda"))
        assertNotEquals(WidgetPreviews.stamp(context, day), WidgetPreviews.stamp(context, day.plusDays(1)))
    }

    /** Su Android 15 simulato: Glance compone l'anteprima vera e la passa ad Android. Che poi si veda lo dice solo il telefono. */
    @Test @Config(sdk = [35], qualifiers = "it-rIT-w461dp-h1026dp-night-xxhdpi")
    fun `consegna su Android 15 senza errori`() = runBlocking {
        val manager = GlanceAppWidgetManager(context)
        for (receiver in listOf(CalendarWidgetReceiver::class, MonthWidgetReceiver::class)) manager.setWidgetPreviews(receiver)
    }
}
