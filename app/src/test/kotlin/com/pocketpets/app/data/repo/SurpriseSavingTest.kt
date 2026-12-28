package com.pocketpets.app.data.repo

import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.data.db.AppDatabase
import com.pocketpets.app.data.db.CarriedFindEntity
import com.pocketpets.app.data.db.SurpriseEntity
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.Species
import com.pocketpets.app.domain.behavior.CatState
import com.pocketpets.app.domain.behavior.PetEnvironment
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.domain.behavior.Surprise
import com.pocketpets.app.domain.behavior.Waiting
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.domain.park.WalkResult
import com.pocketpets.app.testing.FakeClock
import com.pocketpets.app.testing.update
import com.pocketpets.app.ui.sprite.Direction
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.TimeZone
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

@RunWith(RobolectricTestRunner::class)
class SurpriseSavingTest {
    private val clock = FakeClock(Instant.parse("2026-01-01T12:00:00Z"))
    private val db =
        Room
            .inMemoryDatabaseBuilder(ApplicationProvider.getApplicationContext(), AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()

    /** Says yes to every chance there is. */
    private object Lucky : Random() {
        override fun nextBits(bitCount: Int) = 0
    }

    private val repo = PetRepository(db, clock, TimeZone.UTC, Lucky)

    @After fun close() = db.close()

    private fun pass(time: Duration) = clock.advanceBy(time.inWholeMilliseconds)

    private suspend fun catWith(
        waiting: Surprise?,
        gift: Find? = null,
        last: Surprise? = waiting,
    ): Long {
        val id = repo.adopt("Biscuit", Species.CAT, Coat.Ginger)
        db.petDao().update(db.petDao().getById(id)!!.copy(happiness = 50f))
        db.surpriseDao().save(SurpriseEntity(id, clock.now(), waiting?.name, gift?.name, last?.name))
        return id
    }

    private suspend fun happiness(id: Long) = repo.getById(id)!!.stats.happiness

    @Test fun `the first visit only starts the clock`() =
        runTest {
            val id = repo.adopt("Biscuit", Species.CAT, Coat.Ginger)
            pass(30.hours)
            assertThat(repo.comeBack(id)).isNull()
            pass(2.hours)
            assertThat(repo.comeBack(id)).isNull()
            pass(3.hours)
            assertThat(repo.comeBack(id)).isNotNull()
        }

    @Test fun `every look at the cat starts the three hours again`() =
        runTest {
            val id = catWith(null)
            repeat(5) {
                pass(170.minutes)
                assertThat(repo.comeBack(id)).isNull()
            }
        }

    @Test fun `so does a walk with it`() =
        runTest {
            val id = catWith(null)
            pass(5.hours)
            repo.walk(WalkResult(id, searches = 0, find = null))
            assertThat(repo.comeBack(id)).isNull()
        }

    @Test fun `a clock that was turned back starts them again too`() =
        runTest {
            val id = catWith(null)
            pass((-48).hours)
            assertThat(repo.comeBack(id)).isNull()
            pass(3.hours)
            assertThat(repo.comeBack(id)).isNotNull()
        }

    @Test fun `it waits, and nothing comes on top of it`() =
        runTest {
            val id = catWith(null)
            pass(4.hours)
            val first = repo.comeBack(id)!!
            repeat(5) {
                pass(20.hours)
                assertThat(PetRepository(db, clock, TimeZone.UTC, Random(it)).comeBack(id)).isEqualTo(first)
            }
        }

    @Test fun `the next one is something else`() =
        runTest {
            val id = catWith(null, last = null)
            pass(4.hours)
            val first = repo.comeBack(id)!!
            repo.sortOut(id)
            pass(4.hours)
            assertThat(repo.comeBack(id)!!.kind).isNotEqualTo(first.kind)
        }

    @Test fun `there is no cat in a bowl with food in it`() =
        runTest {
            val id = catWith(null, last = Surprise.Gift)
            pass(4.hours)
            repo.saveEnvironment(id, PetEnvironment(Position(0f, 0f), Direction.SOUTH, CatState.Idle, null, bowlFilled = true, null))
            assertThat(repo.comeBack(id)!!.kind).isNotEqualTo(Surprise.Bowl)
        }

    @Test fun `each cat has its own`() =
        runTest {
            val one = catWith(Surprise.Plant)
            val other = catWith(null)
            assertThat(repo.comeBack(one)).isEqualTo(Waiting(Surprise.Plant))
            assertThat(repo.comeBack(other)).isNull()
        }

    @Test fun `a gift is given once`() =
        runTest {
            val id = catWith(Surprise.Gift, Find.Feather)
            assertThat(repo.sortOut(id)).isEqualTo(Waiting(Surprise.Gift, Find.Feather))
            assertThat(repo.sortOut(id)).isNull()
            assertThat(db.findDao().names(id)).containsExactly("Feather")
            assertThat(db.findDao().takenPlaces(id)).containsExactly(0)
            assertThat(happiness(id)).isEqualTo(55f)
            assertThat(repo.comeBack(id)).isNull()
        }

    @Test fun `a find that turned up elsewhere becomes a sock`() =
        runTest {
            val id = catWith(Surprise.Gift, Find.Feather)
            repo.walk(WalkResult(id, searches = 0, find = Find.Feather))
            assertThat(repo.comeBack(id)).isEqualTo(Waiting(Surprise.Gift, gift = null))
            assertThat(repo.sortOut(id)).isEqualTo(Waiting(Surprise.Gift, gift = null))
        }

    @Test fun `a gift is something this cat doesn't have, whatever the others have`() =
        runTest {
            val id = catWith(null, last = Surprise.Plant)
            val other = catWith(Surprise.Gift, Find.Feather)
            for (find in Find.entries - Find.Marble) db.findDao().add(id, find.name, clock.now())
            db.findDao().add(other, Find.Marble.name, clock.now())
            pass(4.hours)
            val gifts =
                List(200) { seed ->
                    db.surpriseDao().save(SurpriseEntity(id, clock.now() - 4.hours))
                    PetRepository(db, clock, TimeZone.UTC, Random(seed)).comeBack(id)?.gift
                }
            assertThat(gifts.filterNotNull().toSet()).containsExactly(Find.Marble)
            assertThat(repo.sortOut(other)?.gift).isEqualTo(Find.Feather)
        }

    @Test fun `opening a gift leaves alone what another cat is carrying`() =
        runTest {
            val id = catWith(Surprise.Gift, Find.Feather)
            val other = catWith(null)
            db.findDao().carry(other, "Acorn")
            repo.sortOut(id)
            assertThat(db.findDao().carried()).containsExactly(CarriedFindEntity(other, "Acorn"))
        }

    @Test fun `a cat that got out by itself is paid nothing`() =
        runTest {
            val id = catWith(Surprise.Curtain)
            repo.dropSurprise(id)
            assertThat(repo.comeBack(id)).isNull()
            assertThat(repo.sortOut(id)).isNull()
            assertThat(happiness(id)).isEqualTo(50f)
        }

    @Test fun `what a newer version of the app left behind does no harm`() =
        runTest {
            val id = catWith(null)
            db.surpriseDao().save(SurpriseEntity(id, clock.now(), "Yarn", null, "Yarn"))
            assertThat(repo.comeBack(id)).isNull()
            db.surpriseDao().save(SurpriseEntity(id, clock.now(), "Gift", "Unicorn", "Gift"))
            assertThat(repo.comeBack(id)).isEqualTo(Waiting(Surprise.Gift, gift = null))
        }

    @Test fun `a pet that doesn't exist has none`() =
        runTest {
            assertThat(repo.comeBack(99)).isNull()
            assertThat(repo.sortOut(99)).isNull()
            repo.dropSurprise(99)
        }
}
