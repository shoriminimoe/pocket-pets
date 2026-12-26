package com.pocketpets.app.domain.park

import com.pocketpets.app.domain.behavior.Position
import kotlin.math.abs
import kotlin.math.hypot

/** A place to send the cat. It searches all of them but the [Pond], where it fishes. */
enum class Spot {
    Bush,
    Bench,
    Flowers,
    Log,
    Reeds,
    Leaves,
    Wall,
    HollowTree,
    Pond,
    ;

    companion object {
        val searchable = entries - Pond
    }
}

/**
 * Where things are in the park, in art pixels from its left edge and down from
 * the horizon. That means the same in every window, so a walk survives a
 * rotation. A cat's [Position] here is the middle of its feet.
 */
object ParkMap {
    const val WIDTH = 580

    /** From the horizon to the nearest place to stand. */
    const val DEPTH = 214

    /** Where the cat comes in and goes out. */
    val GATE = Position(38f, 14f)

    /** The lighter water, right in front of a cat that crouches at the pond. */
    val FISHING_SPOT = Position(253f, 55f)

    /** Where the cat stands to search each place, or to fish. */
    val stand: Map<Spot, Position> =
        mapOf(
            Spot.Bush to Position(121f, 76f),
            Spot.Bench to Position(187f, 62f),
            Spot.Flowers to Position(146f, 212f),
            Spot.Log to Position(241f, 212f),
            Spot.Reeds to Position(380f, 108f),
            Spot.Leaves to Position(382f, 210f),
            Spot.Wall to Position(447f, 64f),
            Spot.HollowTree to Position(536f, 104f),
            Spot.Pond to Position(212f, 64f),
        )

    /** Open grass, where butterflies are. */
    val clearings =
        listOf(
            Position(90f, 180f),
            Position(205f, 150f),
            Position(300f, 170f),
            Position(300f, 112f),
            Position(430f, 160f),
            Position(500f, 180f),
        )

    private const val PATH_Y = 130f

    /** The bend where the path from the gate turns along the park. */
    private val BEND = Position(50f, 110f)

    /** Closer than this, the cat cuts across the grass. */
    private const val NEAR = 60f
    private const val JOIN = 30f
    private const val CLEARING_AWAY = 40f

    /** The way the cat goes: along the path if it is any distance, which also keeps it out of the pond. */
    fun route(
        from: Position,
        to: Position,
    ): List<Position> =
        when {
            isOnTheWayIn(from) && isOnTheWayIn(to) -> {
                listOf(to)
            }

            isOnTheWayIn(from) -> {
                listOf(BEND) + route(BEND, to)
            }

            isOnTheWayIn(to) -> {
                route(from, BEND) + to
            }

            abs(to.x - from.x) <= NEAR -> {
                listOf(to)
            }

            else -> {
                val ahead = if (to.x > from.x) JOIN else -JOIN
                listOf(Position(from.x + ahead, PATH_Y), Position(to.x - ahead, PATH_Y), to)
            }
        }

    private fun isOnTheWayIn(at: Position) = at.x < BEND.x && at.y < BEND.y

    /** The nearest open grass that is still a short run away. */
    fun clearingNear(from: Position): Position = clearings.filter { distance(from, it) >= CLEARING_AWAY }.minBy { distance(from, it) }

    fun distance(
        a: Position,
        b: Position,
    ): Float = hypot(b.x - a.x, b.y - a.y)
}
