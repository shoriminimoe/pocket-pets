package com.pocketpets.app.ui.nav

import android.Manifest
import android.app.Activity
import android.app.Application
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.compose.runtime.Recomposer
import androidx.compose.ui.platform.compositionContext
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.MainActivity
import com.pocketpets.app.PocketPetsApp
import com.pocketpets.app.data.settings.NotificationSettings
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.PetStats
import com.pocketpets.app.domain.Species
import com.pocketpets.app.ui.LooperFrameClock
import com.pocketpets.app.work.NotificationHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController

/** Marmalade is the current pet, and there is a notification about Biscuit. */
class NotificationTapTest : JourneyTest() {
    private val app = ApplicationProvider.getApplicationContext<PocketPetsApp>()
    private val job = SupervisorJob()
    private var other = 0L
    private lateinit var phone: ActivityController<MainActivity>

    /** Gives each activity a recomposer that is paced by the looper, for the reasons in `ScreenTest.render`. */
    private val pacing =
        object : Application.ActivityLifecycleCallbacks {
            override fun onActivityPreCreated(
                activity: Activity,
                savedInstanceState: Bundle?,
            ) {
                val context = job + Handler(Looper.getMainLooper()).asCoroutineDispatcher() + LooperFrameClock
                val recomposer = Recomposer(context)
                CoroutineScope(context).launch { recomposer.runRecomposeAndApplyChanges() }
                activity.window.decorView.compositionContext = recomposer
            }

            override fun onActivityCreated(
                activity: Activity,
                savedInstanceState: Bundle?,
            ) = Unit

            override fun onActivityStarted(activity: Activity) = Unit

            override fun onActivityResumed(activity: Activity) = Unit

            override fun onActivityPaused(activity: Activity) = Unit

            override fun onActivityStopped(activity: Activity) = Unit

            override fun onActivitySaveInstanceState(
                activity: Activity,
                outState: Bundle,
            ) = Unit

            override fun onActivityDestroyed(activity: Activity) = Unit
        }

    @Before fun adoptAnother() {
        other = runBlocking { container.petRepository.adopt("Marmalade", Species.CAT, Coat.Calico) }
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        app.registerActivityLifecycleCallbacks(pacing)
    }

    @After fun closeApp() {
        phone.pause().stop().destroy()
        app.unregisterActivityLifecycleCallbacks(pacing)
        job.cancel()
    }

    /** What the phone sends when the player taps the notification that says the pet is hungry. */
    private fun hungryNotification(petId: Long): Intent {
        val helper = NotificationHelper(app, container.settings, looperClock, TimeZone.UTC)
        val settings = NotificationSettings(true, true, true, true, quietStartHour = 22, quietEndHour = 7)
        val notifications = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        notifications.cancelAll()
        runBlocking {
            helper.maybeNotify(pet(5, id = petId, stats = PetStats(0f, 100f, 100f, 100f)), settings)
            // Fed again, so that the next time it is hungry counts as a new one.
            helper.maybeNotify(pet(5, id = petId, stats = PetStats(100f, 100f, 100f, 100f)), settings)
        }
        return shadowOf(shadowOf(notifications).allNotifications.single().contentIntent).savedIntent
    }

    private fun open(intent: Intent = Intent(app, MainActivity::class.java)) {
        phone = Robolectric.buildActivity(MainActivity::class.java, intent).setup()
        activity = phone.get()
    }

    private fun waitForRoomOf(name: String) = waitFor("room of $name") { sees(name) && sees("Lead") }

    @Test fun `with the app closed, it opens with the pet from the notification`() {
        open(hungryNotification(cat))
        waitForRoomOf("Biscuit")
    }

    @Test fun `with the app open, the pet from the notification comes in`() {
        open()
        waitForRoomOf("Marmalade")
        phone.newIntent(hungryNotification(cat))
        waitForRoomOf("Biscuit")
    }

    @Test fun `with the app in the background, it comes back with the pet from the notification`() {
        open()
        waitForRoomOf("Marmalade")
        phone.pause().stop()
        phone.newIntent(hungryNotification(cat))
        phone.restart().start().resume()
        waitForRoomOf("Biscuit")
    }

    private fun switchTo(petId: Long) = runBlocking { container.petRepository.setActive(petId) }

    private fun active() = runBlocking { container.petRepository.observeActive().first() }?.id

    /** Long enough for a tap that shouldn't do anything to do it all the same. */
    private fun giveItTime() =
        repeat(20) {
            idle(50)
            Thread.sleep(5)
        }

