package com.pocketpets.app.testing

import com.pocketpets.app.data.repo.CollectionRepo
import com.pocketpets.app.data.repo.FoundItem
import com.pocketpets.app.domain.park.Find
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

/** Has the [items] it is given for each pet, and notes in [calls] what it was asked to do. */
class FakeCollection(
    val calls: MutableList<String> = mutableListOf(),
) : CollectionRepo {
    val items = MutableStateFlow(emptyMap<Long, List<FoundItem>>())

    override fun observe(petId: Long) = items.map { it[petId].orEmpty() }.distinctUntilChanged()

    override suspend fun owned(petId: Long) =
        items.value[petId]
            .orEmpty()
            .map { it.find }
            .toSet()

    override suspend fun carry(
        petId: Long,
        find: Find,
    ) {
        calls += "carry:$petId:$find"
    }

    override suspend fun putOnShelf(
        petId: Long,
        find: Find,
        slot: Int,
    ) {
        calls += "put:$petId:$find:$slot"
    }

    override suspend fun takeOffShelf(
        petId: Long,
        find: Find,
    ) {
        calls += "off:$petId:$find"
    }

    override suspend fun settle() {
        calls += "settle"
    }
}
