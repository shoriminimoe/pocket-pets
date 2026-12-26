package com.pocketpets.app.data.repo

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.data.db.AppDatabase
import com.pocketpets.app.data.db.FindEntity
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.Species
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.testing.FakeClock
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
class CollectionRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var collection: CollectionRepository
    private val clock = FakeClock(Instant.parse("2026-12-24T12:00:00Z"))
    private var biscuit = 0L

    @Before fun setup() =
        runTest {
            db =
                Room
                    .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
                    .allowMainThreadQueries()
                    .build()
            collection = CollectionRepository(db, clock)
            biscuit = PetRepository(db, clock, TimeZone.UTC).adopt("Biscuit", Species.CAT, Coat.Ginger)
        }

    @After fun teardown() = db.close()

    private suspend fun bringHome(vararg finds: Find) = finds.forEach { db.findDao().bringHome(it.name, biscuit, clock.now()) }

    private suspend fun shelf(): List<Find?> =
        collection.observe().first().let { all -> List(4) { slot -> all.firstOrNull { it.shelf == slot }?.find } }

    @Test fun `a new find goes on the shelf while there is room`() =
        runTest {
            bringHome(Find.Feather, Find.Marble)
            assertThat(shelf()).containsExactly(Find.Feather, Find.Marble, null, null).inOrder()
        }

    @Test fun `the fifth goes in the cabinet`() =
        runTest {
            bringHome(Find.Feather, Find.Marble, Find.Twig, Find.Acorn, Find.Daisy)
            assertThat(shelf()).containsExactly(Find.Feather, Find.Marble, Find.Twig, Find.Acorn).inOrder()
            assertThat(collection.owned()).contains(Find.Daisy)
        }

    @Test fun `a second of the same changes nothing`() =
        runTest {
            bringHome(Find.Feather)
            collection.takeOffShelf(Find.Feather)
            val before = collection.observe().first()
            clock.advanceBy(86_400_000)
            bringHome(Find.Feather)
            assertThat(collection.observe().first()).isEqualTo(before)
        }

    @Test fun `putting a find on a full place sends the other back`() =
        runTest {
            bringHome(Find.Feather, Find.Marble, Find.Twig, Find.Acorn, Find.Daisy)
            collection.putOnShelf(Find.Daisy, 1)
            assertThat(shelf()).containsExactly(Find.Feather, Find.Daisy, Find.Twig, Find.Acorn).inOrder()
            assertThat(collection.owned()).contains(Find.Marble)
        }

    @Test fun `moving a find along the shelf leaves its old place empty`() =
        runTest {
            bringHome(Find.Feather)
            collection.putOnShelf(Find.Feather, 3)
            assertThat(shelf()).containsExactly(null, null, null, Find.Feather).inOrder()
        }

    @Test fun `the first gap on the shelf is filled`() =
        runTest {
            bringHome(Find.Feather, Find.Marble, Find.Twig)
            collection.takeOffShelf(Find.Marble)
            bringHome(Find.Acorn)
            assertThat(shelf()).containsExactly(Find.Feather, Find.Acorn, Find.Twig, null).inOrder()
        }

    @Test fun `settle brings home what was carried, once`() =
        runTest {
            collection.carry(biscuit, Find.Twig)
            collection.carry(biscuit, Find.Marble)
            assertThat(collection.owned()).isEmpty()
            collection.settle()
            assertThat(collection.owned()).containsExactly(Find.Marble)
            collection.takeOffShelf(Find.Marble)
            collection.settle()
            assertThat(shelf()).containsExactly(null, null, null, null)
        }

    @Test fun `settle with nothing carried does nothing`() =
        runTest {
            collection.settle()
            assertThat(collection.owned()).isEmpty()
        }

    @Test fun `a find knows who found it and when`() =
        runTest {
            bringHome(Find.Marble)
            assertThat(collection.observe().first()).containsExactly(FoundItem(Find.Marble, "Biscuit", clock.now(), shelf = 0))
        }

    /** As after going back to an older version of the app. */
    @Test fun `an unknown find is skipped and kept`() =
        runTest {
            db.findDao().insert(FindEntity("MoonFish", biscuit, clock.now(), shelf = 0))
            bringHome(Find.Marble)
            assertThat(collection.owned()).containsExactly(Find.Marble)
            assertThat(shelf()).containsExactly(null, Find.Marble, null, null).inOrder()
            assertThat(db.findDao().observe().first()).hasSize(2)
        }
}
