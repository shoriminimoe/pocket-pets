package com.pocketpets.app.ui.pet

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Pet
import com.pocketpets.app.domain.behavior.HidingPlace
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.domain.behavior.Surprise
import com.pocketpets.app.ui.inventory.DpRect
import org.junit.Test

class HabitatLayoutTest {
    // Art-pixel sizes: common phone, small phone, tablet, landscape phone.
    private val screens = listOf(180 to 400, 180 to 320, 200 to 320, 800 to 360)
    private val dpPerArt = 2.2857f

    private fun eachLayout(check: (HabitatLayout) -> Unit) {
        for ((w, h) in screens) {
            for (stage in GrowthStage.entries) check(HabitatLayout(w, h, dpPerArt, stage, bottomInset = 8))
        }
    }

    @Test
    fun `cat cell never leaves the screen and feet never leave the floor`() =
        eachLayout { l ->
            assertThat(l.catBounds.minX).isAtLeast(0f)
            assertThat(l.catBounds.maxX + HabitatLayout.CELL * dpPerArt).isAtMost(l.width * dpPerArt + 0.01f)
            val feet = HabitatLayout.FEET_Y * dpPerArt
            assertThat(l.catBounds.minY + feet).isAtLeast(l.floorTop * dpPerArt)
            assertThat(l.catBounds.maxY + feet).isAtMost(l.floorBottom * dpPerArt)
        }

    @Test
    fun `bed bowl and home are reachable`() =
        eachLayout { l ->
            for (p in listOf(l.anchors.bed, l.anchors.bowl, l.home)) assertThat(l.catBounds.clamp(p)).isEqualTo(p)
        }

    @Test
    fun `wherever the bowl is dragged the cat can reach it and eats from behind it`() =
        eachLayout { l ->
            val b = l.bowlBounds
            for (x in listOf(b.minX, (b.minX + b.maxX) / 2, b.maxX)) {
                for (y in listOf(b.minY, (b.minY + b.maxY) / 2, b.maxY)) {
                    val bowl = l.art(Position(x, y))
                    val stand = Position(x + l.anchors.bowlReach.x, y + l.anchors.bowlReach.y)
                    val reached = l.catBounds.clamp(stand)
                    assertThat(reached.x).isWithin(0.01f).of(stand.x)
                    assertThat(reached.y).isWithin(0.01f).of(stand.y)
                    val cat = l.art(stand)
                    assertThat(cat.y + HabitatLayout.FEET_Y).isLessThan(bowl.y + HabitatLayout.BOWL_BASELINE)
                    // The muzzle is above the bowl, not beside it.
                    assertThat(bowl.x + HabitatLayout.BOWL_WIDTH / 2 - cat.x).isIn(10..25)
                }
            }
        }

    @Test
    fun `the default bowl is where the default bowl anchor expects it`() =
        eachLayout { l ->
            assertThat(l.bowlBounds.clamp(l.defaultBowlPosition)).isEqualTo(l.defaultBowlPosition)
            assertThat(l.art(l.defaultBowlPosition)).isEqualTo(l.defaultBowl)
            assertThat(l.anchors.bowl.x).isWithin(0.01f).of(l.defaultBowlPosition.x + l.anchors.bowlReach.x)
            assertThat(l.anchors.bowl.y).isWithin(0.01f).of(l.defaultBowlPosition.y + l.anchors.bowlReach.y)
        }

    @Test
    fun `a toy saved outside the room is drawn beside the cat's nearest legal spot`() =
        eachLayout { l ->
            val saved = Position(9999f, 9999f)
            assertThat(l.toyAt(saved)).isEqualTo(l.toyAt(l.catBounds.clamp(saved)))
        }

