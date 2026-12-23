package com.pocketpets.app.data.repo

import com.pocketpets.app.data.db.AppDatabase
import com.pocketpets.app.data.db.CarriedFindEntity
import com.pocketpets.app.domain.park.Find
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlin.time.Clock
import kotlin.time.Instant

/** Something from the park that is at home now, on [shelf] place 0 to 3 or in the cabinet. */
data class FoundItem(
    val find: Find,
    val finder: String,
    val foundAt: Instant,
    val shelf: Int?,
)

/** What all the pets have found together. A walk adds to it through [PetRepo.walk]. */
interface CollectionRepo {
    fun observe(): Flow<List<FoundItem>>

    suspend fun owned(): Set<Find>

    /** Notes what the cat has in its mouth, in case the app is closed before it gets home. */
    suspend fun carry(
        petId: Long,
        find: Find,
    )

    /** Whatever stood on place [slot] goes back to the cabinet. */
    suspend fun putOnShelf(
        find: Find,
        slot: Int,
    )

    suspend fun takeOffShelf(find: Find)

    /** Brings home what was being carried when the app was closed. Never call this during a walk. */
    suspend fun settle()
}

class CollectionRepository(
    db: AppDatabase,
    private val clock: Clock,
) : CollectionRepo {
    private val dao = db.findDao()

    override fun observe(): Flow<List<FoundItem>> =
        dao.observe().map { finds ->
            finds.mapNotNull { f -> findNamed(f.find)?.let { FoundItem(it, f.finder.orEmpty(), f.foundAt, f.shelf) } }
        }

    override suspend fun owned(): Set<Find> = dao.names().mapNotNull(::findNamed).toSet()

    override suspend fun carry(
        petId: Long,
        find: Find,
    ) = dao.carry(CarriedFindEntity(find.name, petId))

    override suspend fun putOnShelf(
        find: Find,
        slot: Int,
    ) = dao.putOnShelf(find.name, slot)

    override suspend fun takeOffShelf(find: Find) = dao.setPlace(find.name, null)

    override suspend fun settle() = dao.settle(clock.now())

    private fun findNamed(name: String): Find? = Find.entries.firstOrNull { it.name == name }
}
