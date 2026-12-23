package com.pocketpets.app.domain.behavior

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.domain.Mood
import com.pocketpets.app.ui.sprite.Direction
import org.junit.Test
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

class HuntRulesTest {
    private val start = Instant.parse("2026-01-01T12:00:00Z")
    private val bounds = HabitatBounds(0f, 0f, 300f, 200f)
    private val anchors = Anchors(bed = Position(280f, 190f), bowl = Position(20f, 190f))
    private var elapsedMs = 0L

    private fun cat(
        at: Position = Position(100f, 100f),
        state: CatState = CatState.Idle,
    ) = CatBehavior(state, at, at, Direction.SOUTH, nextWanderAt = start + 1_000_000.milliseconds)

    /** Where to hold the rod for the mouse to hang still at ([x], [y]). */
    private fun mouseAt(
        x: Float,
        y: Float,
    ) = Position(x, y - LureRules.STRING_DP)

    /**
     * Plays for [forMs] from where the clock was left and returns every step.
     * [rod] sees the cat as it is and says where the rod tip goes next; null lets
     * go of the mouse, which also hands in the round, as BehaviorEngine does.
     */
    private fun play(
        from: CatBehavior,
        forMs: Long,
        mood: Mood = Mood.IDLE,
        world: HabitatWorld = HabitatWorld(),
        hunter: Hunter = Hunter(),
        rng: Random = Random(0),
        stepMs: Long = 16,
        rod: (CatBehavior) -> Position?,
    ): List<CatBehavior> {
        val steps = mutableListOf(from)
        repeat((forMs / stepMs).toInt()) {
            elapsedMs += stepMs
            val before = steps.last()
            val tip = rod(before)
            val held =
                when {
                    tip == null -> before.copy(lure = null, hunt = null)
                    else -> before.copy(lure = before.lure?.copy(rodTip = tip) ?: LureRules.pickedUp(tip))
                }
            steps +=
                CatBehaviorRules.tick(
                    b = held,
                    now = start + elapsedMs.milliseconds,
                    dtSeconds = stepMs / 1000f,
                    mood = mood,
                    bounds = bounds,
                    anchors = anchors,
                    rng = rng,
                    world = world,
                    hunter = hunter,
                )
        }
        return steps.drop(1)
    }

    /** Plays until the cat is first in [state], and returns it at that moment. */
    private fun playUntil(
        state: CatState,
        from: CatBehavior = cat(),
        hunter: Hunter = Hunter(),
        rod: Position = mouseAt(150f, 100f),
    ): CatBehavior {
        var b = from
        while (b.state != state) {
            check(elapsedMs < 200_000) { "never $state" }
            b = play(b, 16, hunter = hunter) { rod }.last()
        }
        return b
    }

    private fun List<CatBehavior>.states() =
        map { it.state }.fold(emptyList<CatState>()) { all, s ->
            if (all.lastOrNull() ==
                s
            ) {
                all
            } else {
                all + s
            }
        }

    @Test fun `a new mouse gets the cat's attention, then a chase`() {
        val steps = play(cat(), 500) { mouseAt(290f, 100f) }
        assertThat(steps[5].state).isEqualTo(CatState.Alert)
        assertThat(steps.states()).containsExactly(CatState.Alert, CatState.Chasing).inOrder()
    }

    @Test fun `the cat runs much faster than it walks`() {
        val running = playUntil(CatState.Chasing, cat(Position(0f, 100f)), rod = mouseAt(290f, 100f))
        val after = play(running, 1_000) { mouseAt(290f, 100f) }.last()
        assertThat(after.position.x - running.position.x).isGreaterThan(120f)
        assertThat(after.facing).isEqualTo(Direction.EAST)
    }

    @Test fun `a still mouse is stalked, pounced on and caught`() {
        val steps = play(cat(Position(0f, 100f)), 5_000) { mouseAt(250f, 100f) }
        assertThat(steps.states().drop(1).take(4))
            .containsExactly(CatState.Chasing, CatState.Stalking, CatState.Leaping, CatState.Caught)
            .inOrder()
        val caught = steps.first { it.state == CatState.Caught }
        assertThat(caught.hunt?.leaps).isEqualTo(1)
        assertThat(caught.hunt?.catches).isEqualTo(1)
    }

