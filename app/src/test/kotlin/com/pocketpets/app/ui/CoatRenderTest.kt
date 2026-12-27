package com.pocketpets.app.ui

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.lifecycle.SavedStateHandle
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.google.common.truth.Truth.assertWithMessage
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.GrowthStage
import com.pocketpets.app.domain.behavior.CatState
import com.pocketpets.app.domain.behavior.HideGame
import com.pocketpets.app.domain.behavior.HidingPlace
import com.pocketpets.app.domain.behavior.Surprise
import com.pocketpets.app.domain.behavior.Waiting
import com.pocketpets.app.domain.speech.CatSpeech
import com.pocketpets.app.testing.FakeClock
import com.pocketpets.app.testing.FakeCollection
import com.pocketpets.app.ui.park.ParkScreen
import com.pocketpets.app.ui.park.ParkViewModel
import com.pocketpets.app.ui.pet.HabitatLayout
import com.pocketpets.app.ui.pet.PetScreen
import com.pocketpets.app.ui.pet.PetViewModel
import com.pocketpets.app.ui.pet.catSheet
import com.pocketpets.app.ui.pet.tellSheet
import com.pocketpets.app.ui.pixel.decodeArt
import com.pocketpets.app.ui.select.PetList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.android.asCoroutineDispatcher
import kotlinx.coroutines.cancel
import kotlinx.datetime.TimeZone
import org.junit.Test
import kotlin.random.Random
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** The cat has its own coat wherever it is drawn. */
class CoatRenderTest : ScreenTest() {
    private fun art(resId: Int) =
        decodeArt(ApplicationProvider.getApplicationContext<android.content.Context>().resources, resId).asAndroidBitmap()

