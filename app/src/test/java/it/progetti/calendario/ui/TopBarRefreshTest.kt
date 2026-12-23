package it.progetti.calendario.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import it.progetti.calendario.ui.theme.CalendarioTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import java.time.LocalDate
import java.time.YearMonth

/** Piano 2.8: il tasto "Aggiorna" sta nella barra in alto (posizione A) e a ogni tocco chiede l'aggiornamento. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "it-w461dp-h1026dp-night-374dpi")
class TopBarRefreshTest {

    @get:Rule val compose = createComposeRule()

    @Test
    fun `il tasto aggiorna nella barra in alto chiede l'aggiornamento`() {
        var refreshes = 0
        val today = LocalDate.of(2026, 12, 21)
        compose.setContent {
            CalendarioTheme(dark = true) {
                Surface(color = MaterialTheme.colorScheme.background) {
                    TopBar(YearMonth.from(today), today, onMenu = {}, onYear = {}, onToday = {}, onRefresh = { refreshes++ })
                }
            }
        }
        compose.onNodeWithContentDescription("Aggiorna").performClick()
        compose.onNodeWithContentDescription("Aggiorna").performClick()
        assertEquals(2, refreshes)
    }
}
