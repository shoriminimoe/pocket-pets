package com.pocketpets.app.ui

import android.os.Handler
import android.os.Looper
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.behavior.CatState
import com.pocketpets.app.domain.behavior.HidingPlace
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.domain.behavior.Surprise
import com.pocketpets.app.domain.behavior.Waiting
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.domain.speech.CatSpeech
import com.pocketpets.app.testing.FakeClock
import com.pocketpets.app.ui.pet.ArtPoint
import com.pocketpets.app.ui.pet.HabitatLayout
import com.pocketpets.app.ui.pet.PetScreen
import com.pocketpets.app.ui.pet.PetViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.datetime.TimeZone
import org.junit.Test
import org.robolectric.annotation.Config
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Instant

/** What the cat was up to, on screen. */
class SurpriseRenderTest : ScreenTest() {
    private fun surprise(
        name: String,
        waiting: Waiting,
        days: Int = 30,
        now: Instant = noon,
        clock: Clock = FakeClock(now),
        test: (PetViewModel) -> Unit = {},
    ) {
        val scope = CoroutineScope(SupervisorJob() + Handler(Looper.getMainLooper()).asCoroutineDispatcher())
        val repo = FakeRepo(pet(days, now)).apply { surprise = waiting }
        val vm = PetViewModel(repo, clock, TimeZone.UTC, CatSpeech, Random(4), scope)
        try {
            render("surprise_$name", afterStart = { test(vm) }) {
                PetScreen(vm, onOpenSettings = {}, onOpenSelector = {})
            }
        } finally {
            scope.cancel()
        }
    }

    private val PetViewModel.waiting get() = world.value.surprise
    private val PetViewModel.cat get() = behaviorFlow.value

    /** The room on this test's phone, 411x914 dp at 420 dpi. */
    private val room = HabitatLayout(180, 400, 6 / 2.625f, GrowthStage.ADULT)

    private fun middle(
        kind: Surprise,
        bowl: ArtPoint = room.defaultBowl,
    ): ArtPoint = room.surpriseTarget(kind, bowl).let { room.art(Position((it.left + it.right) / 2, (it.top + it.bottom) / 2)) }

    @Test fun `all four with a baby`() {
        for (kind in Surprise.entries) surprise("baby_$kind", Waiting(kind), days = 1)
    }

    @Test fun `all four with a juvenile at dusk`() {
        for (kind in Surprise.entries) surprise("juvenile_$kind", Waiting(kind), days = 5, now = Instant.parse("2026-01-10T18:00:00Z"))
    }

    @Test fun `all four with an adult`() {
        for (kind in Surprise.entries) surprise("adult_$kind", Waiting(kind))
    }

    @Test fun `all four at night`() {
        for (kind in Surprise.entries) surprise("night_$kind", Waiting(kind), now = night)
    }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun `all four in landscape`() {
        for (kind in Surprise.entries) surprise("landscape_$kind", Waiting(kind))
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun `all four on a small phone`() {
        for (kind in Surprise.entries) surprise("small_$kind", Waiting(kind))
    }

    @Test fun `a tap on the gift opens it`() =
        surprise("tap_gift", Waiting(Surprise.Gift, Find.Feather), clock = looperClock) { vm ->
            tap(middle(Surprise.Gift))
            assertThat(vm.waiting).isNull()
            assertThat(vm.opened.value?.gift).isEqualTo(Find.Feather)
            assertThat(labels()).contains("A present: feather")
        }

    @Test fun `the leaf flies off a sock`() =
        surprise("tap_sock", Waiting(Surprise.Gift), clock = looperClock) {
            tap(middle(Surprise.Gift))
            assertThat(labels()).contains("A present: one of your socks")
        }

    @Test fun `the leaf in flight`() =
        surprise("leaf_in_flight", Waiting(Surprise.Gift, Find.Feather), clock = looperClock) { vm ->
            // The picture is taken 1.2 s from now.
            Handler(Looper.getMainLooper()).postDelayed(vm::onSurpriseTapped, 900)
        }

    @Test fun `a tap on the bowl wakes the cat, wherever the bowl is`() =
        surprise("tap_bowl", Waiting(Surprise.Bowl), clock = looperClock) { vm ->
            vm.onBowlMoved(Position(200f, 560f))
            idle(100)
            assertThat(vm.cat.state).isEqualTo(CatState.InBowl)
            tap(middle(Surprise.Bowl, bowl = room.art(vm.world.value.bowlPosition!!)))
            assertThat(vm.cat.state).isEqualTo(CatState.Woken)
        }

    @Test fun `a tap on the plant puts it back up`() =
        surprise("tap_plant", Waiting(Surprise.Plant), clock = looperClock) { vm ->
            tap(middle(Surprise.Plant))
            assertThat(vm.waiting).isNull()
            assertThat(vm.cat.hide).isNull()
        }

    @Test fun `three taps on the curtain free the cat`() =
        surprise("tap_curtain", Waiting(Surprise.Curtain), clock = looperClock) { vm ->
            repeat(2) { tap(middle(Surprise.Curtain)) }
            assertThat(vm.cat.state).isEqualTo(CatState.Tangled)
            tap(middle(Surprise.Curtain))
            assertThat(vm.cat.state).isEqualTo(CatState.TumbledOut)
        }

    @Test fun `after two taps the curtain is about to burst`() =
        surprise("curtain_bursting", Waiting(Surprise.Curtain), clock = looperClock) { repeat(2) { tap(middle(Surprise.Curtain)) } }

    @Test fun `the plant is back up when the eyes open`() =
        surprise("plant_after_hiding", Waiting(Surprise.Plant), clock = looperClock) { vm ->
            vm.onHidingPlaceTapped(HidingPlace.Cubby)
            idle(2_000)
            assertThat(vm.waiting).isNull()
        }

    private fun labels() = semantics().flatMap { it.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }

    @Test fun `a screen reader says what happened and what a tap does`() {
        val expected =
            mapOf(
                Surprise.Gift to ("Biscuit has a present for you" to "Open it"),
                Surprise.Bowl to ("Biscuit is asleep in the bowl" to "Wake up"),
                Surprise.Plant to ("The plant has fallen over" to "Put it back"),
                Surprise.Curtain to ("Biscuit is tangled up in the curtain" to "Help it out"),
            )
        for ((kind, words) in expected) {
            surprise("labels", Waiting(kind)) {
                val (label, action) = words
                val target = semantics().single { label in it.getOrNull(SemanticsProperties.ContentDescription).orEmpty() }
                assertThat(target.getOrNull(SemanticsActions.OnClick)?.label).isEqualTo(action)
                val gone =
                    when (kind) {
                        Surprise.Gift -> null
                        Surprise.Bowl -> "Food bowl"
                        Surprise.Plant -> "Plant"
                        Surprise.Curtain -> "Left curtain"
                    }
                assertWithMessage("$kind").that(labels()).doesNotContain(gone)
            }
        }
    }
}
