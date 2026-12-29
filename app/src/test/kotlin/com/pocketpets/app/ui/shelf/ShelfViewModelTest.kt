package com.pocketpets.app.ui.shelf

import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.data.repo.FoundItem
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.testing.FakeCollection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Test
import kotlin.time.Instant

class ShelfViewModelTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val collection = FakeCollection()
    private val current = MutableStateFlow<Long?>(1)
    private val vm = ShelfViewModel(collection, current, scope)
    private val seen = mutableListOf<Treasures>()

    init {
        scope.launch { vm.treasures.collect { seen += it } }
    }

    @After fun tearDown() = scope.cancel()

    private fun item(
        find: Find,
        shelf: Int?,
    ) = FoundItem(find, Instant.parse("2026-12-24T12:00:00Z"), shelf)

    @Test fun `an empty shelf has four places`() {
        assertThat(vm.treasures.value.shelfOf(1)).containsExactly(null, null, null, null)
    }

    @Test fun `finds stand in their places, and those in the cabinet don't show`() {
        collection.items.value = mapOf(1L to listOf(item(Find.Marble, 3), item(Find.Twig, null), item(Find.Acorn, 0)))
        assertThat(vm.treasures.value.shelfOf(1)).containsExactly(Find.Acorn, null, null, Find.Marble).inOrder()
    }

    @Test fun `another pet in the room doesn't get to see them`() {
        collection.items.value = mapOf(1L to listOf(item(Find.Marble, 3)))
        assertThat(vm.treasures.value.shelfOf(2)).containsExactly(null, null, null, null)
        assertThat(vm.treasures.value.shelfOf(null)).containsExactly(null, null, null, null)
    }

    @Test fun `a switch shows the treasures of the new pet, and never those of the old one as its own`() {
        val marble = listOf(item(Find.Marble, 3))
        val acorn = listOf(item(Find.Acorn, 0))
        collection.items.value = mapOf(1L to marble, 2L to acorn)
        current.value = 2
        assertThat(vm.treasures.value).isEqualTo(Treasures(2, acorn))
        current.value = null
        assertThat(vm.treasures.value).isEqualTo(Treasures())
        assertThat(seen.filter { it.items == marble }.map { it.petId }.toSet()).containsExactly(1L)
        assertThat(seen.filter { it.items == acorn }.map { it.petId }.toSet()).containsExactly(2L)
    }

    @Test fun `putting something on the shelf and taking it off is saved for the pet it belongs to`() {
        vm.put(Find.Marble, 2)
        current.value = 2
        vm.takeOff(Find.Acorn)
        assertThat(collection.calls).containsExactly("put:1:Marble:2", "off:2:Acorn").inOrder()
    }
}
