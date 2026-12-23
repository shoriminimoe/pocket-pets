package com.pocketpets.app.ui

import android.os.Handler
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsConfiguration
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.data.repo.FoundItem
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.domain.park.ParkMap
import com.pocketpets.app.domain.park.Spot
import com.pocketpets.app.domain.park.Walk
import com.pocketpets.app.domain.park.WalkResult
import com.pocketpets.app.domain.park.WalkRules
import com.pocketpets.app.domain.park.WalkState
import com.pocketpets.app.domain.speech.CatSpeech
import com.pocketpets.app.sound.Sound
import com.pocketpets.app.testing.FakeCollection
import com.pocketpets.app.ui.inventory.DpRect
import com.pocketpets.app.ui.park.ParkLayout
import com.pocketpets.app.ui.park.ParkScreen
import com.pocketpets.app.ui.park.ParkViewModel
import com.pocketpets.app.ui.pet.ArtPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.datetime.TimeZone
import org.junit.Test
import org.robolectric.annotation.Config
import kotlin.random.Random

class ParkScreenTest : ScreenTest() {
    private val layout = ParkLayout(180, 400, 6 / 2.625f)
    private val homes = mutableListOf<WalkResult?>()
    private val heard = mutableListOf<Sound>()

    private fun park(
        name: String,
        owned: Set<Find> = emptySet(),
        afterStart: (ParkViewModel) -> Unit = {},
    ) {
        val scope = CoroutineScope(SupervisorJob() + Handler(Looper.getMainLooper()).asCoroutineDispatcher())
        val collection = FakeCollection()
        collection.items.value = owned.map { FoundItem(it, "Biscuit", noon, null) }
        val vm =
            ParkViewModel(
                1,
                FakeRepo(pet(30)),
                collection,
                looperClock,
                TimeZone.UTC,
                CatSpeech,
                SavedStateHandle(),
                scope,
                Random(5),
                scope,
            )
        try {
            render(name, afterStart = { afterStart(vm) }) {
                ParkScreen(vm, onHome = { homes += it }, sounds = { heard += it.sound })
            }
        } finally {
            scope.cancel()
        }
    }

    private val ParkViewModel.walk: Walk get() = checkNotNull(engine.current.value)

    private fun middleOf(
        target: DpRect,
        view: Int = 0,
    ) = ArtPoint(
        ((target.left + target.right) / 2 / layout.dpPerArt).toInt() - view,
        ((target.top + target.bottom) / 2 / layout.dpPerArt).toInt(),
    )

    private fun middleOf(
        spot: Spot,
        view: Int = 0,
    ) = middleOf(layout.targets.getValue(spot), view)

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

    /** A cat by the bench that has just found a marble, with a feather already. */
    private fun choosing() =
        WalkRules.start(1, setOf(Find.Twig), Random(1)).copy(
            at = ParkMap.stand.getValue(Spot.Bench),
            state = WalkState.Choosing,
            target = Spot.Bench,
            searched = setOf(Spot.Bush, Spot.Bench),
            carrying = Find.Feather,
            offered = Find.Marble,
        )

    @Test fun `setting off`() =
        park("park_hud") { vm ->
            assertThat(labels()).contains("6 searches left")
            assertThat(vm.walk.state).isEqualTo(WalkState.Waiting)
        }

    @Test fun `tapping a place sends the cat there`() =
        park("park_tapped") { vm ->
            tap(middleOf(Spot.Bush))
            assertThat(vm.walk.target).isEqualTo(Spot.Bush)
            idle(500)
            assertThat(vm.walk.at).isNotEqualTo(ParkMap.GATE)
        }

    @Test fun `tapping the gate sends it home, and that is told once`() {
        park("park_gate_tapped") { vm ->
            tap(middleOf(layout.gateTarget))
            assertThat(vm.walk.state).isEqualTo(WalkState.Home)
        }
        assertThat(homes).containsExactly(WalkResult(1, 0, null))
    }

