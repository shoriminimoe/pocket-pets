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
    @Query("SELECT finds.find, finds.foundAt, finds.shelf, pets.name FROM finds LEFT JOIN pets ON pets.id = finds.petId")
    fun observe(): Flow<List<FindWithFinder>>

    @Query("SELECT find FROM finds")
    suspend fun names(): List<String>

    /** Keeps an older record of the same find. */
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(find: FindEntity)

    @Query("SELECT shelf FROM finds WHERE shelf IS NOT NULL")
    suspend fun takenPlaces(): List<Int>

    @Query("UPDATE finds SET shelf = NULL WHERE shelf = :slot")
    suspend fun clearPlace(slot: Int)

    @Query("UPDATE finds SET shelf = :slot WHERE find = :find")
    suspend fun setPlace(
        find: String,
        slot: Int?,
    )

    /** Whatever stood there goes back to the cabinet. */
    @Transaction
    suspend fun putOnShelf(
        find: String,
        slot: Int,
    ) {
        clearPlace(slot)
        setPlace(find, slot)
    }

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun carry(find: CarriedFindEntity)

    @Query("SELECT * FROM carried_find LIMIT 1")
    suspend fun carried(): CarriedFindEntity?

    @Query("DELETE FROM carried_find")
    suspend fun dropCarried()

    /** Adds a find to the collection, on the shelf if there is room. */
    @Transaction
    suspend fun add(
        find: String,
        petId: Long,
        at: Instant,
    ) {
        val taken = takenPlaces()
        insert(FindEntity(find, petId, at, shelf = (0 until SHELF_PLACES).firstOrNull { it !in taken }))
    }

    /** [add]s what a cat was carrying. It has nothing in its mouth after that. */
    @Transaction
    suspend fun bringHome(
        find: String,
        petId: Long,
        at: Instant,
    ) {
        add(find, petId, at)
        dropCarried()
    }

    /** Brings home what was being carried when the app was closed, if anything. */
    @Transaction
    suspend fun settle(at: Instant) {
        carried()?.let { bringHome(it.find, it.petId, at) }
    }

    companion object {
        const val SHELF_PLACES = 4
    }
}
