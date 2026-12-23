package com.pocketpets.app.domain.behavior

import com.pocketpets.app.ui.sprite.Direction
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** A game of hide and seek so far. Taken away when the game is handed in. */
data class HideGame(
    val place: HidingPlace,
    /** How many times the cat has come out, found or not. */
    val rounds: Int = 0,
    val wrongGuesses: Int = 0,
    val wrongThisRound: Int = 0,
    /** True once the cat has come out by itself because nobody found it. */
    val gaveUpWaiting: Boolean = false,
    /** How often its paws have been heard this round: while the eyes were shut, and each time it moved. */
    val pawsteps: Int = 0,
    /** Set while something gives the cat away. */
    val tellUntil: Instant? = null,
    val nextTellAt: Instant? = null,
    /** Set after a wrong guess, while the cat still shows where it was before it moves to another place. */
    val sneaksAt: Instant? = null,
    /** On its way out, but still behind what it hid behind. */
    val behind: Boolean = false,
)

/**
 * Hide and seek ([CatBehavior.hide]). Each round goes through
 * [CatState.Counting] while the player's eyes are shut, [CatState.Hidden], and
 * [CatState.Found], [CatState.Won] or [CatState.StrollingOut]. [CatBehaviorRules.tick] hands over
 * to [tick] while [isPlaying]. Pure, like the rest of the rules, and how hard the
 * game is depends only on the constants here.
 */
object HideRules {
    const val ROUNDS = 3

    /** How long the eyes are shut, and how much of that they take to close. */
    private val COUNTING = 2.seconds
    private val CLOSING = 400.milliseconds
    private val PAWSTEPS = listOf(400.milliseconds, 850.milliseconds, 1_300.milliseconds)

    /** The cat gets bored after this long. */
    private val PATIENCE = 60.seconds

    /** After this long a round gets easy, so nobody stays stuck. */
    private val STUCK_AFTER = 30.seconds

    /** With this many wrong guesses in a round, the cat wins it. */
    private const val GUESSES = 3

    /** How long a wrong guess shows where the cat was. */
    private val REVEAL = 700.milliseconds

    /** How long the cat is on show before the next round. */
    private val SHOW = 1_500.milliseconds
    private val CELEBRATION = 2_500.milliseconds
    private val JUMP = 350.milliseconds
    private val STROLL = 500.milliseconds

    /** How far down the floor the cat comes out, and how high it jumps, in dp. */
    private const val OUT = 30f
    private const val JUMP_HEIGHT = 30f

    /** The share of the way out that is still behind the hiding place. */
    private const val BEHIND = 0.4f

    /** How long something gives the cat away, and how long it keeps still in between. */
    private class Pace(
        val tell: Duration,
        val gapMs: LongRange,
    )

    private val PACES =
        listOf(
            Pace(900.milliseconds, 6_000L..8_000L),
            Pace(700.milliseconds, 9_000L..11_000L),
            Pace(500.milliseconds, 12_000L..14_000L),
        )
    private val EASY = Pace(1_200.milliseconds, 2_000L..3_000L)

    private val COMING_OUT = setOf(CatState.Found, CatState.Won, CatState.StrollingOut)

    fun isPlaying(b: CatBehavior): Boolean = b.hide != null && !isFinished(b)

    /** All rounds played, and the cat has had its moment. */
    fun isFinished(b: CatBehavior): Boolean = b.hide != null && b.hide.rounds >= ROUNDS && b.state !in COMING_OUT

    /** Shuts the player's eyes. A cat that is eating, or after the mouse, has no time to play. */
    fun start(
        b: CatBehavior,
        now: Instant,
        rng: Random,
    ): CatBehavior {
        if (b.hide != null || b.lure != null || b.state == CatState.Eating) return b
        return count(b.copy(leap = null, lift = 0f), HideGame(HidingPlace.entries.random(rng)), now)
    }

    /** True while a guess counts. It doesn't while the cat shows where it was, or that would be too easy. */
    fun canLook(b: CatBehavior): Boolean = b.hide != null && b.state == CatState.Hidden && b.hide.sneaksAt == null

    /** The player looks in [place]. */
    fun guess(
        b: CatBehavior,
        place: HidingPlace,
        now: Instant,
    ): CatBehavior {
        val hide = b.hide
        if (hide == null || !canLook(b)) return b
        if (place == hide.place) return comeOut(b, hide, CatState.Found, now)
        val wrong = hide.copy(wrongGuesses = hide.wrongGuesses + 1, wrongThisRound = hide.wrongThisRound + 1)
        if (wrong.wrongThisRound >= GUESSES) return comeOut(b, wrong, CatState.Won, now)
        return b.copy(hide = wrong.copy(tellUntil = now + REVEAL, sneaksAt = now + REVEAL))
    }

    /** Brings the cat out at once, to wait for the player. One that hadn't left its place yet, maybe its bed, needn't wait. */
    fun stop(
        b: CatBehavior,
        now: Instant,
        rng: Random,
    ): CatBehavior {
        if (b.hide == null) return b
        val hadNotLeft = b.state == CatState.Counting && b.hide.pawsteps == 0
        val wanderAt = if (hadNotLeft) now else CatBehaviorRules.nextWanderInstant(now, rng)
        return b.copy(state = CatState.Idle, target = b.position, stateUntil = null, nextWanderAt = wanderAt, hide = null, lift = 0f)
    }

