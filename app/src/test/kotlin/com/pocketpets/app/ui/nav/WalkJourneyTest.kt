package com.pocketpets.app.ui.nav

import android.view.HapticFeedbackConstants
import android.view.View
import android.view.ViewGroup
import androidx.activity.ComponentDialog
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsConfiguration
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.core.view.children
import androidx.test.core.app.ApplicationProvider
import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.LocalDeepLinkPetId
import com.pocketpets.app.PocketPetsApp
import com.pocketpets.app.data.db.CarriedFindEntity
import com.pocketpets.app.di.AppContainer
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.Species
import com.pocketpets.app.domain.park.Find
import com.pocketpets.app.domain.speech.CatSpeech
import com.pocketpets.app.domain.speech.Occasion
import com.pocketpets.app.testing.update
import com.pocketpets.app.ui.ScreenTest
import com.pocketpets.app.ui.pet.ArtPoint
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.robolectric.Shadows.shadowOf
import org.robolectric.shadows.ShadowDialog
import java.util.TimeZone

/** The whole app, with a real database, from the lead to the shelf. */
class WalkJourneyTest : ScreenTest() {
    private val zone = TimeZone.getDefault()
    private lateinit var container: AppContainer
    private var cat = 0L

    @Before fun startApp() {
        TimeZone.setDefault(TimeZone.getTimeZone("UTC"))
        container = AppContainer(ApplicationProvider.getApplicationContext(), looperClock)
        ApplicationProvider.getApplicationContext<PocketPetsApp>().container = container
        cat = runBlocking { container.petRepository.adopt("Biscuit", Species.CAT, Coat.Ginger) }
    }

    @After fun stopApp() {
        container.database.close()
        TimeZone.setDefault(zone)
    }

