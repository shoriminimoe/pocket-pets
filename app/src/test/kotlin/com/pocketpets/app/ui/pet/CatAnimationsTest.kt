package com.pocketpets.app.ui.pet

import com.google.common.collect.Range
import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Mood
import com.pocketpets.app.domain.behavior.CatBehaviorRules
import com.pocketpets.app.domain.behavior.CatState
import com.pocketpets.app.domain.park.FishRules
import com.pocketpets.app.sound.ParkSounds
import com.pocketpets.app.ui.sprite.Direction
import com.pocketpets.app.ui.sprite.requireFacingFits
import org.junit.Test

class CatAnimationsTest {
    private val adult = CatAnimations.forStage(GrowthStage.ADULT, Coat.Ginger)

    @Test
    fun `every stage has its own sheet`() {
        val sheets = GrowthStage.entries.map { CatAnimations.forState(CatState.Idle, it, Coat.Ginger).sheet.resId }
        assertThat(sheets).containsNoDuplicates()
    }

    @Test
    fun `walk is multi-frame at a walking pace`() {
        val a = CatAnimations.forState(CatState.Walking, GrowthStage.ADULT, Coat.Ginger)
        assertThat(a).isEqualTo(adult.walk)
        assertThat(a.frameCount).isAtLeast(4)
        assertThat(a.frameMs).isIn(Range.closed(50L, 250L))
    }

    @Test
    fun `each action has its own pose`() {
        // In these the cat is out of sight or on its way.
        val hiding = setOf(CatState.Counting, CatState.Hidden, CatState.Found, CatState.Won, CatState.StrollingOut)
        val inCurtain = setOf(CatState.Tangled, CatState.TumbledOut)
        val poses = (CatState.entries - hiding - inCurtain).map { CatAnimations.forState(it, GrowthStage.ADULT, Coat.Ginger) }
        assertThat(poses).containsNoDuplicates()
        assertThat(poses).containsAtLeast(adult.sit, adult.lay, adult.eat, adult.play)
    }

    @Test
    fun `idle pose follows mood and petting wins`() {
        fun idle(
            mood: Mood,
            loved: Boolean = false,
        ) = CatAnimations.forState(CatState.Idle, GrowthStage.ADULT, Coat.Ginger, mood, loved)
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
    fun `hunting poses face the mouse`() {
        for (state in listOf(CatState.Chasing, CatState.Stalking, CatState.Leaping, CatState.Caught)) {
            val west = CatAnimations.forState(state, GrowthStage.ADULT, Coat.Ginger, facing = Direction.WEST)
            val east = CatAnimations.forState(state, GrowthStage.ADULT, Coat.Ginger, facing = Direction.EAST)
            assertThat(west.row).isNotEqualTo(east.row)
            assertThat(west.cells).isEqualTo(east.cells)
        }
    }

    @Test
    fun `running is faster than walking`() {
        for (facing in Direction.entries) {
            val run = CatAnimations.forState(CatState.Chasing, GrowthStage.ADULT, Coat.Ginger, facing = facing)
            assertThat(run.frameMs).isLessThan(adult.walk.frameMs)
        }
    }

    @Test
    fun `a cat running up or down the room uses the walk drawn from that side`() {
        fun runRow(facing: Direction) = CatAnimations.forState(CatState.Chasing, GrowthStage.ADULT, Coat.Ginger, facing = facing).row
        assertThat(runRow(Direction.SOUTH)).isEqualTo(adult.walk.row)
        assertThat(runRow(Direction.NORTH)).isEqualTo(adult.walk.row + 1)
    }

    @Test
    fun `every combination resolves to a renderable cell`() {
        // Regression guard for the crash on non-south arrivals: anything PetScreen
        // can feed the renderer must pass its bounds check after facingFor.
        for (stage in GrowthStage.entries) {
            for (state in CatState.entries) {
                for (mood in Mood.entries) {
                    for (facing in Direction.entries) {
                        val animation = CatAnimations.forState(state, stage, Coat.Ginger, mood, facing = facing)
                        requireFacingFits(animation, CatAnimations.facingFor(state, facing))
                    }
                }
            }
        }
    }

    @Test
    fun `a found cat leaps out and then purrs`() {
        fun found(moving: Boolean) = CatAnimations.forState(CatState.Found, GrowthStage.ADULT, Coat.Ginger, moving = moving)
        assertThat(found(moving = true)).isEqualTo(adult.leap(Direction.EAST))
        assertThat(found(moving = false)).isEqualTo(adult.loved)
    }

    @Test
    fun `a bored cat walks out toward the player and sits down`() {
        fun bored(moving: Boolean) =
            CatAnimations.forState(CatState.StrollingOut, GrowthStage.ADULT, Coat.Ginger, Mood.SAD, moving = moving)
        assertThat(bored(moving = true)).isEqualTo(adult.walk)
        assertThat(bored(moving = false)).isEqualTo(adult.sit)
    }

    @Test
    fun `a cat that wins leaps out and prances`() {
        fun won(moving: Boolean) = CatAnimations.forState(CatState.Won, GrowthStage.ADULT, Coat.Ginger, moving = moving)
        assertThat(won(moving = true)).isEqualTo(adult.leap(Direction.EAST))
        assertThat(won(moving = false)).isEqualTo(adult.play)
    }

    @Test
    fun `a trotting cat moves its legs faster, by as much as it moves faster`() {
        val walk = CatAnimations.forState(CatState.Walking, GrowthStage.BABY, Coat.Ginger)
        val trot = CatAnimations.forState(CatState.Walking, GrowthStage.BABY, Coat.Ginger, trotting = true)
        assertThat(trot).isEqualTo(walk.copy(frameMs = (walk.frameMs / CatBehaviorRules.TROT).toLong()))
    }

    @Test fun `out of the curtain it flies, and then lies there`() {
        fun tumbling(moving: Boolean) = CatAnimations.forState(CatState.TumbledOut, GrowthStage.ADULT, Coat.Ginger, moving = moving)
        assertThat(tumbling(moving = true)).isEqualTo(adult.leap(Direction.EAST))
        assertThat(tumbling(moving = false)).isEqualTo(adult.wornOut)
    }

    @Test fun `a wet cat is heard shaking when it is drawn shaking`() {
        val wet = CatAnimationSet(0).wet
        val looksFor = wet.cells.indexOfFirst { it >= 2 } * wet.frameMs / 1_000f
        assertThat(FishRules.SWIPE.inWholeMilliseconds / 1_000f + looksFor).isWithin(0.01f).of(ParkSounds.SHAKES_AT)
    }
}
