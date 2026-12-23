package it.progetti.calendario.game

import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import it.progetti.calendario.ui.theme.CalendarioTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

/** Piano 4.1: in due, il primo giocatore si chiama come le sue pedine: bianche in scuro, nere in chiaro. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "it-w461dp-h1026dp-night-374dpi")
class GameNamesTest {

    @get:Rule val compose = createComposeRule()

    private fun check(dark: Boolean, name: String, other: String) {
        compose.setContent { CalendarioTheme(dark = dark) { GameScreen(onBack = {}) } }
        compose.onNodeWithText("2 GIOCATORI").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("Tocca al $name").assertExists()
        compose.onNodeWithText(other, substring = true).assertDoesNotExist()
    }

    @Test fun `in scuro le pedine sono bianche`() = check(dark = true, "Bianco", "Nero")

    @Test fun `in chiaro le pedine sono nere`() = check(dark = false, "Nero", "Bianco")
}
