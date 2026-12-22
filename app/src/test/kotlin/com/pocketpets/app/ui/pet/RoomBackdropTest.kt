package com.pocketpets.app.ui.pet

import android.content.Context
import androidx.annotation.DrawableRes
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.R
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.TimeOfDay
import com.pocketpets.app.ui.pixel.decodeArt
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class RoomBackdropTest {
    private val layout = HabitatLayout(width = 180, height = 400, dpPerArt = 2f, stage = GrowthStage.ADULT)

    @Test fun `hills stay put while the clouds drift`() {
        val views =
            listOf(
                Triple(TimeOfDay.DAWN, R.drawable.sky_dawn, R.drawable.clouds_dawn),
                Triple(TimeOfDay.DAY, R.drawable.sky_day, R.drawable.clouds_day),
                Triple(TimeOfDay.DUSK, R.drawable.sky_dusk, R.drawable.clouds_dusk),
            )
        for ((time, sky, clouds) in views) {
            val room = room(time, sky, clouds)
            val start = panes(room, second = 0)
            // Far enough apart to cover a full lap of the cloud strip, wrap included.
            for (second in 8..96 step 8) {
                val later = panes(room, second)
                assertWithMessage("$time hills after $second s").that(later.drop(HILLS_TOP)).isEqualTo(start.drop(HILLS_TOP))
            }
            assertWithMessage("$time clouds").that(panes(room, second = 8)).isNotEqualTo(start)
        }
    }

    @Test fun `nothing outside moves at night`() {
        val room = room(TimeOfDay.NIGHT, R.drawable.sky_night, clouds = null)
        assertThat(panes(room, second = 30)).isEqualTo(panes(room, second = 0))
    }

    private fun room(
        time: TimeOfDay,
        @DrawableRes sky: Int,
        @DrawableRes clouds: Int?,
    ): RoomArt {
        val blank = ImageBitmap(1, 1)
        return RoomArt(layout, time, shell = blank, sky = art(sky), clouds = clouds?.let(::art), glow = blank)
    }

    private fun art(
        @DrawableRes id: Int,
    ) = decodeArt(ApplicationProvider.getApplicationContext<Context>().resources, id)

    /** What shows through the window, as rows of pixels. */
    private fun panes(
        room: RoomArt,
        second: Int,
    ): List<List<Int>> {
        val image = ImageBitmap(layout.width, layout.height)
        CanvasDrawScope().draw(
            Density(1f),
            LayoutDirection.Ltr,
            Canvas(image),
            Size(layout.width.toFloat(), layout.height.toFloat()),
        ) { drawRoom(room, frame = second * AMBIENT_FPS, scale = 1) }
        val pixels = image.toPixelMap()
        return List(47) { y -> List(48) { x -> pixels[layout.window.x + 16 + x, layout.window.y + 12 + y].hashCode() } }
    }

    private companion object {
        /** Rows from here down show only hills and the sky right behind them. */
        const val HILLS_TOP = 32
    }
}
