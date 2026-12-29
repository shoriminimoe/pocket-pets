package com.pocketpets.app.data.repo

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.data.db.AppDatabase
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.Species
import com.pocketpets.app.domain.behavior.CatState
import com.pocketpets.app.domain.behavior.PetEnvironment
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.domain.park.WalkResult
import com.pocketpets.app.testing.FakeClock
import com.pocketpets.app.testing.InterleavingClock
import com.pocketpets.app.testing.update
import com.pocketpets.app.ui.sprite.Direction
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
class PetRepositoryTest {
    private lateinit var db: AppDatabase
    private lateinit var repo: PetRepository
    private val clock = FakeClock(Instant.parse("2026-01-01T12:00:00Z"))
    private val interleaving = InterleavingClock(clock)

    @Before fun setup() {
        val ctx = ApplicationProvider.getApplicationContext<android.content.Context>()
        db =
            Room
                .inMemoryDatabaseBuilder(ctx, AppDatabase::class.java)
                .allowMainThreadQueries()
                .build()
        repo = PetRepository(db, interleaving, TimeZone.UTC)
    }

    @After fun teardown() {
        db.close()
    }

    @Test fun `adopt creates a full-stat active pet`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            val pet = repo.observeActive().first()!!
            assertThat(pet.id).isEqualTo(id)
            assertThat(pet.name).isEqualTo("Whiskers")
            assertThat(pet.stats.hunger).isEqualTo(100f)
            assertThat(pet.isActive).isTrue()
        }

    @Test fun `a pet keeps the coat it was adopted with`() =
        runTest {
            val ids = Coat.entries.associateWith { repo.adopt(it.label, Species.CAT, it) }
            for ((coat, id) in ids) {
                repo.feed(id)
                assertThat(repo.getById(id)?.coat).isEqualTo(coat)
            }
        }

    @Test fun `renaming a pet changes its name and nothing else`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Calico)
            val current = repo.adopt("Marmalade", Species.CAT, Coat.Ginger)
            clock.advanceBy(2L * 3_600_000)
            repo.runDecayTick(id)
            val before = repo.getById(id)!!
            repo.rename(id, "  Miso ")
            assertThat(repo.getById(id)).isEqualTo(before.copy(name = "Miso"))
            assertThat(repo.getById(current)?.name).isEqualTo("Marmalade")
            assertThat(repo.observeActive().first()?.id).isEqualTo(current)
        }

    @Test fun `a pet keeps its new name when it is looked after`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            repo.rename(id, "Miso")
            repo.feed(id)
            assertThat(repo.getById(id)?.name).isEqualTo("Miso")
        }

    @Test fun `a pet can't lose its name`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            repo.rename(id, "Miso")
            for (name in listOf("", "  ", "x".repeat(21))) repo.rename(id, name)
            assertThat(repo.getById(id)?.name).isEqualTo("Miso")
        }

    @Test fun `feed bumps hunger and sets lastFedAt`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            clock.advanceBy(2L * 3_600_000)
            repo.feed(id)
            val pet = repo.getById(id)!!
            // After 2h decay (100 - 16 = 84), feed adds 40 → capped at 100
            assertThat(pet.stats.hunger).isEqualTo(100f)
            assertThat(pet.lastFedAt).isEqualTo(clock.now())
        }

    @Test fun `clean removes a poop when present`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            val dao = db.petDao()
            val withPoop = dao.getById(id)!!.copy(poopCount = 1)
            dao.update(withPoop)
            repo.clean(id)
            assertThat(repo.getById(id)!!.poopCount).isEqualTo(0)
        }

    @Test fun `clean with no poops increases cleanliness by 10`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            val dao = db.petDao()
            dao.update(dao.getById(id)!!.copy(cleanliness = 50f))
            repo.clean(id)
            assertThat(repo.getById(id)!!.stats.cleanliness).isWithin(0.01f).of(60f)
        }

    @Test fun `pet bumps happiness up to cap, then no-op`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            val dao = db.petDao()
            dao.update(dao.getById(id)!!.copy(happiness = 50f))
            repeat(5) { repo.pet(id) }
            val after5 = repo.getById(id)!!.stats.happiness
            repo.pet(id)
            val after6 = repo.getById(id)!!.stats.happiness
            assertThat(after6).isEqualTo(after5)
        }

    @Test fun `groom raises cleanliness by 25 and happiness by 2`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            val dao = db.petDao()
            dao.update(dao.getById(id)!!.copy(cleanliness = 40f, happiness = 40f))
            repo.groom(id)
            val after = repo.getById(id)!!.stats
            assertThat(after.cleanliness).isWithin(0.01f).of(65f)
            assertThat(after.happiness).isWithin(0.01f).of(42f)
        }

    @Test fun `groom clamps cleanliness at 100`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            val dao = db.petDao()
            dao.update(dao.getById(id)!!.copy(cleanliness = 90f))
            repo.groom(id)
            assertThat(repo.getById(id)!!.stats.cleanliness).isEqualTo(100f)
        }

    @Test fun `groom caps at 3 successful invocations per 10-minute window`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            val dao = db.petDao()
            dao.update(dao.getById(id)!!.copy(cleanliness = 0f))
            repeat(3) { repo.groom(id) }
            val after3 = repo.getById(id)!!.stats.cleanliness
            repo.groom(id)
            val after4 = repo.getById(id)!!.stats.cleanliness
            assertThat(after4).isEqualTo(after3)
        }

    @Test fun `groom window slides so it allows new grooms after 10 minutes`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            val dao = db.petDao()
            dao.update(dao.getById(id)!!.copy(cleanliness = 0f))
            repeat(3) { repo.groom(id) }
            clock.advanceBy(11L * 60 * 1000)
            dao.update(dao.getById(id)!!.copy(cleanliness = 0f))
            repo.groom(id)
            assertThat(repo.getById(id)!!.stats.cleanliness).isWithin(0.01f).of(25f)
        }

    @Test fun `setActive flips active flag exclusively`() =
        runTest {
            val a = repo.adopt("A", Species.CAT, Coat.Ginger)
            val b = repo.adopt("B", Species.CAT, Coat.Ginger)
            assertThat(repo.observeActive().first()!!.id).isEqualTo(b)
            repo.setActive(a)
            assertThat(repo.observeActive().first()!!.id).isEqualTo(a)
        }

    @Test fun `switching to a pet that doesn't exist leaves the current one active`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            repo.setActive(id + 1)
            assertThat(repo.observeActive().first()?.id).isEqualTo(id)
        }

    @Test fun `switching pets during a decay tick leaves only the new pet active`() =
        runTest {
            val b = repo.adopt("B", Species.CAT, Coat.Ginger)
            val a = repo.adopt("A", Species.CAT, Coat.Ginger)
            interleaving.duringNextUpdate { repo.setActive(b) }
            repo.runDecayTick(a)
            interleaving.join()
            val active = repo.observeAll().first().filter { it.isActive }
            assertThat(active.map { it.id }).containsExactly(b)
        }

    @Test fun `feeding during a decay tick keeps the effects of both`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            val dao = db.petDao()
            dao.update(dao.getById(id)!!.copy(hunger = 28f))
            clock.advanceBy(3_600_000)
            interleaving.duringNextUpdate { repo.feed(id) }
            repo.runDecayTick(id)
            interleaving.join()
            val pet = repo.getById(id)!!
            // 28 - 8 for the hour, + 40 for the meal.
            assertThat(pet.stats.hunger).isWithin(0.01f).of(60f)
            assertThat(pet.lastFedAt).isEqualTo(clock.now())
            assertThat(pet.lastTickAt).isEqualTo(clock.now())
            assertThat(careEventKinds(id)).containsExactly("auto_tick", "feed")
        }

    @Test fun `a care action whose event cannot be recorded changes nothing`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            val dao = db.petDao()
            dao.update(dao.getById(id)!!.copy(hunger = 20f))
            db.openHelper.writableDatabase.execSQL(
                "CREATE TRIGGER reject_events BEFORE INSERT ON care_events " +
                    "BEGIN SELECT RAISE(ABORT, 'rejected'); END",
            )
            assertThat(runCatching { repo.feed(id) }.isFailure).isTrue()
            assertThat(repo.getById(id)!!.stats.hunger).isEqualTo(20f)
        }

    @Test fun `each action records exactly one care event`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            repo.feed(id)
            repo.clean(id)
            repo.pet(id)
            repo.talk(id)
            repo.groom(id)
            repo.runDecayTick(id)
            assertThat(careEventKinds(id))
                .containsExactly("feed", "clean", "pet", "talk", "groom", "auto_tick")
                .inOrder()
        }

    @Test fun `a round is one care event`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            val dao = db.petDao()
            dao.update(dao.getById(id)!!.copy(happiness = 50f, energy = 80f))
            repo.play(id, leaps = 5)
            assertThat(careEventKinds(id)).containsExactly("play")
            val stats = repo.getById(id)!!.stats
            assertThat(stats.happiness).isEqualTo(60f)
            assertThat(stats.energy).isEqualTo(75f)
        }

    @Test fun `a game of hide and seek is one care event`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            val dao = db.petDao()
            dao.update(dao.getById(id)!!.copy(happiness = 50f, energy = 80f))
            repo.hideAndSeek(id, rounds = 3)
            assertThat(careEventKinds(id)).containsExactly("hide")
            val stats = repo.getById(id)!!.stats
            assertThat(stats.happiness).isEqualTo(65f)
            assertThat(stats.energy).isEqualTo(77f)
        }

    @Test fun `talking pays five times in ten minutes`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            val dao = db.petDao()
            dao.update(dao.getById(id)!!.copy(happiness = 50f))
            repeat(8) { repo.talk(id) }
            assertThat(repo.getById(id)!!.stats.happiness).isEqualTo(60f)
            // Petting has a limit of its own.
            repo.pet(id)
            assertThat(repo.getById(id)!!.stats.happiness).isEqualTo(65f)
        }

    @Test fun `remembers when the player last cared for a pet`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            val other = repo.adopt("Tom", Species.CAT, Coat.Ginger)
            assertThat(repo.lastCaredForAt(id)).isNull()
            repo.feed(id)
            val fed = clock.now()
            clock.advanceBy(3 * 60 * 60 * 1000L)
            repo.runDecayTick(id)
            repo.pet(other)
            assertThat(repo.lastCaredForAt(id)).isEqualTo(fed)
        }

    private fun careEventKinds(petId: Long): List<String> =
        db.query("SELECT kind FROM care_events WHERE petId = ? ORDER BY id", arrayOf(petId)).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.getString(0)) }
        }

    @Test fun `saveEnvironment then getEnvironment round-trips per pet`() =
        runTest {
            val a = repo.adopt("A", Species.CAT, Coat.Ginger)
            val b = repo.adopt("B", Species.CAT, Coat.Ginger)

            val envA =
                PetEnvironment(
                    catPosition = Position(80f, 90f),
                    catFacing = Direction.WEST,
                    catState = CatState.Lying,
                    bowlPosition = Position(20f, 30f),
                    bowlFilled = true,
                    toyPosition = Position(40f, 50f),
                )
            val envB =
                PetEnvironment(
                    catPosition = Position(120f, 100f),
                    catFacing = Direction.SOUTH,
                    catState = CatState.Idle,
                    bowlPosition = null,
                    bowlFilled = false,
                    toyPosition = null,
                )

            repo.saveEnvironment(a, envA)
            repo.saveEnvironment(b, envB)
            assertThat(repo.getEnvironment(a)).isEqualTo(envA)
            assertThat(repo.getEnvironment(b)).isEqualTo(envB)
        }

    @Test fun `getEnvironment returns null for unknown pet`() =
        runTest {
            assertThat(repo.getEnvironment(999L)).isNull()
        }

    @Test fun `saveEnvironment overwrites prior state for same pet`() =
        runTest {
            val id = repo.adopt("A", Species.CAT, Coat.Ginger)
            val first =
                PetEnvironment(
                    catPosition = Position(10f, 20f),
                    catFacing = Direction.NORTH,
                    catState = CatState.Walking,
                    bowlPosition = null,
                    bowlFilled = false,
                    toyPosition = null,
                )
            val second = first.copy(bowlFilled = true)
            repo.saveEnvironment(id, first)
            repo.saveEnvironment(id, second)
            assertThat(repo.getEnvironment(id)).isEqualTo(second)
        }

    @Test fun `only idle, walking and lying cats are saved as they are`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            for (state in CatState.entries) {
                repo.saveEnvironment(id, PetEnvironment(Position(1f, 2f), Direction.WEST, state, null, false, null))
                val expected = if (state in listOf(CatState.Walking, CatState.Lying)) state else CatState.Idle
                assertThat(repo.getEnvironment(id)?.catState).isEqualTo(expected)
            }
        }

    @Test fun `saveEnvironment collapses transient Eating to Idle before storing`() =
        runTest {
            val id = repo.adopt("A", Species.CAT, Coat.Ginger)
            val midEating =
                PetEnvironment(
                    catPosition = Position(40f, 160f),
                    catFacing = Direction.SOUTH,
                    catState = CatState.Eating,
                    bowlPosition = null,
                    bowlFilled = false,
                    toyPosition = null,
                )
            repo.saveEnvironment(id, midEating)
            // Eating/Playing have no exit timer once their stateUntil is lost.
            // The repository sanitises them to Idle on save so reads never see
            // a state with no exit condition.
            assertThat(repo.getEnvironment(id)?.catState).isEqualTo(CatState.Idle)
        }

    @Test fun `saveEnvironment collapses transient Playing to Idle before storing`() =
        runTest {
            val id = repo.adopt("A", Species.CAT, Coat.Ginger)
            val midPlaying =
                PetEnvironment(
                    catPosition = Position(60f, 70f),
                    catFacing = Direction.EAST,
                    catState = CatState.Playing,
                    bowlPosition = null,
                    bowlFilled = false,
                    toyPosition = Position(60f, 70f),
                )
            repo.saveEnvironment(id, midPlaying)
            assertThat(repo.getEnvironment(id)?.catState).isEqualTo(CatState.Idle)
        }

    private suspend fun finds(id: Long) = db.findDao().observe(id).first()

    @Test fun `a walk is one care event, and its find is saved with it`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            val dao = db.petDao()
            dao.update(dao.getById(id)!!.copy(happiness = 50f, energy = 80f))
            db.findDao().carry(id, Find.Marble.name)
            repo.walk(WalkResult(id, searches = 4, find = Find.Marble))
            assertThat(careEventKinds(id)).containsExactly("walk")
            assertThat(repo.getById(id)!!.stats.happiness).isEqualTo(58f)
            assertThat(repo.getById(id)!!.stats.energy).isEqualTo(65f)
            assertThat(finds(id).map { it.find }).containsExactly("Marble")
            assertThat(db.findDao().carried()).isEmpty()
        }

    @Test fun `fish eaten on a walk are saved with it`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            val dao = db.petDao()
            dao.update(dao.getById(id)!!.copy(hunger = 40f))
            repo.walk(WalkResult(id, searches = 3, find = Find.Koi, eaten = 2))
            assertThat(careEventKinds(id)).containsExactly("walk")
            assertThat(repo.getById(id)!!.stats.hunger).isEqualTo(70f)
            assertThat(finds(id).map { it.find }).containsExactly("Koi")
        }

    @Test fun `a walk without a search is no care, but its find still counts`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            val before = repo.getById(id)
            repo.walk(WalkResult(id, searches = 0, find = Find.Daisy))
            assertThat(careEventKinds(id)).isEmpty()
            assertThat(repo.getById(id)).isEqualTo(before)
            assertThat(finds(id).map { it.find }).containsExactly("Daisy")
        }

    @Test fun `the pet that went gets the credit, not the active one`() =
        runTest {
            val walker = repo.adopt("Biscuit", Species.CAT, Coat.Ginger)
            val other = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            repo.walk(WalkResult(walker, searches = 2, find = Find.Marble))
            assertThat(repo.getById(walker)!!.stats.energy).isEqualTo(85f)
            assertThat(repo.getById(other)!!.stats.energy).isEqualTo(100f)
            assertThat(finds(walker).map { it.find }).containsExactly("Marble")
            assertThat(finds(other)).isEmpty()
        }

    @Test fun `a walk that cannot be saved whole isn't saved at all`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            db.openHelper.writableDatabase.execSQL("DROP TABLE carried_find")
            val before = repo.getById(id)
            assertThat(runCatching { repo.walk(WalkResult(id, searches = 2, find = Find.Marble)) }.isFailure).isTrue()
            assertThat(repo.getById(id)).isEqualTo(before)
            assertThat(careEventKinds(id)).isEmpty()
        }

    @Test fun `a find that got home on its own is not added again`() =
        runTest {
            val id = repo.adopt("Whiskers", Species.CAT, Coat.Ginger)
            db.findDao().carry(id, Find.Marble.name)
            db.findDao().settle(clock.now())
            repo.walk(WalkResult(id, searches = 2, find = Find.Marble))
            assertThat(finds(id)).hasSize(1)
        }

    // -- releasing a pet

    /** A pet that has everything a pet can have. */
    private suspend fun settledPet(name: String): Long {
        val id = repo.adopt(name, Species.CAT, Coat.Ginger)
        repo.feed(id)
        repo.saveEnvironment(id, PetEnvironment(Position(1f, 2f), Direction.SOUTH, CatState.Idle, null, bowlFilled = true, null))
        repo.walk(WalkResult(id, searches = 1, find = Find.Marble))
        repo.comeBack(id)
        db.findDao().carry(id, Find.Twig.name)
        return id
    }

    /** The tables with a row about this pet. */
    private fun tablesWith(id: Long): List<String> {
        val tables = mutableListOf<String>()
        db.query("SELECT name FROM sqlite_master WHERE type = 'table'", null).use { while (it.moveToNext()) tables += it.getString(0) }
        return tables.filter { table ->
            val columns = mutableListOf<String>()
            db.query("PRAGMA table_info('$table')", null).use { while (it.moveToNext()) columns += it.getString(1) }
            val column = if (table == "pets") "id" else "petId"
            column in columns && db.query("SELECT 1 FROM $table WHERE $column = $id", null).use { it.count > 0 }
        }
    }

    private suspend fun activeIds() =
        repo
            .observeAll()
            .first()
            .filter { it.isActive }
            .map { it.id }

    @Test fun `everything that belongs to a released pet goes with it`() =
        runTest {
            val miso = settledPet("Miso")
            val biscuit = settledPet("Biscuit")
            val everywhere = listOf("pets", "care_events", "pet_environment", "finds", "carried_find", "surprises")
            assertThat(tablesWith(miso)).containsExactlyElementsIn(everywhere)
            repo.release(miso)
            assertThat(tablesWith(miso)).isEmpty()
            assertThat(tablesWith(biscuit)).containsExactlyElementsIn(everywhere)
        }

    @Test fun `after the current pet comes the first that is left`() =
        runTest {
            val (one, two, three) = listOf("One", "Two", "Three").map { repo.adopt(it, Species.CAT, Coat.Ginger) }
            repo.release(three)
            assertThat(activeIds()).containsExactly(one)
            repo.release(one)
            assertThat(activeIds()).containsExactly(two)
        }

    @Test fun `releasing another pet leaves the current one alone`() =
        runTest {
            val one = repo.adopt("One", Species.CAT, Coat.Ginger)
            val two = repo.adopt("Two", Species.CAT, Coat.Ginger)
            repo.adopt("Three", Species.CAT, Coat.Ginger)
            repo.setActive(two)
            repo.release(one)
            assertThat(activeIds()).containsExactly(two)
            repo.release(99)
            assertThat(activeIds()).containsExactly(two)
        }

    @Test fun `the last pet can go too, and the next one to be adopted is current`() =
        runTest {
            repo.release(repo.adopt("Miso", Species.CAT, Coat.Ginger))
            assertThat(repo.observeAll().first()).isEmpty()
            assertThat(repo.observeActive().first()).isNull()
            val next = repo.adopt("Biscuit", Species.CAT, Coat.Ginger)
            assertThat(activeIds()).containsExactly(next)
        }

    @Test fun `whatever still arrives for a released pet does nothing`() =
        runTest {
            val biscuit = repo.adopt("Biscuit", Species.CAT, Coat.Ginger)
            val miso = settledPet("Miso")
            val room = checkNotNull(repo.getEnvironment(miso))
            repo.release(miso)
            repo.saveEnvironment(miso, room)
            repo.feed(miso)
            repo.play(miso, leaps = 3)
            repo.walk(WalkResult(miso, searches = 2, find = Find.Marble))
            repo.runDecayTick(miso)
            repo.rename(miso, "Ghost")
            repo.dropSurprise(miso)
            assertThat(repo.sortOut(miso)).isNull()
            assertThat(repo.comeBack(miso)).isNull()
            assertThat(repo.setActive(miso)).isFalse()
            assertThat(tablesWith(miso)).isEmpty()
            assertThat(activeIds()).containsExactly(biscuit)
        }
}
