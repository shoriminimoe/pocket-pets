package com.pocketpets.app.ui.pet

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Pet
import com.pocketpets.app.domain.behavior.Position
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
    fun `poop spots stay on the floor clear of the bowl and tray`() =
        eachLayout { l ->
            for (petId in 1L..40L) {
                val spots = l.poopSpots(petId)
                assertThat(spots).hasSize(Pet.MAX_POOPS)
                assertThat(l.poopSpots(petId)).isEqualTo(spots)
                for (s in spots) {
                    assertWithMessage("$s in ${l.width}x${l.height}").that(s.x).isAtLeast(l.bowl.x + 32)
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
            for (x in listOf(l.floor.minX, l.floor.maxX)) {
                for (y in listOf(l.floor.minY, l.floor.maxY)) {
                    val spot = l.playSpot(Position(x, y))
                    assertThat(l.catBounds.clamp(spot)).isEqualTo(spot)
                }
            }
        }
}
