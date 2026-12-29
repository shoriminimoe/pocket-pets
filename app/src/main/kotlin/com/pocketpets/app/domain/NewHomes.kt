package com.pocketpets.app.domain

import kotlin.random.Random

/** Where a released pet lives from now on. It is always doing well there, and nobody is to blame for anything. */
object NewHomes {
    private val HOMES =
        listOf(
            "with someone who has a big garden",
            "by the sea, with someone who goes fishing every morning",
            "with a baker, and sleeps right next to the warm oven",
            "in a house with a window seat and a lot of birds to watch",
            "with a librarian, among a thousand books to nap on",
        )

    fun lineFor(
        name: String,
        rng: Random = Random.Default,
    ): String = "$name lives ${HOMES.random(rng)}."
}
