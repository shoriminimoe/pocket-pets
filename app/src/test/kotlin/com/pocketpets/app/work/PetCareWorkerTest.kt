package com.pocketpets.app.work

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.data.db.AppDatabase
import com.pocketpets.app.data.repo.PetRepo
import com.pocketpets.app.data.repo.PetRepository
import com.pocketpets.app.data.settings.SettingsDataStore
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.Species
import com.pocketpets.app.testing.FakeClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
class PetCareWorkerTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: PetRepository
    private val clock = FakeClock(Instant.parse("2026-01-01T12:00:00Z"))

    @Before fun setup() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        db =
            Room
                .inMemoryDatabaseBuilder(ctx, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        repo = PetRepository(db, clock, TimeZone.UTC)
    }

    @After fun teardown() {
        db.close()
    }

    private val app = ApplicationProvider.getApplicationContext<android.app.Application>()
    private val settings = SettingsDataStore(app)
    private val notifications = NotificationHelper(app, settings, clock, TimeZone.UTC)
    private val kinds = listOf(NotificationHelper.EVT_HUNGRY, NotificationHelper.EVT_DIRTY, NotificationHelper.EVT_SAD)

    private fun worker(pets: PetRepo) =
        TestListenableWorkerBuilder<PetCareWorker>(app)
            .setWorkerFactory(
                object : WorkerFactory() {
                    override fun createWorker(
                        appContext: android.content.Context,
                        workerClassName: String,
                        workerParameters: WorkerParameters,
                    ): ListenableWorker = PetCareWorker(appContext, workerParameters, pets, settings, notifications, canReadPets = { true })
                },
            ).build()

    private fun showing() =
        shadowOf(app.getSystemService(NotificationManager::class.java)).allNotifications.map {
            it.extras.getString(Notification.EXTRA_TEXT)
        }

    private suspend fun flagsOf(id: Long) = kinds.filter { settings.isNotifyFlagSet(id, it) }

    /** Adopts a pet and leaves it alone for so long that it needs everything. */
    private suspend fun neglect(vararg names: String): List<Long> {
        shadowOf(app).grantPermissions(Manifest.permission.POST_NOTIFICATIONS)
        val ids = names.map { repo.adopt(it, Species.CAT, Coat.Ginger) }
        // All tests in a process share one store.
        ids.forEach { id -> kinds.forEach { settings.setNotifyFlag(id, it, false) } }
        clock.advanceBy(48L * 3_600_000)
        return ids
    }

    @Test fun `a pet that is forgotten takes its notifications with it, and nobody else's`() =
        runTest {
            val (miso, biscuit) = neglect("Miso", "Biscuit")
            worker(repo).doWork()
            assertThat(showing()).containsAtLeast("Miso is hungry!", "Biscuit is hungry!")
            val others = showing().filterNot { "Miso" in it.orEmpty() }
            notifications.forget(miso)
            assertThat(showing()).containsExactlyElementsIn(others)
            assertThat(flagsOf(miso)).isEmpty()
            assertThat(flagsOf(biscuit)).isNotEmpty()
        }

    /** The pet is released just after the worker has read it. */
    @Test fun `a pet that is released while the worker runs doesn't come back`() =
        runTest {
            val (miso, biscuit) = neglect("Miso", "Biscuit")
            var reads = 0
            val interrupted =
                object : PetRepo by repo {
                    override suspend fun getById(id: Long) =
                        repo.getById(id).also {
                            if (id == miso && reads++ == 0) {
                                repo.release(miso)
                                notifications.forget(miso)
                            }
                        }
                }
            assertThat(worker(interrupted).doWork()).isInstanceOf(ListenableWorker.Result.Success::class.java)
            assertThat(reads).isAtLeast(1)
            assertThat(showing().filter { "Miso" in it.orEmpty() }).isEmpty()
            assertThat(showing()).contains("Biscuit is hungry!")
            assertThat(flagsOf(miso)).isEmpty()
            assertThat(repo.observeAll().first().map { it.id }).containsExactly(biscuit)
        }

    @Test fun `worker decays all pets`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            clock.advanceBy(4L * 3_600_000)
            val result = worker(repo).doWork()
            assertThat(result).isInstanceOf(ListenableWorker.Result.Success::class.java)
            assertThat(repo.getById(id)!!.stats.hunger).isWithin(0.01f).of(68f)
        }
}
