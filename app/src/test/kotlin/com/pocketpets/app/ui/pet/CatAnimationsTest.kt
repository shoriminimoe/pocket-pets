package com.pocketpets.app.ui.pet

import com.google.common.collect.Range
import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Mood
import com.pocketpets.app.domain.behavior.CatState
import com.pocketpets.app.ui.sprite.Direction
import com.pocketpets.app.ui.sprite.requireFacingFits
import org.junit.Test

class CatAnimationsTest {
    private val adult = CatAnimations.forStage(GrowthStage.ADULT)

    @Test
    fun `every stage has its own sheet`() {
        val sheets = GrowthStage.entries.map { CatAnimations.forState(CatState.Idle, it).sheet.resId }
        assertThat(sheets).containsNoDuplicates()
    }

    @Test
    fun `walk is multi-frame at a walking pace`() {
        val a = CatAnimations.forState(CatState.Walking, GrowthStage.ADULT)
        assertThat(a).isEqualTo(adult.walk)
        assertThat(a.frameCount).isAtLeast(4)
        assertThat(a.frameMs).isIn(Range.closed(50L, 250L))
    }

    @Test
    fun `each action has its own pose`() {
        val poses = CatState.entries.map { CatAnimations.forState(it, GrowthStage.ADULT) }
        assertThat(poses).containsNoDuplicates()
        assertThat(poses).containsAtLeast(adult.sit, adult.lay, adult.eat, adult.play)
    }

    @Test
    fun `idle pose follows mood and petting wins`() {
        fun idle(
            mood: Mood,
            loved: Boolean = false,
        ) = CatAnimations.forState(CatState.Idle, GrowthStage.ADULT, mood, loved)
        assertThat(idle(Mood.IDLE)).isEqualTo(adult.sit)
        assertThat(idle(Mood.SAD)).isEqualTo(adult.sad)
        assertThat(idle(Mood.HUNGRY)).isEqualTo(adult.hungry)
        assertThat(idle(Mood.SAD, loved = true)).isEqualTo(adult.loved)
    }

    @Test
    fun `facing is kept while walking and coerced to SOUTH otherwise`() {
        for (facing in Direction.entries) {
            for (state in CatState.entries) {
                val expected = if (state == CatState.Walking) facing else Direction.SOUTH
                assertThat(CatAnimations.facingFor(state, facing)).isEqualTo(expected)
            }
        }
    }

    @Test
    fun `every combination resolves to a renderable cell`() {
        // Regression guard for the crash on non-south arrivals: anything PetScreen
        // can feed the renderer must pass its bounds check after facingFor.
        for (stage in GrowthStage.entries) {
            for (state in CatState.entries) {
                for (mood in Mood.entries) {
                    for (facing in Direction.entries) {
                        requireFacingFits(CatAnimations.forState(state, stage, mood), CatAnimations.facingFor(state, facing))
                    }
                }
            }
        }
    }
}
