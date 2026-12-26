package com.pocketpets.app.ui.park

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.domain.park.FishRules
import com.pocketpets.app.domain.park.ParkMap
import com.pocketpets.app.domain.park.Shadow
import com.pocketpets.app.domain.park.Spot
import com.pocketpets.app.ui.inventory.DpRect
import com.pocketpets.app.ui.pet.HabitatLayout
import com.pocketpets.app.ui.sprite.Direction
import org.junit.Test

class ParkLayoutTest {
    /** Narrowest window, small and common phones, tablet both ways, landscape phone. With and without a navigation bar. */
    private fun eachLayout(check: (ParkLayout) -> Unit) {
        val screens =
            listOf(
                Triple(176, 320, 2.05f),
                Triple(180, 320, 2f),
                Triple(180, 400, 2.2857f),
                Triple(180, 480, 2f),
                Triple(200, 320, 2f),
                Triple(512, 320, 2.5f),
                Triple(800, 360, 1f),
            )
        for ((w, h, dp) in screens) for (inset in listOf(0, 8, 24)) check(ParkLayout(w, h, dp, inset))
    }

    private val ParkLayout.name get() = "${width}x$height"

    private fun DpRect.overlaps(other: DpRect) = left < other.right && other.left < right && top < other.bottom && other.top < bottom

    @Test fun `every place to search fits between the sky and the bottom`() =
        eachLayout { l ->
            assertWithMessage(l.name).that(l.sprites.mapNotNull { it.spot }).containsExactlyElementsIn(Spot.entries)
            for (sprite in l.sprites.filter { it.spot != null }) {
                assertWithMessage("${sprite.spot} in ${l.name}").that(sprite.y).isAtLeast(0)
                assertWithMessage("${sprite.spot} in ${l.name}").that(sprite.baseline).isAtMost(l.height)
            }
            for (at in ParkMap.stand.values + ParkMap.clearings + ParkMap.GATE) {
                assertWithMessage("cat in ${l.name}").that(l.cell(at).y + HabitatLayout.FEET_Y).isAtMost(l.height)
            }
        }

    @Test fun `every place can be tapped and none overlap`() =
        eachLayout { l ->
            val targets = l.targets.mapKeys { it.key.name } + ("Gate" to l.gateTarget)
            assertThat(targets).hasSize(Spot.entries.size + 1)
            for ((name, target) in targets) {
                assertWithMessage("$name width in ${l.name}").that(target.right - target.left).isAtLeast(48f)
                assertWithMessage("$name height in ${l.name}").that(target.bottom - target.top).isAtLeast(48f)
                assertWithMessage("$name left in ${l.name}").that(target.left).isAtLeast(0f)
                assertWithMessage("$name right in ${l.name}").that(target.right).isAtMost(l.parkWidth * l.dpPerArt)
                assertWithMessage("$name bottom in ${l.name}").that(target.bottom).isAtMost(l.height * l.dpPerArt)
                for ((other, second) in targets) {
                    if (name < other) assertWithMessage("$name and $other in ${l.name}").that(target.overlaps(second)).isFalse()
                }
            }
        }

    @Test fun `the view follows the cat but never leaves the park`() =
        eachLayout { l ->
            for (x in listOf(-50f, 0f, 38f, 290f, 580f, 700f)) {
                for (look in listOf(-1000, -60, 0, 60, 1000)) {
                    assertThat(l.viewFor(Position(x, 100f), look)).isIn(0..l.parkWidth - l.width)
                }
            }
            if (l.width <= 200) {
                val view = l.viewFor(Position(290f, 100f))
                assertThat(l.cell(Position(290f, 100f)).x + 32 - view).isEqualTo(l.width / 2)
            }
        }

    @Test fun `a wide window shows the whole park in the middle`() {
        val l = ParkLayout(800, 360, 1f)
        assertThat(l.parkWidth).isEqualTo(800)
        assertThat(l.left).isEqualTo(110)
        assertThat(l.viewFor(Position(500f, 100f), look = 50)).isEqualTo(0)
    }

    @Test fun `the cat stands in front of what it searches`() =
        eachLayout { l ->
            for (sprite in l.sprites.filterNot { it.isFlat }) {
                val spot = sprite.spot ?: continue
                val feet = l.cell(ParkMap.stand.getValue(spot)).y + HabitatLayout.FEET_Y
                assertWithMessage("$spot").that(feet).isGreaterThan(sprite.baseline)
            }
        }

    @Test fun `a find hangs from the mouth unless the cat faces away`() {
        for (stage in GrowthStage.entries) {
            for (facing in listOf(Direction.SOUTH, Direction.EAST, Direction.WEST)) {
                val mouth = checkNotNull(mouthAt(stage, facing))
                assertThat(mouth.x).isIn(8..56)
                assertThat(mouth.y).isIn(35..50)
            }
            assertThat(mouthAt(stage, Direction.NORTH)).isNull()
            assertThat(mouthAt(stage, Direction.EAST)!!.x + mouthAt(stage, Direction.WEST)!!.x).isEqualTo(63)
        }
    }

    @Test fun `only the pond lies flat, with the lighter patch in it`() =
        eachLayout { l ->
            val pond = l.sprites.single { it.isFlat }
            assertThat(pond.spot).isEqualTo(Spot.Pond)
            val patch = l.point(ParkMap.FISHING_SPOT)
            assertThat(patch.x).isIn(pond.x + 20..pond.x + pond.width / 2)
            assertThat(patch.y).isIn(pond.y + 20..pond.baseline - 20)
        }

    @Test fun `a fishing cat sees the patch and every shadow near it`() {
        val l = ParkLayout(176, 320, 2.05f)
        val view = l.viewFor(ParkMap.stand.getValue(Spot.Pond))
        for (t in 0..40) {
            val fish = FishRules.swim(Shadow(crossesAt = 2f, kind = null), t / 10f) ?: continue
            assertThat(l.point(fish.at).x - view).isIn(0..l.width)
        }
    }
}