    @Test
    fun `poop spots stay on the floor clear of the bowl and tray`() =
        eachLayout { l ->
            for (petId in 1L..40L) {
                val spots = l.poopSpots(petId)
                assertThat(spots).hasSize(Pet.MAX_POOPS)
                assertThat(l.poopSpots(petId)).isEqualTo(spots)
                for (s in spots) {
                    assertWithMessage("$s in ${l.width}x${l.height}").that(s.x).isAtLeast(l.defaultBowl.x + 32)
                    assertThat(s.x + HabitatLayout.POOP_WIDTH).isAtMost(l.width)
                    assertThat(s.y + 22).isAtMost(l.floorBottom)
                }
            }
        }

    @Test
    fun `scoop target covers the drawn poop`() =
        eachLayout { l ->
            val spot = l.poopSpots(1).first()
            assertThat(l.poopTarget(spot).contains(Position((spot.x + 10) * dpPerArt, (spot.y + 11) * dpPerArt))).isTrue()
        }

    @Test
    fun `toy lands where it was dropped when the cat has room beside it`() {
        val l = HabitatLayout(180, 400, dpPerArt)
        val drop = Position(110 * dpPerArt, 270 * dpPerArt)
        val toy = l.toyAt(l.playSpot(drop))
        assertThat(toy.x + HabitatLayout.YARN_SIZE / 2).isEqualTo(110)
        assertThat(toy.y + HabitatLayout.YARN_SIZE / 2).isEqualTo(270)
    }

    @Test
    fun `toy dropped in a corner still gives the cat a legal spot`() =
        eachLayout { l ->
            for (x in listOf(l.floor.left, l.floor.right)) {
                for (y in listOf(l.floor.top, l.floor.bottom)) {
                    val spot = l.playSpot(Position(x, y))
                    assertThat(l.catBounds.clamp(spot)).isEqualTo(spot)
                }
            }
        }

    @Test
    fun `a cat's paws are the same distance from the middle whichever way it faces`() =
        eachLayout { l ->
            assertThat((l.hunter.pawsWest.x + l.hunter.pawsEast.x) / 2).isWithin(0.01f).of(HabitatLayout.CELL / 2 * l.dpPerArt)
            assertThat(l.hunter.pawsWest.y).isEqualTo(l.hunter.pawsEast.y)
            assertThat(l.hunter.pawsWest.x).isLessThan(l.hunter.pawsEast.x)
        }

    @Test
    fun `bigger cats leap higher, and babies are slower and leap shorter`() {
        val (baby, juvenile, adult) = GrowthStage.entries.map { HabitatLayout(180, 400, dpPerArt, it).hunter }
        assertThat(listOf(baby.leapHeight, juvenile.leapHeight, adult.leapHeight)).isInStrictOrder()
        assertThat(baby.runSpeed).isEqualTo(110f)
        assertThat(baby.leapRange).isEqualTo(60f)
        for (grown in listOf(juvenile, adult)) {
            assertThat(grown.runSpeed).isEqualTo(150f)
            assertThat(grown.leapRange).isEqualTo(90f)
        }
    }

    /** Like [eachLayout], but with the size an art pixel really has on each screen, narrowest window included. */
    private fun eachRealLayout(check: (HabitatLayout) -> Unit) {
        val screens =
            listOf(Triple(176, 320, 2.05f), Triple(180, 400, 2.2857f), Triple(200, 320, 2f), Triple(512, 320, 2.5f), Triple(800, 360, 1f))
        for ((w, h, dp) in screens) {
            for (stage in GrowthStage.entries) check(HabitatLayout(w, h, dp, stage, bottomInset = 8))
        }
    }

    private fun DpRect.overlaps(other: DpRect) = left < other.right && other.left < right && top < other.bottom && other.top < bottom

