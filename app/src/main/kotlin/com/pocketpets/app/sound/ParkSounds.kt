package com.pocketpets.app.sound

import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.TimeOfDay
import com.pocketpets.app.domain.park.FishRules
import com.pocketpets.app.domain.park.Walk
import com.pocketpets.app.domain.park.WalkState

/** Decides what a change in a walk sounds like, and what lives in the park. */
object ParkSounds {
    /** Seconds from the start of a swipe that missed until the wet cat shakes itself, as it is drawn. */
    internal const val SHAKES_AT = 1.29f

    /** What is heard as the cat comes in. */
    val arriving = SoundCue(Sound.Gate)

    /** Something that sings in the park at this [time]. */
    fun nature(time: TimeOfDay) =
        SoundCue(
            when (time) {
                TimeOfDay.DAWN, TimeOfDay.DAY -> Sound.Tweet
                TimeOfDay.DUSK, TimeOfDay.NIGHT -> Sound.Cricket
            },
        )

    fun between(
        before: Walk,
        after: Walk,
        stage: GrowthStage,
    ): List<SoundCue> {
        if (before.petId != after.petId) return emptyList()
        val sounds =
            buildList {
                if (before.state != after.state) addAll(entering(after.state))
                if (passed(FishRules.PAW_LANDS, before, after)) add(Sound.Splash)
                if (after.state == WalkState.Wet && passed(SHAKES_AT, before, after)) add(Sound.Shake)
                if (before.state == WalkState.Choosing && before.carrying != after.carrying) add(Sound.Pickup)
            }
        return sounds.map { SoundCues.cue(it, stage) }
    }

    /** Whether the cat's swipe is now more than [seconds] ago, and wasn't [before]. */
    private fun passed(
        seconds: Float,
        before: Walk,
        after: Walk,
    ): Boolean = (after.fishing?.sinceSwipe ?: 0f) >= seconds && (before.fishing?.sinceSwipe ?: 0f) < seconds

    private fun entering(state: WalkState): List<Sound> =
        when (state) {
            WalkState.Startled -> listOf(Sound.Chirp)
            WalkState.Chasing -> listOf(Sound.Scamper)
            WalkState.Searching -> listOf(Sound.Rustle, Sound.Snuffle)
            WalkState.Found, WalkState.Choosing -> listOf(Sound.Trill)
            WalkState.Swiping -> listOf(Sound.Leap)
            WalkState.Wet -> listOf(Sound.Meow)
            WalkState.Eating -> listOf(Sound.Crunch)
            WalkState.Home -> listOf(Sound.Gate)
            WalkState.Fishing, WalkState.Waiting, WalkState.Trotting, WalkState.GoingHome -> emptyList()
        }
}
