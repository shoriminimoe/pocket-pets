package com.pocketpets.app.domain.park

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.ui.sprite.Direction
import org.junit.Test
import kotlin.math.abs
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

class FishRulesTest {
    private var now = Instant.parse("2026-01-10T12:00:00Z")

    private val plain = Shadow(crossesAt = 2f, kind = null)
    private val koi = Shadow(crossesAt = 4f, kind = Find.Koi)
    private val late = Shadow(crossesAt = 6f, kind = null)

    private fun walk(
        carrying: Find? = null,
        searched: Set<Spot> = emptySet(),
        distractions: Map<Int, Distraction> = emptyMap(),
        sureFind: Find? = null,
    ) = WalkRules
        .start(petId = 1, owned = setOf(Find.Twig), rng = Random(1))
        .copy(
            hidden = emptyMap(),
            distractions = distractions,
            sureFind = sureFind,
            carrying = carrying,
            searched = searched,
            shoals = List(6) { listOf(plain, koi, late) },
        )

    private fun Walk.step(): Walk {
        now += 16.milliseconds
        return WalkRules.tick(this, now, 0.016f)
    }

    private fun Walk.until(done: (Walk) -> Boolean): Walk {
        var w = this
        repeat(7_500) {
            if (done(w)) return w
            w = w.step()
        }
        error("still $w")
    }

    private fun Walk.until(state: WalkState) = until { it.state == state }

    private fun Walk.toPond() = WalkRules.point(this, Spot.Pond).until(WalkState.Fishing)

    private fun Walk.swipeAt(seconds: Float) = WalkRules.swipe(until { checkNotNull(it.fishing).elapsed >= seconds })

    private val busy = setOf(WalkState.Fishing, WalkState.Swiping, WalkState.Wet, WalkState.Eating)

    private fun Walk.over() = until { it.state !in busy }

    // -- what comes by

    private fun manyShadows(owned: Set<Find> = emptySet()) = List(3_000) { WalkRules.start(1, owned, Random(it)).shoals }

    @Test fun `there is a shoal of three for every paw print`() {
        for (shoals in manyShadows().take(200)) {
            assertThat(shoals).hasSize(WalkRules.SEARCHES)
            for (shoal in shoals) assertThat(shoal).hasSize(3)
        }
    }

    @Test fun `one shadow in ten is special`() {
        val all = manyShadows().flatten().flatten()
        assertThat(all.count { it.kind != null } / all.size.toFloat()).isWithin(0.005f).of(0.1f)
        assertThat(all.mapNotNull { it.kind }.toSet()).containsExactly(Find.Goldfish, Find.Koi, Find.Moonfish)
    }

    @Test fun `a fish that is missing comes by more often`() {
        val kinds = manyShadows(setOf(Find.Goldfish, Find.Koi)).flatten().flatten().mapNotNull { it.kind }
        assertThat(kinds.count { it == Find.Moonfish } / kinds.size.toFloat()).isWithin(0.03f).of(0.6f)
    }

    @Test fun `they pass one at a time, and a go lasts about ten seconds`() {
        val lengths =
            manyShadows().flatten().map { shoal ->
                assertThat(shoal.first().crossesAt).isAtLeast(1.5f)
                for ((a, b) in shoal.zipWithNext()) {
                    assertThat(
                        (b.crossesAt - b.window / 2) - (a.crossesAt + a.window / 2),
                    ).isIn(
                        com.google.common.collect.Range
                            .closed(0.99f, 3.01f),
                    )
                }
                shoal.last().crossesAt
            }
        assertThat(lengths.average()).isWithin(2.0).of(9.0)
        assertThat(lengths.max()).isLessThan(13f)
    }

    // -- how they swim

    @Test fun `a shadow is in the lighter patch exactly as long as it can be caught`() {
        for (fish in listOf(plain, koi)) {
            for (ms in -1_500..1_500 step 5) {
                val t = fish.crossesAt + ms / 1_000f
                val at = FishRules.swim(fish, t)?.at
                val isInPatch = at != null && abs(at.y - ParkMap.FISHING_SPOT.y) <= 7f && at.x < ParkMap.FISHING_SPOT.x + 8
                val canBeCaught = FishRules.inReach(Fishing(listOf(fish), elapsed = t)) != null
                if (abs(abs(ms) / 1_000f - fish.window / 2) >
                    0.02f
                ) {
                    assertWithMessage("$fish at $ms ms").that(isInPatch).isEqualTo(canBeCaught)
                }
            }
        }
        assertThat(plain.window).isEqualTo(0.6f)
        assertThat(koi.window).isEqualTo(0.35f)
    }

