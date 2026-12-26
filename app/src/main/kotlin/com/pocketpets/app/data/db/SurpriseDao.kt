package com.pocketpets.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlin.time.Instant

@Dao
interface SurpriseDao {
    @Query("SELECT * FROM surprises WHERE petId = :petId")
    suspend fun of(petId: Long): SurpriseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun save(surprise: SurpriseEntity)

    @Query("UPDATE surprises SET lastSeenAt = :at WHERE petId = :petId")
    suspend fun seen(
        petId: Long,
        at: Instant,
    )

    /** Nothing is waiting any more. */
    @Query("UPDATE surprises SET waiting = NULL, gift = NULL WHERE petId = :petId")
    suspend fun clear(petId: Long)
}
