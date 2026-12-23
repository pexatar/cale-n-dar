package it.progetti.calendario.ui

import android.Manifest
import android.app.Application
import android.os.Looper
import android.provider.CalendarContract
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import it.progetti.calendario.data.FakeCalendarProvider
import it.progetti.calendario.ui.theme.CalendarioTheme
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.Duration

/**
 * Piano 2.4, tutto il percorso: "Elimina" mostra la barra ANNULLA e NON tocca il calendario; ANNULLA lascia
 * l'evento com'era; finiti i puntini l'evento si cancella davvero; uscendo dall'app si cancella subito.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "it-w461dp-h1026dp-night-374dpi")
class UndoDeletionFlowTest {

    @get:Rule val compose = createComposeRule()

    private lateinit var vm: CalendarViewModel
    private val fake = FakeCalendarProvider
    private val step = 1_000L

    @Before
    fun setUp() {
        fake.reset()
        fake.events += 7L
        Robolectric.setupContentProvider(FakeCalendarProvider::class.java, CalendarContract.AUTHORITY)
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        vm = CalendarViewModel(app)
        compose.setContent {
            CalendarioTheme(dark = true) { Surface(color = MaterialTheme.colorScheme.background) { UndoDeletionBar(vm) } }
        }
    }

    /** Fa passare il tempo sul filo principale (dove gira il conto alla rovescia). */
    private fun passaTempo(ms: Long) {
        shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))
        compose.waitForIdle()
    }

    /** La scrittura finale gira in sottofondo: aspetta (al massimo 5 secondi veri) che arrivi al calendario. */
    private fun awaitDeleted(): Boolean {
        repeat(100) {
            shadowOf(Looper.getMainLooper()).idle()
            if (7L !in fake.events) return true
            Thread.sleep(50)
        }
        return false
    }

    @Test
    fun `annulla lascia l'evento com'era`() {
        compose.runOnIdle { vm.deleteWithUndo(PendingDeletion(7, null), step) }
        compose.onNodeWithText("Evento eliminato").assertExists()
        assertTrue("durante l'attesa il calendario non si tocca", 7L in fake.events)
        compose.onNodeWithText("ANNULLA").performClick()
        compose.onNodeWithText("Evento eliminato").assertDoesNotExist()
        passaTempo(step * (DeletionQueue.DOTS + 2))
        assertTrue("dopo ANNULLA l'evento resta", 7L in fake.events)
    }

    @Test
    fun `finiti i puntini l'evento si cancella davvero`() {
        compose.runOnIdle { vm.deleteWithUndo(PendingDeletion(7, null), step) }
        passaTempo(step * (DeletionQueue.DOTS - 1))
        assertTrue("con un puntino ancora acceso non si cancella", 7L in fake.events)
        compose.onNodeWithText("Evento eliminato").assertExists()
        passaTempo(step)
        assertTrue(awaitDeleted())
        compose.onNodeWithText("Evento eliminato").assertDoesNotExist()
    }

    @Test
    fun `uscendo dall'app si cancella subito`() {
        compose.runOnIdle {
            vm.deleteWithUndo(PendingDeletion(7, null), step)
            vm.commitPendingDeletion()
        }
        assertTrue(awaitDeleted())
        compose.onNodeWithText("Evento eliminato").assertDoesNotExist()
    }
}
