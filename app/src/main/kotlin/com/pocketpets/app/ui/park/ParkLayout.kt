package com.pocketpets.app.ui.park

import androidx.annotation.DrawableRes
import com.pocketpets.app.R
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.domain.park.ParkMap
import com.pocketpets.app.domain.park.Spot
import com.pocketpets.app.ui.inventory.DpRect
import com.pocketpets.app.ui.pet.ArtPoint
import com.pocketpets.app.ui.pet.HabitatLayout
import kotlin.math.ceil
import kotlin.math.roundToInt

/** Something standing in the park. Things with a higher [baseline] are nearer the viewer. */
class ParkSprite(
    @param:DrawableRes val image: Int,
    val x: Int,
    val baseline: Int,
    val width: Int,
    val height: Int,
    val spot: Spot?,
    /** Part of the ground, so everything else stands on top of it. */
    val isFlat: Boolean = false,
) {
    val y = baseline - height
}

/**
 * Fits [ParkMap] to a window, for drawing and for tapping. Sizes are in art
 * pixels, targets in dp. Everything is measured from the left edge of the
 * park: subtract the view's position, [viewFor], to get to the window.
 */
class ParkLayout(
    val width: Int,
    val height: Int,
    val dpPerArt: Float,
    bottomInset: Int = 0,
) {
    val horizon = minOf((height * 0.4f).roundToInt(), height - ParkMap.DEPTH - bottomInset)

    /** In a window wider than the park, more grass on both sides. */
    val parkWidth = maxOf(ParkMap.WIDTH, width)
    val left = (parkWidth - ParkMap.WIDTH) / 2

    val sprites =
        listOf(
            sprite(R.drawable.park_gate, 6, 8, 64, 70),
            sprite(R.drawable.park_tree, 256, 18, 70, 100),
            sprite(R.drawable.park_bench, 146, 54, 62, 40, Spot.Bench),
            sprite(R.drawable.park_wall, 400, 56, 74, 38, Spot.Wall),
            sprite(R.drawable.park_bush, 84, 68, 54, 42, Spot.Bush),
            sprite(R.drawable.park_pond, 222, 90, 150, 74, Spot.Pond, isFlat = true),
            sprite(R.drawable.park_hollow_tree, 478, 96, 96, 134, Spot.HollowTree),
            sprite(R.drawable.park_reeds, 352, 100, 36, 56, Spot.Reeds),
            sprite(R.drawable.park_leaves, 340, 202, 64, 36, Spot.Leaves),
            sprite(R.drawable.park_flowers, 108, 204, 56, 34, Spot.Flowers),
            sprite(R.drawable.park_log, 198, 208, 66, 32, Spot.Log),
            sprite(R.drawable.park_tree, -22, 234, 70, 100),
            sprite(R.drawable.park_tree, 536, 240, 70, 100),
        )

    /** What to tap to send the cat to each place. */
    val targets: Map<Spot, DpRect> =
        sprites
            .mapNotNull { s -> s.spot?.let { it to target(s) } }
            .toMap()
            // The reeds stand in the pond, and are the smaller of the two.
            .let { all -> all + (Spot.Pond to all.getValue(Spot.Pond).copy(right = all.getValue(Spot.Reeds).left)) }

    /** What to tap to go home. */
    val gateTarget: DpRect = target(sprites.first())

    /** Where the left edge of the window is in the park when it follows [cat], or looks [look] further along. */
    fun viewFor(
        cat: Position,
        look: Int = 0,
    ): Int = (left + cat.x.roundToInt() - width / 2 + look).coerceIn(0, parkWidth - width)

    /** The opposite of [viewFor]: how far along one has to look to see the park from [view]. */
    fun lookFor(
        cat: Position,
        view: Int,
    ): Int = view - (left + cat.x.roundToInt() - width / 2)

    /** Where a place in the park is drawn. */
    fun point(at: Position) = ArtPoint(left + at.x.roundToInt(), horizon + at.y.roundToInt())

    /** The corner of the 64x64 cell to draw a cat in that stands [at] this place in the park. */
    fun cell(at: Position) = ArtPoint(left + at.x.roundToInt() - HabitatLayout.CELL / 2, horizon + at.y.roundToInt() - HabitatLayout.FEET_Y)

    private fun sprite(
        @DrawableRes image: Int,
        x: Int,
        baseline: Int,
        width: Int,
        height: Int,
        spot: Spot? = null,
        isFlat: Boolean = false,
    ) = ParkSprite(image, left + x, horizon + baseline, width, height, spot, isFlat)

    /** The thing itself, or more to both sides and upward if that is too small for a finger. */
    private fun target(s: ParkSprite): DpRect {
        val finger = ceil(MIN_TARGET_DP / dpPerArt).toInt()
        val across = maxOf(s.width, finger)
        val from = (s.x + (s.width - across) / 2).coerceIn(0, parkWidth - across)
        return DpRect(
            from * dpPerArt,
            (s.baseline - maxOf(s.height, finger)) * dpPerArt,
            (from + across) * dpPerArt,
            s.baseline * dpPerArt,
        )
    }

    private companion object {
        /** The smallest thing a finger can be expected to hit. */
        const val MIN_TARGET_DP = 48
    }
}
