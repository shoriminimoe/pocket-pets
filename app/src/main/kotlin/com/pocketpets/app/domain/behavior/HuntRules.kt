package com.pocketpets.app.domain.behavior

import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.ui.sprite.Direction
import kotlin.math.PI
import kotlin.math.hypot
import kotlin.math.sin
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * What a cat's build means for hunting. [pawsEast] and [pawsWest] are where it
 * holds a caught mouse when facing that way, from its [CatBehavior.position].
 * Distances are in dp and [runSpeed] in dp per second.
 */
data class Hunter(
    val pawsEast: Position = Position(0f, 0f),
    val pawsWest: Position = Position(0f, 0f),
    val leapHeight: Float = 90f,
    val leapRange: Float = 90f,
    val runSpeed: Float = 150f,
) {
    fun paws(facing: Direction): Position = if (facing == Direction.WEST) pawsWest else pawsEast
}

/** A pounce, fixed at take-off. [height] is how far off the floor it peaks. */
data class Leap(
    val from: Position,
    val to: Position,
    val height: Float,
    val startedAt: Instant,
)

/** One round of play so far. Taken away when the round is handed in, which can be in mid-leap. */
data class Hunt(
    val startedAt: Instant,
    val leaps: Int = 0,
    val catches: Int = 0,
)

/**
 * What the cat does about the mouse on a string ([CatBehavior.lure]).
 * [CatBehaviorRules.tick] hands over to [tick] while [isHunting]. Pure, like the
 * rest of the rules. Everything about how the game feels is tuned by the
 * constants here and in [LureRules].
 */
object HuntRules {
    const val MAX_LEAPS = 15
    private val MAX_ROUND = 90.seconds

    private val ALERT = 400.milliseconds
    private val WIGGLE_MS = 600L..1_400L

    /** After running for this long the cat leaps, even if the mouse never slows down. */
    private val CHASE_LIMIT = 3.seconds
    private val LEAP = 350.milliseconds
    private val LANDED = 500.milliseconds
    private val CAUGHT = 1_500.milliseconds
    private val WORN_OUT = 10.seconds

    /** A mouse faster than this, in dp per second, is chased rather than stalked. */
    private const val FAST = 220f
    private const val CREEP = 25f

    /** How close the paws must come to the middle of the mouse, in dp. */
    private const val CATCH_RADIUS = 26f

    /** How high the cat leaps at a mouse on the floor, in dp. */
    private const val HOP = 14f

    /** How near the cat must be, in dp, to count as underneath a mouse in the air. */
    private const val UNDER = 12f

    /** A stalking cat gives up its spot when the mouse is this many leaps away. */
    private const val LOST = 1.3f

    /** How fast the cat comes down after a catch in mid-air, in dp per second. */
    private const val FALL = 400f

    /** A stalking cat turns round once the mouse is this far past its middle, in dp. */
    private const val TURN = 8f

    private val STATES =
        setOf(
            CatState.Alert,
            CatState.Chasing,
            CatState.Stalking,
            CatState.Leaping,
            CatState.Landed,
            CatState.Caught,
            CatState.WornOut,
        )

    fun runSpeed(stage: GrowthStage): Float = if (stage == GrowthStage.BABY) 110f else 150f

    fun leapRange(stage: GrowthStage): Float = if (stage == GrowthStage.BABY) 60f else 90f

    /** True while these rules decide what the cat does. A meal is finished first. */
    fun isHunting(b: CatBehavior): Boolean = b.state != CatState.Eating && (b.state in STATES || b.lure?.spent == false)

    /** One step for a cat that [isHunting]. The mouse has already been moved. */
    fun tick(
        b: CatBehavior,
        now: Instant,
        dtSeconds: Float,
        bounds: HabitatBounds,
        hunter: Hunter,
        rng: Random,
    ): CatBehavior {
        val lure = b.lure?.takeUnless { it.spent }
        return when {
            b.state == CatState.Leaping -> flyOn(b, lure, now, hunter)
            b.state == CatState.WornOut -> if (isOver(b, now)) calmDown(b, now, rng) else b
            lure == null -> comeDown(b, dtSeconds).let { if (it.lift > 0f) it else calmDown(it, now, rng) }
            else -> hunt(b, Aim.at(lure, b, bounds, hunter), now, dtSeconds, hunter, rng)
        }
    }

