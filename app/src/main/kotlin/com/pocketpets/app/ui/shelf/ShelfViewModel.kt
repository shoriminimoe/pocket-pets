package com.pocketpets.app.ui.shelf

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocketpets.app.data.db.FindDao
import com.pocketpets.app.data.repo.CollectionRepo
import com.pocketpets.app.data.repo.FoundItem
import com.pocketpets.app.domain.park.Find
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the pet [petId] has found, on its shelf and in its cabinet. */
data class Treasures(
    val petId: Long? = null,
    val items: List<FoundItem> = emptyList(),
) {
    /** What stands on each place of [id]'s shelf. Nothing if these belong to another pet, which can be for a moment after a switch. */
    fun shelfOf(id: Long?): List<Find?> = List(FindDao.SHELF_PLACES) { slot -> items.firstOrNull { it.shelf == slot && petId == id }?.find }
}

/** The treasures of the current pet, whose id is in [current]. */
class ShelfViewModel(
    private val collection: CollectionRepo,
    current: Flow<Long?>,
    externalScope: CoroutineScope? = null,
) : ViewModel() {
    private val scope = externalScope ?: viewModelScope

    @OptIn(ExperimentalCoroutinesApi::class)
    val treasures: StateFlow<Treasures> =
        current
            .distinctUntilChanged()
            .flatMapLatest { id -> if (id == null) flowOf(Treasures()) else treasuresOf(id) }
            .stateIn(scope, SharingStarted.WhileSubscribed(KEEP_MS), Treasures())

    /** Clears the shelf at once if another pet's things are on it, but not when the same pet is only shown again. */
    private fun treasuresOf(id: Long): Flow<Treasures> =
        collection
            .observe(id)
            .map { Treasures(id, it) }
            .onStart { if (treasures.value.petId != id) emit(Treasures(id)) }

    fun put(
        find: Find,
        slot: Int,
    ) {
        val petId = treasures.value.petId ?: return
        scope.launch { collection.putOnShelf(petId, find, slot) }
    }

    fun takeOff(find: Find) {
        val petId = treasures.value.petId ?: return
        scope.launch { collection.takeOffShelf(petId, find) }
    }

    private companion object {
        const val KEEP_MS = 5_000L
    }
}
