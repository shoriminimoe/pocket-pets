package com.pocketpets.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.IntSize
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.data.repo.PetRepo
import com.pocketpets.app.data.settings.SettingsDataStore
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Pet
import com.pocketpets.app.domain.PetStats
import com.pocketpets.app.domain.Species
import com.pocketpets.app.domain.behavior.CatState
import com.pocketpets.app.domain.speech.CatSpeech
import com.pocketpets.app.testing.FakeClock
import com.pocketpets.app.ui.adopt.AdoptPetScreen
import com.pocketpets.app.ui.adopt.AdoptViewModel
import com.pocketpets.app.ui.pet.HabitatLayout
import com.pocketpets.app.ui.pet.PetScreen
import com.pocketpets.app.ui.pet.PetViewModel
import com.pocketpets.app.ui.pixel.pixelScaleFor
import com.pocketpets.app.ui.select.PetList
import com.pocketpets.app.ui.settings.SettingsScreen
import com.pocketpets.app.ui.settings.SettingsViewModel
import com.pocketpets.app.ui.theme.PocketPetsTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import kotlin.random.Random

/** Paces frames by looper time, so endless animations advance only as far as we idle. */
private object LooperFrameClock : MonotonicFrameClock {
    override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
        delay(16)
        Snapshot.sendApplyNotifications()
        return onFrame(SystemClock.uptimeMillis() * 1_000_000)
    }
}

/**
 * Draws each screen with real graphics and checks that it isn't blank. The
 * pictures land in app/build/screenshots/ for a human to look at.
 */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h914dp-420dpi")
class ScreenRenderTest {
    private val noon = Instant.parse("2026-01-10T12:00:00Z")
    private val night = Instant.parse("2026-01-10T23:00:00Z")

    private fun pet(
        days: Int,
        now: Instant = noon,
        stats: PetStats = PetStats(80f, 65f, 90f, 75f),
        poops: Int = 0,
        id: Long = 1,
        name: String = "Biscuit",
    ) = Pet(
        id = id,
        name = name,
        species = Species.CAT,
        bornAt = Instant.fromEpochSeconds(now.epochSeconds - days * 86_400L),
        stats = stats,
        lastTickAt = now,
        isActive = id == 1L,
        poopCount = poops,
        lastFedAt = null,
    )

    private class FakeRepo(
        private val pet: Pet,
    ) : PetRepo {
        override fun observeActive(): Flow<Pet?> = flowOf(pet)

        override fun observeAll(): Flow<List<Pet>> = flowOf(listOf(pet))

        override suspend fun getById(id: Long) = pet

        override suspend fun adopt(
            name: String,
            species: Species,
        ) = 1L

        override suspend fun setActive(id: Long) = Unit

        override suspend fun feed(id: Long) = Unit

        override suspend fun clean(id: Long) = Unit

        override suspend fun pet(id: Long) = Unit

        override suspend fun talk(id: Long) = Unit

        override suspend fun runDecayTick(id: Long) = Unit
    }

    private fun render(
        name: String,
        afterStart: () -> Unit = {},
        check: (Bitmap) -> Unit = {},
        content: @Composable () -> Unit,
    ) {
        // Compose's default recomposer hangs off process-wide state that goes stale
        // when Robolectric resets the main looper, so each render gets its own.
        val job = SupervisorJob()
        val context = job + Handler(Looper.getMainLooper()).asCoroutineDispatcher() + LooperFrameClock
        val recomposer = Recomposer(context)
        CoroutineScope(context).launch { recomposer.runRecomposeAndApplyChanges() }
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        val activity = controller.get()
        activity.setContent(recomposer) { PocketPetsTheme { Surface(Modifier.fillMaxSize(), content = content) } }
        val looper = shadowOf(Looper.getMainLooper())
        looper.idleFor(Duration.ofMillis(400))
        afterStart()
        looper.idleFor(Duration.ofMillis(1200))

        val view = activity.window.decorView
        val bitmap = Bitmap.createBitmap(view.width, view.height, Bitmap.Config.ARGB_8888)
        view.draw(Canvas(bitmap))
        val file = File("build/screenshots/$name.png").apply { parentFile?.mkdirs() }
        file.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
        val colours = (0 until 400).map { bitmap.getPixel(it * 37 % bitmap.width, it * bitmap.height / 400) }.toSet()
        assertThat(colours.size).isAtLeast(4)
        check(bitmap)
        controller.pause().stop().destroy()
        job.cancel()
    }

