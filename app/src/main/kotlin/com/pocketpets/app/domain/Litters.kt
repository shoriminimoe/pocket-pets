package com.pocketpets.app.domain

import kotlin.random.Random

/**
 * Deals the kittens to choose from, like cards: coats that haven't been shown
 * yet come first, and no litter has a coat from the one before it.
 */
class Litters(
    private val rng: Random,
) {
    private var unmet = emptySet<Coat>()
    private var last = emptySet<Coat>()

    fun next(): List<Coat> {
        if (unmet.isEmpty()) unmet = Coat.entries.toSet()
        val others = (Coat.entries - last).shuffled(rng)
        val litter = (others.filter { it in unmet } + others.filter { it !in unmet }).take(SIZE)
        unmet = unmet - litter.toSet()
        last = litter.toSet()
        return litter.shuffled(rng)
    }

    private companion object {
        const val SIZE = 3
    }
}
