package com.pocketpets.app.domain.behavior

import com.google.common.collect.Range
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.domain.Mood
import com.pocketpets.app.ui.sprite.Direction
import org.junit.Test
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

class HideRulesTest {
    private val start = Instant.parse("2026-01-10T12:00:00Z")
    private val home = Position(150f, 150f)
    private val bounds = HabitatBounds(0f, 0f, 300f, 200f)
    private val spots = HidingPlace.entries.associateWith { Position(20f + 50f * it.ordinal, 10f) }
    private val anchors = Anchors(bed = Position(280f, 190f), bowl = Position(20f, 190f), hidingSpots = spots)

    private val cat =
        CatBehavior(
            state = CatState.Idle,
            position = home,
            target = home,
            facing = Direction.EAST,
            nextWanderAt = start + 1.hours,
            petId = 1,
        )

    /** Plays from [cat] in the steps the screen would take, always hiding with the same luck. */
    private inner class Game(
        seed: Int = 1,
        cat: CatBehavior = this@HideRulesTest.cat,
        private val mood: Mood = Mood.SLEEPY,
    ) {
        private val rng = Random(seed)
        var now = start
        var b = HideRules.start(cat, now, rng)
        val hide get() = checkNotNull(b.hide)

        fun step(by: Duration = 16.milliseconds) {
            now += by
            b =
                CatBehaviorRules.tick(
                    b = b,
                    now = now,
                    dtSeconds = 0.016f,
                    mood = mood,
                    bounds = bounds,
                    anchors = anchors,
                    rng = rng,
                )
        }

        fun run(
            time: Duration,
            each: () -> Unit = {},
        ) {
            val end = now + time
            while (now < end) {
                step()
                each()
            }
        }

        fun runTo(state: CatState) {
            val end = now + 60.seconds
            while (b.state != state) {
                check(now < end) { "still ${b.state} after a minute, waiting for $state" }
                step()
            }
        }

        fun guess(place: HidingPlace) {
            b = HideRules.guess(b, place, now)
        }

        fun guessWrong() = guess(HidingPlace.entries.first { it != hide.place })

        fun find() {
            runTo(CatState.Hidden)
            guess(hide.place)
        }

        fun runToRound(round: Int) {
            repeat(round - 1) { find() }
            runTo(CatState.Hidden)
        }

        /** How long each giveaway from now on lasts, and how long the cat keeps still before it. */
        fun giveaways(during: Duration): List<Pair<Duration, Duration>> {
            val seen = mutableListOf<Pair<Duration, Duration>>()
            var quietSince = now
            var shownSince: Instant? = null
            run(during) {
                val shown = shownSince
                if (hide.tellUntil != null && shown == null) shownSince = now
                if (hide.tellUntil == null && shown != null) {
                    seen += (now - shown) to (shown - quietSince)
                    quietSince = now
                    shownSince = null
                }
            }
            return seen
        }
    }

    @Test
    fun `starts from any state but eating`() {
        for (state in CatState.entries) {
            val before = cat.copy(state = state, lift = 5f)
            val after = HideRules.start(before, start, Random(1))
            if (state == CatState.Eating) {
                assertThat(after).isEqualTo(before)
            } else {
                assertWithMessage("$state").that(after.state).isEqualTo(CatState.Counting)
                assertWithMessage("$state").that(HideRules.isPlaying(after)).isTrue()
                assertThat(after.lift).isEqualTo(0f)
            }
        }
    }

    @Test
    fun `doesn't start while the mouse is out`() {
        val before = cat.copy(lure = LureRules.pickedUp(home))
        assertThat(HideRules.start(before, start, Random(1))).isEqualTo(before)
    }

    @Test
    fun `starting again during a game changes nothing`() {
        val game = Game()
        game.run(1.seconds)
        assertThat(HideRules.start(game.b, game.now, Random(9))).isEqualTo(game.b)
    }

    @Test
    fun `the cat goes to its hiding place while the eyes are shut`() {
        val game = Game()
        game.run(300.milliseconds)
        assertThat(game.b.position).isEqualTo(home)
        game.run(200.milliseconds)
        assertThat(game.b.position).isEqualTo(spots.getValue(game.hide.place))
        assertThat(game.b.state).isEqualTo(CatState.Counting)
        game.run(1_300.milliseconds)
        assertThat(game.hide.pawsteps).isEqualTo(3)
        game.run(250.milliseconds)
        assertThat(game.b.state).isEqualTo(CatState.Hidden)
    }

    @Test
    fun `never hides in the same place twice in a row, and uses them all`() {
        val used = mutableSetOf<HidingPlace>()
        for (seed in 1..100) {
            val game = Game(seed)
            val places =
                List(3) {
                    game.runTo(CatState.Hidden)
                    game.hide.place.also { game.guess(it) }
                }
            assertThat(places[1]).isNotEqualTo(places[0])
            assertThat(places[2]).isNotEqualTo(places[1])
            used += places
        }
        assertThat(used).containsExactlyElementsIn(HidingPlace.entries)
    }

