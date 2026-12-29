package com.pocketpets.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.Query
import kotlin.time.Instant

@Dao
interface CareEventDao {
    @Insert
    suspend fun insert(event: CareEventEntity)

    /** The worker's `auto_tick` isn't care. */
    @Query("SELECT MAX(at) FROM care_events WHERE petId = :petId AND kind != 'auto_tick'")
    suspend fun lastCareAt(petId: Long): Instant?

    @Query(
        "DELETE FROM care_events WHERE petId = :petId AND id NOT IN " +
            "(SELECT id FROM care_events WHERE petId = :petId ORDER BY id DESC LIMIT 100)",
    )
    suspend fun pruneToLast100(petId: Long)

    @Query("DELETE FROM care_events WHERE petId = :petId")
    suspend fun deleteAll(petId: Long)
}