    @Test
    fun `every hiding place can be tapped`() =
        eachRealLayout { l ->
            assertThat(l.hidingTargets.keys).containsExactlyElementsIn(HidingPlace.entries)
            for ((place, target) in l.hidingTargets) {
                val name = "$place in ${l.width}x${l.height}"
                assertWithMessage("$name width").that(target.right - target.left).isAtLeast(48f)
                assertWithMessage("$name height").that(target.bottom - target.top).isAtLeast(48f)
                assertWithMessage("$name left").that(target.left).isAtLeast(0f)
                assertWithMessage("$name right").that(target.right).isAtMost(l.width * l.dpPerArt)
                assertWithMessage("$name bottom").that(target.bottom).isAtMost(l.floorBottom * l.dpPerArt)
            }
        }

    @Test
    fun `hiding places don't overlap`() =
        eachRealLayout { l ->
            for ((a, first) in l.hidingTargets) {
                for ((b, second) in l.hidingTargets) {
                    if (a < b) assertWithMessage("$a and $b in ${l.width}x${l.height}").that(first.overlaps(second)).isFalse()
                }
            }
        }

    @Test
    fun `a cat can come out of every hiding place`() =
        eachRealLayout { l ->
            assertThat(l.anchors.hidingSpots.keys).containsExactlyElementsIn(HidingPlace.entries)
            for ((place, spot) in l.anchors.hidingSpots) assertWithMessage("$place").that(l.catBounds.clamp(spot)).isEqualTo(spot)
        }

    @Test
    fun `a cat on the floor is in front of the places by the wall`() =
        eachRealLayout { l ->
            for (place in HidingPlace.entries) {
                val nearestTheWall = l.art(Position(l.catBounds.minX, l.catBounds.minY)).y + HabitatLayout.FEET_Y
                assertWithMessage("$place").that(l.hidingBaseline(place)).isLessThan(nearestTheWall)
            }
        }

    @Test
    fun `tapping next to a cat by the wall finds the hiding place, tapping the cat doesn't`() =
        eachRealLayout { l ->
            for ((place, spot) in l.anchors.hidingSpots) {
                val target = l.hidingTargets.getValue(place)
                val overTheCat = Position((target.left + target.right) / 2, target.top + 1f)
                assertWithMessage("over the cat, $place").that(l.hidingPlaceBeside(spot, overTheCat)).isEqualTo(place)
                val face = Position(spot.x + 32 * l.dpPerArt, spot.y + 45 * l.dpPerArt)
                assertWithMessage("the cat at $place").that(l.hidingPlaceBeside(spot, face)).isNull()
            }
            assertThat(l.hidingPlaceBeside(l.home, Position(l.home.x, l.home.y + 63 * l.dpPerArt))).isNull()
        }

    @Test
    fun `the lead and the shelf can be tapped without touching a hiding place`() =
        eachRealLayout { l ->
            val targets = mapOf("lead" to l.leadTarget, "shelf" to l.shelfTarget)
            for ((name, target) in targets) {
                val where = "$name in ${l.width}x${l.height}"
                assertWithMessage("$where width").that(target.right - target.left).isAtLeast(48f)
                assertWithMessage("$where height").that(target.bottom - target.top).isAtLeast(48f)
                assertWithMessage("$where left").that(target.left).isAtLeast(0f)
                assertWithMessage("$where right").that(target.right).isAtMost(l.width * l.dpPerArt)
                for ((place, other) in l.hidingTargets) assertWithMessage("$where and $place").that(target.overlaps(other)).isFalse()
            }
            assertThat(l.leadTarget.overlaps(l.shelfTarget)).isFalse()
        }

    @Test
    fun `finds stand on the shelf's planks, side by side`() =
        eachRealLayout { l ->
            assertThat(l.shelfPlaces).hasSize(4)
            // The planks are 40 and 19 rows down in the drawing.
            assertThat(l.shelfPlaces.map { it.y + 16 - l.shelf.y }).containsExactly(40, 40, 19, 19).inOrder()
            for (place in l.shelfPlaces) assertThat(place.x + 16).isAtMost(l.width)
            assertThat(l.shelfPlaces[1].x - l.shelfPlaces[0].x).isAtLeast(16)
        }