    @Test fun `a cat with the mouse in reach crouches without running first`() {
        val steps = play(cat(), 30_000) { mouseAt(150f, 100f) }
        assertThat(steps.last().hunt?.leaps).isAtLeast(3)
        assertThat(steps.states()).doesNotContain(CatState.Chasing)
    }

    @Test fun `the wiggle lasts between 600 and 1400 ms`() {
        val lengths =
            (0..49).map { seed ->
                elapsedMs = 0
                play(cat(), 4_000, rng = Random(seed)) { mouseAt(150f, 100f) }
                    .dropWhile { it.state != CatState.Stalking }
                    .takeWhile { it.state == CatState.Stalking }
                    .size * 16
            }
        assertThat(lengths.min()).isAtLeast(580)
        assertThat(lengths.max()).isAtMost(1_420)
        assertThat(lengths.max() - lengths.min()).isGreaterThan(400)
    }

    @Test fun `whisking the mouse away mid-wiggle makes the cat leap and miss`() {
        val wiggling = playUntil(CatState.Stalking)
        val steps = play(wiggling, 600) { mouseAt(290f, 20f) }
        assertThat(steps.indexOfFirst { it.state == CatState.Leaping } * 16).isLessThan(100)
        assertThat(steps.states()).containsAtLeast(CatState.Leaping, CatState.Landed).inOrder()
        assertThat(steps.last().hunt?.leaps).isEqualTo(1)
        assertThat(steps.last().hunt?.catches).isEqualTo(0)
    }

    @Test fun `moving the mouse during the leap makes it miss`() {
        val leaping = playUntil(CatState.Leaping)
        val steps = play(leaping, 400) { mouseAt(270f, 100f) }
        assertThat(steps.states()).containsExactly(CatState.Leaping, CatState.Landed).inOrder()
    }

    @Test fun `a mouse waved about without stopping still gets pounces`() {
        val steps =
            play(cat(), 20_000) {
                val angle = 2 * PI * elapsedMs / 1_000
                mouseAt(150f + 70f * cos(angle).toFloat(), 100f + 70f * sin(angle).toFloat())
            }
        assertThat(steps.maxOf { it.hunt?.leaps ?: 0 }).isAtLeast(3)
    }

    @Test fun `a mouse within reach over the wall is caught in mid-air`() {
        val steps = play(cat(), 5_000) { mouseAt(200f, -60f) }
        assertThat(steps.states()).contains(CatState.Caught)
        assertThat(steps.maxOf { it.lift }).isAtLeast(34f)
        assertThat(steps.last { it.state == CatState.Caught }.lift).isEqualTo(0f)
    }

    @Test fun `a mouse too high up is leapt at from right below, and missed`() {
        val steps = play(cat(), 8_000) { mouseAt(200f, -200f) }
        val leaps = steps.filter { it.state == CatState.Leaping }
        assertThat(leaps).isNotEmpty()
        for (b in leaps) assertThat(abs(b.position.x - 200f)).isAtMost(12f)
        assertThat(steps.last().hunt?.catches).isEqualTo(0)
    }

    @Test fun `the caught mouse stays in the cat's paws while the rod moves`() {
        val hunter = Hunter(pawsEast = Position(120f, 120f), pawsWest = Position(26f, 120f))
        val caught = playUntil(CatState.Caught, hunter = hunter, rod = mouseAt(250f, 220f))
        for (b in play(caught, 1_000, hunter = hunter) { mouseAt(10f, 20f) }) {
            assertThat(b.state).isEqualTo(CatState.Caught)
            val paws = if (b.facing == Direction.WEST) hunter.pawsWest else hunter.pawsEast
            assertThat(b.lure?.position).isEqualTo(Position(b.position.x + paws.x, b.position.y + paws.y - b.lift))
        }
    }

    @Test fun `the cat lets go and plays on`() {
        val caught = playUntil(CatState.Caught)
        assertThat(play(caught, 2_000) { mouseAt(290f, 20f) }.states()).containsAtLeast(CatState.Caught, CatState.Chasing).inOrder()
    }

    @Test fun `the cat wears out after 15 leaps`() {
        val tired = playUntil(CatState.WornOut)
        assertThat(tired.hunt?.leaps).isEqualTo(15)
        assertThat(tired.lure?.spent).isTrue()
    }

