package com.pocketpets.app.ui

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsNode
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.sound.SoundCue
import com.pocketpets.app.sound.SoundCues
import com.pocketpets.app.ui.adopt.AdoptPetScreen
import com.pocketpets.app.ui.adopt.AdoptViewModel
import com.pocketpets.app.ui.pet.ArtPoint
import com.pocketpets.app.ui.pixel.LocalClickSound
import org.junit.Test
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import kotlin.random.Random

/** Picking a kitten and giving it a name. */
class AdoptScreenTest : ScreenTest() {
    private val repo = FakeRepo(pet(0))
    private val vm = AdoptViewModel(repo, Random(3))
    private val heard = mutableListOf<SoundCue>()
    private val done = mutableListOf<Long>()

    private fun adopting(
        name: String,
        test: () -> Unit = {},
    ) = render(name, afterStart = test) {
        CompositionLocalProvider(LocalClickSound provides {}) {
            AdoptPetScreen(vm, onAdopt = { done += it }, sounds = { heard += it })
        }
    }

    private fun kittens(): List<SemanticsNode> = nodes().filter { it.config.getOrNull(SemanticsProperties.Role) == Role.RadioButton }

    private val SemanticsNode.label get() = config.getOrNull(SemanticsProperties.ContentDescription)?.single()

    private fun texts() = semantics().flatMap { it.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text }

    private fun button(text: String) =
        nodes().single { node ->
            node.config.getOrNull(SemanticsProperties.Role) == Role.Button &&
                node.config
                    .getOrNull(SemanticsProperties.Text)
                    ?.any { it.text == text } == true
        }

    private fun press(text: String) {
        checkNotNull(button(text).config.getOrNull(SemanticsActions.OnClick)?.action) { "$text is off" }()
        idle(100)
    }

    private fun isOff(text: String) = button(text).config.getOrNull(SemanticsProperties.Disabled) != null

    private fun tap(node: SemanticsNode) =
        node.boundsInRoot.center.let { tap(ArtPoint((it.x / artScale).toInt(), (it.y / artScale).toInt())) }

    @Test fun `three kittens wait to be picked`() =
        adopting("adopt") {
            val litter = vm.state.value.litter
            assertThat(litter).hasSize(3)
            assertThat(kittens().map { it.label }).isEqualTo(litter.map { "${it.label} kitten".replaceFirstChar(Char::uppercase) })
            assertThat(kittens().mapNotNull { it.config.getOrNull(SemanticsProperties.Selected) }).isEqualTo(listOf(false, false, false))
            assertThat(texts()).contains("Three kittens are looking for a home.\nWhich one is yours?")
        }

    @Test fun `the kitten that is tapped is the one that comes home`() =
        adopting("adopt_picked") {
            for (i in 0..2) {
                tap(kittens()[i])
                val coat = vm.state.value.litter[i]
                assertThat(vm.state.value.picked).isEqualTo(coat)
                assertThat(kittens().map { it.config.getOrNull(SemanticsProperties.Selected) }).isEqualTo(List(3) { it == i })
                assertThat(texts()).contains("The ${coat.label} one likes you.\nWhat will you call it?")
            }
            assertThat(heard).isEqualTo(List(3) { SoundCues.answer(GrowthStage.BABY) })
            assertThat(isOff("Adopt")).isTrue()
            vm.setName("Pepper")
            idle(100)
            assertThat(isOff("Adopt")).isFalse()
            press("Adopt")
            assertThat(repo.adopted).containsExactly("Pepper" to vm.state.value.litter[2])
            assertThat(done).containsExactly(1L)
        }

    @Test fun `a name alone is not enough`() =
        adopting("adopt_named") {
            vm.setName("Pepper")
            idle(100)
            assertThat(isOff("Adopt")).isTrue()
        }

    @Test fun `another litter keeps the name but not the pick`() =
        adopting("adopt_another") {
            val first = vm.state.value.litter
            vm.setName("Pepper")
            tap(kittens()[1])
            press("Meet another litter")
            val now = vm.state.value
            assertThat(now.litter.intersect(first.toSet())).isEmpty()
            assertThat(now.picked).isNull()
            assertThat(now.name).isEqualTo("Pepper")
            assertThat(isOff("Adopt")).isTrue()
            assertThat(kittens()).hasSize(3)
        }

    @Test fun `a kitten that isn't there can't be picked`() {
        vm.pick(
            (
                Coat.entries -
                    vm.state.value.litter
                        .toSet()
            ).first(),
        )
        assertThat(vm.state.value.picked).isNull()
    }

    private fun everythingFits() {
        val density = activity.resources.displayMetrics.density
        assertThat(kittens()).hasSize(3)
        for (kitten in kittens()) {
            assertWithMessage("${kitten.label}").that(kitten.size.width / density).isAtLeast(47.9f)
            assertWithMessage("${kitten.label}").that(kitten.size.height / density).isAtLeast(47.9f)
        }
        // They stand in a row without overlapping, and inside the window.
        val edges = kittens().map { it.positionInRoot.x to it.positionInRoot.x + it.size.width }
        for ((a, b) in edges.zipWithNext()) assertThat(b.first).isAtLeast(a.second - 0.5f)
        assertThat(edges.first().first).isAtLeast(0f)
        assertThat(edges.last().second).isAtMost(
            activity.window.decorView.width
                .toFloat(),
        )
        val scrolls = semantics().any { it.getOrNull(SemanticsProperties.VerticalScrollAxisRange) != null }
        assertThat(scrolls).isTrue()
        button("Adopt")
        button("Meet another litter")
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun `adopting in landscape`() =
        adopting("adopt_landscape") {
            vm.pick(vm.state.value.litter[0])
            everythingFits()
        }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun `adopting on a small phone with large text`() {
        RuntimeEnvironment.setFontScale(1.5f)
        adopting("adopt_small") {
            vm.pick(vm.state.value.litter[2])
            everythingFits()
        }
    }
}
