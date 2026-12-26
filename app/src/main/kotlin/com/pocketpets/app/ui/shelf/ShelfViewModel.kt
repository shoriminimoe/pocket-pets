package com.pocketpets.app.ui.shelf

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.pocketpets.app.data.db.FindDao
import com.pocketpets.app.data.repo.CollectionRepo
import com.pocketpets.app.data.repo.FoundItem
import com.pocketpets.app.domain.park.Find
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What the cats have found, on the shelf and in the cabinet. */
class ShelfViewModel(
    private val collection: CollectionRepo,
    externalScope: CoroutineScope? = null,
) : ViewModel() {
    private val scope = externalScope ?: viewModelScope

    val items: StateFlow<List<FoundItem>> =
        collection.observe().stateIn(scope, SharingStarted.WhileSubscribed(KEEP_MS), emptyList())

    /** What stands on each place of the shelf. */
    val shelf: StateFlow<List<Find?>> =
        items.map(::placed).stateIn(scope, SharingStarted.WhileSubscribed(KEEP_MS), placed(emptyList()))

    fun put(
        find: Find,
        slot: Int,
    ) {
        scope.launch { collection.putOnShelf(find, slot) }
    }

    fun takeOff(find: Find) {
        scope.launch { collection.takeOffShelf(find) }
    }

    private fun placed(items: List<FoundItem>) = List(FindDao.SHELF_PLACES) { slot -> items.firstOrNull { it.shelf == slot }?.find }

    private companion object {
        const val KEEP_MS = 5_000L
    }
}
