package com.pocketpets.app.ui

import android.os.Handler
import android.os.Looper
import android.view.MotionEvent
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsConfiguration
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.lifecycle.SavedStateHandle
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.data.repo.FoundItem
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.domain.park.Fishing
import com.pocketpets.app.domain.park.ParkMap
import com.pocketpets.app.domain.park.Shadow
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
import com.pocketpets.app.ui.sprite.Direction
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
        collection.items.value = mapOf(1L to owned.map { FoundItem(it, noon, null) })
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

    private val shoal = listOf(Shadow(2f, null), Shadow(4f, Find.Koi), Shadow(6f, null))

    /** A cat at the pond, [elapsed] seconds into its go. */
    private fun ParkViewModel.fishAt(
        elapsed: Float,
        carrying: Find? = null,
    ) {
        engine.start(
            walk.copy(
                at = ParkMap.stand.getValue(Spot.Pond),
                state = WalkState.Fishing,
                target = Spot.Pond,
                goes = 1,
                fishing = Fishing(shoal, elapsed),
                carrying = carrying,
                facing = Direction.EAST,
            ),
        )
        dismissPhrase()
        idle(20)
    }

    @Test fun `tapping the pond sends the cat there to fish`() =
        park("pond_tapped") { vm ->
            vm.engine.start(vm.walk.copy(at = ParkMap.stand.getValue(Spot.Bench), distractions = emptyMap()))
            idle(50)
            assertThat(labels()).contains("Pond")
            val nearSide = layout.point(ParkMap.FISHING_SPOT)
            tap(ArtPoint(nearSide.x - layout.viewFor(vm.walk.at), nearSide.y))
            assertThat(vm.walk.target).isEqualTo(Spot.Pond)
            idle(2_000)
            assertThat(vm.walk.state).isEqualTo(WalkState.Fishing)
            assertThat(labels()).contains("5 searches left")
        }

    @Test fun `a touch anywhere swipes at once, and only once`() {
        for (at in listOf(ArtPoint(20, 380), ArtPoint(90, 200), ArtPoint(170, 90))) {
            park("pond_swipe") { vm ->
                vm.fishAt(1.9f)
                touch(MotionEvent.ACTION_DOWN, at)
                assertWithMessage("$at").that(vm.walk.state).isEqualTo(WalkState.Swiping)
                val swiped = vm.walk.fishing?.swipedAt
                assertThat(vm.walk.fishing?.caught).isEqualTo(shoal[0])
                touch(MotionEvent.ACTION_UP, at)
                tap(at)
                assertThat(vm.walk.fishing?.swipedAt).isEqualTo(swiped)
                idle(700)
                assertThat(vm.walk.state).isEqualTo(WalkState.Eating)
            }
        }
        assertThat(heard).containsAtLeast(Sound.Leap, Sound.Crunch)
    }

    @Test fun `the home button still works while it crouches`() =
        park("pond_home") { vm ->
            vm.fishAt(1f)
            tap(ArtPoint(166, 14))
            assertThat(vm.walk.state).isEqualTo(WalkState.GoingHome)
        }

    @Test fun `a screen reader hears when a fish is there, and can swipe`() =
        park("pond_reader") { vm ->
            vm.fishAt(0.5f)
            assertThat(labels()).contains("The pond")
            vm.fishAt(1.9f)
            assertThat(labels()).contains("The pond, with a fish in front of Biscuit")
            click("The pond, with a fish in front of Biscuit")
            assertThat(vm.walk.fishing?.caught).isEqualTo(shoal[0])
        }

    private fun ParkViewModel.caughtKoi(carrying: Find?) {
        fishAt(4f, carrying)
        engine.swipe()
        idle(1_300)
        assertThat(walk.state).isEqualTo(WalkState.Choosing)
    }

    @Test fun `the card for a special fish says what it costs to take it home`() {
        for ((button, kept) in mapOf("Take the koi home" to Find.Koi, "Eat the koi" to Find.Feather)) {
            park("pond_card") { vm ->
                vm.caughtKoi(carrying = Find.Feather)
                assertThat(labels()).containsAtLeast("Biscuit caught a koi!", "New", "Taking it home leaves the feather behind.")
                click(button)
                assertWithMessage(button).that(vm.walk.carrying).isEqualTo(kept)
                assertThat(vm.walk.eaten).isEqualTo(if (kept == Find.Koi) 0 else 1)
            }
        }
    }

    @Test fun `with an empty mouth nothing is left behind`() =
        park("pond_card_empty", owned = setOf(Find.Koi)) { vm ->
            vm.caughtKoi(carrying = null)
            assertThat(labels()).containsAtLeast("Biscuit caught a koi!", "Already at home")
            assertThat(labels().none { "behind" in it }).isTrue()
        }

    @Test fun `a hasty finger doesn't press the card`() =
        park("pond_card_hasty") { vm ->
            vm.fishAt(4f, Find.Feather)
            vm.engine.swipe()
            while (vm.walk.state != WalkState.Choosing) idle(16)
            idle(50)
            val button = nodes().first { it.config.label == "Eat the koi" }.boundsInRoot.center
            tap(ArtPoint((button.x / artScale).toInt(), (button.y / artScale).toInt()))
            assertThat(vm.walk.state).isEqualTo(WalkState.Choosing)
            idle(600)
            tap(ArtPoint((button.x / artScale).toInt(), (button.y / artScale).toInt()))
            assertThat(vm.walk.state).isEqualTo(WalkState.Eating)
        }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun `the fish card in landscape`() = park("pond_card_landscape") { vm -> vm.caughtKoi(Find.Clover) }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun `the fish card on a small phone`() = park("pond_card_small") { vm -> vm.caughtKoi(Find.Clover) }

    @Test fun `the view is back at the cat for a second go`() =
        park("pond_again") { vm ->
            vm.engine.start(vm.walk.copy(at = ParkMap.stand.getValue(Spot.Pond), distractions = emptyMap()))
            vm.dismissPhrase()
            idle(500)
            drag(ArtPoint(150, 300), ArtPoint(60, 300))
            idle(100)
            vm.point(Spot.Pond)
            idle(800)
            assertThat(vm.walk.state).isEqualTo(WalkState.Fishing)
            // Let the fish go, and see what is under the finger where the bench should be.
            vm.engine.start(vm.walk.copy(state = WalkState.Waiting, fishing = null))
            idle(100)
            assertThat(labelAt(middleOf(Spot.Bench, layout.viewFor(vm.walk.at)))).isEqualTo("Bench")
        }
}
