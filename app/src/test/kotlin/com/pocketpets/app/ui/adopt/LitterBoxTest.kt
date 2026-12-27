package com.pocketpets.app.ui.adopt

import android.content.Context
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.toPixelMap
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.ui.pet.CatAnimations
import com.pocketpets.app.ui.pet.CatEffects
import com.pocketpets.app.ui.pet.HabitatLayout
import com.pocketpets.app.ui.pet.catSheet
import com.pocketpets.app.ui.pixel.decodeArt
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class LitterBoxTest {
    private val resources = ApplicationProvider.getApplicationContext<Context>().resources

    /** The columns between [left] and [left] + [width] that have something in them, in the rows of [top]. */
    private fun ImageBitmap.columns(
        left: Int,
        width: Int,
        top: IntRange,
    ): IntRange {
        val pixels = toPixelMap()
        val used = (0 until width).filter { x -> top.any { y -> pixels[left + x, y].alpha > 0f } }
        return used.first()..used.last()
    }

    /** The head of a sitting kitten in its cell, ears and all. */
    private fun head(coat: Coat): IntRange {
        val row = CatAnimations.forStage(GrowthStage.BABY, coat).sit.row * HabitatLayout.CELL
        val top = row + CatEffects.headTop(GrowthStage.BABY)
        return decodeArt(resources, catSheet(GrowthStage.BABY, coat)).columns(0, HabitatLayout.CELL, top until top + 14)
    }

    @Test fun `the kittens are centred in the box`() {
        for (box in LitterBox.entries) {
            val front = decodeArt(resources, box.front)
            assertThat(front.width).isEqualTo(box.width)
            assertThat(decodeArt(resources, box.back).width).isEqualTo(box.width)
            val sides = front.columns(0, front.width, 0 until front.height)
            for (coat in Coat.entries) {
                val head = head(coat)
                val left = box.cellOf(0, picked = false).x + head.first - sides.first
                val right = sides.last - (box.cellOf(2, picked = false).x + head.last)
                assertWithMessage("$coat in $box: space on the left and on the right").that(left).isEqualTo(right)
                assertThat(left).isGreaterThan(0)
                val middle = box.cellOf(1, picked = false).x * 2 + head.first + head.last
                assertWithMessage("$coat in the middle of $box").that(middle).isEqualTo(sides.first + sides.last)
            }
        }
    }

    @Test fun `the kittens don't cover each other`() {
        for (box in LitterBox.entries) {
            val widest = Coat.entries.maxOf { head(it).count() }
            for (i in 0..1) {
                assertThat(box.cellOf(i + 1, picked = false).x - box.cellOf(i, picked = false).x).isEqualTo(box.apart)
            }
            assertThat(box.apart).isAtLeast(widest)
        }
    }

    @Test fun `the picked kitten sits up`() {
        for (box in LitterBox.entries) {
            assertThat(box.cellOf(1, picked = true).y).isLessThan(box.cellOf(1, picked = false).y)
            assertThat(box.cellOf(1, picked = true).x).isEqualTo(box.cellOf(1, picked = false).x)
        }
    }

    @Test fun `a finger can tell them apart in every window`() {
        for (dpPerArt in listOf(1f, 1.5f, 2f, 2.2857f, 3f)) {
            assertWithMessage("$dpPerArt dp").that(LitterBox.forScale(dpPerArt).apart * dpPerArt).isAtLeast(48f)
        }
    }
}