    private fun overlap(
        a: DpRect,
        b: DpRect,
    ): Boolean = a.left < b.right && b.left < a.right && a.top < b.bottom && b.top < a.bottom

    private fun HabitatLayout.rect(
        at: ArtPoint,
        width: Int,
        height: Int,
    ) = DpRect(at.x * dpPerArt, at.y * dpPerArt, (at.x + width) * dpPerArt, (at.y + height) * dpPerArt)

    @Test
    fun `a gift and a fallen plant lie clear of the bed, the bowl and the poops`() =
        eachLayout { l ->
            val gift = l.rect(l.giftAt(l.defaultBowl), HabitatLayout.GIFT_WIDTH, HabitatLayout.GIFT_HEIGHT)
            val plant = l.rect(l.fallenPlant, HabitatLayout.FALLEN_WIDTH, HabitatLayout.FALLEN_HEIGHT)
            for (thing in listOf(gift, plant)) {
                assertThat(thing.left).isAtLeast(0f)
                assertThat(overlap(thing, l.rect(l.bed, 64, 40))).isFalse()
                assertThat(overlap(thing, l.bowlRect(l.defaultBowl))).isFalse()
                for (pet in 1L..20L) {
                    for (spot in l.poopSpots(pet)) {
                        assertWithMessage("$spot in ${l.width}x${l.height}").that(overlap(thing, l.poopTarget(spot))).isFalse()
                    }
                }
            }
        }

    @Test
    fun `a gift moves over for a bowl that was dragged to its place`() =
        eachLayout { l ->
            val usual = l.giftAt(l.defaultBowl)
            val moved = l.giftAt(usual)
            assertThat(moved).isNotEqualTo(usual)
            assertThat(moved.x).isAtLeast(0)
            val gift = l.rect(moved, HabitatLayout.GIFT_WIDTH, HabitatLayout.GIFT_HEIGHT)
            assertThat(overlap(gift, l.bowlRect(usual))).isFalse()
        }

    @Test
    fun `the cat sits beside its gift and the plant, on the floor`() =
        eachLayout { l ->
            for (spot in listOf(l.anchors.besideGift, l.anchors.besidePlant)) assertThat(l.catBounds.clamp(spot)).isEqualTo(spot)
            val middle = l.art(l.anchors.besideGift).x + HabitatLayout.CELL / 2
            val gift = l.giftAt(l.defaultBowl)
            assertThat(middle).isNotIn(gift.x..gift.x + HabitatLayout.GIFT_WIDTH)
            assertThat(l.art(l.anchors.besidePlant).x + HabitatLayout.CELL / 2).isAtLeast(l.fallenPlant.x + HabitatLayout.FALLEN_WIDTH)
        }

    @Test
    fun `every surprise is big enough to tap, on screen, and covers what is drawn`() =
        eachLayout { l ->
            for (kind in Surprise.entries) {
                for (bowl in listOf(l.defaultBowl, l.art(Position(l.bowlBounds.minX, l.bowlBounds.minY)))) {
                    val target = l.surpriseTarget(kind, bowl)
                    assertWithMessage("$kind in ${l.width}x${l.height}").that(target.right - target.left).isAtLeast(47.9f)
                    assertThat(target.bottom - target.top).isAtLeast(47.9f)
                    assertThat(target.left).isAtLeast(0f)
                    assertThat(target.right).isAtMost(l.width * dpPerArt + 0.01f)
                    assertThat(target.bottom).isAtMost(l.floorBottom * dpPerArt + 0.01f)
                }
            }
            val gift = l.giftAt(l.defaultBowl)
            val middle = Position((gift.x + 18) * dpPerArt, (gift.y + 11) * dpPerArt)
            assertThat(l.surpriseTarget(Surprise.Gift, l.defaultBowl).contains(middle)).isTrue()
        }
}
