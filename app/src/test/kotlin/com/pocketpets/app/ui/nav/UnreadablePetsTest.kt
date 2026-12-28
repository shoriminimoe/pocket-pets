package com.pocketpets.app.ui.nav

import android.app.NotificationManager
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.testing.TestListenableWorkerBuilder
import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.LocalNotificationTap
import com.pocketpets.app.NotificationTap
import com.pocketpets.app.PocketPetsApp
import com.pocketpets.app.di.AppContainer
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.Species
import com.pocketpets.app.ui.ScreenTest
import com.pocketpets.app.work.PetCareWorker
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertThrows
import org.junit.Before
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

/** The file with the pets was written by a version of the app that this one can't follow. */
class UnreadablePetsTest : ScreenTest() {
    private val app = ApplicationProvider.getApplicationContext<PocketPetsApp>()
    private var version = 0
    private var cat = 0L

    /** As after closing the app and starting it again. */
    private fun restart() {
        app.container.database.close()
        app.container = AppContainer(app, looperClock)
    }

    private fun <T> inFile(use: (SQLiteDatabase) -> T): T =
        SQLiteDatabase.openDatabase(app.getDatabasePath("pocket_pets.db").path, null, SQLiteDatabase.OPEN_READWRITE).use(use)

    private fun everythingInFile() =
        inFile { db ->
            db.rawQuery("SELECT * FROM pets", null).use { rows ->
                buildList { while (rows.moveToNext()) add((0 until rows.columnCount).map(rows::getString)) } to db.version
            }
        }

    @Before fun raiseAPetInANewerVersion() {
        app.container = AppContainer(app, looperClock)
        cat = runBlocking { app.container.petRepository.adopt("Biscuit", Species.CAT, Coat.Ginger) }
        restart()
        inFile {
            version = it.version
            it.execSQL("ALTER TABLE pets ADD COLUMN hat TEXT NOT NULL DEFAULT 'Bowler'")
            it.version = version + 1
        }
    }

    @After fun close() = app.container.database.close()

    private fun petsNow() =
        runBlocking {
            app.container.petRepository
                .observeAll()
                .first()
        }

    @Test fun `a file from a newer version is left as it was`() {
        val before = everythingInFile()
        assertThat(before.first.single()).containsAtLeast("Biscuit", "Bowler")
        assertThrows(IllegalStateException::class.java) { petsNow() }
        restart()
        assertThat(everythingInFile()).isEqualTo(before)
    }

    @Test fun `the pets are back as soon as the app can read the file`() {
        assertThrows(IllegalStateException::class.java) { petsNow() }
        restart()
        inFile { it.version = version }
        assertThat(petsNow().map { it.name }).containsExactly("Biscuit")
    }

    private fun sees(label: String) =
        semantics().any { node -> node.getOrNull(SemanticsProperties.Text).orEmpty().any { label in it.text } }

    /** The database has threads of its own, so give those some real time too. */
    private fun waitFor(label: String) {
        repeat(1_500) {
            if (sees(label)) return
            idle(100)
            Thread.sleep(2)
        }
        error("no $label")
    }

    private fun showsTheirSafety(name: String) {
        val before = everythingInFile()
        // The tap on a notification changes the current pet, so it must not get through either.
        render(name, afterStart = {
            waitFor("Your pets are safe")
            assertThat(semantics().filter { it.getOrNull(SemanticsActions.OnClick) != null }).isEmpty()
            assertThat(sees("Adopt")).isFalse()
        }) { CompositionLocalProvider(LocalNotificationTap provides NotificationTap(cat, number = 1)) { AppNav() } }
        restart()
        assertThat(everythingInFile()).isEqualTo(before)
    }

    @Test fun `the player hears that the pets are safe, and can't adopt`() = showsTheirSafety("unreadable")

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun `the message on a small phone with large text`() {
        RuntimeEnvironment.setFontScale(1.5f)
        showsTheirSafety("unreadable_small")
    }

    @Test
    @Config(qualifiers = "w914dp-h411dp-420dpi")
    fun `the message on its side`() = showsTheirSafety("unreadable_landscape")

    @Test fun `the same goes for a file with the same version but other tables`() {
        inFile {
            it.version = version
            it.execSQL("UPDATE room_master_table SET identity_hash = 'another branch'")
        }
        showsTheirSafety("unreadable_same_version")
    }

    @Test fun `the worker leaves the file alone, and says nothing`() {
        val before = everythingInFile()
        val result = runBlocking { TestListenableWorkerBuilder<PetCareWorker>(app).build().doWork() }
        assertThat(result).isEqualTo(ListenableWorker.Result.success())
        val notifications = app.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        assertThat(shadowOf(notifications).allNotifications).isEmpty()
        restart()
        assertThat(everythingInFile()).isEqualTo(before)
    }
}
