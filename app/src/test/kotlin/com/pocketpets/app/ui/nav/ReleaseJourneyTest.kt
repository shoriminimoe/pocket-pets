package com.pocketpets.app.ui.nav

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.PocketPetsApp
import com.pocketpets.app.data.settings.NotificationSettings
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.PetStats
import com.pocketpets.app.domain.Species
import com.pocketpets.app.work.NotificationHelper
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.Test
import org.robolectric.Shadows.shadowOf

/** From the list of pets to a new home. */
class ReleaseJourneyTest : JourneyTest() {
    private val app = ApplicationProvider.getApplicationContext<PocketPetsApp>()

    private fun pets() = runBlocking { container.petRepository.observeAll().first() }

    private fun adopt(name: String) = runBlocking { container.petRepository.adopt(name, Species.CAT, Coat.Calico) }

    /** Up to the goodbye. */
    private fun release(name: String) {
        waitFor("room") { sees("Switch pet") && sees("Lead") }
        click("Switch pet")
        waitFor("list") { sheetShows("Options for $name") }
        clickInSheet("Options for $name")
        clickInSheet("Release")
        assertThat(sheetShows("Release $name?")).isTrue()
        clickInSheet("Release")
        waitFor("goodbye") { sheetShows("Goodbye, $name!") }
    }

    private fun showing() =
        shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.map {
            it.extras.getString(Notification.EXTRA_TEXT)
        }

    @Test fun `after the current pet the next one is in the room, and the list stays open`() {
        val marmalade = adopt("Marmalade")
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val always = NotificationSettings(true, true, true, true, quietStartHour = 0, quietEndHour = 0)
        val helper = NotificationHelper(app, container.settings, looperClock, TimeZone.UTC)
        runBlocking {
            // All tests in a process share one store.
            container.settings.setNotifyFlag(marmalade, NotificationHelper.EVT_HUNGRY, false)
            helper.maybeNotify(pet(5, id = marmalade, name = "Marmalade", stats = PetStats(0f, 100f, 100f, 100f)), always)
        }
        assertThat(showing()).contains("Marmalade is hungry!")
        render("journey_release", afterStart = {
            waitFor("Marmalade") { sees("Marmalade") }
            release("Marmalade")
            clickInSheet("Wave goodbye")
            waitFor("list without Marmalade") { sheetShows("Your pets") && !sheetShows("Marmalade") && sheetShows("Options for Biscuit") }
            assertThat(sheet.isShowing).isTrue()
            waitFor("Biscuit in the room") { sees("Biscuit") && sees("Lead") }
            waitFor("notification to go") { showing().none { "Marmalade" in it.orEmpty() } }
            waitFor("forgotten flag") {
                runBlocking { !container.settings.isNotifyFlagSet(marmalade, NotificationHelper.EVT_HUNGRY) }
            }
        }) { AppNav() }
        assertThat(pets().map { it.name to it.isActive }).containsExactly("Biscuit" to true)
    }

    @Test fun `releasing a pet that isn't in the room leaves the one that is`() {
        adopt("Marmalade")
        adopt("Pepper")
        runBlocking { container.petRepository.setActive(cat) }
        render("journey_release_other", afterStart = {
            waitFor("Biscuit") { sees("Biscuit") }
            release("Marmalade")
            clickInSheet("Wave goodbye")
            waitFor("list without Marmalade") { sheetShows("Your pets") && !sheetShows("Marmalade") }
            idle(500)
            assertThat(sees("Biscuit")).isTrue()
        }) { AppNav() }
        assertThat(pets().map { it.name to it.isActive }).containsExactly("Biscuit" to true, "Pepper" to false)
    }

    @Test fun `after the last pet the adoption screen opens, with nothing behind it`() {
        render("journey_release_last", afterStart = {
            release("Biscuit")
            idle(1_000)
            assertThat(sheetShows("Goodbye, Biscuit!")).isTrue()
            clickInSheet("Wave goodbye")
            waitFor("litter") { sees("Adopt a Pet") }
            waitFor("closed sheet") { !sheet.isShowing }
            assertThat(activity.onBackPressedDispatcher.hasEnabledCallbacks()).isFalse()

            click(semantics().first { it.getOrNull(SemanticsProperties.Role) == Role.RadioButton }.label!!)
            semantics()
                .single { it.getOrNull(SemanticsActions.SetText) != null }[SemanticsActions.SetText]
                .action!!(AnnotatedString("Pepper"))
            idle(100)
            click("Adopt")
            waitFor("Pepper in the room") { sees("Pepper") && sees("Lead") }
        }) { AppNav() }
        assertThat(pets().map { it.name to it.isActive }).containsExactly("Pepper" to true)
    }

    @Test fun `closing the sheet at the goodbye of the last pet leads there too`() {
        render("journey_release_last_closed", afterStart = {
            release("Biscuit")
            waitFor("empty home") { pets().isEmpty() }
            inSheet().first { it.getOrNull(SemanticsActions.Dismiss) != null }[SemanticsActions.Dismiss].action!!()
            waitFor("litter") { sees("Adopt a Pet") }
        }) { AppNav() }
    }
}