    @Test fun `the cat wears out after 90 seconds`() {
        val slow = Hunter(runSpeed = 1f)
        playUntil(CatState.WornOut, cat(Position(0f, 0f)), hunter = slow, rod = mouseAt(290f, 190f))
        assertThat(elapsedMs).isIn(90_000L..91_000L)
    }

    @Test fun `a worn out cat ignores the mouse until it is picked up again`() {
        val tired = playUntil(CatState.WornOut)
        val rested = play(tired, 20_000) { mouseAt(150f, 100f) }
        assertThat(rested.states()).containsExactly(CatState.WornOut, CatState.Idle).inOrder()
        assertThat(rested.count { it.state == CatState.WornOut } * 16).isIn(9_900..10_100)

        val again = play(rested.last().copy(lure = null), 100) { mouseAt(150f, 100f) }.last()
        assertThat(again.state).isEqualTo(CatState.Alert)
        assertThat(again.hunt?.leaps).isEqualTo(0)
    }

    @Test fun `a mouse picked up while the cat rests waits until it is done`() {
        val tired = playUntil(CatState.WornOut).copy(lure = null)
        val steps = play(tired, 11_000) { mouseAt(150f, 100f) }
        assertThat(steps[600].state).isEqualTo(CatState.WornOut)
        assertThat(steps.last().state).isNotEqualTo(CatState.WornOut)
        assertThat(steps.states()).contains(CatState.Alert)
    }

    @Test fun `a sleeping cat wakes for the mouse and goes back to bed after`() {
        val played = play(cat(anchors.bed, CatState.Lying), 3_000, Mood.SLEEPY) { mouseAt(100f, 100f) }
        assertThat(played.states()).containsAtLeast(CatState.Alert, CatState.Chasing).inOrder()
        val after = play(played.last(), 10_000, Mood.SLEEPY) { null }.last()
        assertThat(after.state).isEqualTo(CatState.Lying)
        assertThat(after.position).isEqualTo(anchors.bed)
    }

    @Test fun `tapping the mouse only wakes a sleeping cat for a moment`() {
        var b = cat(anchors.bed, CatState.Lying)
        repeat(5) {
            b = play(b, 80, Mood.SLEEPY) { mouseAt(100f, 100f) }.last()
            assertThat(b.state).isEqualTo(CatState.Alert)
            b = play(b, 80, Mood.SLEEPY) { null }.last()
            assertThat(b.state).isEqualTo(CatState.Lying)
        }
        assertThat(b.position).isEqualTo(anchors.bed)
    }

    @Test fun `tapping the mouse only distracts a cat from its yarn for a moment`() {
        val yarn = Position(10f, 10f)
        val world = HabitatWorld(toy = yarn)
        val playing = cat(yarn, CatState.Playing).copy(stateUntil = start + 10_000.milliseconds)
        val tapped = play(playing, 80, world = world) { mouseAt(200f, 100f) }.last()
        val after = play(tapped, 80, world = world) { null }.last()
        assertThat(after.state).isEqualTo(CatState.Playing)
        assertThat(after.position).isEqualTo(yarn)
    }

    @Test fun `after a round an ordinary cat rests where it is`() {
        val played = play(cat(), 3_000) { mouseAt(150f, 100f) }.last()
        val after = play(played, 20_000) { null }
        assertThat(after.last().state).isEqualTo(CatState.Idle)
        assertThat(after.last().position).isEqualTo(after[60].position)
    }

    @Test fun `every mood plays`() {
        for (mood in Mood.entries) {
            elapsedMs = 0
            val steps = play(cat(), 5_000, mood) { mouseAt(150f, 100f) }
            assertWithMessage("$mood").that(steps.states()).contains(CatState.Caught)
        }
    }

    @Test fun `a cat finishes eating first`() {
        val eating = cat(state = CatState.Eating).copy(stateUntil = start + 2_000.milliseconds)
        val steps = play(eating, 2_200) { mouseAt(150f, 100f) }
        assertThat(steps[120].state).isEqualTo(CatState.Eating)
        assertThat(steps.last().state).isEqualTo(CatState.Alert)
    }

    @Test fun `yarn on the floor is ignored while the mouse is out`() {
        val world = HabitatWorld(toy = Position(10f, 10f))
        val playing = cat(Position(10f, 10f), CatState.Playing).copy(stateUntil = start + 10_000.milliseconds)
        val steps = play(playing, 3_000, world = world) { mouseAt(200f, 100f) }
        assertThat(steps.first().state).isEqualTo(CatState.Alert)
        assertThat(steps.states()).doesNotContain(CatState.Playing)
        assertThat(steps.last().position.x).isGreaterThan(50f)
    }

