package com.pocketpets.app.domain.park

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.domain.behavior.Position
import org.junit.Test
import kotlin.math.hypot

class ParkMapTest {
    private val places = ParkMap.stand.values + ParkMap.clearings + ParkMap.GATE

    @Test fun `every spot and clearing is in the park`() {
        assertThat(ParkMap.stand.keys).containsExactlyElementsIn(Spot.entries)
        for (p in places) {
            assertThat(p.x).isIn(
                com.google.common.collect.Range
                    .closed(0f, ParkMap.WIDTH.toFloat()),
            )
            assertThat(p.y).isIn(
                com.google.common.collect.Range
                    .closed(0f, ParkMap.DEPTH.toFloat()),
            )
        }
    }

    @Test fun `every way ends where it should`() {
        for (from in places) for (to in places) assertThat(ParkMap.route(from, to).last()).isEqualTo(to)
    }

    @Test fun `no way crosses the pond`() {
        for (from in places) {
            for (to in places) {
                for ((a, b) in (listOf(from) + ParkMap.route(from, to)).zipWithNext()) {
                    val steps = hypot(b.x - a.x, b.y - a.y).toInt() + 1
                    for (i in 0..steps) {
                        val x = a.x + (b.x - a.x) * i / steps
                        val y = a.y + (b.y - a.y) * i / steps
                        assertWithMessage("from $from to $to at $x, $y").that(inPond(x, y)).isFalse()
                    }
                }
            }
        }
    }

    private fun inPond(
        x: Float,
        y: Float,
    ) = hypot((x - 297) / 72, (y - 53) / 35) < 1

    @Test fun `a clearing is never where the cat already is`() {
        for (x in 0..ParkMap.WIDTH step 10) {
            for (y in 0..ParkMap.DEPTH step 10) {
                val at = Position(x.toFloat(), y.toFloat())
                val clearing = ParkMap.clearingNear(at)
                assertThat(hypot(clearing.x - at.x, clearing.y - at.y)).isAtLeast(40f)
            }
        }
    }
}
