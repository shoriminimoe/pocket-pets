package com.pocketpets.app.ui.pet

import android.content.Context
import androidx.compose.ui.graphics.toPixelMap
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.behavior.HidingPlace
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.ui.pixel.decodeArt
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class TellTest {
    private val resources = ApplicationProvider.getApplicationContext<Context>().resources
    private val screens = listOf(Triple(176, 320, 2.05f), Triple(180, 400, 2.2857f), Triple(200, 320, 2f), Triple(800, 360, 1f))

    @Test fun `tapping anything that shows of the cat finds it`() {
        for ((stage, coat) in GrowthStage.entries.flatMap { stage -> Coat.entries.map { stage to it } }) {
            for (place in HidingPlace.entries) {
                val tell = tellFor(place, stage, coat)
                val sheet = decodeArt(resources, tell.sheet.resId).toPixelMap()
                val shown =
                    (0 until sheet.width)
                        .flatMap { x -> (0 until TELL_SIZE).map { y -> ArtPoint(x, y) } }
                        .filter { sheet[it.x, tell.row * TELL_SIZE + it.y].alpha > 0f }
                        .map { ArtPoint(it.x % TELL_SIZE, it.y) }
                        .distinct()
                assertWithMessage("$coat $stage $place").that(shown).isNotEmpty()
                for ((width, height, dp) in screens) {
                    val layout = HabitatLayout(width, height, dp, stage)
                    val at = tellAt(layout, place)
                    val target = layout.hidingTargets.getValue(place)
                    val missed = shown.filter { Position((at.x + it.x + 0.5f) * dp, (at.y + it.y + 0.5f) * dp) !in target }
                    assertWithMessage("$coat $stage $place in ${width}x$height, outside the target").that(missed).isEmpty()
                }
            }
        }
    }
}
