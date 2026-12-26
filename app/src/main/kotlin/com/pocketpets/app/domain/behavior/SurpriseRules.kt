package com.pocketpets.app.domain.behavior

import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.ui.sprite.Direction
import kotlin.math.PI
import kotlin.math.sin
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * When the cat has been up to something, what it was, and what the cat does about
 * it. [CatBehaviorRules.tick] hands over to [tick] while [isActing]. Pure, like the
 * rest of the rules, and how often it happens depends only on the constants here.
 */
object SurpriseRules {
    private val LONG_ENOUGH = 3.hours
    private val LONGEST = 24.hours

    /** How often there is one after [LONG_ENOUGH], however long it was. */
    private const val CHANCE = 0.25f

    /** The share of them that is a mess, after [LONG_ENOUGH] and from [LONGEST] on. */
    private const val MESS_AT_FIRST = 0.25f
    private const val MESS_AT_LAST = 0.75f

    /** How often a gift is a find. Otherwise it is a sock. */
    private const val FIND = 2 / 3f

    /** It takes this many taps to get the cat out of the curtain. */
    const val CURTAIN_TAPS = 3

    /** How long the cat sits beside its gift or its mess. */
    private val SITTING = 30.seconds
    private val OFFENDED = 1_200.milliseconds
    private val STRETCH = 1_400.milliseconds
    private val TUMBLE = 2.seconds
    private val FALL = 350.milliseconds

    /** How far down the floor it tumbles, and how high, in dp. */
    private const val OUT = 30f
    private const val FALL_HEIGHT = 20f

    private val STUCK = setOf(CatState.InBowl, CatState.Tangled)
    private val STATES = STUCK + setOf(CatState.Proud, CatState.Innocent, CatState.Woken, CatState.Stretching, CatState.TumbledOut)

    /** What the player finds after being [away], or null if everything is as it was. [last] is what it was the last time. */
    fun onReturn(
        away: Duration,
        last: Surprise?,
        bowlIsEmpty: Boolean,
        owned: Set<Find>,
        rng: Random,
    ): Waiting? {
        if (away < LONG_ENOUGH || rng.nextFloat() >= CHANCE) return null
        val possible = Surprise.entries.filter { it != last && (it != Surprise.Bowl || bowlIsEmpty) }
        val waited = ((away - LONG_ENOUGH) / (LONGEST - LONG_ENOUGH)).toFloat().coerceAtMost(1f)
        val isMess = rng.nextFloat() < MESS_AT_FIRST + (MESS_AT_LAST - MESS_AT_FIRST) * waited
        val kind = possible.filter { it.isMess == isMess }.ifEmpty { possible }.random(rng)
        return Waiting(kind, if (kind == Surprise.Gift) gift(owned, rng) else null)
    }

    /** An ordinary find that isn't [owned] yet, or null for a sock. */
    private fun gift(
        owned: Set<Find>,
        rng: Random,
    ): Find? = if (rng.nextFloat() < FIND) Find.entries.filter { !it.rare && !it.fish && it !in owned }.randomOrNull(rng) else null

    fun isActing(b: CatBehavior): Boolean = b.state in STATES

    /** Gives the cat its part in [kind]. [spotOf] says where that is. */
    fun act(
        b: CatBehavior,
        kind: Surprise,
        now: Instant,
    ): CatBehavior {
        val state =
            when (kind) {
                Surprise.Gift -> CatState.Proud
                Surprise.Bowl -> CatState.InBowl
                Surprise.Plant -> CatState.Innocent
                Surprise.Curtain -> CatState.Tangled
            }
        val until = if (kind.holdsCat) null else now + SITTING
        return b.copy(state = state, facing = Direction.SOUTH, stateUntil = until, leap = null, lift = 0f)
    }

