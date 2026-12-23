package com.pocketpets.app.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.MonotonicFrameClock
import androidx.compose.runtime.Recomposer
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.node.RootForTest
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsConfiguration
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getAllSemanticsNodes
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.unit.IntSize
import androidx.core.view.children
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.R
import com.pocketpets.app.data.repo.PetRepo
import com.pocketpets.app.data.settings.SettingsDataStore
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Pet
import com.pocketpets.app.domain.PetStats
import com.pocketpets.app.domain.Species
import com.pocketpets.app.domain.behavior.CatBehavior
import com.pocketpets.app.domain.behavior.CatBehaviorRules
import com.pocketpets.app.domain.behavior.CatState
import com.pocketpets.app.domain.behavior.HideGame
import com.pocketpets.app.domain.behavior.HideRules
import com.pocketpets.app.domain.behavior.HidingPlace
import com.pocketpets.app.domain.behavior.Lure
import com.pocketpets.app.domain.behavior.PetEnvironment
import com.pocketpets.app.domain.behavior.Position
import com.pocketpets.app.domain.park.WalkResult
import com.pocketpets.app.domain.speech.CatSpeech
import com.pocketpets.app.sound.Sound
import com.pocketpets.app.sound.SoundPlayer
import com.pocketpets.app.testing.FakeClock
import com.pocketpets.app.ui.adopt.AdoptPetScreen
import com.pocketpets.app.ui.adopt.AdoptViewModel
import com.pocketpets.app.ui.inventory.DRAG_PREVIEW_LIFT_DP
import com.pocketpets.app.ui.pet.ArtPoint
import com.pocketpets.app.ui.pet.HabitatLayout
import com.pocketpets.app.ui.pet.PetScreen
import com.pocketpets.app.ui.pet.PetViewModel
import com.pocketpets.app.ui.pixel.LocalClickSound
import com.pocketpets.app.ui.pixel.PixelButton
import com.pocketpets.app.ui.pixel.PixelIconButton
import com.pocketpets.app.ui.pixel.PixelToggleRow
import com.pocketpets.app.ui.pixel.pixelScaleFor
import com.pocketpets.app.ui.select.PetList
import com.pocketpets.app.ui.settings.SettingsScreen
import com.pocketpets.app.ui.settings.SettingsViewModel
import com.pocketpets.app.ui.sprite.Direction
import com.pocketpets.app.ui.theme.PocketPetsTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch
import kotlinx.datetime.TimeZone
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.Robolectric
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.android.controller.ActivityController
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.io.File
import java.time.Duration
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.time.Clock
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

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
        var groomed = 0
        val rounds = mutableListOf<Int>()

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

        override suspend fun lastCaredForAt(id: Long): Instant? = Instant.DISTANT_FUTURE

        override suspend fun play(
            id: Long,
            leaps: Int,
        ) {
            rounds += leaps
        }

        override suspend fun hideAndSeek(
            id: Long,
            rounds: Int,
        ) = Unit

        override suspend fun groom(id: Long) {
            groomed++
        }

        override suspend fun walk(result: WalkResult) = Unit

        override suspend fun runDecayTick(id: Long) = Unit

        override suspend fun getEnvironment(id: Long): PetEnvironment? = null

        override suspend fun saveEnvironment(
            id: Long,
            env: PetEnvironment,
        ) = Unit
    }

    private lateinit var activity: ComponentActivity

    /** Moves on as far as we idle, for tests in which the cat has to move by itself. */
    private val looperClock =
        object : Clock {
            override fun now() = noon + SystemClock.uptimeMillis().milliseconds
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
        this.activity = activity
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
        repo: FakeRepo = FakeRepo(pet),
        clock: Clock = FakeClock(now),
        afterStart: (PetViewModel) -> Unit = {},
    ) {
        // Cancelled by hand: nothing clears a ViewModel built outside a store.
        val scope = CoroutineScope(SupervisorJob() + Handler(Looper.getMainLooper()).asCoroutineDispatcher())
        val vm = PetViewModel(repo, clock, TimeZone.UTC, CatSpeech, Random(4), scope)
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
    fun `adult eating where the bowl was dragged`() =
        renderPet("pet_adult_bowl_moved", pet(days = 30)) { vm ->
            val layout = phone(GrowthStage.ADULT)
            vm.onFoodDroppedOnBowl()
            vm.onBowlMoved(Position(200f, 560f))
            val at = CatBehaviorRules.bowlAnchor(layout.anchors, layout.catBounds, vm.world.value)
            vm.behaviorFlow.value = vm.behaviorFlow.value.copy(state = CatState.Eating, position = at)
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

    /** Draws the cat on the rug in a state that only lasts a moment in the game. */
    private fun renderPose(
        name: String,
        days: Int,
        state: CatState,
        facing: Direction,
        lift: Float = 0f,
    ) = renderPet(name, pet(days)) { vm ->
        vm.behaviorFlow.value = vm.behaviorFlow.value.copy(state = state, facing = facing, lift = lift)
    }

    @Test
    fun `adult running`() = renderPose("pet_adult_running", 30, CatState.Chasing, Direction.WEST)

    @Test
    fun `adult leaping`() = renderPose("pet_adult_leaping", 30, CatState.Leaping, Direction.EAST, lift = 60f)

    @Test
    fun `baby leaping`() = renderPose("pet_baby_leaping", 1, CatState.Leaping, Direction.WEST, lift = 14f)

    @Test
    fun `adult worn out`() = renderPose("pet_adult_worn_out", 30, CatState.WornOut, Direction.EAST)

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun `landscape phone`() = renderPet("pet_landscape", pet(days = 30))

    @Test
    fun `food carried from the tray fills the bowl`() =
        renderPet("pet_fed", pet(days = 30)) { vm ->
            val bowl = phone(GrowthStage.ADULT).defaultBowl
            drag(from = traySlot(0), to = underPreview(bowl.x + 16, bowl.y + 10))
            assertThat(vm.world.value.bowlFilled).isTrue()
        }

    @Test
    fun `yarn carried to the floor is left there`() =
        renderPet("pet_toy_dropped", pet(days = 30)) { vm ->
            drag(from = traySlot(2), to = underPreview(100, 330))
            val toy = phone(GrowthStage.ADULT).toyAt(vm.world.value.toy!!)
            assertThat(toy.x + HabitatLayout.YARN_SIZE / 2 - 100).isIn(-1..1)
            assertThat(toy.y + HabitatLayout.YARN_SIZE / 2 - 330).isIn(-1..1)
        }

    @Test
    fun `brush carried to the cat grooms it`() {
        val repo = FakeRepo(pet(days = 30))
        renderPet("pet_brushed", pet(days = 30), repo = repo) { vm ->
            val cat =
                phone(GrowthStage.ADULT).art(
                    vm.state.value.behavior!!
                        .position,
                )
            drag(from = traySlot(3), to = underPreview(cat.x + 32, cat.y + 40))
        }
        assertThat(repo.groomed).isEqualTo(1)
    }

    /** Dangles the mouse over the rug until the cat has pounced, with the finger still down at the returned spot. */
    private fun playWithMouse(vm: PetViewModel): ArtPoint {
        val finger = underPreview(130, 300)
        carry(from = traySlot(4), to = finger)
        while ((
                vm.behaviorFlow.value.hunt
                    ?.leaps ?: 0
            ) == 0
        ) {
            check(SystemClock.uptimeMillis() - downAt < 20_000) { "the cat never pounced" }
            idle(100)
        }
        return finger
    }

    @Test
    fun `the mouse dangles from the finger while it is held`() =
        renderPet("pet_mouse_held", pet(days = 30), clock = looperClock) { vm ->
            carry(from = traySlot(4), to = underPreview(150, 250))
            idle(600)
            val mouse =
                phone(GrowthStage.ADULT).art(
                    vm.behaviorFlow.value.lure!!
                        .position,
                )
            assertThat(mouse.x - 150).isIn(-6..6)
            assertThat(mouse.y - 250).isIn(-6..6)
            assertThat(vm.behaviorFlow.value.hunt).isNotNull()
        }

    @Test
    fun `letting go puts the mouse away`() {
        val repo = FakeRepo(pet(days = 30))
        renderPet("pet_after_play", pet(days = 30), repo = repo, clock = looperClock) { vm ->
            touch(MotionEvent.ACTION_UP, playWithMouse(vm))
            assertThat(vm.behaviorFlow.value.lure).isNull()
            assertThat(vm.state.value.activePhrase).isNotNull()
        }
        assertThat(repo.rounds).hasSize(1)
    }

    @Test
    fun `a cancelled touch puts the mouse away`() {
        val repo = FakeRepo(pet(days = 30))
        renderPet("pet_play_cancelled", pet(days = 30), repo = repo, clock = looperClock) { vm ->
            touch(MotionEvent.ACTION_CANCEL, playWithMouse(vm))
            assertThat(vm.behaviorFlow.value.lure).isNull()
            assertThat(vm.state.value.activePhrase).isNull()
        }
        assertThat(repo.rounds).hasSize(1)
    }

    @Test
    fun `a cancelled touch drops nothing`() =
        renderPet("pet_drag_cancelled", pet(days = 30)) { vm ->
            val bowl = phone(GrowthStage.ADULT).defaultBowl
            val overBowl = underPreview(bowl.x + 16, bowl.y + 10)
            carry(from = traySlot(0), to = overBowl)
            touch(MotionEvent.ACTION_CANCEL, overBowl)
            assertThat(vm.world.value.bowlFilled).isFalse()
        }

    @Test
    fun `adult holding the mouse`() =
        renderPet("pet_adult_caught", pet(days = 30)) { vm ->
            val cat = vm.behaviorFlow.value
            val paws = phone(GrowthStage.ADULT).hunter.pawsEast
            val mouse = Position(cat.position.x + paws.x, cat.position.y + paws.y)
            val lure = Lure(rodTip = Position(mouse.x + 60f, mouse.y - 90f), position = mouse)
            vm.behaviorFlow.value = cat.copy(state = CatState.Caught, facing = Direction.EAST, lure = lure)
        }

    @Test
    fun `bowl can be held and dragged across the floor`() =
        renderPet("pet_bowl_dragged", pet(days = 30)) { vm ->
            val layout = phone(GrowthStage.ADULT)
            val from = layout.defaultBowl.let { ArtPoint(it.x + 16, it.y + 10) }
            drag(from, ArtPoint(from.x + 40, from.y - 20), holdMs = 700)
            val moved = layout.art(vm.world.value.bowlPosition!!)
            assertThat(moved.x - layout.defaultBowl.x).isIn(38..42)
            assertThat(moved.y - layout.defaultBowl.y).isIn(-22..-18)
        }

    /** Runs the pet screen in an app that [test] can leave and come back to. */
    private fun inApp(
        sounds: SoundPlayer = SoundPlayer.Silent,
        test: (PetViewModel, ActivityController<ComponentActivity>) -> Unit,
    ) {
        val main = Handler(Looper.getMainLooper()).asCoroutineDispatcher()
        val job = SupervisorJob()
        val recomposer = Recomposer(job + main + LooperFrameClock)
        CoroutineScope(job + main + LooperFrameClock).launch { recomposer.runRecomposeAndApplyChanges() }
        val vm = PetViewModel(FakeRepo(pet(days = 30)), looperClock, TimeZone.UTC, CatSpeech, Random(4), CoroutineScope(job + main))
        val controller = Robolectric.buildActivity(ComponentActivity::class.java).setup()
        activity = controller.get()
        try {
            controller.get().setContent(recomposer) {
                PocketPetsTheme { PetScreen(vm, onOpenSettings = {}, onOpenSelector = {}, sounds = sounds) }
            }
            idle(400)
            test(vm, controller)
        } finally {
            controller.destroy()
            job.cancel()
        }
    }

    @Test
    fun `cat stops walking while the app is in the background`() =
        inApp { vm, app ->
            // Slow walks need room: start in one corner and head for the other.
            val room = phone(GrowthStage.ADULT).catBounds
            val corner = Position(room.minX, room.minY)
            vm.behaviorFlow.value =
                vm.behaviorFlow.value.copy(state = CatState.Walking, position = corner, target = Position(room.maxX, room.maxY))
            idle(500)
            assertThat(vm.behaviorFlow.value.position).isNotEqualTo(corner)

            app.pause().stop()
            // Rewind the walk just before the grace period ends so it can't finish by itself.
            idle(4_900)
            vm.behaviorFlow.value =
                vm.behaviorFlow.value.copy(state = CatState.Walking, position = corner, target = Position(room.maxX, room.maxY))
            idle(300)
            val stoppedAt = vm.behaviorFlow.value.position
            idle(1_000)
            assertThat(vm.behaviorFlow.value.position).isEqualTo(stoppedAt)

            app.restart().start().resume()
            idle(500)
            assertThat(vm.behaviorFlow.value.position).isNotEqualTo(stoppedAt)
        }

    @Test
    fun `the game is only heard while the app is on screen`() {
        val heard = mutableListOf<Sound>()
        inApp(sounds = { heard += it.sound }) { vm, app ->
            val rodTip = Position(200f, 300f)
            vm.onMousePickedUp(rodTip)
            idle(100)
            assertThat(heard).containsExactly(Sound.Squeak, Sound.Chirp)

            app.pause().stop()
            vm.onMouseReleased(cancelled = true)
            idle(100)
            vm.onMousePickedUp(rodTip)
            idle(100)
            assertThat(heard).hasSize(2)

            // What happened in the meantime isn't played late.
            app.restart().start().resume()
            vm.onMouseReleased(cancelled = true)
            idle(100)
            assertThat(heard).hasSize(2)
        }
    }

    private fun traySlot(index: Int) = ArtPoint(20 + index * 104 / 3, 400 - HabitatLayout.TRAY_HEIGHT + 26)

    /** Where the finger must be for the lifted preview to be centred on this spot. */
    private fun underPreview(
        x: Int,
        y: Int,
    ) = ArtPoint(x, y + (DRAG_PREVIEW_LIFT_DP / phone(GrowthStage.ADULT).dpPerArt).roundToInt())

    private var downAt = 0L

    /** Sends one touch event. [at] is in art pixels. */
    private fun touch(
        action: Int,
        at: ArtPoint,
    ) {
        if (action == MotionEvent.ACTION_DOWN) downAt = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), action, at.x * 6f, at.y * 6f, 0)
        activity.dispatchTouchEvent(event)
        event.recycle()
        idle(20)
    }

    private fun idle(ms: Long) = shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(ms))

    /** One finger down, held and moved in steps, but not lifted. Points are in art pixels. */
    private fun carry(
        from: ArtPoint,
        to: ArtPoint,
        holdMs: Long = 0,
    ) {
        touch(MotionEvent.ACTION_DOWN, from)
        idle(holdMs)
        for (step in 1..10) {
            touch(MotionEvent.ACTION_MOVE, ArtPoint(from.x + (to.x - from.x) * step / 10, from.y + (to.y - from.y) * step / 10))
        }
    }

    private fun tap(at: ArtPoint) {
        touch(MotionEvent.ACTION_DOWN, at)
        touch(MotionEvent.ACTION_UP, at)
        idle(50)
    }

    private fun middleOf(place: HidingPlace): ArtPoint {
        val layout = phone(GrowthStage.ADULT)
        val target = layout.hidingTargets.getValue(place)
        return layout.art(Position((target.left + target.right) / 2, (target.top + target.bottom) / 2))
    }

    private fun drag(
        from: ArtPoint,
        to: ArtPoint,
        holdMs: Long = 0,
    ) {
        carry(from, to, holdMs)
        touch(MotionEvent.ACTION_UP, to)
    }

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
        val vm = SettingsViewModel(SettingsDataStore(ApplicationProvider.getApplicationContext<Context>()))
        render("settings", afterStart = { Thread.sleep(200) }) { SettingsScreen(vm, onBack = {}) }
    }

    /** The cat's dark outline and orange fur should be where its behaviour says it is. */
    private fun assertCatDrawn(
        vm: PetViewModel,
        screen: Bitmap,
    ) {
        val cat = vm.state.value.behavior!!
        if (cat.state == CatState.Counting || cat.state == CatState.Hidden || cat.hide?.behind == true) return
        val at = cat.position
        val density =
            ApplicationProvider
                .getApplicationContext<Context>()
                .resources.displayMetrics.density
        val cell = pixelScaleFor(IntSize(screen.width, screen.height)) * HabitatLayout.CELL
        val left = (at.x * density).toInt()
        val top = ((at.y - cat.lift) * density).toInt()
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

    /** Puts the cat in a game of hide and seek, as [change]d from hiding at [place]. */
    private fun renderHiding(
        name: String,
        place: HidingPlace,
        days: Int = 30,
        now: Instant = noon,
        change: (CatBehavior) -> CatBehavior = { it },
    ) = renderPet(name, pet(days, now), now) { vm ->
        val stage = if (days > 7) GrowthStage.ADULT else GrowthStage.BABY
        val spot = phone(stage).anchors.hidingSpots.getValue(place)
        val hidden =
            vm.behaviorFlow.value.copy(
                state = CatState.Hidden,
                position = spot,
                target = spot,
                facing = Direction.SOUTH,
                stateUntil = now + 30.seconds,
                hide = HideGame(place, tellUntil = now + 1.seconds),
            )
        vm.behaviorFlow.value = change(hidden)
    }

    @Test
    fun `every giveaway of a baby`() {
        for (place in HidingPlace.entries) renderHiding("hide_baby_$place", place, days = 1)
    }

    @Test
    fun `every giveaway of an adult`() {
        for (place in HidingPlace.entries) renderHiding("hide_adult_$place", place)
    }

    @Test
    fun `giveaways at night`() {
        for (place in HidingPlace.entries) renderHiding("hide_night_$place", place, now = night)
    }

    /** The cat [ms] milliseconds after it was found, or came out by itself. */
    private fun comingOut(
        state: CatState,
        ms: Int,
        layout: HabitatLayout,
    ): (CatBehavior) -> CatBehavior =
        { b ->
            val found = b.hide?.copy(rounds = 1, tellUntil = null)
            val out =
                b.copy(
                    state = state,
                    stateUntil =
                        noon +
                            (
                                (
                                    if (state ==
                                        CatState.Won
                                    ) {
                                        2_500
                                    } else {
                                        1_500
                                    }
                                ) - ms
                            ).milliseconds,
                    hide = found,
                )
            HideRules.tick(out, noon, layout.catBounds, layout.anchors, Random(1))
        }

    @Test
    fun `the cat jumps out from behind the plant and out from the curtain`() {
        for (place in listOf(HidingPlace.Plant, HidingPlace.RightCurtain)) {
            for (ms in listOf(100, 200, 900)) {
                renderHiding("hide_found_${place}_$ms", place, change = comingOut(CatState.Found, ms, phone(GrowthStage.ADULT)))
            }
        }
    }

    @Test
    fun `the cat celebrates a win`() {
        for (ms in listOf(100, 900)) {
            renderHiding("hide_won_$ms", HidingPlace.LeftCurtain, change = comingOut(CatState.Won, ms, phone(GrowthStage.ADULT)))
        }
    }

    @Test
    fun `a bored cat strolls out of the cubby`() {
        renderHiding("hide_bored", HidingPlace.Cubby, change = comingOut(CatState.StrollingOut, 300, phone(GrowthStage.ADULT)))
    }

    @Test
    fun `tapping the cat tree shuts the player's eyes`() =
        renderPet("hide_eyes_shut", pet(days = 30), clock = looperClock) { vm ->
            tap(middleOf(HidingPlace.Cubby))
            assertThat(vm.behaviorFlow.value.state).isEqualTo(CatState.Counting)
        }

    @Test
    fun `eyes half shut`() =
        renderPet("hide_eyes_half", pet(days = 30), clock = looperClock) { vm ->
            // Pictures are taken 1.2 s later, as the eyes open.
            val b = HideRules.start(vm.behaviorFlow.value, looperClock.now(), Random(1))
            vm.behaviorFlow.value = b.copy(stateUntil = looperClock.now() + 1_050.milliseconds)
        }

    @Test
    fun `tapping where the cat isn't, then where it is`() =
        renderPet("hide_wrong_guess", pet(days = 30), clock = looperClock) { vm ->
            tap(middleOf(HidingPlace.LeftCurtain))
            idle(2_600)
            assertThat(vm.behaviorFlow.value.state).isEqualTo(CatState.Hidden)

            fun place() = checkNotNull(vm.behaviorFlow.value.hide).place

            tap(middleOf(HidingPlace.entries.first { it != place() }))
            val wrong = vm.behaviorFlow.value
            assertThat(wrong.state).isEqualTo(CatState.Hidden)
            assertThat(wrong.hide?.wrongGuesses).isEqualTo(1)
            assertThat(wrong.hide?.tellUntil).isNotNull()

            tap(middleOf(place()))
            assertThat(vm.behaviorFlow.value.state).isEqualTo(CatState.Hidden)
            idle(800)
            tap(middleOf(place()))
            assertThat(vm.behaviorFlow.value.state).isEqualTo(CatState.Found)
        }

    @Test
    fun `a cat by the curtain can be tapped without starting a game, and the curtain above it starts one`() =
        renderPet("hide_cat_by_curtain", pet(days = 30), clock = looperClock) { vm ->
            val layout = phone(GrowthStage.ADULT)
            val spot = layout.anchors.hidingSpots.getValue(HidingPlace.RightCurtain)
            vm.behaviorFlow.value = vm.behaviorFlow.value.copy(position = spot, target = spot)
            idle(50)
            val cat = layout.art(spot)
            tap(ArtPoint(cat.x + 32, cat.y + 45))
            assertThat(vm.behaviorFlow.value.hide).isNull()
            tap(ArtPoint(cat.x + 32, layout.rightCurtain.y + 6))
            assertThat(vm.behaviorFlow.value.state).isEqualTo(CatState.Counting)
        }

    @Test
    fun `picking up food ends the game`() =
        renderPet("hide_food_out", pet(days = 30), clock = looperClock) { vm ->
            tap(middleOf(HidingPlace.LeftCurtain))
            idle(2_600)
            carry(from = traySlot(0), to = underPreview(100, 300))
            assertThat(vm.behaviorFlow.value.hide).isNull()
        }

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun `eyes shut in landscape`() =
        renderPet("hide_landscape_shut", pet(days = 30), clock = looperClock) { vm -> vm.onHidingPlaceTapped(HidingPlace.LeftCurtain) }

    @Test
    fun `a hiding place twinkles now and then`() = renderPet("hide_twinkles", pet(days = 30)) { idle(1_900) }

    @Test
    fun `tapping the cat makes it talk`() =
        renderPet("talk_tapped", pet(days = 30), clock = looperClock) { vm ->
            tapCat(vm)
            assertThat(vm.state.value.activePhrase).isNotNull()
            assertThat(vm.behaviorFlow.value.state).isEqualTo(CatState.Idle)
        }

    @Test
    fun `tapping the cat during a game does nothing`() =
        renderPet("talk_in_game", pet(days = 30), clock = looperClock) { vm ->
            vm.behaviorFlow.value = vm.behaviorFlow.value.copy(hide = HideGame(HidingPlace.Plant), state = CatState.Found)
            idle(50)
            tapCat(vm)
            assertThat(vm.state.value.activePhrase).isNull()
        }

    @Test
    fun `a screen reader can talk to the cat`() =
        renderPet("talk_screen_reader", pet(days = 30), clock = looperClock) { vm ->
            val click = checkNotNull(catSemantics().getOrNull(SemanticsActions.OnClick))
            assertThat(click.label).isEqualTo("Talk")
            click.action?.invoke()
            idle(50)
            assertThat(vm.state.value.activePhrase).isNotNull()
        }

    private fun tapCat(vm: PetViewModel) {
        val cat = phone(GrowthStage.ADULT).art(vm.behaviorFlow.value.position)
        tap(ArtPoint(cat.x + 32, cat.y + 45))
    }

    private fun semantics(): List<SemanticsConfiguration> {
        fun roots(view: View): List<View> = listOf(view) + ((view as? ViewGroup)?.children?.flatMap(::roots)?.toList() ?: emptyList())
        val root = roots(activity.window.decorView).filterIsInstance<RootForTest>().first()
        return root.semanticsOwner
            .getAllSemanticsNodes(mergingEnabled = true)
            .map { it.config }
    }

    private fun catSemantics() =
        semantics().first { it.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()?.startsWith("Biscuit,") == true }

    @Test
    fun `every button, switch and pet in the list clicks once`() {
        var clicks = 0
        val used = mutableListOf<String>()
        val useAll = {
            val actions = semantics().mapNotNull { it.getOrNull(SemanticsActions.OnClick)?.action }
            assertThat(actions).hasSize(6)
            actions.forEach { it() }
        }
        render("clicks", afterStart = useAll) {
            CompositionLocalProvider(LocalClickSound provides { clicks++ }) {
                Column {
                    PixelButton("Button", onClick = { used += "button" })
                    PixelIconButton(R.drawable.ic_back, "Icon", onClick = { used += "icon" })
                    PixelToggleRow("Switch", checked = true, onCheckedChange = { used += "switch" })
                    val pets = listOf(pet(0), pet(5, id = 2, name = "Marmalade"))
                    PetList(pets, { GrowthStage.BABY }, { 1 }, onSelect = { used += it.name }, onAdopt = { used += "adopt" })
                }
            }
        }
        assertThat(used).containsExactly("button", "icon", "switch", "Biscuit", "Marmalade", "adopt")
        assertThat(clicks).isEqualTo(6)
    }

    @Test
    fun `taking the scoop out of the tray pops, and the mouse squeaks instead`() {
        val heard = mutableListOf<Sound>()
        inApp(sounds = { heard += it.sound }) { vm, _ ->
            val nowhere = ArtPoint(90, 5)
            drag(traySlot(1), nowhere)
            idle(50)
            assertThat(heard).containsExactly(Sound.Pickup)
            carry(traySlot(4), ArtPoint(90, 200))
            idle(50)
            assertThat(heard).contains(Sound.Squeak)
            assertThat(heard.count { it == Sound.Pickup }).isEqualTo(1)
            vm.onMouseReleased(cancelled = true)
        }
    }

    private fun sniffAt(
        name: String,
        days: Int,
        stage: GrowthStage,
    ) = renderPet(name, pet(days), clock = looperClock) { vm ->
        vm.onFoodDroppedOnBowl()
        val spot = phone(stage).anchors.bowl
        vm.behaviorFlow.value =
            vm.behaviorFlow.value.copy(state = CatState.Sniffing, position = spot, target = spot, stateUntil = Instant.DISTANT_FUTURE)
    }

    @Test
    fun `a baby sniffs at its bowl`() = sniffAt("sniff_baby", 1, GrowthStage.BABY)

    @Test
    fun `an adult sniffs at its bowl`() = sniffAt("sniff_adult", 30, GrowthStage.ADULT)
}