    private fun hunt(
        b: CatBehavior,
        aim: Aim,
        now: Instant,
        dtSeconds: Float,
        hunter: Hunter,
        rng: Random,
    ): CatBehavior {
        val hunt = b.hunt ?: return enter(b.copy(hunt = Hunt(now), facing = aim.side), CatState.Alert, now, ALERT)

        // Takes the first step of the chase right away, so a cat that needn't run never looks or sounds as if it did.
        fun goAfterIt(from: CatBehavior) = hunt(chase(from, now), aim, now, dtSeconds, hunter, rng)

        return when (b.state) {
            CatState.Alert -> {
                if (isOver(b, now)) goAfterIt(b) else b
            }

            CatState.Chasing -> {
                val near = aim.isInReach(hunter)
                when {
                    now - hunt.startedAt >= MAX_ROUND -> wearOut(b, now)
                    near && isOver(b, now) -> takeOff(b, hunt, aim, now, hunter)
                    near && aim.speed < FAST -> crouch(b, aim, now, rng)
                    else -> run(b, aim, dtSeconds, hunter)
                }
            }

            CatState.Stalking -> {
                when {
                    aim.speed > FAST || isOver(b, now) -> {
                        takeOff(b, hunt, aim, now, hunter)
                    }

                    aim.gap > hunter.leapRange * LOST -> {
                        chase(b, now)
                    }

                    else -> {
                        b.copy(position = toward(b.position, aim.spot, CREEP * dtSeconds), target = aim.spot, facing = aim.side)
                    }
                }
            }

            CatState.Caught, CatState.Landed -> {
                val down = comeDown(b, dtSeconds)
                val held = if (b.state == CatState.Caught) holdMouse(down, hunter) else down
                when {
                    !isOver(b, now) -> held
                    hunt.leaps >= MAX_LEAPS || now - hunt.startedAt >= MAX_ROUND -> wearOut(held, now)
                    else -> goAfterIt(held)
                }
            }

            else -> {
                b
            }
        }
    }

    /**
     * Where the cat has to go to get its paws on the mouse. [spot] is on the
     * floor, [gap] is how far the cat is from it, and [height] is how far the
     * mouse is out of reach above it.
     */
    private class Aim(
        val side: Direction,
        val spot: Position,
        val gap: Float,
        val height: Float,
        val speed: Float,
    ) {
        fun isInReach(hunter: Hunter): Boolean = gap <= if (height > 0f) UNDER else hunter.leapRange

        companion object {
            fun at(
                lure: Lure,
                b: CatBehavior,
                bounds: HabitatBounds,
                hunter: Hunter,
            ): Aim {
                fun spot(side: Direction) = hunter.paws(side).let { Position(lure.position.x - it.x, lure.position.y - it.y) }

                fun fits(side: Direction) = spot(side).x in bounds.minX..bounds.maxX

                // By a wall there is only room to reach the mouse from one side.
                val nearest = sideOf(lure, b, hunter)
                val other = if (nearest == Direction.WEST) Direction.EAST else Direction.WEST
                val side = if (!fits(nearest) && fits(other)) other else nearest
                val wanted = spot(side)
                val spot = bounds.clamp(wanted)
                return Aim(
                    side = side,
                    spot = spot,
                    gap = hypot(spot.x - b.position.x, spot.y - b.position.y),
                    height = (spot.y - wanted.y).coerceAtLeast(0f),
                    speed = lure.speed,
                )
            }

            private fun sideOf(
                lure: Lure,
                b: CatBehavior,
                hunter: Hunter,
            ): Direction {
                val dx = lure.position.x - (b.position.x + (hunter.pawsEast.x + hunter.pawsWest.x) / 2)
                return when {
                    b.state == CatState.Stalking && dx in -TURN..TURN -> b.facing
                    dx < 0f -> Direction.WEST
                    else -> Direction.EAST
                }
            }
        }
    }

    private fun isOver(
        b: CatBehavior,
        now: Instant,
    ): Boolean = b.stateUntil?.let { now >= it } ?: true

    private fun enter(
        b: CatBehavior,
        state: CatState,
        now: Instant,
        length: Duration,
    ) = b.copy(state = state, target = b.position, stateUntil = now + length)