    private val SemanticsConfiguration.label
        get() =
            getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
                ?: getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }

    private fun sees(label: String) = semantics().any { it.label?.startsWith(label) == true }

    private fun click(label: String) {
        val node = semantics().firstOrNull { it.label?.startsWith(label) == true && it.getOrNull(SemanticsActions.OnClick) != null }
        checkNotNull(node?.getOrNull(SemanticsActions.OnClick)?.action) { "no $label among ${semantics().map { it.label }}" }.invoke()
        idle(100)
    }

    /** The database has threads of its own, so give those some real time too. */
    private fun waitFor(
        what: String,
        each: () -> Unit = {},
        condition: () -> Boolean,
    ) {
        repeat(1_500) {
            if (condition()) return
            each()
            idle(100)
            Thread.sleep(2)
        }
        error("no $what among ${semantics().map { it.label }}")
    }

    private fun walkEvents() =
        runBlocking(Dispatchers.IO) {
            container.database.query("SELECT COUNT(*) FROM care_events WHERE kind = 'walk'", null).use {
                it.moveToFirst()
                it.getInt(0)
            }
        }

    private fun finds() =
        runBlocking {
            container.database
                .findDao()
                .observe()
                .first()
        }

    private fun energy() = runBlocking { checkNotNull(container.petRepository.getById(cat)).stats.energy }

    private fun goOut() {
        waitFor("lead") { sees("Lead") }
        idle(500)
        click("Lead")
        waitFor("park") { sees("6 searches left") }
    }

    @Test fun `a first walk brings something home, once`() {
        val before = energy()
        render("journey_home", afterStart = {
            waitFor("empty shelf") { sees("Empty shelf") }
            goOut()
            // The cat may be distracted on the way, and even find something there.
            waitFor("searched bush", each = { if (sees("Keep")) click("Keep") else click("Bush") }) { sees("Bush, searched") }
            idle(1_500)
            assertThat(finds()).isEmpty()
            click("Go home")
            if (sees("6 searches left")) click("Go home")
            waitFor("shelf with a find") { sees("Shelf, 1 find") }
            assertThat(finds().single().finder).isEqualTo("Biscuit")
            assertThat(finds().single().shelf).isEqualTo(0)
            assertThat(walkEvents()).isEqualTo(1)
            assertThat(before - energy()).isIn(
                com.google.common.collect.Range
                    .closed(14f, 17f),
            )

            goOut()
            click("Go home")
            waitFor("living room") { sees("Shelf, 1 find") }
            assertThat(walkEvents()).isEqualTo(1)
            assertThat(finds()).hasSize(1)

            click("Shelf, 1 find")
        }) { AppNav() }
    }

    @Test fun `what the cat carried when the app was closed is on the shelf at the next start`() {
        runBlocking { container.database.findDao().carry(CarriedFindEntity(Find.Marble.name, cat)) }
        render("journey_restart", afterStart = {
            waitFor("shelf with a find") { sees("Shelf, 1 find") }
        }) { AppNav() }
        assertThat(finds().single().find).isEqualTo("Marble")
        assertThat(walkEvents()).isEqualTo(0)
    }

    @Test fun `turning the phone during a walk leaves the find in the cat's mouth`() {
        runBlocking {
            container.settle()
            container.database.findDao().carry(CarriedFindEntity(Find.Marble.name, cat))
            container.settle()
            assertThat(
                container.database
                    .findDao()
                    .carried()
                    ?.find,
            ).isEqualTo("Marble")
        }
        assertThat(finds()).isEmpty()
    }

    @Test fun `a notification only picks the pet once, so another one can go for a walk`() {
        val other = runBlocking { container.petRepository.adopt("Marmalade", Species.CAT, Coat.Ginger) }
        render("journey_deep_link", afterStart = {
            waitFor("Biscuit") { sees("Biscuit") }
            runBlocking { container.petRepository.setActive(other) }
            waitFor("Marmalade") { sees("Marmalade") }
            goOut()
            click("Go home")
            waitFor("living room") { sees("Lead") }
            idle(1_000)
            Thread.sleep(50)
            idle(500)
            assertThat(sees("Marmalade")).isTrue()
        }) {
            CompositionLocalProvider(LocalDeepLinkPetId provides cat) { AppNav() }
        }
    }

    @Test fun `a pet that was switched to during a walk doesn't claim the find`() {
        val other = runBlocking { container.petRepository.adopt("Marmalade", Species.CAT, Coat.Ginger) }
        runBlocking { container.petRepository.setActive(cat) }
        val claims = (CatSpeech.on(Occasion.BroughtHome) + CatSpeech.on(Occasion.BroughtRare)).map { it.animal }
        render("journey_switched", afterStart = {
            waitFor("Biscuit") { sees("Biscuit") }
            goOut()
            waitFor("searched bush", each = { if (sees("Keep")) click("Keep") else click("Bush") }) { sees("Bush, searched") }
            runBlocking { container.petRepository.setActive(other) }
            idle(1_500)
            click("Go home")
            waitFor("living room") { sees("Marmalade") && sees("Lead") }
            waitFor("shelf with a find") { sees("Shelf, 1 find") }
            repeat(10) {
                idle(100)
                Thread.sleep(5)
                assertThat(claims.filter(::sees)).isEmpty()
            }
            assertThat(finds().single().finder).isEqualTo("Biscuit")
        }) { AppNav() }
    }

    @Test fun `the kitten that is adopted walks into the room in its own coat`() {
        runBlocking(Dispatchers.IO) { container.database.clearAllTables() }
        render("journey_adopt", afterStart = {
            waitFor("litter") { sees("Adopt a Pet") }
            repeat(2) { click("Meet another litter") }
            val kitten = semantics().last { it.getOrNull(SemanticsProperties.Role) == Role.RadioButton }
            val coat = Coat.entries.single { "${it.label} kitten".equals(kitten.label, ignoreCase = true) }
            click(kitten.label!!)
            val field = semantics().single { it.getOrNull(SemanticsActions.SetText) != null }
            field[SemanticsActions.SetText].action!!(AnnotatedString("Pepper"))
            idle(100)
            click("Adopt")
            waitFor("living room") { sees("Pepper") && sees("Lead") }
            val pets = runBlocking { container.petRepository.observeAll().first() }
            assertThat(pets.map { it.name to it.coat }).containsExactly("Pepper" to coat)
        }) { AppNav() }
    }

    /** The sheet is in a window of its own. */
    private val sheet get() = ShadowDialog.getLatestDialog() as ComponentDialog

    private fun inSheet() = nodes(checkNotNull(sheet.window).decorView).map { it.config }

    private fun sheetShows(label: String) = ShadowDialog.getLatestDialog() != null && inSheet().any { it.label?.startsWith(label) == true }

    private fun clickInSheet(label: String) {
        inSheet().single { it.label == label && it.getOrNull(SemanticsActions.OnClick) != null }[SemanticsActions.OnClick].action!!()
        idle(100)
    }

    @Test fun `a pet gets a new name from the list, and the room shows it`() {
        render("journey_rename", afterStart = {
            waitFor("Biscuit") { sees("Biscuit") }
            click("Switch pet")
            waitFor("list") { sheetShows("Rename Biscuit") }
            clickInSheet("Rename Biscuit")
            sheet.onBackPressedDispatcher.onBackPressed()
            idle(500)
            assertThat(sheet.isShowing).isTrue()
            assertThat(sheetShows("Your pets")).isTrue()

            clickInSheet("Rename Biscuit")
            val field = inSheet().single { it.getOrNull(SemanticsActions.SetText) != null }
            field[SemanticsActions.SetText].action!!(AnnotatedString("Pepper"))
            idle(100)
            clickInSheet("Save")
            waitFor("new name in the list") { sheetShows("Rename Pepper") }
            waitFor("new name in the room") { sees("Pepper") }
            assertThat(runBlocking { container.petRepository.getById(cat) }?.name).isEqualTo("Pepper")
        }) { AppNav() }
    }

    /** Picks the scoop up out of the tray and returns what the phone was asked to do, or null. */
    private fun feltPickingUp(): Int? {
        val scoop = nodes().single { it.config.label == "Scoop" }
        val at = scoop.boundsInRoot.center.let { ArtPoint((it.x / artScale).toInt(), (it.y / artScale).toInt()) }
        tap(at)

        fun views(view: View): List<View> = listOf(view) + ((view as? ViewGroup)?.children?.flatMap(::views)?.toList() ?: emptyList())
        return views(activity.window.decorView).map { shadowOf(it).lastHapticFeedbackPerformed() }.singleOrNull { it != -1 }
    }

    @Test fun `the phone vibrates unless that is switched off`() {
        render("journey_vibration", afterStart = {
            waitFor("tray") { sees("Scoop") && sees("Biscuit") }
            idle(500)
            assertThat(feltPickingUp()).isEqualTo(HapticFeedbackConstants.LONG_PRESS)
        }) { AppNav() }
        try {
            render("journey_no_vibration", afterStart = {
                waitFor("settings button") { sees("Settings") && sees("Biscuit") }
                click("Settings")
                waitFor("switch") { sees("Vibration") }
                click("Vibration")
                waitFor("saved setting") { runBlocking { !container.settings.vibrationOn.first() } }
                click("Back")
                waitFor("tray") { sees("Scoop") && sees("Biscuit") }
                idle(500)
                assertThat(feltPickingUp()).isNull()
            }) { AppNav() }
        } finally {
            // All tests in a process share one store.
            runBlocking { container.settings.setVibrationOn(true) }
        }
    }

    @Test fun `a cat that catches a fish comes home less hungry`() {
        runBlocking {
            val pets = container.database.petDao()
            pets.update(checkNotNull(pets.getById(cat)).copy(hunger = 50f))
        }
        render("journey_fishing", afterStart = {
            goOut()
            // The cat may be distracted on the way, and even find something there.
            waitFor("crouching cat", each = { if (sees("Keep")) click("Keep") else click("Pond") }) { sees("The pond") }
            val thereIsAFish = "The pond, with a fish in front of Biscuit"
            waitFor("fish") { sees(thereIsAFish) }
            click(thereIsAFish)
            idle(1_500)
            if (sees("Eat the")) click("Eat the")
            idle(3_000)
            click("Go home")
            waitFor("living room") { sees("Lead") }
            waitFor("saved walk") { walkEvents() == 1 }
            val food = runBlocking { checkNotNull(container.petRepository.getById(cat)).stats.hunger }
            assertThat(food).isIn(
                com.google.common.collect.Range
                    .closed(64f, 65f),
            )
        }) { AppNav() }
    }
}