    /** One step of a game that [isPlaying]. */
    fun tick(
        b: CatBehavior,
        now: Instant,
        bounds: HabitatBounds,
        anchors: Anchors,
        rng: Random,
    ): CatBehavior {
        val hide = b.hide ?: return b
        val until = b.stateUntil ?: now
        val spot = anchors.hidingSpots[hide.place] ?: b.position
        return when (b.state) {
            CatState.Counting -> {
                val elapsed = now - (until - COUNTING)
                when {
                    now >= until -> hideAt(b, hide, spot, now, rng)
                    elapsed < CLOSING -> b
                    else -> b.copy(position = spot, target = spot, hide = hide.copy(pawsteps = PAWSTEPS.count { elapsed >= it }))
                }
            }

            CatState.Hidden -> {
                when {
                    now >= until -> comeOut(b, hide.copy(gaveUpWaiting = true), CatState.StrollingOut, now)
                    hide.sneaksAt != null && now >= hide.sneaksAt -> sneak(b, hide, anchors, now, rng)
                    else -> b.copy(hide = giveAway(b, hide, now, rng))
                }
            }

            else -> {
                when {
                    now < until -> emerge(b, hide, spot, bounds, showOf(b.state) - (until - now))
                    hide.rounds < ROUNDS -> count(b, hide.next(rng), now)
                    else -> calmDown(b, now, rng)
                }
            }
        }
    }

    private fun HideGame.elsewhere(rng: Random) = (HidingPlace.entries - place).random(rng)

    private fun HideGame.next(rng: Random) =
        copy(
            place = elsewhere(rng),
            wrongThisRound = 0,
            pawsteps = 0,
            behind = false,
        )

    private fun count(
        b: CatBehavior,
        hide: HideGame,
        now: Instant,
    ) = b.copy(state = CatState.Counting, target = b.position, facing = Direction.SOUTH, stateUntil = now + COUNTING, hide = hide)

    private fun hideAt(
        b: CatBehavior,
        hide: HideGame,
        spot: Position,
        now: Instant,
        rng: Random,
    ): CatBehavior {
        val hidden = b.copy(state = CatState.Hidden, position = spot, target = spot, stateUntil = now + PATIENCE)
        return hidden.copy(hide = hide.copy(nextTellAt = now + gapOf(hidden, hide, now, rng)))
    }

    /** Off to another place in the blink of an eye. Only its paws are heard, and then it keeps still again. */
    private fun sneak(
        b: CatBehavior,
        hide: HideGame,
        anchors: Anchors,
        now: Instant,
        rng: Random,
    ): CatBehavior {
        val place = hide.elsewhere(rng)
        val spot = anchors.hidingSpots[place] ?: b.position
        val moved =
            hide.copy(
                place = place,
                pawsteps = hide.pawsteps + 1,
                sneaksAt = null,
                tellUntil = null,
                nextTellAt = now + gapOf(b, hide, now, rng),
            )
        return b.copy(position = spot, target = spot, hide = moved)
    }

    /** Shows something of the cat every now and then. */
    private fun giveAway(
        b: CatBehavior,
        hide: HideGame,
        now: Instant,
        rng: Random,
    ): HideGame {
        val next = hide.nextTellAt
        return when {
            hide.tellUntil != null && now < hide.tellUntil -> hide

            hide.tellUntil != null -> hide.copy(tellUntil = null, nextTellAt = now + gapOf(b, hide, now, rng))

            next == null || now >= next -> hide.copy(tellUntil = now + paceOf(b, hide, now).tell)

            // The round just got easier, so the long wait it was in the middle of is cut short.
            next - now > paceOf(b, hide, now).gapMs.last.milliseconds -> hide.copy(nextTellAt = now + gapOf(b, hide, now, rng))

            else -> hide
        }
    }

    private fun gapOf(
        b: CatBehavior,
        hide: HideGame,
        now: Instant,
        rng: Random,
    ): Duration = paceOf(b, hide, now).gapMs.let { rng.nextLong(it.first, it.last + 1) }.milliseconds

    private fun paceOf(
        b: CatBehavior,
        hide: HideGame,
        now: Instant,
    ): Pace {
        val hiddenFor = b.stateUntil?.let { now - (it - PATIENCE) } ?: Duration.ZERO
        return if (hiddenFor >= STUCK_AFTER) EASY else PACES[hide.rounds.coerceAtMost(PACES.lastIndex)]
    }

    private fun showOf(state: CatState): Duration = if (state == CatState.Won) CELEBRATION else SHOW

    private fun comeOut(
        b: CatBehavior,
        hide: HideGame,
        state: CatState,
        now: Instant,
    ) = b.copy(
        state = state,
        stateUntil = now + showOf(state),
        hide = hide.copy(rounds = hide.rounds + 1, tellUntil = null, nextTellAt = null, sneaksAt = null, behind = true),
    )

    /** Jumps or strolls from [spot] onto the floor, and stays there. */
    private fun emerge(
        b: CatBehavior,
        hide: HideGame,
        spot: Position,
        bounds: HabitatBounds,
        elapsed: Duration,
    ): CatBehavior {
        val jumps = b.state != CatState.StrollingOut
        val t = (elapsed / if (jumps) JUMP else STROLL).toFloat().coerceIn(0f, 1f)
        val out = bounds.clamp(Position(spot.x, spot.y + OUT))
        return b.copy(
            position = if (t < 1f) Position(spot.x, spot.y + (out.y - spot.y) * t) else out,
            target = out,
            lift = if (jumps && t < 1f) JUMP_HEIGHT * sin(PI * t).toFloat() else 0f,
            hide = hide.copy(behind = t < BEHIND),
        )
    }

    /** The game is over, but stays in [CatBehavior.hide] to be handed in. */
    private fun calmDown(
        b: CatBehavior,
        now: Instant,
        rng: Random,
    ) = b.copy(state = CatState.Idle, target = b.position, stateUntil = null, nextWanderAt = CatBehaviorRules.nextWanderInstant(now, rng))
}
