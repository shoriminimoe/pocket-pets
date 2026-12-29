package com.pocketpets.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface PetDao {
    @Query("SELECT * FROM pets ORDER BY id ASC")
    fun observeAll(): Flow<List<PetEntity>>

    @Query("SELECT * FROM pets WHERE isActive = 1 LIMIT 1")
    fun observeActive(): Flow<PetEntity?>

    @Query("SELECT * FROM pets WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): PetEntity?

    @Insert(onConflict = OnConflictStrategy.ABORT)
    suspend fun insert(pet: PetEntity): Long

    @Update(entity = PetEntity::class)
    suspend fun updateCare(update: PetCareUpdate)

    @Query("UPDATE pets SET name = :name WHERE id = :id")
    suspend fun rename(
        id: Long,
        name: String,
    )

    /** What belongs to it in other tables goes too, except its care events. */
    @Query("DELETE FROM pets WHERE id = :id")
    suspend fun delete(id: Long)

    @Query("SELECT MIN(id) FROM pets")
    suspend fun firstId(): Long?

    @Query("UPDATE pets SET isActive = 0")
    suspend fun clearActiveFlag()

    @Query("UPDATE pets SET isActive = 1 WHERE id = :id")
    suspend fun setActive(id: Long)

    /** Returns false for an unknown [id], and changes nothing, or no pet would be active any more. */
    @Transaction
    suspend fun setActiveExclusive(id: Long): Boolean {
        if (getById(id) == null) return false
        clearActiveFlag()
        setActive(id)
        return true
    }
}
