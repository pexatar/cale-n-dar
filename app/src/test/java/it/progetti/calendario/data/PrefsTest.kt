package it.progetti.calendario.data

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Memoria dei luoghi salvati con l'app: ordine dal più recente, conservata sul telefono. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class PrefsTest {

    private val context: Context = ApplicationProvider.getApplicationContext()

    @Test fun `i luoghi salvati restano in ordine anche riaprendo l'app`() {
        val prefs = Prefs(context)
        assertEquals(emptyList<String>(), prefs.savedPlaces)
        prefs.rememberPlace("Palestra")
        prefs.rememberPlace("Via Giuseppe Verdi, 10, 00000 Garbello MI")
        prefs.rememberPlace("palestra")   // già presente: torna in cima con la nuova scrittura
        prefs.rememberPlace("")           // vuoto: nessun effetto
        // Una nuova istanza rilegge dal telefono, come all'apertura successiva dell'app
        assertEquals(listOf("palestra", "Via Giuseppe Verdi, 10, 00000 Garbello MI"), Prefs(context).savedPlaces)
    }
}