    @Test fun `letting go in mid-leap still lands`() {
        val leaping = playUntil(CatState.Leaping)
        val landing = checkNotNull(leaping.leap).to
        val steps = play(leaping, 400) { null }
        assertThat(steps.states()).contains(CatState.Leaping)
        assertThat(steps.last().state).isEqualTo(CatState.Idle)
        assertThat(steps.last().position).isEqualTo(landing)
        assertThat(steps.last().lift).isEqualTo(0f)
    }

    @Test fun `letting go of a cat that caught the mouse in mid-air lets it down gently`() {
        val caught = playUntil(CatState.Caught, rod = mouseAt(200f, -60f))
        assertThat(caught.lift).isGreaterThan(20f)
        val steps = play(caught, 500) { null }
        for ((a, b) in steps.zipWithNext()) assertThat(a.lift - b.lift).isAtMost(7f)
        assertThat(steps.last().state).isEqualTo(CatState.Idle)
        assertThat(steps.last().lift).isEqualTo(0f)
    }

    @Test fun `grabbing the mouse again in mid-leap starts a new round after landing`() {
        val leaping = playUntil(CatState.Leaping)
        val letGo = play(leaping, 16) { null }.last()
        val steps = play(letGo, 600) { mouseAt(150f, 100f) }
        assertThat(steps.states()).containsAtLeast(CatState.Leaping, CatState.Alert).inOrder()
        assertThat(steps.last().hunt).isNotNull()
        assertThat(steps.last().hunt?.leaps).isEqualTo(0)
    }

    @Test fun `the cat never leaves its bounds, wherever the mouse is`() {
        val hunter = Hunter(pawsEast = Position(120f, 120f), pawsWest = Position(26f, 120f))
        for (x in listOf(-5_000f, 150f, 5_000f)) {
            for (y in listOf(-5_000f, 100f, 5_000f)) {
                elapsedMs = 0
                for (b in play(cat(), 10_000, hunter = hunter) { Position(x, y) }) {
                    assertThat(bounds.clamp(b.position)).isEqualTo(b.position)
                }
            }
        }
    }

    @Test fun `with real paws the cat can catch a still mouse anywhere on the floor`() {
        // A phone's room, in dp: the cat's cell is 146 wide and its paws are near either side of it.
        val phone = HabitatBounds(0f, 0f, 265f, 300f)
        val hunter = Hunter(pawsEast = Position(126f, 119f), pawsWest = Position(20f, 119f))
        for (startX in listOf(0f, 130f, 265f)) {
            for (x in 5..405 step 25) {
                for (y in listOf(125f, 250f, 400f)) {
                    elapsedMs = 0
                    var b = cat(Position(startX, 150f))
                    while (b.state != CatState.Caught && elapsedMs < 12_000) b = tickIn(phone, hunter, b, mouseAt(x.toFloat(), y))
                    assertWithMessage("cat from $startX, mouse at $x, $y").that(b.state).isEqualTo(CatState.Caught)
                }
            }
        }
    }

    private fun tickIn(
        room: HabitatBounds,
        hunter: Hunter,
        b: CatBehavior,
        tip: Position,
    ): CatBehavior {
        elapsedMs += 16
        val held = b.copy(lure = b.lure ?: LureRules.pickedUp(tip))
        val now = start + elapsedMs.milliseconds
        return CatBehaviorRules.tick(held, now, 0.016f, Mood.IDLE, room, anchors, Random(0), hunter = hunter)
    }

    @Test fun `a slow frame in mid-leap lands on target`() {
        val leaping = playUntil(CatState.Leaping)
        val landed = play(leaping, 1_000, stepMs = 1_000) { mouseAt(290f, 20f) }.single()
        assertThat(landed.position).isEqualTo(checkNotNull(leaping.leap).to)
        assertThat(landed.lift).isEqualTo(0f)
    }

    @Test fun `a leap goes no further than the cat can jump`() {
        val leap = checkNotNull(playUntil(CatState.Leaping, hunter = Hunter(leapRange = 60f)).leap)
        assertThat(hypot(leap.to.x - leap.from.x, leap.to.y - leap.from.y)).isAtMost(60.01f)
    }
}
