package com.pocketpets.app.sound

import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.behavior.CatBehavior
import com.pocketpets.app.domain.behavior.CatState
import com.pocketpets.app.domain.behavior.HideGame
import kotlin.time.Duration.Companion.milliseconds

/** A sound to play now. A higher [rate] plays it faster and higher. */
data class SoundCue(
    val sound: Sound,
    val rate: Float = 1f,
)

/** Decides what a change in the cat, or in the mouse it is after, sounds like. */
object SoundCues {
    /** From one bite to the next. */
    val BITE_EVERY = 650.milliseconds

    /** From the first stroke of the brush until the cat starts to purr. */
    val BRUSHING = 500.milliseconds

    private val BITES = listOf(1f, 0.92f, 1.06f, 0.96f, 1.03f, 0.9f)

    fun between(
        before: CatBehavior,
        after: CatBehavior,
        stage: GrowthStage,
    ): List<SoundCue> {
        // A pet switch, which isn't something either cat did.
        if (before.petId != after.petId) return emptyList()
        val sounds =
            buildList {
                if (before.lure == null && after.lure != null) add(Sound.Squeak)
                if (before.state != after.state) addAll(entering(after.state))
                addAll(hiding(before.hide, after.hide))
                // A cat that just won trills instead.
                if (contains(Sound.Rustle) && after.state == CatState.Hidden) add(Sound.Giggle)
            }
        return sounds.map { cue(it, stage) }
    }

    /** What a cat says when it is spoken to. That changes nothing about the cat, so [between] can't tell. */
    fun answer(stage: GrowthStage): SoundCue = cue(Sound.Meow, stage)

    fun purr(stage: GrowthStage): SoundCue = cue(Sound.Purr, stage)

    /** Bite [n] of a meal, each a little different from the last. */
    fun bite(n: Int): SoundCue = SoundCue(Sound.Crunch, BITES[n % BITES.size])

    /** [sound] as a cat of this [stage] makes it. */
    internal fun cue(
        sound: Sound,
        stage: GrowthStage,
    ) = SoundCue(sound, if (sound.isVoice) voiceOf(stage) else 1f)

    private fun entering(state: CatState): List<Sound> =
        when (state) {
            CatState.Alert -> listOf(Sound.Chirp)
            CatState.Chasing -> listOf(Sound.Scamper)
            CatState.Leaping -> listOf(Sound.Leap)
            CatState.Sniffing -> listOf(Sound.Snuffle)
            CatState.Landed -> listOf(Sound.Thump)
            CatState.Caught -> listOf(Sound.Squeak, Sound.Trill)
            CatState.Hidden -> listOf(Sound.Giggle)
            CatState.Found, CatState.Won -> listOf(Sound.Trill)
            CatState.Woken -> listOf(Sound.Meow)
            CatState.TumbledOut -> listOf(Sound.Thump, Sound.Meow)
            else -> emptyList()
        }

    private fun hiding(
        before: HideGame?,
        after: HideGame?,
    ): List<Sound> =
        when {
            before == null || after == null -> emptyList()
            after.pawsteps > before.pawsteps -> listOf(Sound.Scamper)
            after.wrongGuesses > before.wrongGuesses -> listOf(Sound.Rustle)
            else -> emptyList()
        }

    private fun voiceOf(stage: GrowthStage): Float =
        when (stage) {
            GrowthStage.BABY -> 1.35f
            GrowthStage.JUVENILE -> 1.15f
            GrowthStage.ADULT -> 1f
        }
}