    @Test fun `it comes from the right, passes the cat's nose going down, and leaves`() {
        assertThat(FishRules.swim(plain, 0.1f)).isNull()
        val coming = checkNotNull(FishRules.swim(plain, 1f))
        val passing = checkNotNull(FishRules.swim(plain, 2f))
        val leaving = checkNotNull(FishRules.swim(plain, 3f))
        assertThat(coming.at.x).isGreaterThan(passing.at.x + 10)
        assertThat(passing.at).isEqualTo(ParkMap.FISHING_SPOT)
        assertThat(passing.heading).isEqualTo(2)
        assertThat(leaving.at.x).isGreaterThan(passing.at.x + 10)
        assertThat(leaving.at.y).isGreaterThan(coming.at.y)
        assertThat(FishRules.swim(plain, 3.9f)).isNull()
    }

    @Test fun `it fades in and out`() {
        assertThat(checkNotNull(FishRules.swim(plain, 0.7f)).clearness).isLessThan(0.3f)
        assertThat(checkNotNull(FishRules.swim(plain, 2f)).clearness).isEqualTo(1f)
    }

    // -- a go

    @Test fun `the cat crouches at the edge, and that costs a paw print`() {
        val crouching = walk().toPond()
        assertThat(crouching.at).isEqualTo(ParkMap.stand[Spot.Pond])
        assertThat(crouching.facing).isEqualTo(Direction.EAST)
        assertThat(crouching.searchesLeft).isEqualTo(5)
        assertThat(crouching.searched).isEmpty()
    }

    @Test fun `a swipe at a plain fish catches it, and the cat eats it`() {
        val swiping = walk(carrying = Find.Feather).toPond().swipeAt(2f)
        assertThat(swiping.state).isEqualTo(WalkState.Swiping)
        val eating = swiping.until(WalkState.Eating)
        assertThat(eating.eaten).isEqualTo(1)
        val done = eating.over()
        assertThat(done.state).isEqualTo(WalkState.Waiting)
        assertThat(done.eaten).isEqualTo(1)
        assertThat(done.carrying).isEqualTo(Find.Feather)
        assertThat(done.fishing).isNull()
    }

    @Test fun `too early and too late are a miss, and a wet cat`() {
        for (at in listOf(0.6f, 1.65f, 2.35f, 3.75f, 4.22f)) {
            val swiping = walk().toPond().swipeAt(at)
            assertWithMessage("$at").that(checkNotNull(swiping.fishing).caught).isNull()
            val wet = swiping.until { it.state != WalkState.Swiping }
            assertThat(wet.state).isEqualTo(WalkState.Wet)
            val done = wet.over()
            assertThat(done.state).isEqualTo(WalkState.Waiting)
            assertThat(done.eaten).isEqualTo(0)
            assertThat(done.searchesLeft).isEqualTo(5)
        }
    }

    @Test fun `just in time counts`() {
        for (at in listOf(1.72f, 2.27f, 3.84f, 4.15f)) {
            assertWithMessage("$at").that(checkNotNull(walk().toPond().swipeAt(at).fishing).caught).isNotNull()
        }
    }

    @Test fun `a tap that was still meant for the pond isn't a swipe`() {
        val crouching = walk().toPond().until { checkNotNull(it.fishing).elapsed >= 0.4f }
        assertThat(WalkRules.swipe(crouching)).isEqualTo(crouching)
    }

    @Test fun `it swipes only once`() {
        val early = walk().toPond().swipeAt(1f)
        val again = early.until { checkNotNull(it.fishing).elapsed >= 1.3f }
        assertThat(WalkRules.swipe(again)).isEqualTo(again)
        assertThat(WalkRules.swipe(walk())).isEqualTo(walk())
    }

    @Test fun `without a swipe the fish leave and the cat gets up`() {
        val crouching = walk().toPond()
        val began = now
        val done = crouching.over()
        assertThat(done.state).isEqualTo(WalkState.Waiting)
        assertThat((now - began).inWholeMilliseconds).isIn(7_000L..8_000L)
        assertThat(done.searchesLeft).isEqualTo(5)
    }

    @Test fun `pointing elsewhere does nothing during a go`() {
        val crouching = walk().toPond()
        assertThat(WalkRules.point(crouching, Spot.Bench)).isEqualTo(crouching)
    }

    @Test fun `fish wait while nobody is watching`() {
        val crouching = walk().toPond().until { checkNotNull(it.fishing).elapsed >= 1f }
        val back = WalkRules.tick(crouching, now + 5_000.milliseconds, 0.016f)
        assertThat(checkNotNull(back.fishing).elapsed).isWithin(0.02f).of(checkNotNull(crouching.fishing).elapsed)
    }

