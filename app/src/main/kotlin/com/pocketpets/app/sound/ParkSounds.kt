package com.pocketpets.app.sound

import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.park.Walk
import com.pocketpets.app.domain.park.WalkState

/** Decides what a change in a walk sounds like. */
object ParkSounds {
    fun between(
        before: Walk,
        after: Walk,
        stage: GrowthStage,
    ): List<SoundCue> {
        if (before.petId != after.petId) return emptyList()
        val sounds =
            buildList {
                if (before.state != after.state) addAll(entering(after.state))
                if (before.state == WalkState.Choosing && before.carrying != after.carrying) add(Sound.Pickup)
            }
        return sounds.map { SoundCues.cue(it, stage) }
    }

    private fun entering(state: WalkState): List<Sound> =
        when (state) {
            WalkState.Startled -> listOf(Sound.Chirp)
            WalkState.Chasing -> listOf(Sound.Scamper)
            WalkState.Searching -> listOf(Sound.Rustle, Sound.Snuffle)
            WalkState.Found, WalkState.Choosing -> listOf(Sound.Trill)
            WalkState.Swiping -> listOf(Sound.Leap)
            WalkState.Wet -> listOf(Sound.Meow)
            WalkState.Eating -> listOf(Sound.Crunch)
            WalkState.Fishing, WalkState.Waiting, WalkState.Trotting, WalkState.GoingHome, WalkState.Home -> emptyList()
        }
}
