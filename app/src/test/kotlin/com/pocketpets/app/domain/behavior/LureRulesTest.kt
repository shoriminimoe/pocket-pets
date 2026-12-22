package com.pocketpets.app.domain.behavior

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.math.hypot

class LureRulesTest {
    private val tip = Position(100f, 50f)

    /** The mouse at each step after the rod jumps 100 dp to the right. */
    private fun afterJump(
        steps: Int,
        dtSeconds: Float,
    ): List<Lure> {
        val jumped = LureRules.pickedUp(tip).copy(rodTip = Position(200f, 50f))
        return generateSequence(jumped) { LureRules.step(it, dtSeconds) }.drop(1).take(steps).toList()
    }

    @Test fun `a mouse just picked up hangs still under the rod`() {
        val lure = LureRules.pickedUp(tip)
        assertThat(lure.position).isEqualTo(Position(100f, 98f))
        assertThat(lure.speed).isEqualTo(0f)
        assertThat(LureRules.step(lure, 0.016f)).isEqualTo(lure)
    }

    @Test fun `the mouse lags behind a moving rod`() {
        val x = afterJump(steps = 1, dtSeconds = 0.016f).single().position.x
        assertThat(x).isGreaterThan(100f)
        assertThat(x).isLessThan(150f)
    }

    @Test fun `the mouse swings past and then settles`() {
        val swing = afterJump(steps = 125, dtSeconds = 0.016f)
        assertThat(swing.maxOf { it.position.x }).isGreaterThan(205f)
        assertThat(swing.last().position.x).isWithin(1f).of(200f)
        assertThat(swing.last().speed).isLessThan(5f)
    }

    @Test fun `a slow frame does not fling the mouse away`() {
        for (lure in afterJump(steps = 50, dtSeconds = 0.1f)) {
            assertThat(hypot(lure.position.x - 200f, lure.position.y - 50f)).isLessThan(200f)
        }
    }
}
