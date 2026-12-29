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
import androidx.compose.ui.semantics.SemanticsNode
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
import com.pocketpets.app.domain.Coat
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
import com.pocketpets.app.domain.behavior.Waiting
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
internal object LooperFrameClock : MonotonicFrameClock {
    override suspend fun <R> withFrameNanos(onFrame: (frameTimeNanos: Long) -> R): R {
        delay(16)
        Snapshot.sendApplyNotifications()
        return onFrame(SystemClock.uptimeMillis() * 1_000_000)
    }
}

/** Puts screens on a phone that draws with real graphics, and touches them. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(qualifiers = "w411dp-h914dp-420dpi")
abstract class ScreenTest {
    protected val noon = Instant.parse("2026-01-10T12:00:00Z")
    protected val night = Instant.parse("2026-01-10T23:00:00Z")

    protected fun pet(
        days: Int,
        now: Instant = noon,
        stats: PetStats = PetStats(80f, 65f, 90f, 75f),
        poops: Int = 0,
        id: Long = 1,
        name: String = "Biscuit",
        coat: Coat = Coat.Ginger,
    ) = Pet(
        id = id,
        name = name,
        species = Species.CAT,
        coat = coat,
        bornAt = Instant.fromEpochSeconds(now.epochSeconds - days * 86_400L),
        stats = stats,
        lastTickAt = now,
        isActive = id == 1L,
        poopCount = poops,
        lastFedAt = null,
    )

    protected class FakeRepo(
        private val pet: Pet,
    ) : PetRepo {
        var groomed = 0
        val adopted = mutableListOf<Pair<String, Coat>>()
        val rounds = mutableListOf<Int>()
        var surprise: Waiting? = null

        override fun observeActive(): Flow<Pet?> = flowOf(pet)

        override fun observeAll(): Flow<List<Pet>> = flowOf(listOf(pet))

        override suspend fun getById(id: Long) = pet

        override suspend fun adopt(
            name: String,
            species: Species,
            coat: Coat,
        ): Long {
            adopted += name to coat
            return 1
        }

        override suspend fun rename(
            id: Long,
            name: String,
        ) = Unit

        override suspend fun release(id: Long) = Unit

        override suspend fun setActive(id: Long) = true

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

        override suspend fun comeBack(id: Long) = surprise

        override suspend fun sortOut(id: Long): Waiting? = surprise.also { surprise = null }

        override suspend fun dropSurprise(id: Long) {
            surprise = null
        }

        override suspend fun runDecayTick(id: Long) = Unit

        override suspend fun getEnvironment(id: Long): PetEnvironment? = null

        override suspend fun saveEnvironment(
            id: Long,
            env: PetEnvironment,
        ) = Unit
    }

    protected lateinit var activity: ComponentActivity

    /** Moves on as far as we idle, for tests in which the cat has to move by itself. */
    protected val looperClock =
        object : Clock {
            override fun now() = noon + SystemClock.uptimeMillis().milliseconds
        }

    protected fun render(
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
        idle(400)
        afterStart()
        idle(1200)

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

    protected var downAt = 0L

    /** Device pixels to an art pixel on this test's phone. */
    protected var artScale = 6f

    /** Sends one touch event. [at] is in art pixels. */
    protected fun touch(
        action: Int,
        at: ArtPoint,
    ) {
        if (action == MotionEvent.ACTION_DOWN) downAt = SystemClock.uptimeMillis()
        val event = MotionEvent.obtain(downAt, SystemClock.uptimeMillis(), action, at.x * artScale, at.y * artScale, 0)
        activity.dispatchTouchEvent(event)
        event.recycle()
        idle(20)
    }

    protected fun idle(ms: Long) {
        val until = SystemClock.uptimeMillis() + ms
        do {
            // Compose only does this by itself in the first test of a process, or while something is animated.
            Snapshot.sendApplyNotifications()
            val left = (until - SystemClock.uptimeMillis()).coerceAtLeast(0)
            shadowOf(Looper.getMainLooper()).idleFor(Duration.ofMillis(minOf(left, 50)))
        } while (left > 50)
    }

    /** One finger down, held and moved in steps, but not lifted. Points are in art pixels. */
    protected fun carry(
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

    protected fun tap(at: ArtPoint) {
        touch(MotionEvent.ACTION_DOWN, at)
        touch(MotionEvent.ACTION_UP, at)
        idle(50)
    }

    protected fun drag(
        from: ArtPoint,
        to: ArtPoint,
        holdMs: Long = 0,
    ) {
        carry(from, to, holdMs)
        touch(MotionEvent.ACTION_UP, to)
    }

    protected fun semantics(): List<SemanticsConfiguration> = nodes().map { it.config }

    /** Everything on the screen, or in the window of [decor]. */
    protected fun nodes(decor: View = activity.window.decorView): List<SemanticsNode> {
        fun roots(view: View): List<View> = listOf(view) + ((view as? ViewGroup)?.children?.flatMap(::roots)?.toList() ?: emptyList())
        val root = roots(decor).filterIsInstance<RootForTest>().first()
        // Otherwise that waits for the next touch.
        root.measureAndLayoutForTest()
        return root.semanticsOwner.getAllSemanticsNodes(mergingEnabled = true)
    }
}
