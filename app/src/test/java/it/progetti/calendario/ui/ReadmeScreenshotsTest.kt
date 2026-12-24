package it.progetti.calendario.ui

import android.Manifest
import android.app.Application
import android.content.ContentValues
import android.graphics.Bitmap
import android.os.Looper
import android.provider.CalendarContract
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import android.provider.Settings
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.test.captureToImage
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onRoot
import androidx.test.core.app.ApplicationProvider
import it.progetti.calendario.data.FakeCalendarProvider
import it.progetti.calendario.data.ViewMode
import it.progetti.calendario.ui.theme.CalendarioTheme
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.io.FileOutputStream
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZoneOffset

/**
 * Renders the README screenshots: the whole app, in English, on top of the fake calendar provider with sample data.
 * Output: app/build/readme/ (copy to docs/images/raw/ when the UI changes).
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [34], qualifiers = "en-rGB-w461dp-h1026dp-night-374dpi")
class ReadmeScreenshotsTest {

    @get:Rule val compose = createComposeRule()

    private val fake = FakeCalendarProvider
    private val today = LocalDate.now()
    private lateinit var vm: CalendarViewModel

    private fun add(id: Long, title: String, day: LocalDate, hour: Int?, minutes: Int, color: Long, place: String? = null, days: Long = 1) {
        val zone = if (hour == null) ZoneOffset.UTC else ZoneId.systemDefault()
        val start = day.atTime(hour ?: 0, 0).atZone(zone)
        val end = if (hour == null) start.plusDays(days) else start.plusMinutes(minutes.toLong())
        fake.instances += mapOf(
            Instances.EVENT_ID to id, Instances.BEGIN to start.toInstant().toEpochMilli(), Instances.END to end.toInstant().toEpochMilli(),
            Instances.TITLE to title, Instances.EVENT_LOCATION to place, Instances.ALL_DAY to (if (hour == null) 1 else 0), Instances.CALENDAR_ID to 1L,
            Instances.DISPLAY_COLOR to color.toInt(), Instances.CALENDAR_DISPLAY_NAME to "Personal", Instances.CALENDAR_ACCESS_LEVEL to 700,
        )
    }

    @Before
    fun setUp() {
        fake.reset()
        fake.calendarAccounts += "alex@example.com" to "com.google"
        val (blue, green, red, yellow) = listOf(0xFF039BE5, 0xFF33B679, 0xFFD50000, 0xFFF6BF26)
        val monday = today.startOfWeek()
        add(1, "Design review", monday, 9, 90, blue, "Office")
        add(2, "Dentist", monday, 15, 60, red, "12 High Street")
        add(3, "Conference", monday.plusDays(1), null, 0, green, days = 2)
        add(4, "Gym", monday.plusDays(1), 18, 60, green)
        add(5, "Anna's birthday", today, null, 0, yellow)
        add(6, "Team lunch", today, 12, 90, blue, "Riverside Café")
        add(7, "Call Sam", today, 16, 30, green)
        add(8, "Dinner with friends", today, 20, 120, red, "The Old Mill")
        add(9, "Gym", monday.plusDays(4), 18, 60, green)
        add(10, "Cinema", monday.plusDays(5), 21, 120, blue, "Odeon")
        for ((i, offset) in listOf(-20L, -17L, -13L, -10L, 8L, 12L, 15L).withIndex()) add(20L + i, listOf("Piano lesson", "Accountant", "Book club")[i % 3], today.plusDays(offset), 17, 60, listOf(blue, red, green)[i % 3])
        fake.events += 8L
        fake.rows[8] = ContentValues().apply {
            put(Events.CALENDAR_ID, 1L); put(Events.TITLE, "Dinner with friends"); put(Events.EVENT_LOCATION, "The Old Mill"); put(Events.DESCRIPTION, "Bring dessert"); put(Events.ALL_DAY, 0)
            put(Events.DTSTART, today.atTime(20, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()); put(Events.DTEND, today.atTime(22, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli())
            put(Events.EVENT_COLOR, red.toInt()); put(Events.EVENT_COLOR_KEY, "11"); put(Events.DISPLAY_COLOR, red.toInt()); put(Events.CALENDAR_DISPLAY_NAME, "alex@example.com"); put(Events.CALENDAR_ACCESS_LEVEL, 700)
        }
        fake.reminders += FakeCalendarProvider.Saved(8, 30)
        Robolectric.setupContentProvider(FakeCalendarProvider::class.java, CalendarContract.AUTHORITY)
        val app = ApplicationProvider.getApplicationContext<Application>()
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        Settings.System.putString(app.contentResolver, Settings.System.TIME_12_24, "24")
        AppClock.update(app)
        vm = CalendarViewModel(app)
    }

    private fun shot(name: String, waitFor: String, dark: Boolean = true, open: CalendarViewModel.() -> Unit) {
        vm.open()
        compose.setContent { CalendarioTheme(dark = dark) { Surface(color = MaterialTheme.colorScheme.background) { AppRoot(vm) } } }
        compose.waitUntil(5_000) {
            shadowOf(Looper.getMainLooper()).idle()
            compose.onAllNodesWithText(waitFor, substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        compose.waitForIdle()
        val bitmap = compose.onRoot().captureToImage().asAndroidBitmap()
        File("build/readme").mkdirs()
        FileOutputStream("build/readme/$name.png").use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
    }

    /** Slightly zoomed out and scrolled to 8:00, whatever the time of day. */
    private fun CalendarViewModel.morningWeek() {
        changeViewMode(ViewMode.WEEK)
        hourHeight = 48f
        timeGridScroll = (7.6f * 48 * 374 / 160).toInt()
    }

    @Test fun month() = shot("month", "Dentist") { changeViewMode(ViewMode.MONTH) }
    @Test fun day() = shot("month-day", "Riverside") { changeViewMode(ViewMode.MONTH); monthCollapse = 1f }
    @Test fun week() = shot("week", "Cinema") { morningWeek() }
    @Test fun weekLight() = shot("week-light", "Cinema", dark = false) { morningWeek() }
    @Test fun agenda() = shot("agenda", "Riverside") { changeViewMode(ViewMode.AGENDA) }
    @Test fun editor() = shot("editor", "SAVE") { navigate(Screen.Editor(8, today, null)) }
}
