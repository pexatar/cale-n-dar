package it.progetti.calendario.ui.event

import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import it.progetti.calendario.ui.theme.CalendarioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/**
 * Piano 2.2: chiudendo il modulo con modifiche non salvate (✕ o "indietro") compare "Esci senza salvare?";
 * senza modifiche si esce subito. Il gesto "indietro" generale dell'app (come in AppRoot) resta sotto.
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "it-w461dp-h1026dp-night-374dpi")
class UnsavedChangesGuardTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private var changes by mutableStateOf(false)
    private var exits = 0
    /** "Indietro" arrivato al gestore generale dell'app invece che al modulo. */
    private var appBacks = 0
    private lateinit var close: () -> Unit

    private fun show(hasChanges: Boolean) {
        changes = hasChanges
        compose.setContent {
            CalendarioTheme(dark = true) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    BackHandler { appBacks++ } // come quello di AppRoot, registrato prima del modulo
                    close = unsavedChangesGuard(hasChanges = changes, onExit = { exits++ })
                    Text("modulo")
                }
            }
        }
    }

    private fun pressBack() {
        compose.runOnIdle { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.waitForIdle()
    }

    private val dialog get() = compose.onNodeWithText("ESCI SENZA SALVARE?")

    @Test
    fun `senza modifiche la croce chiude subito`() {
        show(hasChanges = false)
        compose.runOnIdle { close() }
        compose.waitForIdle()
        assertEquals(1, exits)
        dialog.assertDoesNotExist()
    }

    @Test
    fun `con modifiche la croce chiede conferma e annulla resta nel modulo`() {
        show(hasChanges = true)
        compose.runOnIdle { close() }
        compose.waitForIdle()
        dialog.assertExists()
        compose.onNodeWithText("Le modifiche andranno perse.").assertExists()
        assertEquals(0, exits)
        compose.onNodeWithText("ANNULLA").performClick()
        compose.waitForIdle()
        dialog.assertDoesNotExist()
        assertEquals(0, exits)
    }

    @Test
    fun `con modifiche esci chiude senza salvare`() {
        show(hasChanges = true)
        compose.runOnIdle { close() }
        compose.waitForIdle()
        compose.onNodeWithText("ESCI").performClick()
        compose.waitForIdle()
        assertEquals(1, exits)
        dialog.assertDoesNotExist()
    }

    @Test
    fun `indietro con modifiche chiede conferma, senza modifiche va all'app`() {
        show(hasChanges = true)
        pressBack()
        dialog.assertExists()
        assertEquals(0, appBacks)
        assertEquals(0, exits)

        compose.onNodeWithText("ANNULLA").performClick()
        compose.waitForIdle()
        changes = false // per esempio, il titolo scritto e poi cancellato
        compose.waitForIdle()
        pressBack()
        dialog.assertDoesNotExist()
        assertEquals(1, appBacks)
    }
}
