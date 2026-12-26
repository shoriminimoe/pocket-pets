package com.pocketpets.app.domain.park

import com.pocketpets.app.domain.behavior.CatBehaviorRules
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.ui.sprite.Direction
import kotlin.random.Random
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/**
 * A walk in the park. You [point] at a place, and the cat trots there and
 * searches it, unless something else catches its eye. Pure, and how a walk
 * feels depends only on the constants here and in [Finds].
 */
object WalkRules {
    /** How many places the cat searches before it is tired. */
    const val SEARCHES = 6

    /** Art pixels a second, and how much faster the cat chases things and goes home. */
    private const val SPEED = 28f
    private const val HURRY = 1.6f

    /** One, two or three things to find, this often out of ten. */
    private val HOW_MANY = listOf(1, 1, 1, 2, 2, 2, 2, 3, 3, 3)
    private const val DISTRACTED = 0.25f
    private const val MAX_DISTRACTIONS = 2
    private const val WORTH_IT = 0.6f

    private val STARTLED = 600.milliseconds
    private val SEARCHING = 2.seconds
    private val RUMMAGING = 1.seconds
    private val SHOWING_OFF = 1_200.milliseconds

    /** A sign that there may be something in a place, and how long until it gives the next. */
    private const val SIGN_MS = 800L
    private const val SIGN_EVERY_MS = 7_000L

    /** Keeps the places from giving their signs in step. */
    private const val SIGN_SPREAD_MS = 570L

    private val BUSY =
        setOf(
            WalkState.Startled,
            WalkState.Chasing,
            WalkState.Searching,
            WalkState.Found,
            WalkState.Choosing,
            WalkState.Fishing,
            WalkState.Swiping,
            WalkState.Wet,
            WalkState.Eating,
            WalkState.GoingHome,
            WalkState.Home,
        )

    /** A new walk for a pet whose household has [owned] so far. */
    fun start(
        petId: Long,
        owned: Set<Find>,
        rng: Random,
    ): Walk {
        val used = mutableSetOf<Find>()

        fun something() = Finds.pick(owned, used, rng).also(used::add)
        val spots = Spot.searchable.shuffled(rng)
        val count = HOW_MANY.random(rng)
        val hidden = spots.take(count).associateWith { something() }
        val distractions = mutableMapOf<Int, Distraction>()
        for (trip in 0 until SEARCHES) {
            if (rng.nextFloat() < DISTRACTED && distractions.size < MAX_DISTRACTIONS) {
                distractions[trip] = Distraction(if (rng.nextFloat() < WORTH_IT) something() else null)
            }
        }
        return Walk(
            petId = petId,
            hidden = hidden,
            decoy = spots[count],
            distractions = distractions,
            sureFind = if (owned.isEmpty()) something() else null,
            at = ParkMap.GATE,
            facing = Direction.SOUTH,
            shoals = FishRules.shoals(owned, rng),
        )
    }

    /** The player taps [spot]. */
    fun point(
        w: Walk,
        spot: Spot,
    ): Walk {
        if (w.state in BUSY || spot in w.searched || (w.state == WalkState.Trotting && w.target == spot)) return w
        val way = ParkMap.route(w.at, ParkMap.stand.getValue(spot))
        val turnsAt = if (w.used in w.distractions) lengthOf(w.at, way) / 2 else null
        return w.copy(state = WalkState.Trotting, way = way, target = spot, turnsAt = turnsAt, stateUntil = null)
    }

    /** The player keeps what the cat has, or lets it [swap] that for what it has just found. A fish that isn't taken is eaten. */
    fun choose(
        w: Walk,
        swap: Boolean,
    ): Walk {
        if (w.state != WalkState.Choosing) return w
        return when {
            swap -> next(w.copy(carrying = w.offered, offered = null))
            w.fishing != null -> FishRules.eat(w)
            else -> next(w.copy(offered = null))
        }
    }

    /** The player taps while the cat crouches at the pond. */
    fun swipe(w: Walk): Walk = FishRules.swipe(w)

    /** Turns for home, from wherever the cat is and whatever it is doing. */
    fun goHome(w: Walk): Walk {
        if (w.state == WalkState.GoingHome || w.state == WalkState.Home) return w
        return w.copy(
            state = WalkState.GoingHome,
            way = ParkMap.route(w.at, ParkMap.GATE),
            target = null,
            chased = null,
            turnsAt = null,
            stateUntil = null,
            offered = null,
            fishing = null,
        )
    }

