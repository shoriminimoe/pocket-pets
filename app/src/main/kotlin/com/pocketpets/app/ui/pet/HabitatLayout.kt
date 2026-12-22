package com.pocketpets.app.ui.pet

import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Pet
import com.pocketpets.app.domain.behavior.Anchors
import com.pocketpets.app.domain.behavior.HabitatBounds
import com.pocketpets.app.domain.behavior.HuntRules
import com.pocketpets.app.domain.behavior.Hunter
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.ui.inventory.DpRect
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
    val plant = ArtPoint(2, floorTop - 56)
    val catTree = ArtPoint(width - 46, floorTop - 64)
    val nightLight = ArtPoint(width / 2 + 24, floorTop - 15)
    val rug = ArtPoint((width - 120) / 2, floorTop + (floorBottom - floorTop) * 3 / 10)
    val bed = ArtPoint(width - 64, floorBottom - 80)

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
        )

    /** On the rug: where the cat is when the screen first opens. */
    val home = catBounds.clamp(Position(dp((width - CELL) / 2), dp(rug.y + 30 - FEET_Y)))

    /** The visible floor, where a toy may be dropped. */
    val floor = DpRect(0f, dp(floorTop), dp(width), dp(floorBottom))

    /** Where the bowl may be dragged: on the floor, and only where the cat can reach to eat. */
    val bowlBounds =
        HabitatBounds(
            minX = dp((-bowlReach.x).coerceAtLeast(0)),
            minY = dp(floorTop),
            maxX = dp(width - CELL - bowlReach.x),
            maxY = dp(floorBottom - BOWL_HEIGHT),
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
        private const val SLOP = 5
        private const val MIN_FLOOR = 90
    }
}
