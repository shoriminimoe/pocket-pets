package com.pocketpets.app.ui.pet

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class SurprisesTest {
    private fun cells(
        taps: Int,
        isShaking: Boolean,
    ) = (0..11).map { tangledCell(taps, isShaking, it) }.toSet()

    @Test fun `the curtain hangs still until it is tapped, and then wriggles both ways`() {
        assertThat(cells(taps = 0, isShaking = false)).containsExactly(0)
        assertThat(cells(taps = 1, isShaking = true)).containsExactly(1, 2)
        assertThat(cells(taps = 1, isShaking = false)).containsExactly(0)
    }

    @Test fun `after the second tap it doesn't stop wriggling, and is about to burst`() {
        assertThat(cells(taps = 2, isShaking = true)).containsExactly(1, 2, 3)
        assertThat(cells(taps = 2, isShaking = false)).containsExactly(1, 2, 3)
    }

    @Test fun `the leaf flies up and away, and is gone within a second`() {
        val flight = (0..12).map(::leafAfter)
        assertThat(flight.first().alpha).isEqualTo(1f)
        assertThat(flight.map { -it.y }).isInStrictOrder()
        assertThat(flight.map { it.x }).isInStrictOrder()
        assertThat(flight.last().alpha).isEqualTo(0f)
    }
}
