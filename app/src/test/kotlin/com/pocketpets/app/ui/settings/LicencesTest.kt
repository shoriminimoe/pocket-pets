package com.pocketpets.app.ui.settings

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import java.io.File

class LicencesTest {
    private val inRepo = File("../docs/licenses/Jersey10-OFL.txt").readText()

    @Test fun `the app brings along the same licence as the repo`() {
        assertThat(File("src/main/res/raw/jersey10_ofl.txt").readText()).isEqualTo(inRepo)
    }

    private fun words(text: String) = text.split(Regex("\\s+")).filter { it.isNotEmpty() && it.any { c -> c != '-' } }

    @Test fun `nothing but the ruled lines and the breaks is left out of it`() {
        val withoutDashes = inRepo.lines().filterNot { it.startsWith("---") }.joinToString("\n")
        assertThat(words(paragraphsOf(inRepo).joinToString(" "))).containsExactlyElementsIn(words(withoutDashes)).inOrder()
    }

    @Test fun `lines are joined, and headings stay on their own`() {
        val paragraphs = paragraphsOf(inRepo)
        assertThat(paragraphs.filter { '\n' in it || "---" in it }).isEmpty()
        assertThat(paragraphs).containsAtLeast(
            "SIL OPEN FONT LICENSE Version 1.1 - 26 February 2007",
            "PREAMBLE",
            "DEFINITIONS",
            "PERMISSION & CONDITIONS",
            "1) Neither the Font Software nor any of its individual components, in Original or Modified Versions, may be sold by itself.",
            "TERMINATION",
            "DISCLAIMER",
        )
        assertThat(paragraphs.last()).startsWith("THE FONT SOFTWARE IS PROVIDED")
        assertThat(paragraphs.last()).endsWith("OTHER DEALINGS IN THE FONT SOFTWARE.")
    }
}
