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
