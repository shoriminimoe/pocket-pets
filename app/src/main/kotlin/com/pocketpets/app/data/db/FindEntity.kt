package com.pocketpets.app.data.db

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.PrimaryKey
import kotlin.time.Instant

/** Something a pet brought home from the park. All pets share these. */
@Entity(tableName = "finds")
data class FindEntity(
    /** Name of a [com.pocketpets.app.domain.park.Find], maybe one that only a newer version of the app knows. */
    @PrimaryKey val find: String,
    val petId: Long,
    val foundAt: Instant,
    /** Its place on the shelf, or null in the cabinet. */
    val shelf: Int?,
)

/** What the cat has in its mouth on a walk, in case the app doesn't live to see it get home. At most one row. */
@Entity(tableName = "carried_find")
data class CarriedFindEntity(
    val find: String,
    val petId: Long,
    @PrimaryKey val id: Int = 1,
)

/** A find with the name of the pet that found it. */
data class FindWithFinder(
    val find: String,
    val foundAt: Instant,
    val shelf: Int?,
    @ColumnInfo(name = "name") val finder: String?,
)
