package com.pocketpets.app.domain.park

import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.ui.sprite.Direction
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * A fish under water. It is right in front of the cat [crossesAt] seconds after
 * the cat crouched. [kind] is null for a plain one, which can only be eaten.
 */
data class Shadow(
    val crossesAt: Float,
    val kind: Find?,
) {
    /** For how many seconds it can be caught, half of them before [crossesAt]. */
    val window: Float get() = if (kind == null) FishRules.PLAIN_WINDOW else FishRules.SPECIAL_WINDOW
}

/** One go at the pond. [elapsed] is in seconds, and stands still while nobody is watching. */
data class Fishing(
    val shadows: List<Shadow>,
    val elapsed: Float = 0f,
    val swipedAt: Float? = null,
    val caught: Shadow? = null,
) {
    /** Seconds since the cat swiped, or null if it hasn't. */
    val sinceSwipe: Float? get() = swipedAt?.let { elapsed - it }
}

/** Where a shadow is in the park. [heading] counts eighths of a turn, clockwise from east. */
data class Swimmer(
    val at: Position,
    val heading: Int,
    /** From 0, deep down, to 1, just under the surface. */
    val clearness: Float,
)

/**
 * A go at the pond: three shadows pass, and the cat swipes once.
 * [WalkRules.tick] hands over to [tick] while the cat [isFishing]. Pure, and how
 * hard it is depends only on the constants here.
 */
object FishRules {
    /** For how many seconds a fish is in front of the cat. */
    internal const val PLAIN_WINDOW = 0.6f
    internal const val SPECIAL_WINDOW = 0.35f

    private const val SHADOWS = 3
    private const val SPECIAL = 0.1f

    /** Seconds before the first can be caught, and between one and the next. */
    private const val FIRST_FROM = 1.7f
    private const val FIRST_TO = 3.2f
    private const val PAUSE_FROM = 1f
    private const val PAUSE_TO = 3f

    /** A tap in the first moments was still meant to send the cat here. */
    private const val SETTLES = 0.5f

    /** Seconds from the start of a swipe until the paw is in the water. */
    const val PAW_LANDS = 0.11f

    internal val SWIPE = 600.milliseconds
    private val SHAKE_DRY = 2.seconds
    private val MEAL = 1_500.milliseconds

    /** Half the height of the lighter patch, in art pixels: what a fish swims through while it can be caught. */
    private const val PATCH = 7f

    /** The bend a fish swims, half as high as this and as deep into the pond. */
    private const val BEND_Y = 20f
    private const val BEND_X = 46f
    private const val QUARTER = (PI / 2).toFloat()

    private val STATES = setOf(WalkState.Fishing, WalkState.Swiping, WalkState.Wet, WalkState.Eating)

    fun isFishing(w: Walk): Boolean = w.state in STATES

    /** What will come by, for every go there could be on a walk. */
    fun shoals(
        owned: Set<Find>,
        rng: Random,
    ): List<List<Shadow>> = List(WalkRules.SEARCHES) { shoal(owned, rng) }

    private fun shoal(
        owned: Set<Find>,
        rng: Random,
    ): List<Shadow> {
        var clear = between(FIRST_FROM, FIRST_TO, rng)
        return List(SHADOWS) {
            val window = Shadow(0f, if (rng.nextFloat() < SPECIAL) Finds.pickFish(owned, rng) else null)
            val shadow = window.copy(crossesAt = clear + window.window / 2)
            clear += window.window + between(PAUSE_FROM, PAUSE_TO, rng)
            shadow
        }
    }

    private fun between(
        from: Float,
        to: Float,
        rng: Random,
    ) = from + rng.nextFloat() * (to - from)

    /** The cat has reached the bank and gets down. From here on, the go is used up. */
    internal fun crouch(w: Walk): Walk =
        w.copy(state = WalkState.Fishing, facing = Direction.EAST, goes = w.goes + 1, fishing = Fishing(w.shoals[w.goes]))

    /** The fish that a swipe would catch right now. */
    fun inReach(f: Fishing): Shadow? = f.shadows.firstOrNull { abs(f.elapsed - it.crossesAt) <= it.window / 2 }

    /** Where a fish is [elapsed] seconds into the go, or null while it can't be seen. */
    fun swim(
        shadow: Shadow,
        elapsed: Float,
    ): Swimmer? {
        val along = turned(shadow, elapsed)
        if (abs(along) >= QUARTER) return null
        val at = Position(ParkMap.FISHING_SPOT.x + BEND_X * (1 - cos(along)), ParkMap.FISHING_SPOT.y + BEND_Y * sin(along))
        val course = atan2(cos(along) * BEND_Y, sin(along) * BEND_X)
        return Swimmer(at, (course / (PI / 4)).roundToInt().mod(8), minOf(1f, cos(along) * 2))
    }

    /** How far round the bend it is: 0 in front of the cat, a quarter turn at either end. */
    private fun turned(
        shadow: Shadow,
        elapsed: Float,
    ): Float = (elapsed - shadow.crossesAt) * (2 * PATCH / shadow.window) / BEND_Y

    /** The cat's one swipe, at whatever is in front of it at this moment. */
    internal fun swipe(w: Walk): Walk {
        val fishing = w.fishing
        if (w.state != WalkState.Fishing || fishing == null || fishing.elapsed < SETTLES) return w
        return w.copy(state = WalkState.Swiping, fishing = fishing.copy(swipedAt = fishing.elapsed, caught = inReach(fishing)))
    }

    internal fun eat(w: Walk): Walk = w.copy(state = WalkState.Eating, eaten = w.eaten + 1, offered = null, stateUntil = null)

    /** One step for a cat that [isFishing]. */
    internal fun tick(
        w: Walk,
        now: Instant,
        dtSeconds: Float,
    ): Walk {
        val fishing = w.fishing ?: return WalkRules.next(w)
        val on = w.copy(fishing = fishing.copy(elapsed = fishing.elapsed + dtSeconds))
        return when (w.state) {
            WalkState.Fishing -> if (areGone(on.fishing)) WalkRules.next(on) else on
            WalkState.Swiping -> WalkRules.after(SWIPE, on, now, ::land)
            WalkState.Wet -> WalkRules.after(SHAKE_DRY, on, now, WalkRules::next)
            else -> WalkRules.after(MEAL, on, now, WalkRules::next)
        }
    }

    private fun areGone(f: Fishing?) = f == null || f.shadows.all { turned(it, f.elapsed) >= QUARTER }

    private fun land(w: Walk): Walk {
        val caught = w.fishing?.caught
        return when {
            caught == null -> w.copy(state = WalkState.Wet)
            caught.kind == null -> eat(w)
            else -> w.copy(state = WalkState.Choosing, offered = caught.kind)
        }
    }
}
