package com.pocketpets.app.sound

import android.content.Context
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.SoundPool
import androidx.annotation.VisibleForTesting

fun interface SoundPlayer {
    fun play(cue: SoundCue)

    companion object {
        val Silent = SoundPlayer {}
    }
}

/** Passes sounds on to [out] unless the player has switched them off or silenced the phone. */
class GameSounds(
    private val isOn: () -> Boolean,
    private val isPhoneSilent: () -> Boolean,
    private val out: SoundPlayer,
) : SoundPlayer {
    override fun play(cue: SoundCue) {
        if (isOn() && !isPhoneSilent()) out.play(cue)
    }
}

/**
 * Plays at media volume. It never asks for audio focus, so music and podcasts
 * carry on. Every sound starts loading at once, in the background; one that is
 * asked for before it has loaded is skipped.
 */
class SoundPoolPlayer(
    context: Context,
) : SoundPlayer {
    @VisibleForTesting
    internal val pool: SoundPool =
        SoundPool
            .Builder()
            .setMaxStreams(4)
            .setAudioAttributes(
                AudioAttributes
                    .Builder()
                    .setUsage(AudioAttributes.USAGE_GAME)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
                    .build(),
            ).build()

    private val ids = Sound.entries.associateWith { pool.load(context, it.resId, 1) }

    override fun play(cue: SoundCue) {
        pool.play(ids.getValue(cue.sound), 1f, 1f, 1, 0, cue.rate)
    }
}

/** True on silent and on vibrate. Media volume alone doesn't follow either. */
fun Context.isPhoneSilent(): Boolean {
    val audio = getSystemService(Context.AUDIO_SERVICE) as AudioManager
    return audio.ringerMode != AudioManager.RINGER_MODE_NORMAL
}
