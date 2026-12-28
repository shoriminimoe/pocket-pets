package com.pocketpets.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import kotlin.time.Instant

@Dao
interface FindDao {
    @Query("SELECT * FROM finds WHERE petId = :petId")
    fun observe(petId: Long): Flow<List<FindEntity>>

    @Query("SELECT find FROM finds WHERE petId = :petId")
    suspend fun names(petId: Long): List<String>

    @Query("SELECT EXISTS (SELECT 1 FROM pets WHERE id = :petId)")
    suspend fun hasPet(petId: Long): Boolean

    /** Keeps an older record of the same find. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(find: FindEntity)

    @Query("SELECT shelf FROM finds WHERE petId = :petId AND shelf IS NOT NULL")
    suspend fun takenPlaces(petId: Long): List<Int>

    @Query("UPDATE finds SET shelf = NULL WHERE petId = :petId AND shelf = :slot")
    suspend fun clearPlace(
        petId: Long,
        slot: Int,
    )

    @Query("UPDATE finds SET shelf = :slot WHERE petId = :petId AND find = :find")
    suspend fun setPlace(
        petId: Long,
        find: String,
        slot: Int?,
    )

    /** Whatever stood there goes back to the cabinet. */
    @Transaction
    suspend fun putOnShelf(
        petId: Long,
        find: String,
        slot: Int,
    ) {
        clearPlace(petId, slot)
        setPlace(petId, find, slot)
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertCarried(find: CarriedFindEntity)

    /** Does nothing for a pet that is gone. */
    @Transaction
    suspend fun carry(
        petId: Long,
        find: String,
    ) {
        if (hasPet(petId)) insertCarried(CarriedFindEntity(petId, find))
    }

    @Query("SELECT * FROM carried_find")
    suspend fun carried(): List<CarriedFindEntity>

    @Query("DELETE FROM carried_find WHERE petId = :petId")
    suspend fun dropCarried(petId: Long)

    /** Gives a find to a pet, on its shelf if there is room. Does nothing for a pet that is gone. */
    @Transaction
    suspend fun add(
        petId: Long,
        find: String,
        at: Instant,
    ) {
        if (!hasPet(petId)) return
        val taken = takenPlaces(petId)
        insert(FindEntity(petId, find, at, shelf = (0 until SHELF_PLACES).firstOrNull { it !in taken }))
    }

    /** [add]s what a cat was carrying. It has nothing in its mouth after that. */
    @Transaction
    suspend fun bringHome(
        petId: Long,
        find: String,
        at: Instant,
    ) {
        add(petId, find, at)
        dropCarried(petId)
    }

    /** Brings home what was being carried when the app was closed, if anything. */
    @Transaction
    suspend fun settle(at: Instant) {
        for (it in carried()) bringHome(it.petId, it.find, at)
    }

    companion object {
        const val SHELF_PLACES = 4
    }
}
