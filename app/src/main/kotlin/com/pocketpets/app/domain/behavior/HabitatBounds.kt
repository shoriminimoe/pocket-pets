package com.pocketpets.app.domain.behavior

import kotlin.math.abs

/**
 * Axis-aligned rectangle of dp coordinates that the cat is allowed to occupy.
 * Inclusive on both ends — `clamp` uses `coerceIn` so positions snap exactly
 * to the wall when out-of-range. Anything inside [keepClear] is moved to its
 * nearest edge that is still in bounds.
 */
data class HabitatBounds(
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
    val keepClear: HabitatBounds? = null,
) {
    init {
        require(minX < maxX) { "empty bounds: minX=$minX must be < maxX=$maxX" }
        require(minY < maxY) { "empty bounds: minY=$minY must be < maxY=$maxY" }
    }

    fun clamp(p: Position): Position {
        val inside = Position(p.x.coerceIn(minX, maxX), p.y.coerceIn(minY, maxY))
        val clear = keepClear ?: return inside
        val (x, y) = inside
        if (x <= clear.minX || x >= clear.maxX || y <= clear.minY || y >= clear.maxY) return inside
        return listOf(Position(clear.minX, y), Position(clear.maxX, y), Position(x, clear.minY), Position(x, clear.maxY))
            .filter { it.x in minX..maxX && it.y in minY..maxY }
            .minByOrNull { abs(it.x - x) + abs(it.y - y) } ?: inside
    }
}
