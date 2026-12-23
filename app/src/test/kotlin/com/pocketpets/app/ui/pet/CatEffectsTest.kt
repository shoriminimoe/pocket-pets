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
}
