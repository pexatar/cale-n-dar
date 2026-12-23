package it.progetti.calendario.data

import android.Manifest
import android.accounts.Account
import android.app.Application
import android.content.ContentResolver
import android.provider.CalendarContract
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadows.ShadowContentResolver

/**
 * Piano 2.8, tasto "Aggiorna": l'app chiede ad Android di sincronizzare subito ogni account che ha calendari sul
 * telefono, una volta sola per account, mai per i calendari "solo sul telefono" (non hanno nulla da sincronizzare).
 */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class RepositorySyncTest {

    private lateinit var repo: CalendarRepository
    private val app get() = ApplicationProvider.getApplicationContext<Application>()
    private val google = Account("mario.rossi@gmail.com", "com.google")
    private val work = Account("lavoro@azienda.it", "com.google")
    private val local = Account("Telefono", CalendarContract.ACCOUNT_TYPE_LOCAL)

    @Before
    fun setUp() {
        FakeCalendarProvider.reset()
        Robolectric.setupContentProvider(FakeCalendarProvider::class.java, CalendarContract.AUTHORITY)
        repo = CalendarRepository(app)
    }

    private fun requests(account: Account) = ShadowContentResolver.getStatus(account, CalendarContract.AUTHORITY, true).syncRequests

    @Test
    fun `aggiorna chiede la sincronizzazione una volta per ogni account, subito`() = runBlocking {
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        FakeCalendarProvider.calendarAccounts += listOf(
            google.name to google.type, google.name to google.type, // due calendari dello stesso account
            work.name to work.type,
            local.name to local.type,
        )
        assertEquals(2, repo.requestSync())
        assertEquals(1, requests(google))
        assertEquals(1, requests(work))
        assertEquals("i calendari solo sul telefono non si sincronizzano", 0, requests(local))
        val extras = ShadowContentResolver.getStatus(google, CalendarContract.AUTHORITY).syncExtras
        assertTrue("come \"Sincronizza ora\"", extras.getBoolean(ContentResolver.SYNC_EXTRAS_MANUAL))
        assertFalse("non urgente: interromperebbe un invio in corso", extras.getBoolean(ContentResolver.SYNC_EXTRAS_EXPEDITED))
    }

    /** Piano 3.1: quanti promemoria accetta un evento lo dice il calendario; se tace vale il predefinito. */
    @Test
    fun `il massimo dei promemoria arriva dal calendario`() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        FakeCalendarProvider.calendarAccounts += google.name to google.type
        FakeCalendarProvider.maxReminders = 3
        assertEquals(3, repo.loadCalendars().single().maxReminders)
        FakeCalendarProvider.maxReminders = null
        assertEquals(DEFAULT_MAX_REMINDERS, repo.loadCalendars().single().maxReminders)
    }

    /** Piano 3.4: ogni account ha la sua tavolozza; i colori dei calendari non c'entrano. */
    @Test
    fun `ogni calendario ha i colori degli eventi del suo account, in ordine`() {
        shadowOf(app).grantPermissions(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        FakeCalendarProvider.calendarAccounts += listOf(google.name to google.type, work.name to work.type, local.name to local.type)
        val event = CalendarContract.Colors.TYPE_EVENT
        FakeCalendarProvider.colors.addAll(
            listOf(
            listOf(google.name, google.type, event, "10", 0x10), listOf(google.name, google.type, event, "9", 0x09),
            listOf(google.name, google.type, CalendarContract.Colors.TYPE_CALENDAR, "1", 0x01), listOf(work.name, work.type, event, "3", 0x03),
            ),
        )
        val (first, second, third) = repo.loadCalendars()
        assertEquals(listOf(EventColor("9", 0x09), EventColor("10", 0x10)), first.eventColors)
        assertEquals(listOf(EventColor("3", 0x03)), second.eventColors)
        assertTrue("sul telefono non si sceglie", third.eventColors.isEmpty())
        assertTrue(first.isGoogle && !third.isGoogle)
    }

    @Test
    fun `senza il permesso al calendario non chiede nulla`() = runBlocking {
        FakeCalendarProvider.calendarAccounts += google.name to google.type
        assertEquals(0, repo.requestSync())
        assertEquals(0, requests(google))
    }
}
