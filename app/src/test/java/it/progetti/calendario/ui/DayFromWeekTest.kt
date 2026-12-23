package it.progetti.calendario.ui

import android.Manifest
import android.app.Application
import android.provider.CalendarContract
import androidx.activity.ComponentActivity
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import it.progetti.calendario.data.FakeCalendarProvider
import it.progetti.calendario.data.ViewMode
import it.progetti.calendario.ui.theme.CalendarioTheme
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import java.time.LocalDate

/** Piano 5.1: toccando un giorno in alto nella Settimana si apre il Giorno su quella data; "indietro" riporta alla Settimana. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34], qualifiers = "it-w461dp-h1026dp-night-374dpi")
class DayFromWeekTest {

    @get:Rule val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private lateinit var vm: CalendarViewModel

    /** Un giorno di questa settimana che non è oggi. */
    private val other: LocalDate get() = vm.today.startOfWeek().let { if (it == vm.today) it.plusDays(1) else it }

    @Before
    fun setUp() {
        FakeCalendarProvider.reset()
        Robolectric.setupContentProvider(FakeCalendarProvider::class.java, CalendarContract.AUTHORITY)
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        AppClock.update(app)
        vm = CalendarViewModel(app)
        vm.changeViewMode(ViewMode.WEEK)
        compose.setContent {
            CalendarioTheme(dark = true) { Surface(color = MaterialTheme.colorScheme.background) { AppRoot(vm) } }
        }
        compose.waitForIdle()
    }

    private val header get() = compose.onNodeWithContentDescription(other.spoken(app.resources, vm.today))
    private val dispatcher get() = compose.activity.onBackPressedDispatcher
    private fun back() { compose.runOnUiThread { dispatcher.onBackPressed() }; compose.waitForIdle() }

    @Test
    fun `un tocco apre quel giorno, indietro torna alla settimana`() {
        assertEquals("Apri il giorno", header.fetchSemanticsNode().config[SemanticsActions.OnClick].label)
        header.performClick()
        compose.waitForIdle()
        assertEquals(ViewMode.DAY, vm.viewMode)
        assertEquals(other, vm.selectedDate)
        header.assertExists() // nel Giorno, la stessa data in alto
        back()
        assertEquals(ViewMode.WEEK, vm.viewMode)
        assertEquals("resta su quel giorno", other, vm.selectedDate)
        assertFalse("dalla Settimana indietro esce, come sempre", dispatcher.hasEnabledCallbacks())
    }

    @Test
    fun `arrivando al giorno dalla barra in basso indietro fa quello di sempre`() {
        header.performClick()
        compose.waitForIdle()
        assertTrue(dispatcher.hasEnabledCallbacks())
        compose.onNodeWithText("AGENDA").performClick()
        compose.waitForIdle()
        compose.onNodeWithText("GIORNO").performClick()
        compose.waitForIdle()
        assertEquals(ViewMode.DAY, vm.viewMode)
        assertFalse(dispatcher.hasEnabledCallbacks())
    }
}
