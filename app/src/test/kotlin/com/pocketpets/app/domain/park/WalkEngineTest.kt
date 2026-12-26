package com.pocketpets.app.domain.park

import com.google.common.truth.Truth.assertThat
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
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
class WalkEngineTest {
    private class Setup(
        private val test: TestScope,
        val engine: WalkEngine,
        val carried: List<Pair<Long, Find>>,
        val results: List<WalkResult>,
    ) {
        val walk get() = engine.current.value!!

        fun watch(): Job = test.backgroundScope.launch { engine.walk.collect {} }
    }

    private fun engineTest(test: suspend TestScope.(Setup) -> Unit) =
        runTest(UnconfinedTestDispatcher()) {
            val clock =
                object : Clock {
                    override fun now() = Instant.parse("2026-01-01T12:00:00Z") + currentTime.milliseconds
                }
            val carried = mutableListOf<Pair<Long, Find>>()
            val results = mutableListOf<WalkResult>()
            val engine = WalkEngine(clock, onCarrying = { pet, find -> carried += pet to find }, onHome = { results += it })
            test(Setup(this, engine, carried, results))
        }

    private fun walk(
        hidden: Map<Spot, Find> = mapOf(Spot.Bush to Find.Marble),
        carrying: Find? = null,
    ) = WalkRules.start(7, setOf(Find.Twig), Random(1)).copy(hidden = hidden, distractions = emptyMap(), carrying = carrying)

    @Test fun `the cat only moves while it is watched`() =
        engineTest { s ->
            s.engine.start(walk())
            s.engine.point(Spot.Bush)
            advanceTimeBy(5.seconds)
            assertThat(s.walk.at).isEqualTo(ParkMap.GATE)
            val watching = s.watch()
            advanceTimeBy(1.seconds)
            val at = s.walk.at
            assertThat(at).isNotEqualTo(ParkMap.GATE)
            watching.cancel()
            advanceTimeBy(5.seconds)
            assertThat(s.walk.at).isEqualTo(at)
        }

    @Test fun `a pause isn't walked in one step`() =
        engineTest { s ->
            s.engine.start(walk())
            s.engine.point(Spot.HollowTree)
            s.watch().also { advanceTimeBy(1.seconds) }.cancel()
            val before = s.walk.at
            advanceTimeBy(1.hours)
            s.watch()
            advanceTimeBy(20.milliseconds)
            assertThat(ParkMap.distance(before, s.walk.at)).isLessThan(5f)
        }

    @Test fun `each new thing in its mouth is reported once`() =
        engineTest { s ->
            s.engine.start(walk(hidden = mapOf(Spot.Bush to Find.Marble, Spot.Bench to Find.Acorn, Spot.Log to Find.Daisy)))
            s.watch()
            for (spot in listOf(Spot.Bush, Spot.Bench)) {
                s.engine.point(spot)
                advanceTimeBy(1.minutes)
            }
            assertThat(s.carried).containsExactly(7L to Find.Marble)
            s.engine.choose(swap = true)
            assertThat(s.carried).containsExactly(7L to Find.Marble, 7L to Find.Acorn).inOrder()
            s.engine.point(Spot.Log)
            advanceTimeBy(1.minutes)
            s.engine.choose(swap = false)
            assertThat(s.carried).hasSize(2)
        }

    @Test fun `coming home is handed in once`() =
        engineTest { s ->
            s.engine.start(walk())
            s.watch()
            s.engine.point(Spot.Bush)
            advanceTimeBy(1.minutes)
            assertThat(s.results).isEmpty()
            s.engine.goHome()
            advanceTimeBy(1.minutes)
            assertThat(s.results).containsExactly(WalkResult(7, searches = 1, find = Find.Marble))
            s.engine.end()
            assertThat(s.results).hasSize(1)
        }

    @Test fun `ending a walk early hands it in with what it carried`() =
        engineTest { s ->
            s.engine.start(walk(carrying = Find.Acorn))
            s.engine.end()
            s.engine.end()
            assertThat(s.results).containsExactly(WalkResult(7, searches = 0, find = Find.Acorn))
            assertThat(s.walk.state).isEqualTo(WalkState.Home)
        }

    @Test fun `without a walk nothing happens`() =
        engineTest { s ->
            s.watch()
            s.engine.point(Spot.Bush)
            s.engine.goHome()
            s.engine.end()
            advanceTimeBy(1.seconds)
            assertThat(s.engine.current.value).isNull()
            assertThat(s.results).isEmpty()
        }

    @Test fun `goes at the pond and fish eaten are part of the result`() =
        engineTest { s ->
            val shoal = listOf(Shadow(crossesAt = 1f, kind = null))
            s.engine.start(walk(carrying = Find.Feather).copy(shoals = List(6) { shoal }, searched = setOf(Spot.Bush)))
            s.watch()
            s.engine.point(Spot.Pond)
            while (s.walk.fishing.let { it == null || it.elapsed < 1f }) advanceTimeBy(16.milliseconds)
            s.engine.swipe()
            advanceTimeBy(3.seconds)
            s.engine.end()
            assertThat(s.results).containsExactly(WalkResult(7, searches = 2, find = Find.Feather, eaten = 1))
        }
}
