package com.pocketpets.app.ui.shelf

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsConfiguration
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.data.repo.FoundItem
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.ui.ScreenTest
import kotlinx.datetime.TimeZone
import org.junit.Test
import org.robolectric.annotation.Config
import kotlin.time.Instant

class CabinetTest : ScreenTest() {
    private val christmasEve = Instant.parse("2026-12-24T23:30:00Z")
    private val changes = mutableListOf<String>()

    private fun item(
        find: Find,
        shelf: Int? = null,
        finder: String = "Biscuit",
    ) = FoundItem(find, finder, christmasEve, shelf)

    private val some = listOf(item(Find.Acorn, 0), item(Find.Marble), item(Find.StarStone, 1), item(Find.Twig))
    private val shelfFull = some.take(3) + item(Find.Twig, 2) + item(Find.Ribbon, 3)

    private fun cabinet(
        name: String,
        items: List<FoundItem>,
        afterStart: () -> Unit = {},
    ) = render(name, afterStart) {
        Cabinet(
            items,
            TimeZone.UTC,
            onPut = { find, slot -> changes += "put $find on $slot" },
            onTakeOff = { changes += "take off $it" },
        )
    }

    private val SemanticsConfiguration.label
        get() =
            getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
                ?: getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }

    private fun labels() = semantics().mapNotNull { it.label }

    private fun click(label: String) {
        val node = semantics().first { it.label == label && it.getOrNull(SemanticsActions.OnClick) != null }
        checkNotNull(node.getOrNull(SemanticsActions.OnClick)?.action).invoke()
        idle(100)
    }

    @Test fun `a line says who found something, and when`() {
        assertThat(foundLine(item(Find.Marble), TimeZone.UTC)).isEqualTo("Blue marble. Biscuit found it on 24 December.")
        assertThat(foundLine(item(Find.Marble), TimeZone.of("Europe/Berlin"))).isEqualTo("Blue marble. Biscuit found it on 25 December.")
    }

    @Test fun `without a finder it only says when`() {
        assertThat(foundLine(item(Find.Twig, finder = ""), TimeZone.UTC)).isEqualTo("Twig. Found on 24 December.")
    }

    @Test fun `what is missing keeps its name to itself`() =
        cabinet("cabinet_empty", emptyList()) {
            assertThat(labels().count { it == "Not found yet" }).isEqualTo(Find.entries.size)
            for (find in Find.entries) assertThat(labels().none { find.label in it.lowercase() }).isTrue()
            assertThat(labels()).contains("0 of 21 found")
        }

    @Test fun `putting something on the shelf uses the first free place`() {
        cabinet("cabinet_some", some) {
            click("Blue marble")
            assertThat(labels()).contains("Blue marble. Biscuit found it on 24 December.")
            click("Put on the shelf")
        }
        assertThat(changes).containsExactly("put Marble on 2")
    }

    @Test fun `with a full shelf something has to make room`() {
        cabinet("cabinet_choose", shelfFull) {
            click("Blue marble")
            click("Put on the shelf")
            assertThat(changes).isEmpty()
            assertThat(labels()).contains("Which one makes room?")
        }
        cabinet("cabinet_chosen", shelfFull) {
            click("Blue marble")
            click("Put on the shelf")
            click("Swap with twig")
            assertThat(labels()).doesNotContain("Which one makes room?")
        }
        assertThat(changes).containsExactly("put Marble on 2")
    }

    @Test fun `something on the shelf can go back`() {
        cabinet("cabinet_on_shelf", some) {
            click("Star stone")
            assertThat(labels()).doesNotContain("Put on the shelf")
            click("Take off the shelf")
        }
        assertThat(changes).containsExactly("take off StarStone")
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun `the cabinet in landscape`() = cabinet("cabinet_landscape", some) { click("Acorn") }
}
