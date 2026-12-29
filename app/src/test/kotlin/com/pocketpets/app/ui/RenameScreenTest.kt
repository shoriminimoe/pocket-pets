package com.pocketpets.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextRange
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.ui.select.PetSheet
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Giving a pet another name, from its options. */
class RenameScreenTest : ScreenTest() {
    private var pets by mutableStateOf(
        listOf(
            pet(5),
            pet(40, id = 2, name = "Marmalade", coat = Coat.Calico),
            pet(12, id = 3, name = "Sir Pounce", coat = Coat.GreyTabby),
        ),
    )
    private val renamed = mutableListOf<Pair<Long, String>>()
    private val selected = mutableListOf<Long>()

    private fun inSheet(
        name: String,
        test: () -> Unit,
    ) = render(name, afterStart = test) {
        PetSheet(
            pets,
            stageOf = { GrowthStage.ADULT },
            ageInDays = { 30 },
            onSelect = { selected += it.id },
            onAdopt = {},
            onRename = { pet, name ->
                renamed += pet.id to name
                pets = pets.map { if (it.id == pet.id) it.copy(name = name.trim()) else it }
            },
            onRelease = {},
            onNobodyLeft = {},
        )
    }

    private val SemanticsNode.label
        get() =
            config.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
                ?: config.getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }

    private fun sees(label: String) = nodes().any { it.label?.contains(label) == true }

    private fun button(label: String) = nodes().single { it.label == label && it.config.getOrNull(SemanticsActions.OnClick) != null }

    private fun press(label: String) {
        button(label).config[SemanticsActions.OnClick].action!!()
        idle(100)
    }

    private fun field() = nodes().single { it.config.getOrNull(SemanticsActions.SetText) != null }

    private fun type(name: String) {
        field().config[SemanticsActions.SetText].action!!(AnnotatedString(name))
        idle(100)
    }

    private fun isOff(label: String) = button(label).config.getOrNull(SemanticsProperties.Disabled) != null

    private fun startRenaming(name: String) {
        press("Options for $name")
        press("Rename")
    }

    private fun seesTheOptionsOf(name: String) = sees(name) && sees("Release") && sees("Back")

    @Test fun `every pet has options`() =
        inSheet("rename_list") {
            for (pet in pets) button("Options for ${pet.name}")
            val lines = nodes().flatMap { it.config.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text }
            assertThat(lines).containsAtLeast("Sir Pounce", "Adult grey tabby cat", "30 days old").inOrder()
            assertThat(selected).isEmpty()
        }

    @Test fun `the page starts with the name the pet has, ready to type`() =
        inSheet("rename") {
            startRenaming("Marmalade")
            assertThat(sees("Your pets")).isFalse()
            assertThat(sees("Rename Marmalade")).isTrue()
            val field = field().config
            assertThat(field[SemanticsProperties.EditableText].text).isEqualTo("Marmalade")
            assertThat(field[SemanticsProperties.TextSelectionRange]).isEqualTo(TextRange("Marmalade".length))
            assertThat(field[SemanticsProperties.Focused]).isTrue()
            assertThat(isOff("Save")).isFalse()
        }

    @Test fun `saving goes back to the options, with the new name`() =
        inSheet("rename_saved") {
            startRenaming("Marmalade")
            type("Pepper")
            press("Save")
            assertThat(renamed).containsExactly(2L to "Pepper")
            assertThat(seesTheOptionsOf("Pepper")).isTrue()
            assertThat(selected).isEmpty()
        }

    @Test fun `done on the keyboard saves too`() =
        inSheet("rename_done") {
            startRenaming("Biscuit")
            type("Pepper")
            field().config[SemanticsActions.OnImeAction].action!!()
            idle(100)
            assertThat(renamed).containsExactly(1L to "Pepper")
            assertThat(seesTheOptionsOf("Pepper")).isTrue()
        }

    @Test fun `never mind and back change nothing, and the next try starts afresh`() =
        inSheet("rename_cancelled") {
            press("Options for Marmalade")
            for (leave in listOf({ press("Never mind") }, { activity.onBackPressedDispatcher.onBackPressed() })) {
                press("Rename")
                type("Pepper")
                leave()
                idle(100)
                assertThat(seesTheOptionsOf("Marmalade")).isTrue()
                assertThat(activity.isFinishing).isFalse()
            }
            press("Rename")
            assertThat(field().config[SemanticsProperties.EditableText].text).isEqualTo("Marmalade")
            assertThat(renamed).isEmpty()
        }

    @Test fun `a pet needs a name of up to 20 characters`() =
        inSheet("rename_too_long") {
            startRenaming("Marmalade")
            for (name in listOf("", "   ", "Marmalade the Magnificent")) {
                type(name)
                assertWithMessage("'$name'").that(isOff("Save")).isTrue()
                field().config[SemanticsActions.OnImeAction].action!!()
                idle(100)
                assertThat(sees("Never mind")).isTrue()
            }
            assertThat(renamed).isEmpty()
        }

    private fun bigEnough(vararg labels: String) {
        val density = activity.resources.displayMetrics.density
        for (label in labels) {
            val size = button(label).size
            assertWithMessage(label).that(size.width / density).isAtLeast(47.9f)
            assertWithMessage(label).that(size.height / density).isAtLeast(47.9f)
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun `the list on a small phone with large text`() {
        RuntimeEnvironment.setFontScale(1.5f)
        inSheet("rename_list_small") { bigEnough("Options for Biscuit", "Options for Marmalade", "Options for Sir Pounce") }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun `the page on a small phone with large text`() {
        RuntimeEnvironment.setFontScale(1.5f)
        inSheet("rename_small") {
            startRenaming("Sir Pounce")
            bigEnough("Save", "Never mind")
        }
    }
}
