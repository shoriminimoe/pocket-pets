package com.pocketpets.app.ui.nav

import androidx.activity.ComponentDialog
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsConfiguration
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.text.AnnotatedString
import androidx.test.core.app.ApplicationProvider
import com.pocketpets.app.PocketPetsApp
import com.pocketpets.app.di.AppContainer
import com.pocketpets.app.domain.Coat
import com.pocketpets.app.domain.Species
import com.pocketpets.app.ui.ScreenTest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.robolectric.shadows.ShadowDialog
import java.util.TimeZone

/** The whole app, with a real database and one pet, Biscuit. */
abstract class JourneyTest : ScreenTest() {
    private val zone = TimeZone.getDefault()
    protected lateinit var container: AppContainer
    protected var cat = 0L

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

    protected val SemanticsConfiguration.label
        get() =
            getOrNull(SemanticsProperties.ContentDescription)?.firstOrNull()
                ?: getOrNull(SemanticsProperties.Text)?.joinToString(" ") { it.text }

    protected fun sees(label: String) = semantics().any { it.label?.startsWith(label) == true }

    protected fun click(label: String) {
        val node = semantics().firstOrNull { it.label?.startsWith(label) == true && it.getOrNull(SemanticsActions.OnClick) != null }
        checkNotNull(node?.getOrNull(SemanticsActions.OnClick)?.action) { "no $label among ${semantics().map { it.label }}" }.invoke()
        idle(100)
    }

    /** On the adoption screen. */
    protected fun adoptAKitten(name: String) {
        click(semantics().first { it.getOrNull(SemanticsProperties.Role) == Role.RadioButton }.label!!)
        semantics()
            .single { it.getOrNull(SemanticsActions.SetText) != null }[SemanticsActions.SetText]
            .action!!(AnnotatedString(name))
        idle(100)
        click("Adopt")
    }

    /** The sheet is in a window of its own. */
    protected val sheet get() = ShadowDialog.getLatestDialog() as ComponentDialog

    protected fun inSheet() = nodes(checkNotNull(sheet.window).decorView).map { it.config }

    protected fun sheetShows(label: String) =
        ShadowDialog.getLatestDialog() != null && inSheet().any { it.label?.startsWith(label) == true }

    protected fun clickInSheet(label: String) {
        inSheet().single { it.label == label && it.getOrNull(SemanticsActions.OnClick) != null }[SemanticsActions.OnClick].action!!()
        idle(100)
    }

    /** The database has threads of its own, so give those some real time too. */
    protected fun waitFor(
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

    protected fun walkEvents() =
        runBlocking(Dispatchers.IO) {
            container.database.query("SELECT COUNT(*) FROM care_events WHERE kind = 'walk'", null).use {
                it.moveToFirst()
                it.getInt(0)
            }
        }

    protected fun finds(petId: Long = cat) =
        runBlocking {
            container.database
                .findDao()
                .observe(petId)
                .first()
        }

    protected fun goOut() {
        waitFor("lead") { sees("Lead") }
        idle(500)
        click("Lead")
        waitFor("park") { sees("6 searches left") }
    }
}