    // -- a special one

    private fun caughtKoi(carrying: Find? = null) = walk(carrying).toPond().swipeAt(4f).until(WalkState.Choosing)

    @Test fun `with a special fish you choose, even with an empty mouth`() {
        val choosing = caughtKoi()
        assertThat(choosing.offered).isEqualTo(Find.Koi)
        assertThat(choosing.carrying).isNull()
        assertThat(choosing.eaten).isEqualTo(0)
    }

    @Test fun `taking it home leaves the other behind`() {
        val done = WalkRules.choose(caughtKoi(carrying = Find.Feather), swap = true)
        assertThat(done.carrying).isEqualTo(Find.Koi)
        assertThat(done.eaten).isEqualTo(0)
        assertThat(done.state).isEqualTo(WalkState.Waiting)
        assertThat(done.fishing).isNull()
    }

    @Test fun `eating it keeps the other`() {
        val eating = WalkRules.choose(caughtKoi(carrying = Find.Feather), swap = false)
        assertThat(eating.state).isEqualTo(WalkState.Eating)
        assertThat(eating.eaten).isEqualTo(1)
        val done = eating.over()
        assertThat(done.carrying).isEqualTo(Find.Feather)
        assertThat(done.offered).isNull()
        assertThat(done.fishing).isNull()
    }

    // -- the rest of the walk

    @Test fun `it can fish until it is tired, and searches count too`() {
        var w = walk(searched = setOf(Spot.Bush, Spot.Bench))
        repeat(3) { w = w.toPond().over() }
        assertThat(w.searchesLeft).isEqualTo(1)
        assertThat(w.state).isEqualTo(WalkState.Waiting)
        w = w.toPond().over()
        assertThat(w.searchesLeft).isEqualTo(0)
        assertThat(w.state).isEqualTo(WalkState.GoingHome)
    }

    @Test fun `with the last paw print you still choose before going home`() {
        val five = Spot.entries.take(5).toSet()
        val choosing = walk(searched = five).toPond().swipeAt(4f).until(WalkState.Choosing)
        val home = WalkRules.choose(choosing, swap = true)
        assertThat(home.state).isEqualTo(WalkState.GoingHome)
        assertThat(home.carrying).isEqualTo(Find.Koi)
        assertThat(WalkRules.choose(choosing, swap = false).over().state).isEqualTo(WalkState.GoingHome)
    }

    @Test fun `it can be distracted on the way, which costs nothing`() {
        val w = walk(distractions = mapOf(0 to Distraction(null)))
        val back = WalkRules.point(w, Spot.Pond).until(WalkState.Chasing).until(WalkState.Waiting)
        assertThat(back.searchesLeft).isEqualTo(6)
        assertThat(back.goes).isEqualTo(0)
    }

    @Test fun `a go counts as a trip for the next distraction`() {
        val w = walk(distractions = mapOf(1 to Distraction(null))).toPond().over()
        assertThat(WalkRules.point(w, Spot.HollowTree).until { it.state != WalkState.Trotting }.state).isEqualTo(WalkState.Startled)
    }

    @Test fun `fishing doesn't use up the sure find`() {
        assertThat(
            walk(sureFind = Find.Marble)
                .toPond()
                .swipeAt(2f)
                .over()
                .sureFind,
        ).isEqualTo(Find.Marble)
    }

    @Test fun `going home works at any moment and keeps what it carries`() {
        val crouching = walk(carrying = Find.Feather).toPond()
        val swiping = crouching.swipeAt(4f)
        val moments =
            listOf(
                crouching,
                swiping,
                swiping.until(WalkState.Choosing),
                crouching.swipeAt(1f).until(WalkState.Wet),
                crouching.swipeAt(2f).until(WalkState.Eating),
            )
        for (moment in moments) {
            val going = WalkRules.goHome(moment)
            assertThat(going.fishing).isNull()
            assertThat(going.offered).isNull()
            val home = going.until(WalkState.Home)
            assertThat(home.carrying).isEqualTo(Find.Feather)
            assertThat(home.eaten).isEqualTo(moment.eaten)
        }
    }

    @Test fun `nothing is ever hidden in the pond, and it gives no signs`() {
        repeat(2_000) {
            val w = WalkRules.start(1, emptySet(), Random(it))
            assertThat(w.hidden).doesNotContainKey(Spot.Pond)
            assertThat(w.decoy).isNotEqualTo(Spot.Pond)
        }
    }
}
