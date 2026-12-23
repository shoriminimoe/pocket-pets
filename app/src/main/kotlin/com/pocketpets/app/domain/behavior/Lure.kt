package com.pocketpets.app.domain.behavior

import kotlin.math.hypot

/**
 * The toy mouse while it is in the player's hand, hanging on a string from
 * [rodTip]. [position] is the middle of the mouse. Everything is in dp, and
 * [velocity] in dp per second.
 *
 * [spent] means the cat has worn itself out on this mouse, and ignores it until
 * it is picked up again.
 */
data class Lure(
    val rodTip: Position,
    val position: Position,
    val velocity: Position = Position(0f, 0f),
    val spent: Boolean = false,
) {
    val speed: Float get() = hypot(velocity.x, velocity.y)
}

/** How the mouse swings: a damped spring that pulls it to where it would hang still. */
object LureRules {
    const val STRING_DP = 48f

    /** How fast it swings, in radians per second. */
    private const val SWING = 14f

    /** Below 1 it swings past before settling. */
    private const val DAMPING = 0.35f

    /** Long frames are cut into slices this short, or the spring would overshoot more and more. */
    private const val MAX_SLICE_SECONDS = 0.008f

    fun pickedUp(rodTip: Position): Lure = Lure(rodTip = rodTip, position = restingPlace(rodTip))

    fun step(
        lure: Lure,
        dtSeconds: Float,
    ): Lure {
        val rest = restingPlace(lure.rodTip)
        var (x, y) = lure.position
        var (vx, vy) = lure.velocity
        var left = dtSeconds
        while (left > 0f) {
            val dt = minOf(left, MAX_SLICE_SECONDS)
            vx += (SWING * SWING * (rest.x - x) - 2 * DAMPING * SWING * vx) * dt
            vy += (SWING * SWING * (rest.y - y) - 2 * DAMPING * SWING * vy) * dt
            x += vx * dt
            y += vy * dt
            left -= dt
        }
        return lure.copy(position = Position(x, y), velocity = Position(vx, vy))
    }

    private fun restingPlace(rodTip: Position) = Position(rodTip.x, rodTip.y + STRING_DP)
}