    @Test fun `so does the home button`() =
        park("park_home_button") { vm ->
            vm.engine.start(vm.walk.copy(at = ParkMap.stand.getValue(Spot.Log)))
            idle(50)
            click("Go home")
            assertThat(vm.walk.state).isEqualTo(WalkState.GoingHome)
        }

    @Test fun `swiping looks around, and the view returns when the cat walks`() =
        park("park_swiped") { vm ->
            drag(ArtPoint(150, 300), ArtPoint(20, 300))
            val view = checkNotNull((90..130).firstOrNull { labelAt(middleOf(Spot.Bench, it)) == "Bench" })
            tap(middleOf(Spot.Bench, view))
            assertThat(vm.walk.target).isEqualTo(Spot.Bench)
            idle(600)
            tap(middleOf(Spot.Bush, layout.viewFor(vm.walk.at)))
            assertThat(vm.walk.target).isEqualTo(Spot.Bush)
            vm.dismissPhrase()
            idle(500)
            tap(middleOf(layout.gateTarget, layout.viewFor(vm.walk.at)))
            assertThat(vm.walk.state).isAnyOf(WalkState.GoingHome, WalkState.Home)
        }

    /** What a finger would hit here. */
    private fun labelAt(at: ArtPoint): String? =
        nodes()
            .lastOrNull { node ->
                node.config.getOrNull(SemanticsActions.OnClick) != null &&
                    node.boundsInRoot.contains(
                        androidx.compose.ui.geometry
                            .Offset(at.x * artScale, at.y * artScale),
                    )
            }?.config
            ?.label

    @Test fun `places say what can be seen, and nothing more`() =
        park("park_labels") { vm ->
            val walk = vm.walk
            vm.engine.start(walk.copy(at = ParkMap.stand.getValue(Spot.Log), searched = setOf(Spot.Log)))
            idle(200)
            assertThat(labels()).containsAtLeast("Log, searched", "5 searches left")
            val stirring = mutableSetOf<String>()
            repeat(120) {
                idle(100)
                stirring += labels().filter { ", rustling" in it }
            }
            assertThat(stirring).isNotEmpty()
            assertThat(stirring.size).isAtMost(4)
            for (find in Find.entries) assertThat(labels().none { find.label in it.lowercase() }).isTrue()
        }

    @Test fun `the card offers to keep or to swap`() {
        for ((button, kept) in mapOf("Keep the feather" to Find.Feather, "Swap for the blue marble" to Find.Marble)) {
            park("park_card", owned = setOf(Find.Feather)) { vm ->
                vm.engine.start(choosing())
                idle(300)
                assertThat(labels()).containsAtLeast("Biscuit can only carry one", "New", "Already at home")
                click(button)
                assertWithMessage(button).that(vm.walk.carrying).isEqualTo(kept)
                assertThat(vm.walk.state).isEqualTo(WalkState.Waiting)
                assertThat(labels()).doesNotContain(button)
            }
        }
        assertThat(heard).contains(Sound.Pickup)
    }

    @Test fun `a tap beside the card does nothing`() =
        park("park_card_open") { vm ->
            vm.engine.start(choosing())
            idle(300)
            tap(middleOf(Spot.Flowers, layout.viewFor(vm.walk.at)))
            tap(ArtPoint(90, 60))
            assertThat(vm.walk.state).isEqualTo(WalkState.Choosing)
        }

    @Test fun `half an eggshell reads well on the card`() =
        park("park_card_owned", owned = setOf(Find.Eggshell, Find.Clover)) { vm ->
            vm.engine.start(choosing().copy(carrying = Find.Clover, offered = Find.Eggshell))
            idle(300)
            assertThat(labels()).containsAtLeast("Keep the four-leaf clover", "Swap for the half eggshell")
        }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun `the card in landscape`() = park("park_card_landscape") { vm -> vm.engine.start(choosing()) }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun `the card on a small phone`() = park("park_card_small") { vm -> vm.engine.start(choosing()) }
}
