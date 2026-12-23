package com.pocketpets.app.sound

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import com.google.common.collect.Range
import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs

/** Checks the files that tools/generate_sounds.py writes. Only ears can tell whether they sound good. */
@RunWith(RobolectricTestRunner::class)
class SoundFilesTest {
    private class Wav(
        bytes: ByteArray,
    ) {
        private val data = ByteBuffer.wrap(bytes).order(ByteOrder.LITTLE_ENDIAN)
        val channels = data.getShort(22).toInt()
        val sampleRate = data.getInt(24)
        val bitsPerSample = data.getShort(34).toInt()

        // The script writes the plain 44-byte header, with the samples right after it.
        val samples = List(data.getInt(40) / 2) { data.getShort(44 + it * 2) / 32_768f }
        val durationMs = samples.size * 1000 / sampleRate
        val peak = samples.maxOf { abs(it) }
    }

    @Test fun `every sound is a short, clean recording`() {
        val resources = ApplicationProvider.getApplicationContext<Context>().resources
        for (sound in Sound.entries) {
            val wav = Wav(resources.openRawResource(sound.resId).use { it.readBytes() })

            fun check(what: String) = assertWithMessage("$sound: $what")
            check("sample rate").that(wav.sampleRate).isEqualTo(22_050)
            check("channels").that(wav.channels).isEqualTo(1)
            check("bits").that(wav.bitsPerSample).isEqualTo(16)
            check("length in ms").that(wav.durationMs).isIn(Range.closed(60, 1_200))
            check("audible, but never clipping").that(wav.peak).isIn(Range.closed(0.1f, 0.8f))
            check("no click at the start").that(abs(wav.samples.first())).isLessThan(0.02f)
            check("no click at the end").that(abs(wav.samples.last())).isLessThan(0.02f)
        }
    }
}