    private fun renderPet(
        name: String,
        pet: Pet,
        now: Instant = noon,
        afterStart: (PetViewModel) -> Unit = {},
    ) {
        // Cancelled by hand: nothing clears a ViewModel built outside a store.
        val scope = CoroutineScope(SupervisorJob() + Handler(Looper.getMainLooper()).asCoroutineDispatcher())
        val vm = PetViewModel(FakeRepo(pet), FakeClock(now), TimeZone.UTC, CatSpeech, Random(4), scope)
        try {
            render(name, afterStart = { afterStart(vm) }, check = { assertCatDrawn(vm, it) }) {
                PetScreen(vm, onOpenSettings = {}, onOpenSelector = {})
            }
        } finally {
            scope.cancel()
        }
    }

    @Test
    fun `baby at noon`() = renderPet("pet_baby_day", pet(days = 1))

    @Test
    fun `adult talking in a messy room`() =
        renderPet("pet_adult_messy", pet(days = 30, stats = PetStats(60f, 20f, 40f, 75f), poops = 4)) { it.talk() }

    @Test
    fun `juvenile eating at dusk`() =
        renderPet("pet_juvenile_eating", pet(5, Instant.parse("2026-01-10T18:00:00Z")), Instant.parse("2026-01-10T18:00:00Z")) { vm ->
            vm.onFoodDroppedOnBowl()
            vm.behaviorFlow.value =
                vm.behaviorFlow.value.copy(state = CatState.Eating, position = phone(GrowthStage.JUVENILE).anchors.bowl)
        }

    @Test
    fun `adult asleep at night`() =
        renderPet("pet_adult_night", pet(30, night), night) { vm ->
            vm.behaviorFlow.value =
                vm.behaviorFlow.value.copy(state = CatState.Lying, position = phone(GrowthStage.ADULT).anchors.bed)
        }

    @Test
    fun `adult playing with yarn`() =
        renderPet("pet_adult_playing", pet(days = 30)) { vm ->
            val spot = phone(GrowthStage.ADULT).home
            vm.onToyDropped(spot)
            vm.behaviorFlow.value = vm.behaviorFlow.value.copy(state = CatState.Playing, position = spot)
        }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun `landscape phone`() = renderPet("pet_landscape", pet(days = 30))

    @Test
    fun adopt() {
        val vm = AdoptViewModel(FakeRepo(pet(0)))
        render("adopt") { AdoptPetScreen(vm, onAdopt = {}) }
    }

    @Test
    fun `pet list`() {
        val pets = listOf(pet(0), pet(5, id = 2, name = "Marmalade"), pet(40, id = 3, name = "Sir Pounce"))
        val stages = GrowthStage.entries
        render("pet_list") {
            PetList(pets, { stages[pets.indexOf(it)] }, { listOf(0, 5, 40)[pets.indexOf(it)] }, onSelect = {}, onAdopt = {})
        }
    }

    @Test
    fun settings() {
        val vm = SettingsViewModel(SettingsDataStore(ApplicationProvider.getApplicationContext()))
        render("settings", afterStart = { Thread.sleep(200) }) { SettingsScreen(vm, onBack = {}) }
    }

    /** The cat's dark outline and orange fur should be where its behaviour says it is. */
    private fun assertCatDrawn(
        vm: PetViewModel,
        screen: Bitmap,
    ) {
        val at =
            vm.state.value.behavior!!
                .position
        val density =
            ApplicationProvider
                .getApplicationContext<Context>()
                .resources.displayMetrics.density
        val cell = pixelScaleFor(IntSize(screen.width, screen.height)) * HabitatLayout.CELL
        val left = (at.x * density).toInt()
        val top = (at.y * density).toInt()
        var fur = 0
        for (x in left until minOf(left + cell, screen.width) step 3) {
            for (y in top until minOf(top + cell, screen.height) step 3) {
                val hsv = FloatArray(3).also { Color.colorToHSV(screen.getPixel(x, y), it) }
                if (hsv[0] in 0f..45f && hsv[1] > 0.55f && hsv[2] > 0.35f) fur++
            }
        }
        val samples = (cell / 3) * (cell / 3)
        assertWithMessage("share of the cat's cell that is orange").that(fur / samples.toFloat()).isGreaterThan(0.05f)
    }

    /** The layout PetScreen computes for this class's default device. */
    private fun phone(stage: GrowthStage) = HabitatLayout(width = 180, height = 400, dpPerArt = 6 / 2.625f, stage = stage)
}
