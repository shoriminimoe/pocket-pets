package com.pocketpets.app.domain

import com.google.common.truth.Truth.assertThat
import org.junit.Test
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class StatAdjustmentsTest {
    private val t0 = Instant.parse("2026-01-01T12:00:00Z")

    private fun pet(
        level: Float = 40f,
        poopCount: Int = 0,
    ) = Pet(
        id = 1,
        name = "Whiskers",
        species = Species.CAT,
        bornAt = t0,
        stats = PetStats(level, level, level, level),
        lastTickAt = t0,
        isActive = true,
        poopCount = poopCount,
        lastFedAt = null,
    )

    @Test fun `feeding adds 40 hunger and 5 happiness and records when`() {
        val now = t0 + 1.hours
        assertThat(StatAdjustments.feed(pet(), now))
            .isEqualTo(pet().copy(stats = PetStats(hunger = 80f, cleanliness = 40f, happiness = 45f, energy = 40f), lastFedAt = now))
    }

    @Test fun `feeding caps hunger and happiness at 100`() {
        assertThat(StatAdjustments.feed(pet(level = 98f), t0).stats)
            .isEqualTo(PetStats(hunger = 100f, cleanliness = 98f, happiness = 100f, energy = 98f))
    }

    @Test fun `cleaning takes away one poop and leaves the stats alone`() {
        assertThat(StatAdjustments.clean(pet(poopCount = 2))).isEqualTo(pet(poopCount = 1))
    }

    @Test fun `cleaning with no poops adds 10 cleanliness`() {
        assertThat(StatAdjustments.clean(pet()))
            .isEqualTo(pet().copy(stats = PetStats(hunger = 40f, cleanliness = 50f, happiness = 40f, energy = 40f)))
    }

    @Test fun `cleaning caps cleanliness at 100`() {
        assertThat(StatAdjustments.clean(pet(level = 95f)).stats.cleanliness).isEqualTo(100f)
    }

    @Test fun `petting adds 5 happiness`() {
        assertThat(StatAdjustments.pet(pet()))
            .isEqualTo(pet().copy(stats = PetStats(hunger = 40f, cleanliness = 40f, happiness = 45f, energy = 40f)))
    }

    @Test fun `petting caps happiness at 100`() {
        assertThat(StatAdjustments.pet(pet(level = 98f)).stats.happiness).isEqualTo(100f)
    }

    @Test fun `talking adds 2 happiness`() {
        assertThat(StatAdjustments.talk(pet()))
            .isEqualTo(pet().copy(stats = PetStats(hunger = 40f, cleanliness = 40f, happiness = 42f, energy = 40f)))
    }

    @Test fun `talking caps happiness at 100`() {
        assertThat(StatAdjustments.talk(pet(level = 99f)).stats.happiness).isEqualTo(100f)
    }

    @Test fun `grooming adds 25 cleanliness and 2 happiness`() {
        assertThat(StatAdjustments.groom(pet()))
            .isEqualTo(pet().copy(stats = PetStats(hunger = 40f, cleanliness = 65f, happiness = 42f, energy = 40f)))
    }

    @Test fun `grooming caps cleanliness and happiness at 100`() {
        assertThat(StatAdjustments.groom(pet(level = 99f)).stats)
            .isEqualTo(PetStats(hunger = 99f, cleanliness = 100f, happiness = 100f, energy = 99f))
    }
}
