package com.pocketpets.app.ui

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.core.graphics.get
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.data.repo.FoundItem
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.Pet
import com.pocketpets.app.domain.PetStats
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.domain.park.WalkResult
import com.pocketpets.app.domain.speech.CatSpeech
import com.pocketpets.app.domain.speech.Occasion
import com.pocketpets.app.testing.FakeClock
import com.pocketpets.app.ui.inventory.DpRect
import com.pocketpets.app.ui.park.FIND_SIZE
import com.pocketpets.app.ui.pet.ArtPoint
import com.pocketpets.app.ui.pet.HabitatLayout
import com.pocketpets.app.ui.pet.PetScreen
import com.pocketpets.app.ui.pet.PetViewModel
import com.pocketpets.app.ui.shelf.Treasures
import com.pocketpets.app.ui.theme.Cream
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

/** The lead and the shelf in the living room. */
class ShelfRenderTest : ScreenTest() {
    private val layout = HabitatLayout(width = 180, height = 400, dpPerArt = 6 / 2.625f, stage = GrowthStage.ADULT)
    private var walks = 0
    private var openings = 0

    private fun room(
        name: String,
        shelf: List<Find?> = List(4) { null },
        pet: Pet = pet(days = 30),
        now: Instant = noon,
        clock: Clock = FakeClock(now),
        check: (Bitmap) -> Unit = {},
        afterStart: (PetViewModel) -> Unit = {},
    ) {
        val scope = CoroutineScope(SupervisorJob() + Handler(Looper.getMainLooper()).asCoroutineDispatcher())
        val vm = PetViewModel(FakeRepo(pet), clock, TimeZone.UTC, CatSpeech, Random(4), scope)
        try {
            render(name, afterStart = { afterStart(vm) }, check = check) {
                PetScreen(
                    vm,
                    onOpenSettings = {},
                    onOpenSelector = {},
                    treasures = Treasures(pet.id, shelf.mapIndexedNotNull { slot, find -> find?.let { FoundItem(it, noon, slot) } }),
                    onOpenShelf = { openings++ },
                    onGoOut = { walks++ },
                )
            }
        } finally {
            scope.cancel()
        }
    }

    private fun tapMiddle(
        target: DpRect,
        dpPerArt: Float = layout.dpPerArt,
    ) = tap(ArtPoint(((target.left + target.right) / 2 / dpPerArt).toInt(), ((target.top + target.bottom) / 2 / dpPerArt).toInt()))

    private val full = listOf(Find.Feather, Find.Marble, Find.RedLeaf, Find.OldCoin)

    @Test fun `an empty shelf`() = room("shelf_empty")

    @Test fun `a full shelf`() = room("shelf_full", full)

    @Test fun `a full shelf at night`() = room("shelf_night", full, pet(30, night), night)

    @Test
    @Config(qualifiers = "w800dp-h360dp-land-xhdpi")
    fun `the shelf and the lead are in reach in landscape`() {
        artScale = 2f
        val wide = HabitatLayout(width = 800, height = 360, dpPerArt = 1f)
        val see = { screen: Bitmap -> assertUncovered(screen, wide.shelfPlaces + wide.lead) }
        room("shelf_landscape", full, check = see) {
            tapMiddle(wide.shelfTarget, dpPerArt = 1f)
            tapMiddle(wide.leadTarget, dpPerArt = 1f)
        }
        assertThat(openings).isEqualTo(1)
        assertThat(walks).isEqualTo(1)
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun `a touch on the stats panel doesn't go through it`() {
        artScale = 4f
        val small = HabitatLayout(width = 180, height = 320, dpPerArt = 2f)
        room("shelf_through_panel", full) { tap(ArtPoint(small.shelf.x + 20, small.shelf.y + 12)) }
        assertThat(openings).isEqualTo(0)
    }

    /** That the cream stats panel isn't over any of these 16x16 cells. The baseboard is cream too, but only two rows of a cell. */
    private fun assertUncovered(
        screen: Bitmap,
        cells: List<ArtPoint>,
    ) {
        val scale = artScale.toInt()
        for (cell in cells) {
            val covered =
                (0 until FIND_SIZE * FIND_SIZE).count { i ->
                    screen[(cell.x + i % FIND_SIZE) * scale, (cell.y + i / FIND_SIZE) * scale] == Cream.toArgb()
                }
            assertWithMessage("panel over $cell").that(covered).isAtMost(32)
        }
    }

    @Test
    @Config(qualifiers = "w360dp-h640dp-xhdpi")
    fun `the shelf and the lead are in reach on a small phone`() {
        artScale = 4f
        val small = HabitatLayout(width = 180, height = 320, dpPerArt = 2f)
        val see = { screen: Bitmap -> assertUncovered(screen, small.shelfPlaces.take(2) + small.lead) }
        room("shelf_small", full, check = see) {
            tap(small.shelfPlaces.first().let { ArtPoint(it.x + 8, it.y + 12) })
            tap(ArtPoint(small.lead.x + 12, small.lead.y + 20))
        }
        assertThat(openings).isEqualTo(1)
        assertThat(walks).isEqualTo(1)
    }

    @Test fun `tapping the lead takes the cat out`() {
        room("lead_tapped") { tapMiddle(layout.leadTarget) }
        assertThat(walks).isEqualTo(1)
    }

    @Test fun `a tired cat stays in, and says so`() {
        room("lead_tired", pet = pet(30, stats = PetStats(80f, 80f, 80f, 35f)), clock = looperClock) { vm ->
            tapMiddle(layout.leadTarget)
            assertThat(CatSpeech.on(Occasion.TooTired)).contains(vm.state.value.activePhrase)
        }
        assertThat(walks).isEqualTo(0)
    }

    @Test fun `tapping the shelf opens the cabinet`() {
        room("shelf_tapped", full) { tapMiddle(layout.shelfTarget) }
        assertThat(openings).isEqualTo(1)
    }

    @Test fun `a screen reader finds the lead and the shelf`() {
        room("shelf_screen_reader", full.take(2) + listOf(null, null)) {
            val clicks =
                semantics().associate {
                    it.getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull() to it.getOrNull(SemanticsActions.OnClick)
                }
            assertThat(clicks["Lead"]?.label).isEqualTo("Go for a walk")
            assertThat(clicks["Shelf, 2 finds"]?.label).isEqualTo("Open the cabinet")
        }
    }

    @Test fun `what has just been brought home sparkles`() =
        room("shelf_new_find", full.take(3) + null, clock = looperClock) { vm ->
            vm.onHomecoming(WalkResult(1, searches = 6, find = Find.RedLeaf))
            assertThat(vm.justFound.value).isEqualTo(Find.RedLeaf)
            idle(3_100)
            assertThat(vm.justFound.value).isNull()
            vm.onHomecoming(WalkResult(1, searches = 6, find = Find.RedLeaf))
        }
}
