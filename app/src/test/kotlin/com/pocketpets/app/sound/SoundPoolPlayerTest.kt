package com.pocketpets.app.sound

import android.content.Context
import android.media.AudioManager
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf

@RunWith(RobolectricTestRunner::class)
class SoundPoolPlayerTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val audio = context.getSystemService(AudioManager::class.java)

    @Test fun `every sound is loaded and played at the cue's rate`() {
        val player = SoundPoolPlayer(context)
        val pool = shadowOf(player.pool)
        for (sound in Sound.entries) {
            player.play(SoundCue(sound, 1.35f))
            val playbacks = pool.getResourcePlaybacks(sound.resId)
            assertWithMessage("$sound").that(playbacks.map { it.rate }).containsExactly(1.35f)
            assertWithMessage("$sound").that(playbacks.single().leftVolume).isGreaterThan(0f)
        }
    }

    @Test fun `music keeps playing`() {
        SoundPoolPlayer(context).play(SoundCue(Sound.Chirp))
        assertThat(shadowOf(audio).lastAudioFocusRequest).isNull()
    }

    @Test fun `silent and vibrate both count as silent`() {
        audio.ringerMode = AudioManager.RINGER_MODE_NORMAL
        assertThat(context.isPhoneSilent()).isFalse()
        audio.ringerMode = AudioManager.RINGER_MODE_VIBRATE
        assertThat(context.isPhoneSilent()).isTrue()
        audio.ringerMode = AudioManager.RINGER_MODE_SILENT
        assertThat(context.isPhoneSilent()).isTrue()
    }
}
