package com.pocketpets.app.data.db

import com.pocketpets.app.domain.Pet
import kotlin.time.Instant

/**
 * The columns of a pet that time and care change. `isActive` is left out so
 * that writing a pet's stats can never undo a pet switch.
 */
data class PetCareUpdate(
    val id: Long,
    val hunger: Float,
    val cleanliness: Float,
    val happiness: Float,
    val energy: Float,
    val lastTickAt: Instant,
    val poopCount: Int,
    val lastFedAt: Instant?,
) {
    companion object {
        fun fromDomain(p: Pet) =
            PetCareUpdate(
                id = p.id,
                hunger = p.stats.hunger,
                cleanliness = p.stats.cleanliness,
                happiness = p.stats.happiness,
                energy = p.stats.energy,
                lastTickAt = p.lastTickAt,
                poopCount = p.poopCount,
                lastFedAt = p.lastFedAt,
            )
    }
}
