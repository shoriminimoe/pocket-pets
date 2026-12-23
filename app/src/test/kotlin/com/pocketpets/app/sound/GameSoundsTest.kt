package com.pocketpets.app.sound

import com.google.common.truth.Truth.assertThat
import org.junit.Test

class GameSoundsTest {
    private val cue = SoundCue(Sound.Chirp, 1.35f)
    private val played = mutableListOf<SoundCue>()
    private var isOn = true
    private var isPhoneSilent = false
    private val sounds = GameSounds({ isOn }, { isPhoneSilent }, { played += it })

    @Test fun `sounds play when switched on`() {
        sounds.play(cue)
        assertThat(played).containsExactly(cue)
    }

    @Test fun `nothing plays when switched off`() {
        isOn = false
        sounds.play(cue)
        assertThat(played).isEmpty()
        isOn = true
        sounds.play(cue)
        assertThat(played).containsExactly(cue)
    }

    @Test fun `nothing plays while the phone is on silent or vibrate`() {
        isPhoneSilent = true
        sounds.play(cue)
        assertThat(played).isEmpty()
        isPhoneSilent = false
        sounds.play(cue)
        assertThat(played).containsExactly(cue)
    }
}
