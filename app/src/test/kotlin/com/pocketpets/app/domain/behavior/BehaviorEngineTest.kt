package com.pocketpets.app.domain.behavior

import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.domain.Mood
import com.pocketpets.app.ui.sprite.Direction
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Test
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

@OptIn(ExperimentalCoroutinesApi::class)
class BehaviorEngineTest {
    private val home = Position(100f, 50f)
    private val bed = Position(180f, 80f)
    private val bowl = Position(20f, 80f)
    private val room = BehaviorEngine.Room(HabitatBounds(0f, 0f, 200f, 100f), Anchors(bed, bowl), home)

    private val mood = MutableStateFlow(Mood.IDLE)
    private val world = MutableStateFlow(HabitatWorld())

    private class Setup(
        private val test: TestScope,
        val engine: BehaviorEngine,
    ) {
        val cat get() = engine.current.value

        /** Watches the cat, on virtual time, until the test ends or the job is cancelled. */
        fun watch(): Job = test.backgroundScope.launch { engine.behavior.collect {} }
    }

    private fun engineTest(test: suspend TestScope.(Setup) -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            val clock =
                object : Clock {
                    override fun now() = Instant.parse("2026-01-01T12:00:00Z") + currentTime.milliseconds
                }
            test(Setup(this, BehaviorEngine(mood, world, clock, Random(0))))
        }

    private fun saved(
        position: Position,
        state: CatState = CatState.Idle,
    ) = PetEnvironment(position, Direction.WEST, state, bowlPosition = null, bowlFilled = false, toyPosition = null)

    @Test fun `a new cat starts at home`() =
        engineTest { s ->
            s.engine.placeIn(room)
            assertThat(s.cat.position).isEqualTo(home)
        }

    @Test fun `a cat already in the room is only nudged when the room changes`() =
        engineTest { s ->
            s.engine.placeIn(room)
            s.engine.placeIn(BehaviorEngine.Room(HabitatBounds(0f, 0f, 60f, 100f), Anchors(bed, bowl), Position(10f, 10f)))
            assertThat(s.cat.position).isEqualTo(Position(60f, 50f))
        }

    @Test fun `a walking cat keeps going, to somewhere inside the new room`() =
        engineTest { s ->
            s.engine.placeIn(room)
            s.engine.current.value = s.cat.copy(state = CatState.Walking, target = Position(200f, 50f))
            s.engine.placeIn(BehaviorEngine.Room(HabitatBounds(0f, 0f, 150f, 100f), Anchors(bed, bowl), home))
            assertThat(s.cat.position).isEqualTo(home)
            assertThat(s.cat.target).isEqualTo(Position(150f, 50f))
        }

    @Test fun `a sleeping cat moves with its bed`() =
        engineTest { s ->
            s.engine.load(1L, saved(bed, CatState.Lying))
            s.engine.placeIn(BehaviorEngine.Room(room.bounds, Anchors(bed = Position(140f, 90f), bowl = bowl), home))
            assertThat(s.cat.position).isEqualTo(Position(140f, 90f))
        }

    @Test fun `an eating cat stays with the bowl`() =
        engineTest { s ->
            s.engine.placeIn(room)
            s.engine.current.value = s.cat.copy(state = CatState.Eating)
            world.value = HabitatWorld(bowlPosition = Position(70f, 60f))
            s.engine.placeIn(room)
            assertThat(s.cat.position).isEqualTo(Position(70f, 60f))
        }

    @Test fun `a saved cat comes back where it was, facing the same way`() =
        engineTest { s ->
            s.engine.load(1L, saved(Position(30f, 40f)))
            s.engine.placeIn(room)
            assertThat(s.cat.position).isEqualTo(Position(30f, 40f))
            assertThat(s.cat.facing).isEqualTo(Direction.WEST)
        }

    @Test fun `loading a cat with nothing saved sends it home`() =
        engineTest { s ->
            s.engine.load(1L, saved(Position(30f, 40f)))
            s.engine.placeIn(room)
            s.engine.load(1L, null)
            s.engine.placeIn(room)
            assertThat(s.cat.position).isEqualTo(home)
        }

    @Test fun `nothing moves until the room is known`() =
        engineTest { s ->
            val before = s.cat
            mood.value = Mood.SLEEPY
            s.watch()
            advanceTimeBy(1.minutes)
            assertThat(s.cat).isEqualTo(before)
        }

    @Test fun `a sleepy cat goes to bed`() =
        engineTest { s ->
            s.engine.placeIn(room)
            s.watch()
            mood.value = Mood.SLEEPY
            advanceTimeBy(3.seconds)
            assertThat(s.cat.state).isEqualTo(CatState.Lying)
            assertThat(s.cat.position).isEqualTo(bed)
        }

    @Test fun `a hungry cat eats once there is food, then stops`() =
        engineTest { s ->
            s.engine.placeIn(room)
            s.watch()
            mood.value = Mood.HUNGRY
            advanceTimeBy(3.seconds)
            assertThat(s.cat.state).isEqualTo(CatState.Idle)

            world.value = HabitatWorld(bowlFilled = true)
            advanceTimeBy(3.seconds)
            assertThat(s.cat.state).isEqualTo(CatState.Eating)
            assertThat(s.cat.position).isEqualTo(bowl)

            world.value = HabitatWorld()
            advanceTimeBy(5.seconds)
            assertThat(s.cat.state).isEqualTo(CatState.Idle)
        }

    @Test fun `the cat only moves while watched, and does not catch up afterwards`() =
        engineTest { s ->
            s.engine.placeIn(room)
            mood.value = Mood.SLEEPY
            advanceTimeBy(1.minutes)
            assertThat(s.cat.position).isEqualTo(home)

            val watching = s.watch()
            advanceTimeBy(500.milliseconds)
            val reached = s.cat.position.x
            assertThat(reached).isGreaterThan(home.x + 20f)
            watching.cancel()
            advanceTimeBy(1.hours)
            assertThat(s.cat.position.x).isEqualTo(reached)

            s.watch()
            advanceTimeBy(20.milliseconds)
            assertThat(s.cat.position.x - reached).isGreaterThan(0f)
            assertThat(s.cat.position.x - reached).isLessThan(2f)
        }
}
