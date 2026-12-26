package com.pocketpets.app.sound

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.behavior.CatBehavior
import com.pocketpets.app.domain.behavior.CatState
import com.pocketpets.app.domain.behavior.HideGame
import com.pocketpets.app.domain.behavior.HidingPlace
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

    @Test fun `a cat complains when it is woken in its bowl, and when it falls out of the curtain`() {
        assertThat(sounds(cat(CatState.InBowl), cat(CatState.Woken))).containsExactly(Sound.Meow)
        assertThat(sounds(cat(CatState.Tangled), cat(CatState.TumbledOut))).containsExactly(Sound.Thump, Sound.Meow).inOrder()
        for (stuck in listOf(CatState.InBowl, CatState.Tangled)) assertThat(sounds(cat(stuck), cat(CatState.Idle))).isEmpty()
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

    private fun hiding(
        state: CatState,
        hide: HideGame = HideGame(HidingPlace.Plant),
    ) = cat(state).copy(lure = null, hide = hide)

    @Test fun `every pawstep is heard while the eyes are shut`() {
        val steps = (0..3).map { hiding(CatState.Counting, HideGame(HidingPlace.Plant, pawsteps = it)) }
        assertThat(sounds(cat(CatState.Idle).copy(lure = null), steps[0])).isEmpty()
        for ((before, after) in steps.zipWithNext()) assertThat(sounds(before, after)).containsExactly(Sound.Scamper)
    }

    @Test fun `the cat giggles once it is hidden`() {
        assertThat(sounds(hiding(CatState.Counting), hiding(CatState.Hidden))).containsExactly(Sound.Giggle)
    }

    @Test fun `a wrong guess rustles and makes the cat giggle`() {
        val wrong = hiding(CatState.Hidden, HideGame(HidingPlace.Plant, wrongGuesses = 1))
        assertThat(sounds(hiding(CatState.Hidden), wrong)).containsExactly(Sound.Rustle, Sound.Giggle)
    }

    @Test fun `a found cat trills, and one that gave up says nothing`() {
        assertThat(sounds(hiding(CatState.Hidden), hiding(CatState.Found))).containsExactly(Sound.Trill)
        assertThat(sounds(hiding(CatState.Hidden), hiding(CatState.StrollingOut))).isEmpty()
    }

    @Test fun `the next round starts in silence, and so does the end of a game`() {
        val found = hiding(CatState.Found, HideGame(HidingPlace.Plant, rounds = 1, pawsteps = 3, wrongGuesses = 2))
        val next = hiding(CatState.Counting, HideGame(HidingPlace.Cubby, rounds = 1, pawsteps = 0, wrongGuesses = 2))
        assertThat(sounds(found, next)).isEmpty()
        assertThat(sounds(found, cat(CatState.Idle).copy(lure = null))).isEmpty()
    }

    @Test fun `a pet switch in the middle of a game is silent`() {
        val before = hiding(CatState.Hidden)
        assertThat(sounds(before, cat(CatState.Idle, petId = 2).copy(lure = null))).isEmpty()
        assertThat(sounds(cat(CatState.Idle, petId = 2), before)).isEmpty()
    }

    @Test fun `a baby giggles higher, but its plant rustles like any other`() {
        val wrong = hiding(CatState.Hidden, HideGame(HidingPlace.Plant, wrongGuesses = 1))
        val cues = SoundCues.between(hiding(CatState.Hidden), wrong, GrowthStage.BABY).associate { it.sound to it.rate }
        assertThat(cues).containsExactly(Sound.Rustle, 1f, Sound.Giggle, 1.35f)
    }

    @Test fun `paws scamper when the cat sneaks to another place`() {
        val sneaked = hiding(CatState.Hidden, HideGame(HidingPlace.Cubby, wrongGuesses = 2, pawsteps = 4))
        val before = hiding(CatState.Hidden, HideGame(HidingPlace.Plant, wrongGuesses = 2, pawsteps = 3))
        assertThat(sounds(before, sneaked)).containsExactly(Sound.Scamper)
    }

    @Test fun `a cat that wins trills instead of giggling`() {
        val before = hiding(CatState.Hidden, HideGame(HidingPlace.Plant, wrongGuesses = 2))
        val won = hiding(CatState.Won, HideGame(HidingPlace.Plant, rounds = 1, wrongGuesses = 3))
        assertThat(sounds(before, won)).containsExactly(Sound.Rustle, Sound.Trill)
    }

    @Test fun `a full cat sniffs at its bowl`() {
        assertThat(sounds(cat(CatState.Walking), cat(CatState.Sniffing))).containsExactly(Sound.Snuffle)
    }
}
