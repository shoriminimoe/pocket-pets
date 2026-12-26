package com.pocketpets.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import kotlin.time.Instant

/** What one pet is up to while nobody is there. */
@Entity(
    tableName = "surprises",
    foreignKeys = [
        ForeignKey(
            entity = PetEntity::class,
            parentColumns = ["id"],
            childColumns = ["petId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class SurpriseEntity(
    @PrimaryKey val petId: Long,
    /** When the player was last with this pet, to the minute. */
    val lastSeenAt: Instant,
    /** Name of the [com.pocketpets.app.domain.behavior.Surprise] nobody has sorted out yet, or null. */
    val waiting: String? = null,
    /** Name of the [com.pocketpets.app.domain.park.Find] under the leaf, or null for a sock. */
    val gift: String? = null,
    /** The surprise that came last, sorted out or not. */
    val last: String? = null,
)
