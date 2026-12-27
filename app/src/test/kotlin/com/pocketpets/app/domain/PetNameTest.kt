package com.pocketpets.app.domain

import com.google.common.truth.Truth.assertWithMessage
import org.junit.Test

class PetNameTest {
    @Test fun `a name has 1 to 20 characters, not counting the spaces around it`() {
        for (name in listOf("M", "Miso", "Sir Pounce", " Miso ", "x".repeat(20), " ${"x".repeat(20)} ")) {
            assertWithMessage("'$name'").that(PetName.isValid(name)).isTrue()
        }
        for (name in listOf("", " ", "\n", "x".repeat(21))) assertWithMessage("'$name'").that(PetName.isValid(name)).isFalse()
    }
}
