package com.pocketpets.app.ui.shelf

import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.data.repo.FoundItem
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.testing.FakeCollection
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.junit.After
import org.junit.Test
import kotlin.time.Instant

class ShelfViewModelTest {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Unconfined)
    private val collection = FakeCollection()
    private val vm = ShelfViewModel(collection, scope)

    init {
        scope.launch { vm.shelf.collect {} }
    }

    @After fun tearDown() = scope.cancel()

    private fun item(
        find: Find,
        shelf: Int?,
    ) = FoundItem(find, "Biscuit", Instant.parse("2026-12-24T12:00:00Z"), shelf)

    @Test fun `an empty shelf has four places`() {
        assertThat(vm.shelf.value).containsExactly(null, null, null, null)
    }

    @Test fun `finds stand in their places, and those in the cabinet don't show`() {
        collection.items.value = listOf(item(Find.Marble, 3), item(Find.Twig, null), item(Find.Acorn, 0))
        assertThat(vm.shelf.value).containsExactly(Find.Acorn, null, null, Find.Marble).inOrder()
    }

    @Test fun `putting something on the shelf and taking it off is saved`() {
        vm.put(Find.Marble, 2)
        vm.takeOff(Find.Acorn)
        assertThat(collection.calls).containsExactly("put:Marble:2", "off:Acorn").inOrder()
    }
}
