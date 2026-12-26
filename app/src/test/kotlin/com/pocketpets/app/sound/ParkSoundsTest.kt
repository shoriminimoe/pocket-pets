package com.pocketpets.app.sound

import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.domain.park.WalkRules
import com.pocketpets.app.domain.park.WalkState
import org.junit.Test
import kotlin.random.Random

class ParkSoundsTest {
    private val waiting = WalkRules.start(1, emptySet(), Random(1))

    private fun entering(state: WalkState) = ParkSounds.between(waiting, waiting.copy(state = state), GrowthStage.ADULT).map { it.sound }

    @Test fun `what the cat does on a walk can be heard`() {
        assertThat(entering(WalkState.Startled)).containsExactly(Sound.Chirp)
        assertThat(entering(WalkState.Chasing)).containsExactly(Sound.Scamper)
        assertThat(entering(WalkState.Searching)).containsExactly(Sound.Rustle, Sound.Snuffle)
        assertThat(entering(WalkState.Found)).containsExactly(Sound.Trill)
        assertThat(entering(WalkState.Choosing)).containsExactly(Sound.Trill)
        assertThat(entering(WalkState.Swiping)).containsExactly(Sound.Leap)
        assertThat(entering(WalkState.Wet)).containsExactly(Sound.Meow)
        assertThat(entering(WalkState.Eating)).containsExactly(Sound.Crunch)
        for (quiet in listOf(WalkState.Fishing, WalkState.Waiting, WalkState.Trotting, WalkState.GoingHome, WalkState.Home)) {
            assertThat(entering(quiet)).isEmpty()
        }
    }

    @Test fun `a swap can be heard, keeping can't`() {
        val choosing = waiting.copy(state = WalkState.Choosing, carrying = Find.Twig, offered = Find.Marble)

        fun after(swap: Boolean) = ParkSounds.between(choosing, WalkRules.choose(choosing, swap), GrowthStage.ADULT).map { it.sound }
        assertThat(after(swap = true)).containsExactly(Sound.Pickup)
        assertThat(after(swap = false)).isEmpty()
    }

    @Test fun `a kitten trills higher, but rustles the same`() {
        val found = ParkSounds.between(waiting, waiting.copy(state = WalkState.Found), GrowthStage.BABY).single()
        assertThat(found.rate).isGreaterThan(1.2f)
        val searching = ParkSounds.between(waiting, waiting.copy(state = WalkState.Searching), GrowthStage.BABY)
        assertThat(searching.map { it.rate }).containsExactly(1f, 1f)
    }

    @Test fun `another pet's walk is silent`() {
        val other = waiting.copy(petId = 2, state = WalkState.Found)
        assertThat(ParkSounds.between(waiting, other, GrowthStage.ADULT)).isEmpty()
    }
}
