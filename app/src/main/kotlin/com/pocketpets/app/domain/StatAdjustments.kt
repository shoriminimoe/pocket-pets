package com.pocketpets.app.domain

import kotlin.time.Instant

/** What each care action does to a pet. Decay over time is [StatDecay]'s job. */
object StatAdjustments {
    private const val FEED_HUNGER = 40f
    private const val FEED_HAPPINESS = 5f
    private const val CLEAN_CLEANLINESS = 10f
    private const val PET_HAPPINESS = 5f
    private const val TALK_HAPPINESS = 2f
    private const val GROOM_CLEANLINESS = 25f
    private const val GROOM_HAPPINESS = 2f
    private const val LEAP_HAPPINESS = 2f
    private const val LEAP_ENERGY = 1f
    private const val HIDING_HAPPINESS = 5f
    private const val HIDING_ENERGY = 1f

    private const val SURPRISE_HAPPINESS = 5f

    private const val WALK_ENERGY = 15f
    private const val SEARCH_HAPPINESS = 2f
    private const val FISH_HUNGER = 15f

    /** Below this a cat would rather not go out. */
    private const val MIN_ENERGY_TO_WALK = 40f

    /** Leaps past this many in a round are just for fun. */
    private const val MAX_PAID_LEAPS = 10

    /** Playing stops tiring a cat out here, well above where it needs a nap. */
    private const val PLAY_MIN_ENERGY = 30f

    /** True if a meal would be used up completely. */
    fun hasRoomForMeal(pet: Pet): Boolean = pet.stats.hunger <= 100f - FEED_HUNGER

    /** Also starts the clock on the next poop, through [Pet.lastFedAt]. */
    fun feed(
        pet: Pet,
        now: Instant,
    ): Pet = pet.raise(hunger = FEED_HUNGER, happiness = FEED_HAPPINESS).copy(lastFedAt = now)

    /** Scoops one poop, or freshens up the cat if there are none. */
    fun clean(pet: Pet): Pet =
        if (pet.poopCount > 0) {
            pet.copy(poopCount = pet.poopCount - 1)
        } else {
            pet.raise(cleanliness = CLEAN_CLEANLINESS)
        }

    fun pet(pet: Pet): Pet = pet.raise(happiness = PET_HAPPINESS)

    fun talk(pet: Pet): Pet = pet.raise(happiness = TALK_HAPPINESS)

    fun groom(pet: Pet): Pet = pet.raise(cleanliness = GROOM_CLEANLINESS, happiness = GROOM_HAPPINESS)

    /** One round with the mouse on a string, in which the cat pounced [leaps] times. */
    fun play(
        pet: Pet,
        leaps: Int,
    ): Pet {
        val paid = leaps.coerceAtMost(MAX_PAID_LEAPS)
        return pet.raise(happiness = paid * LEAP_HAPPINESS).tire(paid * LEAP_ENERGY)
    }

    /** One game of hide and seek, in which the cat came out [rounds] times. */
    fun hideAndSeek(
        pet: Pet,
        rounds: Int,
    ): Pet = pet.raise(happiness = rounds * HIDING_HAPPINESS).tire(rounds * HIDING_ENERGY)

    /** The player has sorted out what the cat was up to. A mess costs nothing. */
    fun sortOut(pet: Pet): Pet = pet.raise(happiness = SURPRISE_HAPPINESS)

    fun canWalk(pet: Pet): Boolean = pet.stats.energy >= MIN_ENERGY_TO_WALK

    /**
     * One walk in the park, on which the cat searched, or fished, [searches] times
     * and had [eaten] fish for itself. A fish is a snack: no poop comes of it.
     */
    fun walk(
        pet: Pet,
        searches: Int,
        eaten: Int = 0,
    ): Pet =
        if (searches == 0) {
            pet
        } else {
            pet.raise(hunger = eaten * FISH_HUNGER, happiness = searches * SEARCH_HAPPINESS).tire(WALK_ENERGY)
        }

    private fun Pet.tire(energy: Float): Pet {
        val left = (stats.energy - energy).coerceAtLeast(minOf(stats.energy, PLAY_MIN_ENERGY))
        return copy(stats = stats.copy(energy = left))
    }

    private fun Pet.raise(
        hunger: Float = 0f,
        cleanliness: Float = 0f,
        happiness: Float = 0f,
    ): Pet =
        copy(
            stats =
                stats.copy(
                    hunger = (stats.hunger + hunger).coerceAtMost(100f),
                    cleanliness = (stats.cleanliness + cleanliness).coerceAtMost(100f),
                    happiness = (stats.happiness + happiness).coerceAtMost(100f),
                ),
        )
}
