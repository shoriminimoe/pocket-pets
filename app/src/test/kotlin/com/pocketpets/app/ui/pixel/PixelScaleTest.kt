package com.pocketpets.app.ui.pixel

import androidx.compose.ui.unit.IntSize
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class PixelScaleTest {
    @Test
    fun `phones get whole-pixel scales`() {
        assertThat(pixelScaleFor(IntSize(1080, 2400))).isEqualTo(6)
        assertThat(pixelScaleFor(IntSize(1079, 2399))).isEqualTo(6)
        assertThat(pixelScaleFor(IntSize(720, 1600))).isEqualTo(4)
        assertThat(pixelScaleFor(IntSize(1440, 3120))).isEqualTo(8)
    }

    @Test
    fun `landscape is limited by height`() {
        assertThat(pixelScaleFor(IntSize(2400, 1080))).isEqualTo(3)
    }

    @Test
    fun `never drops below one`() {
        assertThat(pixelScaleFor(IntSize(100, 100))).isEqualTo(1)
        assertThat(pixelScaleFor(IntSize.Zero)).isEqualTo(1)
    }
}
