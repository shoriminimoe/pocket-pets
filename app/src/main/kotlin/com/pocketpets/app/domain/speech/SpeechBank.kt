package com.pocketpets.app.domain.speech

import com.pocketpets.app.domain.Mood
import kotlin.random.Random

interface SpeechBank {
    fun forMood(mood: Mood): List<Phrase>

    /** What to say after a round with the mouse, depending on whether the cat [caught] it. */
    fun afterPlay(caught: Boolean): List<Phrase>

    /** What to say after hide and seek, depending on whether the player [foundFirstTry] every time. */
    fun afterHiding(foundFirstTry: Boolean): List<Phrase>

    fun random(
        mood: Mood,
        rng: Random = Random.Default,
    ): Phrase {
        val pool = forMood(mood)
        require(pool.isNotEmpty()) { "No phrases for mood $mood" }
        return pool[rng.nextInt(pool.size)]
    }
}