    private fun Bitmap.colours(): Map<Int, Int> {
        val pixels = IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }
        return pixels.filter { it ushr 24 == 0xFF }.groupingBy { it }.eachCount()
    }

    /** Its commonest colour that a ginger cat doesn't have. */
    private fun marker(
        sheet: Int,
        ginger: Int,
    ): Int = (art(sheet).colours() - art(ginger).colours().keys).maxBy { it.value }.key

    private fun Bitmap.count(colour: Int) = colours()[colour] ?: 0

    private fun room(
        name: String,
        coat: Coat,
        days: Int = 30,
        now: Instant = noon,
        waiting: Waiting? = null,
        afterStart: (PetViewModel) -> Unit = {},
    ): Bitmap {
        lateinit var picture: Bitmap
        val scope = CoroutineScope(SupervisorJob() + Handler(Looper.getMainLooper()).asCoroutineDispatcher())
        val repo = FakeRepo(pet(days, now, coat = coat)).apply { surprise = waiting }
        val vm = PetViewModel(repo, FakeClock(now), TimeZone.UTC, CatSpeech, Random(4), scope)
        try {
            render(name, afterStart = { afterStart(vm) }, check = { picture = it }) {
                PetScreen(vm, onOpenSettings = {}, onOpenSelector = {})
            }
        } finally {
            scope.cancel()
        }
        return picture
    }

    private fun assertOnlyIn(
        coated: Bitmap,
        ginger: Bitmap,
        colour: Int,
        what: String,
    ) {
        val art = (artScale * artScale).toInt()
        assertWithMessage("$what: art pixels in its colour").that((coated.count(colour) - ginger.count(colour)) / art).isAtLeast(8)
    }

    @Test fun `in the room`() {
        for ((stage, days) in mapOf(GrowthStage.BABY to 1, GrowthStage.JUVENILE to 5, GrowthStage.ADULT to 30)) {
            val ginger = room("coat_${stage}_Ginger", Coat.Ginger, days)
            for (coat in Coat.entries - Coat.Ginger) {
                val colour = marker(catSheet(stage, coat), catSheet(stage, Coat.Ginger))
                assertOnlyIn(room("coat_${stage}_$coat", coat, days), ginger, colour, "$coat $stage")
            }
        }
    }

    @Test fun `at night`() {
        for (coat in Coat.entries) room("coat_night_$coat", coat, now = night)
    }

    @Test fun `in hide and seek`() {
        fun hiding(
            coat: Coat,
            place: HidingPlace,
        ) = room("coat_hiding_${place}_$coat", coat) { vm ->
            val spot = HabitatLayout(180, 400, 6 / 2.625f, GrowthStage.ADULT).anchors.hidingSpots.getValue(place)
            vm.behaviorFlow.value =
                vm.behaviorFlow.value.copy(
                    state = CatState.Hidden,
                    position = spot,
                    target = spot,
                    stateUntil = noon + 30.seconds,
                    hide = HideGame(place, tellUntil = noon + 1.seconds),
                )
        }
        val ginger = hiding(Coat.Ginger, HidingPlace.Plant)
        for (coat in Coat.entries - Coat.Ginger) {
            val colour = marker(tellSheet(GrowthStage.ADULT, coat), tellSheet(GrowthStage.ADULT, Coat.Ginger))
            assertOnlyIn(hiding(coat, HidingPlace.Plant), ginger, colour, "$coat tail")
        }
        for (place in HidingPlace.entries) hiding(Coat.Siamese, place)
    }

    @Test fun `tangled in the curtain`() {
        val waiting = Waiting(Surprise.Curtain)
        val colour = marker(tellSheet(GrowthStage.ADULT, Coat.Black), tellSheet(GrowthStage.ADULT, Coat.Ginger))
        val ginger = room("coat_curtain_Ginger", Coat.Ginger, waiting = waiting)
        assertOnlyIn(room("coat_curtain_Black", Coat.Black, waiting = waiting), ginger, colour, "tail")
    }

    private fun park(coat: Coat): Bitmap {
        lateinit var picture: Bitmap
        val scope = CoroutineScope(SupervisorJob() + Handler(Looper.getMainLooper()).asCoroutineDispatcher())
        val vm =
            ParkViewModel(
                1,
                FakeRepo(pet(30, coat = coat)),
                FakeCollection(),
                looperClock,
                TimeZone.UTC,
                CatSpeech,
                SavedStateHandle(),
                scope,
                Random(5),
                scope,
            )
        try {
            render("coat_park_$coat", check = { picture = it }) { ParkScreen(vm, onHome = {}, sounds = {}) }
        } finally {
            scope.cancel()
        }
        return picture
    }

    @Test fun `in the park`() {
        val ginger = park(Coat.Ginger)
        for (coat in Coat.entries - Coat.Ginger) {
            assertOnlyIn(park(coat), ginger, marker(catSheet(GrowthStage.ADULT, coat), catSheet(GrowthStage.ADULT, Coat.Ginger)), "$coat")
        }
    }

    @Test fun `in the list of pets`() {
        val pets = Coat.entries.mapIndexed { i, coat -> pet(30, id = i + 1L, name = coat.name, coat = coat) }
        var picture: Bitmap? = null
        val check: () -> Unit = {
            val lines = semantics().flatMap { it.getOrNull(SemanticsProperties.Text).orEmpty() }.map { it.text }
            assertThat(
                lines,
            ).containsAtLeast("Adult ginger cat · 30 days old", "Adult grey tabby cat · 30 days old", "Adult Siamese cat · 30 days old")
        }
        render("coat_list", afterStart = check, check = { picture = it }) {
            PetList(pets, { GrowthStage.ADULT }, { 30 }, onSelect = {}, onAdopt = {})
        }
        for (coat in Coat.entries - Coat.Ginger) {
            val colour = marker(catSheet(GrowthStage.ADULT, coat), catSheet(GrowthStage.ADULT, Coat.Ginger))
            assertWithMessage("$coat").that(picture!!.count(colour)).isAtLeast(8 * 36)
        }
    }
}
