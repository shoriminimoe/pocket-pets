package com.pocketpets.app.ui.pet

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.domain.behavior.Lure
import com.pocketpets.app.domain.behavior.LureRules
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.ui.inventory.DRAG_PREVIEW_LIFT_DP
import org.junit.Test
import kotlin.math.abs
import kotlin.math.roundToInt

class MouseInHandTest {
    private fun assertNoGaps(points: List<ArtPoint>) {
        for ((a, b) in points.zipWithNext()) {
            assertThat(maxOf(abs(a.x - b.x), abs(a.y - b.y))).isEqualTo(1)
        }
    }

    @Test
    fun `lines have no gaps`() {
        val from = ArtPoint(3, -2)
        for ((dx, dy) in listOf(9 to 0, 9 to 4, 5 to 5, 2 to 8, 0 to 9, -3 to 7, -9 to 1, -6 to -6, 1 to -9, 8 to -3)) {
            val to = ArtPoint(from.x + dx, from.y + dy)
            val line = line(from, to)
            assertThat(line.first()).isEqualTo(from)
            assertThat(line.last()).isEqualTo(to)
            assertThat(line).hasSize(maxOf(abs(dx), abs(dy)) + 1)
            assertNoGaps(line)
        }
    }

    @Test
    fun `a line of no length is one pixel`() {
        assertThat(line(ArtPoint(4, 5), ArtPoint(4, 5))).containsExactly(ArtPoint(4, 5))
    }

    @Test
    fun `the rod joins finger and tip and stays clear of the resting mouse`() {
        for (dpPerArt in listOf(1.5f, 2f, 6 / 2.625f, 3f)) {
            val string = (LureRules.STRING_DP / dpPerArt).roundToInt()
            val tip = ArtPoint(100, 100)
            val finger = ArtPoint(100, 100 + string + (DRAG_PREVIEW_LIFT_DP / dpPerArt).roundToInt())
            val rod = rod(finger, tip)
            assertThat(rod.first()).isEqualTo(finger)
            assertThat(rod.last()).isEqualTo(tip)
            assertNoGaps(rod)

            // The body, without the thin tail it hangs by. The rod is drawn one pixel thicker on each side.
            val mouse = tip.y + string
            for (p in rod.filter { it.y in mouse - 4..mouse + 10 }) {
                assertWithMessage("$p at $dpPerArt dp per art pixel").that(p.x + 1).isLessThan(tip.x - 8)
            }
        }
    }

    @Test
    fun `the mouse leans the way it swings`() {
        fun frame(dx: Float) = mouseFrame(Lure(rodTip = Position(100f, 0f), position = Position(100f + dx, 48f)))
        assertThat(frame(-20f)).isEqualTo(0)
        assertThat(frame(0f)).isEqualTo(1)
        assertThat(frame(3f)).isEqualTo(1)
        assertThat(frame(20f)).isEqualTo(2)
    }
}
