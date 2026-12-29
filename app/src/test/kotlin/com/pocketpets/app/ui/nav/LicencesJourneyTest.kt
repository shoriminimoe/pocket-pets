package com.pocketpets.app.ui.nav

import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import com.google.common.truth.Truth.assertThat
import org.junit.Test

class LicencesJourneyTest : JourneyTest() {
    /** The licence is a long text: from the top to the last line. */
    private fun scrollToTheEnd() {
        val page = semantics().single { it.getOrNull(SemanticsActions.ScrollBy) != null }
        val range = page[SemanticsProperties.VerticalScrollAxisRange]
        assertThat(range.maxValue()).isGreaterThan(0f)
        page[SemanticsActions.ScrollBy].action!!(0f, range.maxValue())
        idle(1_000)
        assertThat(range.value()).isEqualTo(range.maxValue())
    }

    @Test fun `the font's licence opens from the settings, and leads back there`() {
        render("licences", afterStart = {
            waitFor("room") { sees("Settings") && sees("Lead") }
            click("Settings")
            for (leave in listOf({ click("Back") }, { activity.onBackPressedDispatcher.onBackPressed() })) {
                waitFor("settings") { sees("Vibration") }
                click("Licences")
                waitFor("licence") { sees("SIL OPEN FONT LICENSE") && !sees("Vibration") }
                assertThat(sees("Copyright 2023 The Soft Type Project Authors")).isTrue()
                scrollToTheEnd()
                assertThat(sees("THE FONT SOFTWARE IS PROVIDED")).isTrue()
                leave()
            }
            waitFor("settings") { sees("Vibration") && !sees("SIL OPEN") }
            click("Licences")
            waitFor("licence") { sees("SIL OPEN FONT LICENSE") && !sees("Vibration") }
        }) { AppNav() }
    }
}