    /** Where the cat is in [state], or null if that has nothing to do with a surprise. */
    fun spotOf(
        state: CatState,
        anchors: Anchors,
        bounds: HabitatBounds,
        world: HabitatWorld,
    ): Position? =
        when (state) {
            CatState.Proud -> bounds.clamp(anchors.besideGift)
            CatState.Innocent -> bounds.clamp(anchors.besidePlant)
            CatState.InBowl, CatState.Woken -> world.bowlPosition?.let { bounds.clamp(it + anchors.inBowl) } ?: anchors.bowl
            CatState.Stretching -> CatBehaviorRules.bowlAnchor(anchors, bounds, world)
            CatState.Tangled -> anchors.hidingSpots[HidingPlace.LeftCurtain]
            CatState.TumbledOut -> anchors.hidingSpots[HidingPlace.LeftCurtain]?.let { bounds.clamp(it + Position(0f, OUT)) }
            else -> null
        }

    /** Where the cat goes when it gets out of [state], or null if it isn't stuck. */
    fun wayOut(
        state: CatState,
        anchors: Anchors,
        bounds: HabitatBounds,
        world: HabitatWorld,
    ): Position? =
        when (state) {
            CatState.InBowl, CatState.Woken -> spotOf(CatState.Stretching, anchors, bounds, world)
            CatState.Tangled -> spotOf(CatState.TumbledOut, anchors, bounds, world)
            else -> null
        }

    /** The player frees the cat. Does nothing if it isn't stuck. */
    fun release(
        b: CatBehavior,
        now: Instant,
    ): CatBehavior =
        when (b.state) {
            CatState.InBowl -> b.copy(state = CatState.Woken, stateUntil = now + OFFENDED)
            CatState.Tangled -> b.copy(state = CatState.TumbledOut, stateUntil = now + TUMBLE)
            else -> b
        }

    /** The cat gets out by itself, as there is something better to do. Follow with [wayOut]. */
    fun letGo(
        b: CatBehavior,
        now: Instant,
    ): CatBehavior = if (b.state in STUCK || b.state == CatState.Woken) calmDown(b, now) else b

    /** One step of a cat that [isActing]. [isTempted] is true if there is food or yarn it would rather go to. */
    fun tick(
        b: CatBehavior,
        now: Instant,
        bounds: HabitatBounds,
        anchors: Anchors,
        world: HabitatWorld,
        isTempted: Boolean,
        rng: Random,
    ): CatBehavior {
        val spot = spotOf(b.state, anchors, bounds, world) ?: b.position
        val there = b.copy(position = spot, target = spot)
        val until = b.stateUntil ?: now
        return when (b.state) {
            CatState.InBowl, CatState.Tangled -> {
                there
            }

            CatState.Proud, CatState.Innocent -> {
                when {
                    isTempted -> calmDown(b, now)
                    now >= until -> calmDown(b, CatBehaviorRules.nextWanderInstant(now, rng))
                    else -> b
                }
            }

            CatState.Woken -> {
                if (now < until) {
                    there
                } else {
                    val beside = wayOut(b.state, anchors, bounds, world) ?: spot
                    b.copy(state = CatState.Stretching, position = beside, target = beside, stateUntil = now + STRETCH)
                }
            }

            CatState.TumbledOut -> {
                if (now <
                    until
                ) {
                    fall(there, spot, anchors, TUMBLE - (until - now))
                } else {
                    calmDown(there, CatBehaviorRules.nextWanderInstant(now, rng))
                }
            }

            else -> {
                if (now < until) b else calmDown(b, CatBehaviorRules.nextWanderInstant(now, rng))
            }
        }
    }

    /** From the curtain to its [landing], in a little arc. */
    private fun fall(
        b: CatBehavior,
        landing: Position,
        anchors: Anchors,
        elapsed: Duration,
    ): CatBehavior {
        val from = anchors.hidingSpots[HidingPlace.LeftCurtain] ?: landing
        val t = (elapsed / FALL).toFloat().coerceIn(0f, 1f)
        if (t >= 1f) return b.copy(lift = 0f)
        val at = Position(from.x + (landing.x - from.x) * t, from.y + (landing.y - from.y) * t)
        return b.copy(position = at, lift = FALL_HEIGHT * sin(PI * t).toFloat())
    }

    private fun calmDown(
        b: CatBehavior,
        wanderAt: Instant,
    ) = b.copy(state = CatState.Idle, target = b.position, stateUntil = null, nextWanderAt = wanderAt, lift = 0f)

    private operator fun Position.plus(other: Position) = Position(x + other.x, y + other.y)
}
