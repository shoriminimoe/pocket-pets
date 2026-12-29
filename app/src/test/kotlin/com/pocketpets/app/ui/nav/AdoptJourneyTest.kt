package com.pocketpets.app.ui.nav

import com.google.common.truth.Truth.assertThat
import org.junit.Test

/** From the list of pets to one more. */
class AdoptJourneyTest : JourneyTest() {
    @Test fun `back leaves the app from the room of a cat that was just adopted`() {
        render("journey_adopt", afterStart = {
            waitFor("room") { sees("Switch pet") && sees("Lead") }
            click("Switch pet")
            waitFor("list") { sheetShows("Adopt new pet") }
            clickInSheet("Adopt new pet")
            waitFor("litter") { sees("Adopt a Pet") }
            adoptAKitten("Pepper")
            waitFor("Pepper in the room") { sees("Pepper") && sees("Lead") && !sees("Adopt a Pet") }
            assertThat(activity.onBackPressedDispatcher.hasEnabledCallbacks()).isFalse()
        }) { AppNav() }
    }
}
