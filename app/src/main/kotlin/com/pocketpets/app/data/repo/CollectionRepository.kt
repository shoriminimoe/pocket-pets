package com.pocketpets.app.data.repo

import com.pocketpets.app.data.db.AppDatabase
import com.pocketpets.app.domain.park.Find
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.time.Clock
import kotlin.time.Instant

/** A pet's treasure that is at home now, on [shelf] place 0 to 3 or in the cabinet. */
data class FoundItem(
    val find: Find,
    val foundAt: Instant,
    val shelf: Int?,
)

/** What each pet has found. A walk adds to it through [PetRepo.walk], and a gift through [PetRepo.sortOut]. */
interface CollectionRepo {
    fun observe(petId: Long): Flow<List<FoundItem>>

    suspend fun owned(petId: Long): Set<Find>

    /** Notes what the cat has in its mouth, in case the app is closed before it gets home. */
    suspend fun carry(
        petId: Long,
        find: Find,
    )

    /** Whatever stood on place [slot] of this pet's shelf goes back to the cabinet. */
    suspend fun putOnShelf(
        petId: Long,
        find: Find,
        slot: Int,
    )

    suspend fun takeOffShelf(
        petId: Long,
        find: Find,
    )

    /** Brings home what was being carried when the app was closed. Never call this during a walk. */
    suspend fun settle()
}

class CollectionRepository(
    db: AppDatabase,
    private val clock: Clock,
) : CollectionRepo {
    private val dao = db.findDao()

    override fun observe(petId: Long): Flow<List<FoundItem>> =
        dao.observe(petId).map { finds ->
            finds.mapNotNull { f -> findNamed(f.find)?.let { FoundItem(it, f.foundAt, f.shelf) } }
        }

    override suspend fun owned(petId: Long): Set<Find> = dao.names(petId).mapNotNull(::findNamed).toSet()

    override suspend fun carry(
        petId: Long,
        find: Find,
    ) = dao.carry(petId, find.name)

    override suspend fun putOnShelf(
        petId: Long,
        find: Find,
        slot: Int,
    ) = dao.putOnShelf(petId, find.name, slot)

    override suspend fun takeOffShelf(
        petId: Long,
        find: Find,
    ) = dao.setPlace(petId, find.name, null)

    override suspend fun settle() = dao.settle(clock.now())

    private fun findNamed(name: String): Find? = Find.entries.firstOrNull { it.name == name }
}
