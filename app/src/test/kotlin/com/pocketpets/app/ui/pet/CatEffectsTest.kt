package com.pocketpets.app.ui.pet

import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.R
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Mood
import com.pocketpets.app.domain.behavior.CatState
import org.junit.Test

class CatEffectsTest {
    private fun pictures(
        state: CatState,
        mood: Mood,
    ) = CatEffects.particles(state, mood, GrowthStage.ADULT, loved = false, frame = 5).map { it.resId }.toSet()

    @Test fun `a sleepy cat has no zzz while it hunts`() {
        for (state in listOf(CatState.Alert, CatState.Chasing, CatState.Stalking, CatState.Leaping, CatState.Landed)) {
            assertWithMessage("$state").that(pictures(state, Mood.SLEEPY)).isEmpty()
        }
    }

    @Test fun `a cat that caught the mouse sings`() {
        assertThat(pictures(CatState.Caught, Mood.SLEEPY)).containsExactly(R.drawable.fx_note)
    }

    @Test fun `a worn out cat is happy whatever its mood`() {
        for (mood in Mood.entries) assertThat(pictures(CatState.WornOut, mood)).containsExactly(R.drawable.fx_heart)
    }

    @Test fun `nothing floats over a cat that is hiding or has just given up`() {
        for (state in listOf(CatState.Counting, CatState.Hidden, CatState.StrollingOut)) {
            for (mood in Mood.entries) assertWithMessage("$state $mood").that(pictures(state, mood)).isEmpty()
        }
    }

    @Test fun `a cat that was found sings`() {
        assertThat(pictures(CatState.Found, Mood.SAD)).containsExactly(R.drawable.fx_note)
    }

    @Test fun `a cat that wins sings louder than one that was found`() {
        fun notes(state: CatState) = CatEffects.particles(state, Mood.SAD, GrowthStage.ADULT, loved = false, frame = 5)
        assertThat(notes(CatState.Won).map { it.resId }.toSet()).containsExactly(R.drawable.fx_note)
        assertThat(notes(CatState.Won).size).isGreaterThan(notes(CatState.Found).size)
    }

    @Test fun `nothing floats over a cat that is busy sniffing`() {
        for (mood in Mood.entries) assertWithMessage("$mood").that(pictures(CatState.Sniffing, mood)).isEmpty()
    }

    @Test fun `a cat snores in its bowl, whatever its mood`() {
        for (mood in Mood.entries) assertThat(pictures(CatState.InBowl, mood)).containsExactly(R.drawable.fx_zzz)
    }

    @Test fun `it is pleased with its gift, and whistles beside the plant`() {
        assertThat(pictures(CatState.Proud, Mood.SAD)).containsExactly(R.drawable.fx_heart)
        assertThat(pictures(CatState.Innocent, Mood.SAD)).containsExactly(R.drawable.fx_note)
    }

    @Test fun `nothing floats over a cat in the curtain, or on its way out of something`() {
        for (state in listOf(CatState.Woken, CatState.Stretching, CatState.Tangled, CatState.TumbledOut)) {
            assertThat(pictures(state, Mood.SLEEPY)).isEmpty()
        }
    }
}
