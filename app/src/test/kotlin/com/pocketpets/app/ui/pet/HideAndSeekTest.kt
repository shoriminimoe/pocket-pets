package com.pocketpets.app.ui.pet

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.behavior.CatState
import com.pocketpets.app.domain.behavior.HidingPlace
import com.pocketpets.app.domain.behavior.Position
import org.junit.Test

class HideAndSeekTest {
    @Test fun `open eyes cover nothing`() {
        for (column in 0 until 180) assertThat(openRows(closed = 0f, column, width = 180, height = 341)).isEqualTo(0 until 341)
    }

    @Test fun `shut eyes leave no gap`() {
        for (height in listOf(340, 341)) {
            for (column in 0 until 180) assertThat(openRows(closed = 1f, column, width = 180, height)).isEmpty()
        }
    }

    @Test fun `the lids close steadily from both sides`() {
        for (column in listOf(0, 90, 179)) {
            val steps = (0..10).map { openRows(it / 10f, column, width = 180, height = 340) }
            for ((before, after) in steps.zipWithNext()) {
                assertThat(after.first).isAtLeast(before.first)
                assertThat(after.last).isAtMost(before.last)
                assertThat(after.count()).isLessThan(before.count())
            }
        }
    }

    @Test fun `every place has a giveaway of its own kind, in every cat's size`() {
        for (stage in GrowthStage.entries) {
            val rows = HidingPlace.entries.associateWith { tellFor(it, stage, Coat.Ginger).row }
            assertThat(rows[HidingPlace.LeftCurtain]).isEqualTo(rows[HidingPlace.RightCurtain])
            assertThat(rows.values.toSet()).hasSize(3)
        }
        val sheets = GrowthStage.entries.map { tellFor(HidingPlace.Plant, it, Coat.Ginger).sheet.resId }
        assertThat(sheets).containsNoDuplicates()
    }

    @Test fun `a giveaway doesn't start over while it lasts`() {
        val longest = 1_200
        for (place in HidingPlace.entries) {
            val tell = tellFor(place, GrowthStage.BABY, Coat.Ginger)
            assertWithMessage("$place").that(tell.frameCount * tell.frameMs).isAtLeast(longest)
        }
    }

    @Test fun `giveaways are drawn on screen, at their own hiding place`() {
        for ((width, height) in listOf(176 to 320, 180 to 400, 800 to 360)) {
            val layout = HabitatLayout(width, height, dpPerArt = 1f)
            for (place in HidingPlace.entries) {
                val at = tellAt(layout, place)
                // A tail starts at the left of its cell, everything else is in the middle.
                val middle = at.x + if (place == HidingPlace.Plant) 0f else TELL_SIZE / 2f
                val target = layout.hidingTargets.getValue(place)
                assertWithMessage("$place in $width").that(at.x).isIn(0..width - TELL_SIZE)
                assertWithMessage("$place in $width").that(middle).isAtLeast(target.left)
                assertWithMessage("$place in $width").that(middle).isAtMost(target.right)
            }
        }
    }

    @Test fun `there is no cat to touch while the eyes are shut, or it is hidden or stuck`() {
        val untouchable = CatState.entries.filterNot { it.canBeTouched }
        assertThat(untouchable).containsExactly(CatState.Counting, CatState.Hidden, CatState.InBowl, CatState.Tangled)
    }

    @Test fun `every half minute another hiding place twinkles for a second`() {
        val layout = HabitatLayout(180, 400, dpPerArt = 1f)
        val hints = (0 until 120).mapNotNull { second -> hidingHint(layout, second)?.let { second to it } }
        assertThat(hints).hasSize(HidingPlace.entries.size)
        assertThat(hints.zipWithNext { (a, _), (b, _) -> b - a }.toSet()).containsExactly(30)
        // Not right away, when there is so much else to look at.
        assertThat(hints.first().first).isIn(2..5)
        val twinkling =
            hints.map { (_, at) ->
                layout.hidingTargets.entries
                    .single { (_, target) -> Position(at.x + 13f, at.y + 5f) in target }
                    .key
            }
        assertThat(twinkling).containsExactlyElementsIn(HidingPlace.entries)
    }
}
