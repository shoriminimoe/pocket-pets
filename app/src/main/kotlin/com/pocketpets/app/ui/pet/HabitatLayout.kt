package com.pocketpets.app.ui.pet

import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Pet
import com.pocketpets.app.domain.behavior.Anchors
import com.pocketpets.app.domain.behavior.HabitatBounds
import com.pocketpets.app.domain.behavior.HidingPlace
import com.pocketpets.app.domain.behavior.HuntRules
import com.pocketpets.app.domain.behavior.Hunter
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.domain.behavior.Surprise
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
    val floorTop = (height * 0.44f).roundToInt().coerceAtLeast(MIN_WALL)
    val trayHeight = TRAY_HEIGHT + bottomInset
    val floorBottom = (height - trayHeight).coerceAtLeast(floorTop + MIN_FLOOR)

    val window = ArtPoint((width - 80) / 2, floorTop - 112)
    val picture = ArtPoint(12, floorTop - 106)

    /** In a wide room the stats panel covers most of the wall, but there is space beside the furniture. */
    private val isWide = width >= WIDE_ROOM

    /** On the wall, or standing on the floor beside the cat tree. */
    val shelf = if (isWide) ArtPoint(width - 106, floorTop - 44) else ArtPoint(width - 52, floorTop - 112)

    /** Where the finds on the shelf go: two on each plank, the lower one first as the stats panel may hide the upper. */
    val shelfPlaces = listOf(8 to 24, 28 to 24, 8 to 3, 28 to 3).map { (x, y) -> ArtPoint(shelf.x + x, shelf.y + y) }

    /** On its hook under the picture, or beside the plant. The way to the park. */
    val lead = if (isWide) ArtPoint(66, floorTop - 48) else ArtPoint(14, floorTop - 80)
    val plant = ArtPoint(0, floorTop - 56)

    /** The curtains hang from the window's gold ties down to the floor. */
    val leftCurtain = ArtPoint(window.x - 6, floorTop - CURTAIN_HEIGHT + 2)
    val rightCurtain = ArtPoint(window.x + WINDOW_WIDTH + 6 - CURTAIN_WIDTH, leftCurtain.y)
    val catTree = ArtPoint(width - 46, floorTop - 64)
    val nightLight = ArtPoint(width / 2 - 7, floorTop - 15)
    val rug = ArtPoint((width - 120) / 2, floorTop + (floorBottom - floorTop) * 3 / 10)
    val bed = ArtPoint(width - 64, floorBottom - 80)

    /** Where the bowl is until someone drags it. */
    val defaultBowl = ArtPoint(10, floorBottom - 42)

    /** On the rug, away from where poops can be. */
    private val gift = ArtPoint(minOf(rug.x + 50, bed.x - GIFT_WIDTH), minOf(rug.y + 4, floorBottom - 72))

    /** The plant on its side, with the pot still by the wall. */
    val fallenPlant = ArtPoint(plant.x, floorTop - 30)

    /** The left curtain with the cat in it. It covers the window's own drape and tie. */
    val tangledCurtain = ArtPoint(window.x - 15, window.y + 11)

    /** Where the tail of the cat in the curtain sticks out. */
    val tangledTail = ArtPoint(window.x + 30, floorTop - 30)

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
            inBowl = Position(dp(CAT_IN_BOWL.x), dp(CAT_IN_BOWL.y)),
            besideGift = catBounds.clamp(Position(dp(gift.x - 46), dp(gift.y - 44))),
            besidePlant = catBounds.clamp(Position(dp(plant.x + 70), dp(floorTop - 6))),
        )

    /** What to tap to look in each hiding place. */
    val hidingTargets: Map<HidingPlace, DpRect> = HidingPlace.entries.associateWith(::hidingTarget)

    /** What to tap to go out. Bigger than the lead where a finger needs it, up over the picture. */
    val leadTarget = wallTarget(lead.x, LEAD_WIDTH, lead.y, if (isWide) floorTop else plant.y)
    val shelfTarget = wallTarget(shelf.x, SHELF_WIDTH, shelf.y, shelf.y + SHELF_HEIGHT)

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

    /** On one side of the cat, or on the other if the [bowl] is there. */
    fun giftAt(bowl: ArtPoint): ArtPoint {
        val isInTheWay =
            bowl.x < gift.x + GIFT_WIDTH && gift.x < bowl.x + BOWL_WIDTH && bowl.y < gift.y + GIFT_HEIGHT && gift.y < bowl.y + BOWL_HEIGHT
        return if (isInTheWay) ArtPoint((gift.x - 64).coerceAtLeast(0), gift.y) else gift
    }

    /** The cell of a cat asleep in its [bowl]. The left edge can be off screen, though the cat isn't. */
    fun catInBowl(bowl: ArtPoint): ArtPoint = ArtPoint(bowl.x + CAT_IN_BOWL.x, bowl.y + CAT_IN_BOWL.y)

    /** What to tap to sort out a surprise. */
    fun surpriseTarget(
        kind: Surprise,
        bowl: ArtPoint,
    ): DpRect =
        when (kind) {
            Surprise.Gift -> fingerTarget(giftAt(bowl), GIFT_WIDTH, GIFT_HEIGHT)
            Surprise.Bowl -> fingerTarget(ArtPoint(bowl.x - 6, bowl.y - 28), BOWL_WIDTH + 12, BOWL_HEIGHT + 28)
            Surprise.Plant -> fingerTarget(fallenPlant, FALLEN_WIDTH, FALLEN_HEIGHT)
            Surprise.Curtain -> fingerTarget(ArtPoint(tangledCurtain.x, floorTop - 56), TANGLED_WIDTH + 12, 60)
        }

    /** At least as big as a finger, and on the wall or the floor. */
    private fun fingerTarget(
        at: ArtPoint,
        artWidth: Int,
        artHeight: Int,
    ): DpRect {
        val finger = ceil(MIN_TARGET_DP / dpPerArt).toInt()
        val across = maxOf(artWidth, finger)
        val down = maxOf(artHeight, finger)
        val left = (at.x + (artWidth - across) / 2).coerceIn(0, width - across)
        val top = (at.y + (artHeight - down) / 2).coerceIn(0, floorBottom - down)
        return DpRect(dp(left), dp(top), dp(left + across), dp(top + down))
    }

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
            HidingPlace.LeftCurtain, HidingPlace.RightCurtain -> floorTop + 1
            HidingPlace.Plant, HidingPlace.Cubby -> floorTop + 9
        }

    /** The column a cat in this hiding place is centered on. */
    private fun hidingColumn(place: HidingPlace): Int =
        when (place) {
            HidingPlace.Plant -> plant.x + PLANT_WIDTH / 2
            HidingPlace.LeftCurtain -> leftCurtain.x + CURTAIN_WIDTH / 2
            HidingPlace.RightCurtain -> rightCurtain.x + CURTAIN_WIDTH / 2
            HidingPlace.Cubby -> catTree.x + CAT_TREE_WIDTH / 2
        }

    private fun hidingSpot(place: HidingPlace): Position =
        catBounds.clamp(Position(dp(hidingColumn(place) - CELL / 2), dp(floorTop + 10 - FEET_Y)))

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
                HidingPlace.Plant -> plant.x..plant.x + PLANT_WIDTH + TAIL_WIDTH
                HidingPlace.LeftCurtain -> around(CURTAIN_WIDTH, PLANT_WIDTH + TAIL_WIDTH..width / 2)
                HidingPlace.RightCurtain -> around(CURTAIN_WIDTH, width / 2..catTreeFrom)
                HidingPlace.Cubby -> around(CAT_TREE_WIDTH, catTreeFrom..width)
            }
        val top =
            when (place) {
                HidingPlace.LeftCurtain, HidingPlace.RightCurtain -> leftCurtain.y
                HidingPlace.Plant -> plant.y
                HidingPlace.Cubby -> catTree.y
            }
        return DpRect(dp(columns.first), dp(top), dp(columns.last), dp(floorTop + 10))
    }

    /** Something on the wall, stretched upward and to both sides if it is too small for a finger. */
    private fun wallTarget(
        x: Int,
        artWidth: Int,
        top: Int,
        bottom: Int,
    ): DpRect {
        val finger = ceil(MIN_TARGET_DP / dpPerArt).toInt()
        val across = maxOf(artWidth, finger)
        val left = (x + (artWidth - across) / 2).coerceIn(0, width - across)
        return DpRect(dp(left), dp(minOf(top, bottom - finger)), dp(left + across), dp(bottom))
    }

    /** The hiding place at [at], unless that is on the [cat], which is smaller than its cell. */
    fun hidingPlaceBeside(
        cat: Position,
        at: Position,
    ): HidingPlace? {
        val body = DpRect(cat.x + dp(CAT_LEFT), cat.y + dp(CatEffects.headTop(stage)), cat.x + dp(CELL - CAT_LEFT), cat.y + dp(CELL))
        return if (at in body) null else hidingTargets.entries.firstOrNull { (_, target) -> at in target }?.key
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

        /** First column of the cell that a sitting cat reaches. */
        private const val CAT_LEFT = 16
        const val TRAY_HEIGHT = 52
        const val BOWL_WIDTH = 32
        const val BOWL_HEIGHT = 20

        /** Row of the bowl that touches the floor, for depth sorting. */
        const val BOWL_BASELINE = 19
        const val POOP_WIDTH = 20
        const val GIFT_WIDTH = 36
        const val GIFT_HEIGHT = 22
        const val FALLEN_WIDTH = 80
        const val FALLEN_HEIGHT = 50

        /** From the bowl's corner to that of the cell with the cat in it, which shows the bowl too. */
        private val CAT_IN_BOWL = ArtPoint(-16, -40)
        const val YARN_SIZE = 18
        private const val WINDOW_WIDTH = 80
        private const val CURTAIN_WIDTH = 36
        private const val CURTAIN_HEIGHT = 66
        private const val PLANT_WIDTH = 46

        /** How far a tail sticks out from behind the plant, over the edge of the curtain. */
        private const val TAIL_WIDTH = 8
        private const val CAT_TREE_WIDTH = 44
        private const val LEAD_WIDTH = 24
        private const val SHELF_WIDTH = 52
        private const val SHELF_HEIGHT = 46

        /** From this width on, the shelf and the lead fit beside the furniture. */
        private const val WIDE_ROOM = 320

        /** Leaves a strip of wall under the stats panel on a short screen. */
        private const val MIN_WALL = 154

        /** The smallest thing a finger can be expected to hit. */
        private const val MIN_TARGET_DP = 48
        private const val SLOP = 5
        private const val MIN_FLOOR = 90
    }
}
