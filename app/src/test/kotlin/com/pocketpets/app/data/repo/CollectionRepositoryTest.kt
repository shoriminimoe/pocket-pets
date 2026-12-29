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
    private var miso = 0L

    @Before fun setup() =
        runTest {
            db =
                Room
                    .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
                    .allowMainThreadQueries()
                    .build()
            collection = CollectionRepository(db, clock)
            val pets = PetRepository(db, clock, TimeZone.UTC)
            biscuit = pets.adopt("Biscuit", Species.CAT, Coat.Ginger)
            miso = pets.adopt("Miso", Species.CAT, Coat.Calico)
        }

    @After fun teardown() = db.close()

    private suspend fun bringHome(
        vararg finds: Find,
        pet: Long = biscuit,
    ) = finds.forEach { db.findDao().bringHome(pet, it.name, clock.now()) }

    private suspend fun shelf(pet: Long = biscuit): List<Find?> =
        collection.observe(pet).first().let { all -> List(4) { slot -> all.firstOrNull { it.shelf == slot }?.find } }

    @Test fun `a new find goes on the shelf while there is room`() =
        runTest {
            bringHome(Find.Feather, Find.Marble)
            assertThat(shelf()).containsExactly(Find.Feather, Find.Marble, null, null).inOrder()
        }

    @Test fun `the fifth goes in the cabinet`() =
        runTest {
            bringHome(Find.Feather, Find.Marble, Find.Twig, Find.Acorn, Find.Daisy)
            assertThat(shelf()).containsExactly(Find.Feather, Find.Marble, Find.Twig, Find.Acorn).inOrder()
            assertThat(collection.owned(biscuit)).contains(Find.Daisy)
        }

    @Test fun `a second of the same changes nothing`() =
        runTest {
            bringHome(Find.Feather)
            collection.takeOffShelf(biscuit, Find.Feather)
            val before = collection.observe(biscuit).first()
            clock.advanceBy(86_400_000)
            bringHome(Find.Feather)
            assertThat(collection.observe(biscuit).first()).isEqualTo(before)
        }

    @Test fun `putting a find on a full place sends the other back`() =
        runTest {
            bringHome(Find.Feather, Find.Marble, Find.Twig, Find.Acorn, Find.Daisy)
            collection.putOnShelf(biscuit, Find.Daisy, 1)
            assertThat(shelf()).containsExactly(Find.Feather, Find.Daisy, Find.Twig, Find.Acorn).inOrder()
            assertThat(collection.owned(biscuit)).contains(Find.Marble)
        }

    @Test fun `moving a find along the shelf leaves its old place empty`() =
        runTest {
            bringHome(Find.Feather)
            collection.putOnShelf(biscuit, Find.Feather, 3)
            assertThat(shelf()).containsExactly(null, null, null, Find.Feather).inOrder()
        }

    @Test fun `the first gap on the shelf is filled`() =
        runTest {
            bringHome(Find.Feather, Find.Marble, Find.Twig)
            collection.takeOffShelf(biscuit, Find.Marble)
            bringHome(Find.Acorn)
            assertThat(shelf()).containsExactly(Find.Feather, Find.Acorn, Find.Twig, null).inOrder()
        }

    @Test fun `settle brings home what was carried, once`() =
        runTest {
            collection.carry(biscuit, Find.Twig)
            collection.carry(biscuit, Find.Marble)
            assertThat(collection.owned(biscuit)).isEmpty()
            collection.settle()
            assertThat(collection.owned(biscuit)).containsExactly(Find.Marble)
            collection.takeOffShelf(biscuit, Find.Marble)
            collection.settle()
            assertThat(shelf()).containsExactly(null, null, null, null)
        }

    @Test fun `settle with nothing carried does nothing`() =
        runTest {
            collection.settle()
            assertThat(collection.owned(biscuit)).isEmpty()
        }

    @Test fun `a find knows when it was found`() =
        runTest {
            bringHome(Find.Marble)
            assertThat(collection.observe(biscuit).first()).containsExactly(FoundItem(Find.Marble, clock.now(), shelf = 0))
        }

    /** As after going back to an older version of the app. */
    @Test fun `an unknown find is skipped and kept`() =
        runTest {
            db.findDao().insert(FindEntity(biscuit, "MoonFish", clock.now(), shelf = 0))
            bringHome(Find.Marble)
            assertThat(collection.owned(biscuit)).containsExactly(Find.Marble)
            assertThat(shelf()).containsExactly(null, Find.Marble, null, null).inOrder()
            assertThat(db.findDao().observe(biscuit).first()).hasSize(2)
        }

    @Test fun `two pets can have the same, each on its own shelf`() =
        runTest {
            bringHome(Find.Feather, Find.Marble)
            bringHome(Find.Marble, Find.Twig, pet = miso)
            assertThat(shelf()).containsExactly(Find.Feather, Find.Marble, null, null).inOrder()
            assertThat(shelf(miso)).containsExactly(Find.Marble, Find.Twig, null, null).inOrder()
            assertThat(collection.owned(miso)).containsExactly(Find.Marble, Find.Twig)
        }

    @Test fun `moving something on one shelf leaves the other alone`() =
        runTest {
            bringHome(Find.Feather, Find.Marble)
            bringHome(Find.Marble, Find.Twig, pet = miso)
            collection.putOnShelf(biscuit, Find.Marble, 0)
            assertThat(shelf()).containsExactly(Find.Marble, null, null, null).inOrder()
            collection.takeOffShelf(biscuit, Find.Marble)
            assertThat(shelf()).containsExactly(null, null, null, null)
            assertThat(shelf(miso)).containsExactly(Find.Marble, Find.Twig, null, null).inOrder()
        }

    @Test fun `what each pet was carrying goes to that pet`() =
        runTest {
            collection.carry(biscuit, Find.Twig)
            collection.carry(miso, Find.Marble)
            bringHome(Find.Acorn)
            collection.settle()
            assertThat(collection.owned(biscuit)).containsExactly(Find.Acorn)
            assertThat(collection.owned(miso)).containsExactly(Find.Marble)
        }

    @Test fun `treasures go when their pet goes, and nothing more is brought to it`() =
        runTest {
            bringHome(Find.Feather)
            bringHome(Find.Feather, pet = miso)
            collection.carry(biscuit, Find.Twig)
            db.openHelper.writableDatabase.execSQL("DELETE FROM pets WHERE id = $biscuit")
            collection.settle()
            collection.carry(biscuit, Find.Koi)
            bringHome(Find.Marble)
            assertThat(db.findDao().names(biscuit)).isEmpty()
            assertThat(db.findDao().carried()).isEmpty()
            assertThat(collection.owned(miso)).containsExactly(Find.Feather)
        }
}
