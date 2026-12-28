package com.pocketpets.app.data.db

import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.PrimaryKey
import kotlin.time.Instant

/** Something a pet brought home. It belongs to that pet, and another one can have the same. */
@Entity(
    tableName = "finds",
    primaryKeys = ["petId", "find"],
    foreignKeys = [
        ForeignKey(
            entity = PetEntity::class,
            parentColumns = ["id"],
            childColumns = ["petId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class FindEntity(
    val petId: Long,
    /** Name of a [com.pocketpets.app.domain.park.Find], maybe one that only a newer version of the app knows. */
    val find: String,
    val foundAt: Instant,
    /** Its place on the pet's shelf, or null in the cabinet. */
    val shelf: Int?,
)

/** What a cat has in its mouth on a walk, in case the app doesn't live to see it get home. */
@Entity(
    tableName = "carried_find",
    foreignKeys = [
        ForeignKey(
            entity = PetEntity::class,
            parentColumns = ["id"],
            childColumns = ["petId"],
            onDelete = ForeignKey.CASCADE,
        ),
    ],
)
data class CarriedFindEntity(
    @PrimaryKey val petId: Long,
    val find: String,
)
