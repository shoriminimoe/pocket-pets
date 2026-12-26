package com.pocketpets.app.sound

import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.TimeOfDay
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.domain.park.FishRules
import com.pocketpets.app.domain.park.Fishing
import com.pocketpets.app.domain.park.ParkMap
import com.pocketpets.app.domain.park.Shadow
import com.pocketpets.app.domain.park.Spot
import com.pocketpets.app.domain.park.Walk
import com.pocketpets.app.domain.park.WalkRules
import com.pocketpets.app.domain.park.WalkState
import org.junit.Test
import kotlin.random.Random
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Instant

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
        assertThat(entering(WalkState.Home)).containsExactly(Sound.Gate)
        for (quiet in listOf(WalkState.Fishing, WalkState.Waiting, WalkState.Trotting, WalkState.GoingHome)) {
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

    /** Everything heard from a swipe [at] seconds into a go until the cat is done, with when it was heard. */
    private fun swiping(
        at: Float,
        step: Int = 16,
    ): List<Pair<Sound, Float>> {
        var now = Instant.parse("2026-01-10T12:00:00Z")
        val crouching =
            waiting.copy(
                at = ParkMap.stand.getValue(Spot.Pond),
                state = WalkState.Fishing,
                goes = 1,
                fishing = Fishing(listOf(Shadow(2f, null)), at),
            )
        val heard = mutableListOf<Pair<Sound, Float>>()
        var before: Walk = crouching
        var after = WalkRules.swipe(crouching)
        while (true) {
            val since = (after.fishing?.elapsed ?: before.fishing?.elapsed ?: at) - at
            heard += ParkSounds.between(before, after, GrowthStage.ADULT).map { it.sound to since }
            if (!FishRules.isFishing(after)) return heard
            before = after
            now += step.milliseconds
            after = WalkRules.tick(after, now, step / 1_000f)
        }
    }

    @Test fun `the splash comes as the paw lands, and a wet cat shakes itself dry`() {
        for (step in listOf(16, 100)) {
            val miss = swiping(at = 1f, step)
            assertThat(miss.map { it.first }).containsExactly(Sound.Leap, Sound.Splash, Sound.Meow, Sound.Shake).inOrder()
            assertThat(miss[1].second).isWithin(step / 1_000f).of(FishRules.PAW_LANDS)
            assertThat(miss[3].second).isWithin(step / 1_000f + 0.02f).of(1.29f)
        }
    }

    @Test fun `a catch splashes too, but leaves the cat dry`() {
        assertThat(swiping(at = 2f).map { it.first }).containsExactly(Sound.Leap, Sound.Splash, Sound.Crunch).inOrder()
    }

    @Test fun `birds sing by day and crickets in the evening`() {
        val heard = TimeOfDay.entries.associateWith { ParkSounds.nature(it).sound }
        assertThat(heard).containsExactly(
            TimeOfDay.DAWN,
            Sound.Tweet,
            TimeOfDay.DAY,
            Sound.Tweet,
            TimeOfDay.DUSK,
            Sound.Cricket,
            TimeOfDay.NIGHT,
            Sound.Cricket,
        )
    }
}