    private fun checkPace(
        name: String,
        giveaways: List<Pair<Duration, Duration>>,
        lasts: Int,
        gap: IntRange,
    ) {
        assertWithMessage("$name giveaways").that(giveaways).isNotEmpty()
        for ((shown, quiet) in giveaways) {
            assertWithMessage("$name lasts, in ms").that(shown.inWholeMilliseconds.toInt()).isIn(Range.closed(lasts, lasts + 32))
            assertWithMessage("$name gap, in ms").that(quiet.inWholeMilliseconds.toInt()).isIn(Range.closed(gap.first - 32, gap.last + 32))
        }
    }

    @Test
    fun `each round has its own pace`() {
        for (seed in 1..20) {
            checkPace("round 1", Game(seed).apply { runToRound(1) }.giveaways(29.seconds), 900, 6_000..8_000)
            checkPace("round 2", Game(seed).apply { runToRound(2) }.giveaways(29.seconds), 700, 9_000..11_000)
            checkPace("round 3", Game(seed).apply { runToRound(3) }.giveaways(29.seconds), 500, 12_000..14_000)
        }
    }

    @Test
    fun `gets easier after 30 seconds, without a last long wait`() {
        for (seed in 1..20) {
            for (round in 1..3) {
                val game = Game(seed).apply { runToRound(round) }
                // Lets a giveaway that is already under way finish.
                game.run(31.seconds)
                val late = game.giveaways(25.seconds)
                assertWithMessage("round $round").that(late.size).isAtLeast(5)
                for ((shown, quiet) in late.drop(1)) {
                    assertThat(shown.inWholeMilliseconds.toInt()).isIn(Range.closed(1_200, 1_232))
                    assertThat(quiet.inWholeMilliseconds.toInt()).isIn(Range.closed(1_968, 3_032))
                }
                assertThat(late.first().second).isLessThan(3_100.milliseconds)
            }
        }
    }

    @Test
    fun `a wrong guess gives nothing away`() {
        val game = Game().apply { runToRound(1) }
        val next = game.hide.nextTellAt
        game.guessWrong()
        assertThat(game.b.state).isEqualTo(CatState.Hidden)
        assertThat(game.hide.tellUntil).isNull()
        assertThat(game.hide.nextTellAt).isEqualTo(next)
        assertThat(game.hide.wrongGuesses).isEqualTo(1)
        assertThat(game.hide.wrongThisRound).isEqualTo(1)
    }

    @Test
    fun `one wrong guess doesn't make the cat move`() {
        val game = Game().apply { runToRound(1) }
        val place = game.hide.place
        game.guessWrong()
        game.run(5.seconds)
        assertThat(game.hide.place).isEqualTo(place)
        assertThat(game.hide.pawsteps).isEqualTo(3)
    }

    @Test
    fun `the cat sneaks to another place after every second wrong guess`() {
        for (seed in 1..30) {
            val game = Game(seed).apply { runToRound(1) }
            repeat(3) { times ->
                val before = game.hide.place
                game.guessWrong()
                game.guessWrong()
                // The giggle comes first, then the paws.
                game.run(400.milliseconds)
                assertThat(game.hide.place).isEqualTo(before)
                assertThat(game.hide.pawsteps).isEqualTo(3 + times)
                game.run(400.milliseconds)
                assertThat(game.hide.place).isNotEqualTo(before)
                assertThat(game.hide.pawsteps).isEqualTo(4 + times)
                assertThat(game.b.position).isEqualTo(spots.getValue(game.hide.place))
                assertThat(game.b.state).isEqualTo(CatState.Hidden)
            }
        }
    }

    @Test
    fun `a cat that sneaked away keeps still for a while, wherever it was seen before`() {
        val game = Game().apply { runToRound(1) }
        while (game.hide.tellUntil == null) game.step()
        game.guessWrong()
        game.guessWrong()
        game.run(700.milliseconds)
        assertThat(game.hide.tellUntil).isNull()
        checkPace("after sneaking", game.giveaways(9.seconds), 900, 6_000..8_000)
    }

    @Test
    fun `sneaking doesn't make the cat wait any longer`() {
        val game = Game().apply { runToRound(1) }
        game.run(40.seconds)
        game.guessWrong()
        game.guessWrong()
        game.run(19.seconds)
        assertThat(game.b.state).isEqualTo(CatState.Hidden)
        game.run(1_100.milliseconds)
        assertThat(game.b.state).isEqualTo(CatState.StrollingOut)
    }

    @Test
    fun `a cat found just before it sneaks away stays found`() {
        val game = Game().apply { runToRound(1) }
        game.guessWrong()
        game.guessWrong()
        val place = game.hide.place
        game.guess(place)
        game.run(1.seconds)
        assertThat(game.b.state).isEqualTo(CatState.Found)
        assertThat(game.hide.place).isEqualTo(place)
        game.runTo(CatState.Hidden)
        val next = game.hide.place
        game.run(2.seconds)
        assertThat(game.hide.place).isEqualTo(next)
        assertThat(game.hide.wrongThisRound).isEqualTo(0)
        assertThat(game.hide.wrongGuesses).isEqualTo(2)
    }

