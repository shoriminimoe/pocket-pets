package com.pocketpets.app.ui

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.ui.select.PetSheet
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

/** Letting a pet go, from its options. */
class ReleaseScreenTest : ScreenTest() {
    private var pets by mutableStateOf(listOf(pet(5), pet(40, id = 2, name = "Marmalade", coat = Coat.Calico)))
    private val released = mutableListOf<Long>()
    private var nobodyLeft = 0

    /** What to do about a release. The database can take a moment. */
    private var onRelease = { id: Long -> pets = pets.filter { it.id != id } }

    private fun inSheet(
        name: String,
        test: () -> Unit,
    ) = render(name, afterStart = test) {
        PetSheet(
            pets,
            stageOf = { GrowthStage.ADULT },
            ageInDays = { 30 },
            onSelect = {},
            onAdopt = {},
            onRename = { _, _ -> },
            onRelease = {
                released += it.id
                onRelease(it.id)
            },
            onNobodyLeft = { nobodyLeft++ },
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

    private fun goBack() {
        activity.onBackPressedDispatcher.onBackPressed()
        idle(100)
        assertThat(activity.isFinishing).isFalse()
    }

    private fun seesTheList() = sees("Your pets") && sees("Adopt new pet")

    private fun seesTheOptions() = sees("Marmalade") && sees("Rename") && sees("Release") && sees("Back")

    @Test fun `the options lead back to the list`() =
        inSheet("release_options") {
            for (leave in listOf({ press("Back") }, ::goBack)) {
                press("Options for Marmalade")
                assertThat(seesTheOptions()).isTrue()
                assertThat(seesTheList()).isFalse()
                leave()
                assertThat(seesTheList()).isTrue()
            }
            press("Options for Marmalade")
        }

    @Test fun `it asks first, and keeping the pet changes nothing`() =
        inSheet("release_ask") {
            press("Options for Marmalade")
            for (keep in listOf({ press("Keep Marmalade") }, ::goBack)) {
                press("Release")
                assertThat(sees("Release Marmalade?")).isTrue()
                assertThat(sees("can't be undone")).isTrue()
                keep()
                assertThat(seesTheOptions()).isTrue()
            }
            assertThat(released).isEmpty()
            press("Release")
        }

    @Test fun `a goodbye says where the pet lives now, and then comes the list without it`() {
        for ((i, leave) in listOf({ press("Wave goodbye") }, ::goBack).withIndex()) {
            released.clear()
            pets = listOf(pet(5), pet(40, id = 2, name = "Marmalade", coat = Coat.Calico))
            inSheet("release_goodbye_$i") {
                press("Options for Marmalade")
                press("Release")
                press("Release")
                assertThat(released).containsExactly(2L)
                assertThat(sees("Goodbye, Marmalade!")).isTrue()
                assertThat(nodes().count { it.label?.startsWith("Marmalade ") == true }).isEqualTo(1)
                leave()
                assertThat(seesTheList()).isTrue()
                assertThat(sees("Biscuit")).isTrue()
                assertThat(sees("Marmalade")).isFalse()
                assertThat(nobodyLeft).isEqualTo(0)
            }
        }
    }

    @Test fun `a slow database doesn't bring the pet back to the list`() {
        onRelease = {}
        inSheet("release_slow") {
            press("Options for Marmalade")
            press("Release")
            press("Release")
            press("Wave goodbye")
            assertThat(seesTheList()).isTrue()
            assertThat(sees("Marmalade")).isFalse()
        }
    }

    @Test fun `after the last pet there is no list`() {
        pets = pets.drop(1)
        inSheet("release_last") {
            press("Options for Marmalade")
            press("Release")
            press("Release")
            assertThat(nobodyLeft).isEqualTo(0)
            assertThat(sees("Goodbye, Marmalade!")).isTrue()
            press("Wave goodbye")
            assertThat(nobodyLeft).isEqualTo(1)
        }
    }

    @Test fun `a list that hasn't been read yet isn't an empty home`() {
        pets = emptyList()
        inSheet("release_not_read") { assertThat(nobodyLeft).isEqualTo(0) }
    }

    private fun bigEnough(vararg labels: String) {
        val density = activity.resources.displayMetrics.density
        for (label in labels) {
            val node = button(label)
            assertWithMessage(label).that(node.size.width / density).isAtLeast(47.9f)
            assertWithMessage(label).that(node.size.height / density).isAtLeast(47.9f)
            assertWithMessage("$label on the screen").that(node.boundsInRoot.height / density).isAtLeast(47.9f)
        }
    }

    private val longName = "Sir Pounce-a-lot III"

    private fun small(
        name: String,
        test: () -> Unit,
    ) {
        RuntimeEnvironment.setFontScale(1.5f)
        pets = listOf(pet(5, name = longName))
        inSheet(name, test)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun `the options on a small phone with large text`() =
        small("release_options_small") {
            press("Options for $longName")
            bigEnough("Rename", "Release", "Back")
        }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun `the question on a small phone with large text`() =
        small("release_ask_small") {
            press("Options for $longName")
            press("Release")
            bigEnough("Keep $longName", "Release")
        }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun `the goodbye on a small phone with large text`() =
        small("release_goodbye_small") {
            press("Options for $longName")
            press("Release")
            press("Release")
            bigEnough("Wave goodbye")
        }
}
