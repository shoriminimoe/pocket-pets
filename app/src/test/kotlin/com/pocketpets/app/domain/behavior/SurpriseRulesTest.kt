package com.pocketpets.app.domain.behavior

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.domain.Mood
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.ui.sprite.Direction
import org.junit.Test
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class SurpriseRulesTest {
    private fun returns(
        away: Duration,
        times: Int = 20_000,
        last: Surprise? = null,
        bowlIsEmpty: Boolean = true,
        owned: Set<Find> = emptySet(),
    ): List<Waiting?> {
        val rng = Random(7)
        return List(times) { SurpriseRules.onReturn(away, last, bowlIsEmpty, owned, rng) }
    }

    private fun <T> List<T>.share(condition: (T) -> Boolean) = count(condition).toFloat() / size

    @Test fun `nothing happens in less than three hours, or when the clock was turned back`() {
        for (away in listOf((-5).hours, 0.minutes, 179.minutes)) {
            assertWithMessage("$away").that(returns(away, times = 500).filterNotNull()).isEmpty()
        }
    }

    @Test fun `it is one return in four, however long that took`() {
        for (away in listOf(3.hours, 12.hours, 1.days, 30.days)) {
            assertWithMessage("$away").that(returns(away).share { it != null }).isWithin(0.015f).of(0.25f)
        }
    }

    @Test fun `the longer nobody is there, the likelier it is a mess`() {
        fun messes(away: Duration) = returns(away).filterNotNull().share { it.kind.isMess }
        assertThat(messes(3.hours)).isWithin(0.03f).of(0.25f)
        assertThat(messes(12.hours)).isWithin(0.03f).of(0.46f)
        assertThat(messes(24.hours)).isWithin(0.03f).of(0.75f)
        assertThat(messes(30.days)).isWithin(0.03f).of(0.75f)
    }

    @Test fun `all four happen, but never the same one twice in a row`() {
        assertThat(returns(8.hours).mapNotNull { it?.kind }.toSet()).containsExactlyElementsIn(Surprise.entries)
        for (last in Surprise.entries) {
            val next = returns(8.hours, last = last).filterNotNull()
            assertThat(next.map { it.kind }.toSet()).containsExactlyElementsIn(Surprise.entries - last)
            assertThat(next.share { it.kind.isMess }).isWithin(0.03f).of(0.37f)
        }
    }

    @Test fun `it doesn't sleep in a bowl with food in it`() {
        val kinds = returns(8.hours, bowlIsEmpty = false).mapNotNull { it?.kind }
        assertThat(kinds.toSet()).containsExactly(Surprise.Gift, Surprise.Plant, Surprise.Curtain)
        val afterGift = returns(8.hours, last = Surprise.Gift, bowlIsEmpty = false).mapNotNull { it?.kind }
        assertThat(afterGift.toSet()).containsExactly(Surprise.Plant, Surprise.Curtain)
    }

    private fun gifts(owned: Set<Find>) = returns(3.hours, owned = owned).filterNotNull().filter { it.kind == Surprise.Gift }

    @Test fun `a gift is something new and ordinary, or a sock`() {
        val ordinary = Find.entries.filter { !it.rare && !it.fish }
        val owned = ordinary.drop(3).toSet()
        val gifts = gifts(owned)
        assertThat(gifts.mapNotNull { it.gift }.toSet()).containsExactlyElementsIn(ordinary.take(3))
        assertThat(gifts.share { it.gift == null }).isWithin(0.04f).of(1 / 3f)
        assertThat(gifts(ordinary.toSet()).mapNotNull { it.gift }).isEmpty()
        assertThat(returns(3.hours).filterNotNull().filter { it.kind != Surprise.Gift }.mapNotNull { it.gift }).isEmpty()
    }

    // -- the cat's part in it ---------------------------------------------------------------------

    private val now = Instant.parse("2026-01-10T12:00:00Z")
    private val bounds = HabitatBounds(0f, 0f, 300f, 300f)
    private val anchors =
        Anchors(
            bed = Position(250f, 250f),
            bowl = Position(20f, 200f),
            bowlReach = Position(5f, -100f),
            hidingSpots = HidingPlace.entries.associateWith { Position(60f, 10f) },
            inBowl = Position(-40f, -90f),
            besideGift = Position(100f, 90f),
            besidePlant = Position(140f, 40f),
        )
    private val world = HabitatWorld(bowlPosition = Position(80f, 240f))

    private fun acting(kind: Surprise) =
        SurpriseRules.act(
            CatBehavior(CatState.Idle, Position(1f, 1f), Position(9f, 9f), Direction.EAST, now + 45.seconds, petId = 1),
            kind,
            now,
        )

    /** Every state it goes through, with when it began. */
    private fun CatBehavior.live(
        forTime: Duration,
        mood: Mood = Mood.IDLE,
        world: HabitatWorld = this@SurpriseRulesTest.world,
    ): List<Pair<CatState, Duration>> {
        var cat = this
        val seen = mutableListOf(cat.state to Duration.ZERO)
        var t = Duration.ZERO
        while (t < forTime) {
            t += 0.1.seconds
            cat = CatBehaviorRules.tick(cat, now + t, 0.1f, mood, bounds, anchors, Random(1), world = world, hasRoom = true)
            if (cat.state != seen.last().first) seen += cat.state to t
        }
        return seen
    }

    @Test fun `each has its place in the room`() {
        fun spot(kind: Surprise) = SurpriseRules.spotOf(acting(kind).state, anchors, bounds, world)
        assertThat(spot(Surprise.Gift)).isEqualTo(Position(100f, 90f))
        assertThat(spot(Surprise.Plant)).isEqualTo(Position(140f, 40f))
        assertThat(spot(Surprise.Curtain)).isEqualTo(Position(60f, 10f))
        assertThat(spot(Surprise.Bowl)).isEqualTo(Position(40f, 150f))
        assertThat(SurpriseRules.spotOf(CatState.Idle, anchors, bounds, world)).isNull()
    }

    @Test fun `beside its gift or the plant it sits for a while and then gets on with its day`() {
        for ((kind, state) in mapOf(Surprise.Gift to CatState.Proud, Surprise.Plant to CatState.Innocent)) {
            val seen = acting(kind).live(40.seconds)
            assertThat(seen.map { it.first }.take(2)).containsExactly(state, CatState.Idle).inOrder()
            assertThat(seen[1].second).isEqualTo(30.seconds)
        }
    }

    @Test fun `food and yarn tempt it away at once, its bed doesn't`() {
        val sitting = acting(Surprise.Gift)
        assertThat(sitting.live(1.seconds, world = world.copy(bowlFilled = true)).map { it.first }).contains(CatState.Walking)
        assertThat(sitting.live(1.seconds, world = world.copy(toy = Position(10f, 10f))).map { it.first }).contains(CatState.Walking)
        assertThat(sitting.live(20.seconds, Mood.SLEEPY).map { it.first }).containsExactly(CatState.Proud)
    }

    @Test fun `in the bowl or the curtain it stays until it is freed`() {
        val busy = world.copy(bowlFilled = true, toy = Position(10f, 10f))
        for (kind in listOf(Surprise.Bowl, Surprise.Curtain)) {
            for (mood in listOf(Mood.IDLE, Mood.SLEEPY, Mood.HUNGRY)) assertThat(acting(kind).live(5.minutes, mood, busy)).hasSize(1)
        }
    }

    @Test fun `woken in the bowl it looks offended, stretches beside it and is itself again`() {
        val seen = SurpriseRules.release(acting(Surprise.Bowl), now).live(4.seconds).map { it.first }
        assertThat(seen).containsExactly(CatState.Woken, CatState.Stretching, CatState.Idle).inOrder()
    }

    @Test fun `out of the curtain it tumbles onto the floor`() {
        val out = SurpriseRules.release(acting(Surprise.Curtain).copy(position = Position(60f, 10f)), now)
        assertThat(out.state).isEqualTo(CatState.TumbledOut)
        assertThat(out.live(4.seconds).map { it.first }).containsExactly(CatState.TumbledOut, CatState.Idle).inOrder()
        assertThat(SurpriseRules.spotOf(CatState.TumbledOut, anchors, bounds, world)?.y).isGreaterThan(10f)
    }

    @Test fun `it can also be let go at once, wherever it is stuck`() {
        for (kind in listOf(Surprise.Bowl, Surprise.Curtain)) {
            val free = SurpriseRules.letGo(acting(kind), now)
            assertThat(free.state).isEqualTo(CatState.Idle)
            assertThat(free.stateUntil).isNull()
        }
        val sitting = acting(Surprise.Gift)
        assertThat(SurpriseRules.letGo(sitting, now)).isEqualTo(sitting)
    }

    @Test fun `once freed at night it goes to bed`() {
        val seen = SurpriseRules.release(acting(Surprise.Bowl), now).live(20.seconds, Mood.SLEEPY)
        assertThat(seen.last().first).isEqualTo(CatState.Lying)
    }

    @Test fun `none of it is saved as something the cat is doing`() {
        for (kind in Surprise.entries) assertThat(acting(kind).state.momentary).isTrue()
        for (state in listOf(CatState.Woken, CatState.Stretching, CatState.TumbledOut)) assertThat(state.momentary).isTrue()
    }
}
