package com.pocketpets.app.testing

import com.pocketpets.app.data.repo.CollectionRepo
import com.pocketpets.app.data.repo.FoundItem
import com.pocketpets.app.domain.park.Find
import kotlinx.coroutines.flow.MutableStateFlow

/** Has the [items] it is given, and notes in [calls] what it was asked to do. */
class FakeCollection(
    val calls: MutableList<String> = mutableListOf(),
) : CollectionRepo {
    val items = MutableStateFlow(emptyList<FoundItem>())

    override fun observe() = items

    override suspend fun owned() = items.value.map { it.find }.toSet()

    override suspend fun carry(
        petId: Long,
        find: Find,
    ) {
        calls += "carry:$petId:$find"
    }

    override suspend fun putOnShelf(
        find: Find,
        slot: Int,
    ) {
        calls += "put:$find:$slot"
    }

    override suspend fun takeOffShelf(find: Find) {
        calls += "off:$find"
    }

    override suspend fun settle() {
        calls += "settle"
    }
}
