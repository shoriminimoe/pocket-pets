package com.pocketpets.app.sound

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.behavior.CatBehavior
import com.pocketpets.app.domain.behavior.CatState
import com.pocketpets.app.domain.behavior.LureRules
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.ui.sprite.Direction
import org.junit.Test
import kotlin.time.Instant

class SoundCuesTest {
    private val spot = Position(100f, 100f)
    private val mouse = LureRules.pickedUp(spot)

    private fun cat(
        state: CatState,
        petId: Long = 1,
    ) = CatBehavior(state, spot, spot, Direction.EAST, Instant.DISTANT_FUTURE, petId = petId, lure = mouse)

    private fun sounds(
        before: CatBehavior,
        after: CatBehavior,
    ) = SoundCues.between(before, after, GrowthStage.ADULT).map { it.sound }

    @Test fun `the mouse squeaks when it is picked up, and not when it is put away`() {
        val without = cat(CatState.Idle).copy(lure = null)
        assertThat(sounds(without, cat(CatState.Idle))).containsExactly(Sound.Squeak)
        assertThat(sounds(cat(CatState.Idle), without)).isEmpty()
    }

    @Test fun `the cat chirps when it notices the mouse`() {
        assertThat(sounds(cat(CatState.Idle), cat(CatState.Alert))).containsExactly(Sound.Chirp)
    }

    @Test fun `paws scamper when a chase starts`() {
        assertThat(sounds(cat(CatState.Alert), cat(CatState.Chasing))).containsExactly(Sound.Scamper)
    }

    @Test fun `a leap has a sound of its own`() {
        assertThat(sounds(cat(CatState.Stalking), cat(CatState.Leaping))).containsExactly(Sound.Leap)
    }

    @Test fun `a miss lands with a thump`() {
        assertThat(sounds(cat(CatState.Leaping), cat(CatState.Landed))).containsExactly(Sound.Thump)
    }

    @Test fun `a catch makes the mouse squeak and the cat trill`() {
        assertThat(sounds(cat(CatState.Leaping), cat(CatState.Caught))).containsExactly(Sound.Squeak, Sound.Trill)
    }

    @Test fun `switching pets is silent`() {
        for (state in CatState.entries) {
            val before = cat(CatState.Idle).copy(lure = null)
            assertWithMessage("$state").that(sounds(before, cat(state, petId = 2))).isEmpty()
        }
    }

    @Test fun `nothing plays while the cat stays in one state`() {
        for (state in CatState.entries) {
            val moved = cat(state).copy(position = Position(120f, 100f), lure = mouse.copy(rodTip = Position(9f, 9f)))
            assertWithMessage("$state").that(sounds(cat(state), moved)).isEmpty()
        }
    }

    @Test fun `a baby's voice is higher but its thump isn't`() {
        fun rates(
            stage: GrowthStage,
            to: CatState,
        ) = SoundCues.between(cat(CatState.Leaping), cat(to), stage).associate { it.sound to it.rate }

        assertThat(rates(GrowthStage.BABY, CatState.Caught)).containsExactly(Sound.Squeak, 1f, Sound.Trill, 1.35f)
        assertThat(rates(GrowthStage.JUVENILE, CatState.Caught)).containsExactly(Sound.Squeak, 1f, Sound.Trill, 1.15f)
        assertThat(rates(GrowthStage.ADULT, CatState.Caught)).containsExactly(Sound.Squeak, 1f, Sound.Trill, 1f)
        assertThat(rates(GrowthStage.BABY, CatState.Landed)).containsExactly(Sound.Thump, 1f)
    }
}
