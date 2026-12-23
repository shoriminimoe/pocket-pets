package com.pocketpets.app.ui.pet

import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Pet
import com.pocketpets.app.domain.behavior.Anchors
import com.pocketpets.app.domain.behavior.HabitatBounds
import com.pocketpets.app.domain.behavior.HidingPlace
import com.pocketpets.app.domain.behavior.HuntRules
import com.pocketpets.app.domain.behavior.Hunter
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.ui.inventory.DpRect
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.random.Random

/** Top-left corner of a sprite, in art pixels. */
data class ArtPoint(
    val x: Int,
    val y: Int,
)

/**
 * Where everything in the room goes: the single source for drawing, for the
 * cat's movement and for drop targets, so the three can't drift apart.
 *
 * Sizes and [ArtPoint]s are in art pixels. Anything handed to the domain
 * (bounds, anchors, rects) is in dp, converted by [dpPerArt]. A cat's
 * [Position] is the top-left of its 64x64 cell, with its feet at [FEET_Y].
 */
class HabitatLayout(
    val width: Int,
    val height: Int,
    val dpPerArt: Float,
    val stage: GrowthStage = GrowthStage.ADULT,
    bottomInset: Int = 0,
) {
    val floorTop = (height * 0.44f).roundToInt()
    val trayHeight = TRAY_HEIGHT + bottomInset
    val floorBottom = (height - trayHeight).coerceAtLeast(floorTop + MIN_FLOOR)

    val window = ArtPoint((width - 80) / 2, floorTop - 112)
    val picture = ArtPoint(12, floorTop - 106)
    val shelf = ArtPoint(width - 54, floorTop - 112)
    val plant = ArtPoint(0, floorTop - 56)

    /** The curtains hang from the window's gold ties down to the floor. */
    val leftCurtain = ArtPoint(window.x - 6, floorTop - CURTAIN_HEIGHT + 2)
    val rightCurtain = ArtPoint(window.x + WINDOW_WIDTH + 6 - CURTAIN_WIDTH, leftCurtain.y)
    val catTree = ArtPoint(width - 46, floorTop - 64)
    val nightLight = ArtPoint(width / 2 - 7, floorTop - 15)
    val rug = ArtPoint((width - 120) / 2, floorTop + (floorBottom - floorTop) * 3 / 10)
    val bed = ArtPoint(width - 64, floorBottom - 80)

    /** The cardboard box the cat came home in. */
    val box = ArtPoint(4, floorTop + 10)

    /** Where the bowl is until someone drags it. */
    val defaultBowl = ArtPoint(10, floorBottom - 42)

    /** Cell column of the cat's mouth while eating, per stage. */
    private val mouthX =
        when (stage) {
            GrowthStage.BABY -> 21
            GrowthStage.JUVENILE -> 18
            GrowthStage.ADULT -> 15
        }

    /** Where the yarn sits in the cat's cell while it plays. */
    private val toyInCell =
        when (stage) {
            GrowthStage.BABY -> ArtPoint(37, 43)
            GrowthStage.JUVENILE -> ArtPoint(42, 43)
            GrowthStage.ADULT -> ArtPoint(46, 43)
        }

    /** The cat's build, for hunting. It holds the mouse where it holds the yarn. */
    val hunter =
        (toyInCell.x + YARN_SIZE / 2).let { pawX ->
            val pawY = toyInCell.y + YARN_SIZE / 2
            Hunter(
                pawsEast = Position(dp(pawX), dp(pawY)),
                pawsWest = Position(dp(CELL - pawX), dp(pawY)),
                leapHeight = dp(FEET_Y - CatEffects.headTop(stage)),
                leapRange = HuntRules.leapRange(stage),
                runSpeed = HuntRules.runSpeed(stage),
            )
        }

    /** Keeps the whole cat on screen and its feet on the floorboards. */
    val catBounds =
        HabitatBounds(
            minX = 0f,
            minY = dp(floorTop + 10 - FEET_Y),
            maxX = dp((width - CELL).coerceAtLeast(1)),
            maxY = dp(floorBottom - 2 - FEET_Y),
        )

    /** From the bowl's corner to the cat's, with its mouth over the food. */
    private val bowlReach = ArtPoint(BOWL_WIDTH / 2 - mouthX, 14 - FEET_Y)

    val anchors =
        Anchors(
            bed = catBounds.clamp(Position(dp(bed.x - 3), dp(bed.y + 25 - FEET_Y))),
            bowl = catBounds.clamp(Position(dp(defaultBowl.x + bowlReach.x), dp(defaultBowl.y + bowlReach.y))),
            bowlReach = Position(dp(bowlReach.x), dp(bowlReach.y)),
            hidingSpots = HidingPlace.entries.associateWith(::hidingSpot),
        )

    /** What to tap to look in each hiding place. */
    val hidingTargets: Map<HidingPlace, DpRect> = HidingPlace.entries.associateWith(::hidingTarget)

    /** On the rug: where the cat is when the screen first opens. */
    val home = catBounds.clamp(Position(dp((width - CELL) / 2), dp(rug.y + 30 - FEET_Y)))

    /** The visible floor, where a toy may be dropped. */
    val floor = DpRect(0f, dp(floorTop), dp(width), dp(floorBottom))

    /** Where the bowl may be dragged: on the floor, clear of the box, and only where the cat can reach to eat. */
    val bowlBounds =
        HabitatBounds(
            minX = dp((-bowlReach.x).coerceAtLeast(0)),
            minY = dp(floorTop),
            maxX = dp(width - CELL - bowlReach.x),
            maxY = dp(floorBottom - BOWL_HEIGHT),
            keepClear =
                hidingTargets.getValue(HidingPlace.Box).let {
                    HabitatBounds(it.left - dp(BOWL_WIDTH), it.top - dp(BOWL_HEIGHT), it.right, it.bottom)
                },
        )

    val defaultBowlPosition = Position(dp(defaultBowl.x), dp(defaultBowl.y))

    fun bowlRect(bowl: ArtPoint): DpRect = DpRect(dp(bowl.x), dp(bowl.y), dp(bowl.x + BOWL_WIDTH), dp(bowl.y + BOWL_HEIGHT))

    fun catRect(cat: Position): DpRect = DpRect(cat.x, cat.y, cat.x + dp(CELL), cat.y + dp(CELL))

    /** One spot per possible poop, stable for a given pet and clear of the bed and bowl. */
    fun poopSpots(petId: Long): List<ArtPoint> {
        val rng = Random(petId)
        val left = defaultBowl.x + 34
        val column = (width - left - 4) / Pet.MAX_POOPS
        return List(Pet.MAX_POOPS) { i ->
            ArtPoint(
                x = left + column * i + rng.nextInt((column - POOP_WIDTH).coerceAtLeast(1)),
                y = floorBottom - 44 + rng.nextInt(20),
            )
        }.shuffled(rng)
    }

    fun poopTarget(spot: ArtPoint): DpRect = target(spot, POOP_WIDTH, 22)

    /** Where the cat should stand to play with a toy dropped at [drop]. */
    fun playSpot(drop: Position): Position =
        catBounds.clamp(Position(drop.x - dp(toyInCell.x + YARN_SIZE / 2), drop.y - dp(toyInCell.y + YARN_SIZE / 2)))

    /** Where to draw the yarn for a [playSpot], even one saved when the room was another size. */
    fun toyAt(playSpot: Position): ArtPoint = art(catBounds.clamp(playSpot)).let { ArtPoint(it.x + toyInCell.x, it.y + toyInCell.y) }

    /** Row of a hiding place that touches the floor, for depth sorting. A cat by the wall is in front of it. */
    fun hidingBaseline(place: HidingPlace): Int =
        when (place) {
            HidingPlace.Box -> box.y + BOX_HEIGHT - 1
            HidingPlace.LeftCurtain, HidingPlace.RightCurtain -> floorTop + 1
            HidingPlace.Plant, HidingPlace.Cubby -> floorTop + 9
        }

    /** The column a cat in this hiding place is centered on. */
    private fun hidingColumn(place: HidingPlace): Int =
        when (place) {
            HidingPlace.Box -> box.x + BOX_WIDTH / 2
            HidingPlace.Plant -> plant.x + PLANT_WIDTH / 2
            HidingPlace.LeftCurtain -> leftCurtain.x + CURTAIN_WIDTH / 2
            HidingPlace.RightCurtain -> rightCurtain.x + CURTAIN_WIDTH / 2
            HidingPlace.Cubby -> catTree.x + CAT_TREE_WIDTH / 2
        }

    private fun hidingSpot(place: HidingPlace): Position {
        val feet = if (place == HidingPlace.Box) hidingBaseline(place) - 5 else floorTop + 10
        return catBounds.clamp(Position(dp(hidingColumn(place) - CELL / 2), dp(feet - FEET_Y)))
    }

    /** The furniture itself, or more where that is too small for a finger, without reaching into its neighbour. */
    private fun hidingTarget(place: HidingPlace): DpRect {
        val finger = ceil(MIN_TARGET_DP / dpPerArt).toInt()
        val column = hidingColumn(place)
        val catTreeFrom = minOf(catTree.x, width - finger)

        fun around(
            artWidth: Int,
            within: IntRange,
        ): IntRange {
            val half = (maxOf(artWidth, finger) + 1) / 2
            val left = (column - half).coerceAtLeast(within.first)
            val right = (column + half).coerceAtMost(within.last)
            return maxOf(minOf(left, right - finger), within.first)..minOf(maxOf(right, left + finger), within.last)
        }
        val columns =
            when (place) {
                HidingPlace.Box -> around(BOX_WIDTH, 0..width)
                HidingPlace.Plant -> plant.x..plant.x + PLANT_WIDTH + TAIL_WIDTH
                HidingPlace.LeftCurtain -> around(CURTAIN_WIDTH, PLANT_WIDTH + TAIL_WIDTH..width / 2)
                HidingPlace.RightCurtain -> around(CURTAIN_WIDTH, width / 2..catTreeFrom)
                HidingPlace.Cubby -> around(CAT_TREE_WIDTH, catTreeFrom..width)
            }
        val rows =
            when (place) {
                HidingPlace.Box -> box.y..box.y + maxOf(BOX_HEIGHT, finger)
                HidingPlace.LeftCurtain, HidingPlace.RightCurtain -> leftCurtain.y..box.y
                HidingPlace.Plant -> plant.y..box.y
                HidingPlace.Cubby -> catTree.y..box.y
            }
        return DpRect(dp(columns.first), dp(rows.first), dp(columns.last), dp(rows.last))
    }

    /** Snaps a dp position to the pixel grid. */
    fun art(p: Position): ArtPoint = ArtPoint((p.x / dpPerArt).roundToInt(), (p.y / dpPerArt).roundToInt())

    private fun dp(art: Int): Float = art * dpPerArt

    /** Sprite bounds plus a finger-friendly margin. */
    private fun target(
        at: ArtPoint,
        w: Int,
        h: Int,
    ) = DpRect(dp(at.x - SLOP), dp(at.y - SLOP), dp(at.x + w + SLOP), dp(at.y + h + SLOP))

    companion object {
        const val CELL = 64
        const val FEET_Y = 60
        const val TRAY_HEIGHT = 52
        const val BOWL_WIDTH = 32
        const val BOWL_HEIGHT = 20

        /** Row of the bowl that touches the floor, for depth sorting. */
        const val BOWL_BASELINE = 19
        const val POOP_WIDTH = 20
        const val YARN_SIZE = 18
        private const val WINDOW_WIDTH = 80
        private const val CURTAIN_WIDTH = 36
        private const val CURTAIN_HEIGHT = 66
        private const val PLANT_WIDTH = 46

        /** How far a tail sticks out from behind the plant, over the edge of the curtain. */
        private const val TAIL_WIDTH = 8
        private const val CAT_TREE_WIDTH = 44
        private const val BOX_WIDTH = 68
        private const val BOX_HEIGHT = 46

        /** The smallest thing a finger can be expected to hit. */
        private const val MIN_TARGET_DP = 48
        private const val SLOP = 5
        private const val MIN_FLOOR = 90
    }
}
