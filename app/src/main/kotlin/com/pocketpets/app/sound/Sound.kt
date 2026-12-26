package com.pocketpets.app.sound

import androidx.annotation.RawRes
import com.pocketpets.app.R

/** The game's sound effects, made by tools/generate_sounds.py. [isVoice] ones come out of the cat. */
enum class Sound(
    @param:RawRes val resId: Int,
    val isVoice: Boolean,
) {
    Squeak(R.raw.squeak, isVoice = false),
    Chirp(R.raw.chirp, isVoice = true),
    Scamper(R.raw.scamper, isVoice = false),
    Leap(R.raw.leap, isVoice = true),
    Thump(R.raw.thump, isVoice = false),
    Trill(R.raw.trill, isVoice = true),
    Rustle(R.raw.rustle, isVoice = false),
    Giggle(R.raw.giggle, isVoice = true),
    Meow(R.raw.meow, isVoice = true),
    Pickup(R.raw.pickup, isVoice = false),
    Pour(R.raw.pour, isVoice = false),
    Crunch(R.raw.crunch, isVoice = false),
    Snuffle(R.raw.snuffle, isVoice = false),
    Purr(R.raw.purr, isVoice = true),
    Scoop(R.raw.scoop, isVoice = false),
    Brush(R.raw.brush, isVoice = false),
    Bounce(R.raw.bounce, isVoice = false),
    Tick(R.raw.tick, isVoice = false),
    Splash(R.raw.splash, isVoice = false),
    Shake(R.raw.shake, isVoice = false),
    Tweet(R.raw.tweet, isVoice = false),
    Cricket(R.raw.cricket, isVoice = false),
    Gate(R.raw.gate, isVoice = false),
}