    private fun chase(
        b: CatBehavior,
        now: Instant,
    ) = enter(b, CatState.Chasing, now, CHASE_LIMIT)

    private fun crouch(
        b: CatBehavior,
        aim: Aim,
        now: Instant,
        rng: Random,
    ) = enter(b.copy(facing = aim.side), CatState.Stalking, now, rng.nextLong(WIGGLE_MS.first, WIGGLE_MS.last + 1).milliseconds)

    private fun run(
        b: CatBehavior,
        aim: Aim,
        dtSeconds: Float,
        hunter: Hunter,
    ) = b.copy(
        position = toward(b.position, aim.spot, hunter.runSpeed * dtSeconds),
        target = aim.spot,
        facing = if (aim.gap > UNDER) CatBehaviorRules.directionOf(b.position, aim.spot) else aim.side,
    )

    private fun takeOff(
        b: CatBehavior,
        hunt: Hunt,
        aim: Aim,
        now: Instant,
        hunter: Hunter,
    ): CatBehavior {
        val leap =
            Leap(
                from = b.position,
                to = toward(b.position, aim.spot, hunter.leapRange),
                height = aim.height.coerceIn(HOP, hunter.leapHeight),
                startedAt = now,
            )
        return enter(b, CatState.Leaping, now, LEAP)
            .copy(target = leap.to, facing = aim.side, leap = leap, hunt = hunt.copy(leaps = hunt.leaps + 1))
    }

    private fun flyOn(
        b: CatBehavior,
        lure: Lure?,
        now: Instant,
        hunter: Hunter,
    ): CatBehavior {
        val leap = b.leap ?: return enter(b, CatState.Landed, now, LANDED)
        val t = ((now - leap.startedAt) / LEAP).toFloat().coerceIn(0f, 1f)
        val inAir =
            b.copy(
                position = Position(leap.from.x + (leap.to.x - leap.from.x) * t, leap.from.y + (leap.to.y - leap.from.y) * t),
                lift = if (t < 1f) leap.height * sin(PI * t).toFloat() else 0f,
            )
        val paws = pawsOf(inAir, hunter)
        return when {
            t >= 0.5f && b.hunt != null && lure != null &&
                hypot(lure.position.x - paws.x, lure.position.y - paws.y) <= CATCH_RADIUS -> {
                val caught = inAir.copy(leap = null, hunt = b.hunt.copy(catches = b.hunt.catches + 1))
                holdMouse(enter(caught, CatState.Caught, now, CAUGHT), hunter)
            }

            t >= 1f -> {
                enter(inAir.copy(leap = null), CatState.Landed, now, LANDED)
            }

            else -> {
                inAir
            }
        }
    }

    private fun wearOut(
        b: CatBehavior,
        now: Instant,
    ) = enter(b, CatState.WornOut, now, WORN_OUT).copy(lift = 0f, lure = b.lure?.copy(spent = true))

    /** Back to an ordinary idle cat. If a new mouse is waiting, the next step notices it. */
    private fun calmDown(
        b: CatBehavior,
        now: Instant,
        rng: Random,
    ) = b.copy(
        state = CatState.Idle,
        target = b.position,
        stateUntil = null,
        hunt = null,
        nextWanderAt = CatBehaviorRules.nextWanderInstant(now, rng),
    )

    private fun comeDown(
        b: CatBehavior,
        dtSeconds: Float,
    ) = if (b.lift == 0f) b else b.copy(lift = (b.lift - FALL * dtSeconds).coerceAtLeast(0f))

    private fun holdMouse(
        b: CatBehavior,
        hunter: Hunter,
    ) = b.copy(lure = b.lure?.copy(position = pawsOf(b, hunter), velocity = Position(0f, 0f)))

    private fun pawsOf(
        b: CatBehavior,
        hunter: Hunter,
    ): Position = hunter.paws(b.facing).let { Position(b.position.x + it.x, b.position.y + it.y - b.lift) }

    /** The point at most [distance] along the way from [from] to [to]. */
    private fun toward(
        from: Position,
        to: Position,
        distance: Float,
    ): Position {
        val dx = to.x - from.x
        val dy = to.y - from.y
        val length = hypot(dx, dy)
        if (length <= distance) return to
        return Position(from.x + dx * distance / length, from.y + dy * distance / length)
    }
}