    @Test
    fun `guesses only count while the cat is hidden`() {
        val game = Game()
        game.run(1.seconds)
        val counting = game.b
        for (place in HidingPlace.entries) assertThat(HideRules.guess(counting, place, game.now)).isEqualTo(counting)
        game.find()
        val found = game.b
        for (place in HidingPlace.entries) assertThat(HideRules.guess(found, place, game.now)).isEqualTo(found)
        assertThat(HideRules.guess(cat, HidingPlace.Plant, start)).isEqualTo(cat)
    }

    @Test
    fun `a right guess brings the cat out from behind`() {
        val game = Game().apply { find() }
        assertThat(game.b.state).isEqualTo(CatState.Found)
        assertThat(game.hide.rounds).isEqualTo(1)
        assertThat(game.hide.behind).isTrue()
        var highest = 0f
        game.run(1.seconds) {
            highest = maxOf(highest, game.b.lift)
            assertThat(bounds.clamp(game.b.position)).isEqualTo(game.b.position)
        }
        assertThat(highest).isWithin(1f).of(30f)
        assertThat(game.b.state).isEqualTo(CatState.Found)
        assertThat(game.b.lift).isEqualTo(0f)
        assertThat(game.hide.behind).isFalse()
        val spot = spots.getValue(game.hide.place)
        assertThat(game.b.position).isEqualTo(Position(spot.x, spot.y + 30f))
        assertThat(game.hide.wrongGuesses).isEqualTo(0)
    }

    @Test
    fun `a cat nobody finds strolls out after a minute`() {
        val game = Game().apply { runToRound(1) }
        game.run(59.seconds)
        assertThat(game.b.state).isEqualTo(CatState.Hidden)
        game.run(1_100.milliseconds)
        assertThat(game.b.state).isEqualTo(CatState.StrollingOut)
        assertThat(game.hide.gaveUpWaiting).isTrue()
        assertThat(game.hide.rounds).isEqualTo(1)
        assertThat(game.b.lift).isEqualTo(0f)
        game.run(1.seconds)
        assertThat(game.b.position).isEqualTo(game.b.target)
        game.run(1.seconds)
        assertThat(game.b.state).isEqualTo(CatState.Counting)
    }

    @Test
    fun `an hour away costs one round`() {
        val game = Game().apply { runToRound(1) }
        game.step(1.hours)
        assertThat(game.b.state).isEqualTo(CatState.StrollingOut)
        game.runTo(CatState.Hidden)
        assertThat(game.hide.rounds).isEqualTo(1)
        game.run(59.seconds)
        assertThat(game.b.state).isEqualTo(CatState.Hidden)
    }

    @Test
    fun `three rounds and it is over`() {
        val game = Game()
        repeat(3) {
            assertThat(HideRules.isFinished(game.b)).isFalse()
            game.find()
        }
        assertThat(HideRules.isFinished(game.b)).isFalse()
        game.run(1_600.milliseconds)
        assertThat(HideRules.isFinished(game.b)).isTrue()
        assertThat(HideRules.isPlaying(game.b)).isFalse()
        assertThat(game.hide.rounds).isEqualTo(3)
    }

    @Test
    fun `stopping brings the cat out where it is hidden`() {
        val game = Game().apply { runToRound(1) }
        val stopped = HideRules.stop(game.b, game.now, Random(1))
        assertThat(stopped.state).isEqualTo(CatState.Idle)
        assertThat(stopped.position).isEqualTo(spots.getValue(game.hide.place))
        assertThat(stopped.hide).isNull()

        game.find()
        game.run(100.milliseconds)
        assertThat(game.b.lift).isGreaterThan(0f)
        assertThat(HideRules.stop(game.b, game.now, Random(1)).lift).isEqualTo(0f)
    }

    @Test
    fun `a sleeping cat that never got to hide lies down again right away`() {
        val game = Game(cat = cat.copy(state = CatState.Lying, position = anchors.bed, target = anchors.bed))
        game.run(200.milliseconds)
        game.b = HideRules.stop(game.b, game.now, Random(1))
        game.run(100.milliseconds)
        assertThat(game.b.state).isEqualTo(CatState.Lying)
    }

    @Test
    fun `stopping when there is no game changes nothing`() {
        assertThat(HideRules.stop(cat, start, Random(1))).isEqualTo(cat)
    }

    @Test
    fun `a cat that comes out for the player waits for them`() {
        val game = Game(mood = Mood.IDLE).apply { runToRound(1) }
        game.b = HideRules.stop(game.b, game.now, Random(1))
        val cameOut = game.b.position
        game.run(20.seconds)
        assertThat(game.b.state).isEqualTo(CatState.Idle)
        assertThat(game.b.position).isEqualTo(cameOut)
    }
}
