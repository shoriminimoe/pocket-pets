package com.pocketpets.app.domain.speech

import com.pocketpets.app.domain.Mood
import kotlin.random.Random

/** Something the cat has more to say about than its mood. */
enum class Occasion {
    /** Tapped while it sleeps. */
    Asleep,

    /** Has just eaten, or is still at it. */
    Fed,
    Brushed,

    /** Came to a full bowl without being hungry. */
    FullUp,

    /** Nobody has cared for it in a long time. */
    LeftAlone,

    /** Asked to go for a walk without the energy for it. */
    TooTired,

    /** Has just arrived in the park. */
    SettingOff,

    /** Back from the park with something, with something rare, or without anything. */
    BroughtHome,
    BroughtRare,
    BroughtNothing,

    /** Had a present for the player: a find, or one of their own socks. */
    GaveFind,
    GaveSock,

    /** Woken in its bowl, which it had to itself. */
    WokenInBowl,

    /** The player has put the plant back up. */
    PlantFell,

    /** Out of the curtain at last. */
    Untangled,
}

interface SpeechBank {
    fun forMood(mood: Mood): List<Phrase>

    /** What to say after a round with the mouse, depending on whether the cat [caught] it. */
    fun afterPlay(caught: Boolean): List<Phrase>

    /** What to say after hide and seek, depending on whether the player [foundFirstTry] every time. */
    fun afterHiding(foundFirstTry: Boolean): List<Phrase>

    /** What to say about something in particular. */
    fun on(occasion: Occasion): List<Phrase>
}

/** One of these at random, but not the one said [last] if there is any other. */
fun List<Phrase>.pick(
    last: Phrase?,
    rng: Random,
): Phrase = filter { it != last }.ifEmpty { this }.random(rng)