    fun tick(
        w: Walk,
        now: Instant,
        dtSeconds: Float,
    ): Walk =
        when (w.state) {
            WalkState.Waiting, WalkState.Choosing, WalkState.Home -> {
                w
            }

            WalkState.Trotting -> {
                trot(w, dtSeconds)
            }

            WalkState.Fishing, WalkState.Swiping, WalkState.Wet, WalkState.Eating -> {
                FishRules.tick(w, now, dtSeconds)
            }

            WalkState.Startled -> {
                after(STARTLED, w, now, ::chase)
            }

            WalkState.Chasing -> {
                w
                    .walkOn(
                        SPEED * HURRY * dtSeconds,
                    ).let { if (it.way.isEmpty()) it.copy(state = WalkState.Searching) else it }
            }

            WalkState.Searching -> {
                after(if (w.target == null) RUMMAGING else SEARCHING, w, now, ::finishSearch)
            }

            WalkState.Found -> {
                after(SHOWING_OFF, w, now, ::next)
            }

            WalkState.GoingHome -> {
                w.walkOn(SPEED * HURRY * dtSeconds).let { if (it.way.isEmpty()) it.copy(state = WalkState.Home) else it }
            }
        }

    /** The places that rustle or glint right now. Worked out from the time alone, so the decoy is no different. */
    fun signs(
        w: Walk,
        now: Instant,
    ): Set<Spot> =
        (w.hidden.keys + w.decoy)
            .filter { spot ->
                val every = SIGN_EVERY_MS + spot.ordinal * SIGN_SPREAD_MS
                spot !in w.searched && now.toEpochMilliseconds().mod(every) < SIGN_MS
            }.toSet()

    private fun trot(
        w: Walk,
        dtSeconds: Float,
    ): Walk {
        val on = w.walkOn(SPEED * dtSeconds)
        return when {
            on.turnsAt != null && lengthOf(on.at, on.way) <= on.turnsAt -> on.copy(state = WalkState.Startled, turnsAt = null)
            on.way.isEmpty() && on.target == Spot.Pond -> FishRules.crouch(on)
            on.way.isEmpty() -> on.copy(state = WalkState.Searching)
            else -> on
        }
    }

    private fun chase(w: Walk): Walk {
        val trip = w.used
        val clearing = ParkMap.clearingNear(w.at)
        return w.copy(
            state = WalkState.Chasing,
            way = ParkMap.route(w.at, clearing),
            target = null,
            chased = w.distractions[trip],
            distractions = w.distractions - trip,
        )
    }

    private fun finishSearch(w: Walk): Walk {
        val spot = w.target
        val found = if (spot == null) w.chased?.find else w.hidden[spot] ?: w.sureFind
        val done =
            w.copy(
                searched = if (spot == null) w.searched else w.searched + spot,
                hidden = if (spot == null) w.hidden else w.hidden - spot,
                sureFind = if (found == null) w.sureFind else null,
                chased = null,
            )
        return when {
            found == null -> next(done)
            w.carrying == null -> done.copy(state = WalkState.Found, carrying = found)
            else -> done.copy(state = WalkState.Choosing, offered = found)
        }
    }

    /** Ready for the next trip, or too tired for one. */
    internal fun next(w: Walk): Walk =
        if (w.searchesLeft == 0) goHome(w) else w.copy(state = WalkState.Waiting, target = null, fishing = null)

    /** Stays in the current state for [duration], counted from its first tick. */
    internal fun after(
        duration: Duration,
        w: Walk,
        now: Instant,
        then: (Walk) -> Walk,
    ): Walk =
        when {
            w.stateUntil == null -> w.copy(stateUntil = now + duration)
            now < w.stateUntil -> w
            else -> then(w.copy(stateUntil = null))
        }

    /** Moves the cat [distance] further along its way, around corners if need be. */
    private fun Walk.walkOn(distance: Float): Walk {
        var at = at
        var facing = facing
        var left = distance
        var way = way
        while (way.isNotEmpty() && left > 0f) {
            val to = way.first()
            val length = ParkMap.distance(at, to)
            if (length > 0f) facing = CatBehaviorRules.directionOf(at, to)
            if (length <= left) {
                at = to
                way = way.drop(1)
            } else {
                at = Position(at.x + (to.x - at.x) * left / length, at.y + (to.y - at.y) * left / length)
            }
            left -= length
        }
        return copy(at = at, facing = facing, way = way)
    }

    private fun lengthOf(
        from: Position,
        way: List<Position>,
    ): Float = (listOf(from) + way).zipWithNext { a, b -> ParkMap.distance(a, b) }.sum()
}
