package com.pocketpets.app.sound

import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.behavior.CatBehavior
import com.pocketpets.app.domain.behavior.CatState

/** A sound to play now. A higher [rate] plays it faster and higher. */
data class SoundCue(
    val sound: Sound,
    val rate: Float = 1f,
)

/** Decides what a change in the cat, or in the mouse it is after, sounds like. */
object SoundCues {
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
            }
        return sounds.map { SoundCue(it, if (it.isVoice) voiceOf(stage) else 1f) }
    }

    private fun entering(state: CatState): List<Sound> =
        when (state) {
            CatState.Alert -> listOf(Sound.Chirp)
            CatState.Chasing -> listOf(Sound.Scamper)
            CatState.Leaping -> listOf(Sound.Leap)
            CatState.Landed -> listOf(Sound.Thump)
            CatState.Caught -> listOf(Sound.Squeak, Sound.Trill)
            else -> emptyList()
        }

    private fun voiceOf(stage: GrowthStage): Float =
        when (stage) {
            GrowthStage.BABY -> 1.35f
            GrowthStage.JUVENILE -> 1.15f
            GrowthStage.ADULT -> 1f
        }
}