    @Test fun `a second notification for the same pet works like the first`() {
        open(hungryNotification(cat))
        waitForRoomOf("Biscuit")
        switchTo(other)
        waitForRoomOf("Marmalade")
        phone.newIntent(hungryNotification(cat))
        waitForRoomOf("Biscuit")
    }

    @Test fun `turning the phone doesn't follow a notification again`() {
        open()
        waitForRoomOf("Marmalade")
        phone.newIntent(hungryNotification(cat))
        waitForRoomOf("Biscuit")
        switchTo(other)
        waitForRoomOf("Marmalade")
        phone.recreate()
        activity = phone.get()
        waitForRoomOf("Marmalade")
        giveItTime()
        assertThat(active()).isEqualTo(other)
        // It still listens after that.
        phone.newIntent(hungryNotification(cat))
        waitForRoomOf("Biscuit")
    }

    @Test fun `turning the phone doesn't bring back the notification that opened the app`() {
        open(hungryNotification(cat))
        waitForRoomOf("Biscuit")
        // A newer one, so that the one that opened the app isn't the last that was followed.
        phone.newIntent(hungryNotification(other))
        waitForRoomOf("Marmalade")
        phone.recreate()
        activity = phone.get()
        waitForRoomOf("Marmalade")
        giveItTime()
        assertThat(active()).isEqualTo(other)
    }

    @Test fun `opening the app from the recent apps doesn't follow its old notification again`() {
        open(hungryNotification(cat).addFlags(Intent.FLAG_ACTIVITY_LAUNCHED_FROM_HISTORY))
        waitForRoomOf("Marmalade")
        giveItTime()
        assertThat(active()).isEqualTo(other)
    }

    @Test fun `a notification for a pet that is gone changes nothing`() {
        open()
        waitForRoomOf("Marmalade")
        click("Settings")
        waitFor("settings") { sees("Vibration") }
        phone.newIntent(hungryNotification(other + 1))
        giveItTime()
        assertThat(active()).isEqualTo(other)
        assertThat(sees("Vibration")).isTrue()
    }

    @Test fun `a tap in the settings leads to the living room`() {
        open()
        waitForRoomOf("Marmalade")
        click("Settings")
        waitFor("settings") { sees("Vibration") }
        phone.newIntent(hungryNotification(cat))
        waitForRoomOf("Biscuit")
    }

    @Test fun `a tap leads to the living room when Android closed the app in the settings`() {
        open()
        waitForRoomOf("Marmalade")
        click("Settings")
        waitFor("settings") { sees("Vibration") }
        val saved = Bundle()
        phone
            .pause()
            .stop()
            .saveInstanceState(saved)
            .destroy()
        phone = Robolectric.buildActivity(MainActivity::class.java, Intent(app, MainActivity::class.java)).create(saved)
        phone.newIntent(hungryNotification(cat))
        phone
            .start()
            .restoreInstanceState(saved)
            .postCreate(saved)
            .resume()
            .visible()
        activity = phone.get()
        waitForRoomOf("Biscuit")
    }

    @Test fun `a tap on the adoption screen leads to the living room`() {
        open()
        waitForRoomOf("Marmalade")
        click("Switch pet")
        waitFor("list") { sheetShows("Adopt new pet") }
        clickInSheet("Adopt new pet")
        waitFor("litter") { sees("Adopt a Pet") }
        phone.newIntent(hungryNotification(cat))
        waitForRoomOf("Biscuit")
    }

    @Test fun `a tap closes the list of pets, unless its pet is gone`() {
        open()
        waitForRoomOf("Marmalade")
        click("Switch pet")
        waitFor("list") { sheetShows("Your pets") }
        phone.newIntent(hungryNotification(other + 1))
        giveItTime()
        assertThat(sheet.isShowing).isTrue()
        phone.newIntent(hungryNotification(cat))
        waitForRoomOf("Biscuit")
        waitFor("closed list") { !sheet.isShowing }
    }

    @Test fun `a tap during a walk waits at home, and the cat in the park brings its find there`() {
        open()
        waitForRoomOf("Marmalade")
        goOut()
        // The cat may be distracted on the way, and even find something there.
        waitFor("searched bush", each = { if (sees("Keep")) click("Keep") else click("Bush") }) { sees("Bush, searched") }
        phone.newIntent(hungryNotification(cat))
        waitFor("Biscuit to be current") { active() == cat }
        giveItTime()
        assertThat(sees("Bush, searched")).isTrue()
        idle(1_500)
        click("Go home")
        waitForRoomOf("Biscuit")
        waitFor("saved walk") { finds(other).size == 1 }
        giveItTime()
        assertThat(sees("Empty shelf")).isTrue()
        assertThat(finds(cat)).isEmpty()
        assertThat(walkEvents()).isEqualTo(1)
    }
}
