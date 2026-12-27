package com.pocketpets.app.domain

import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.domain.Coat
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
        coat = Coat.Ginger,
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

    @Test fun `sorting out a surprise adds 5 happiness`() {
        assertThat(StatAdjustments.sortOut(pet())).isEqualTo(pet().copy(stats = PetStats(40f, 40f, 45f, 40f)))
        assertThat(StatAdjustments.sortOut(pet(level = 98f)).stats.happiness).isEqualTo(100f)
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

    private fun afterPlay(
        leaps: Int,
        happiness: Float = 50f,
        energy: Float = 80f,
    ): PetStats {
        val before = pet().copy(stats = PetStats(hunger = 40f, cleanliness = 40f, happiness = happiness, energy = energy))
        val after = StatAdjustments.play(before, leaps)
        assertThat(after.copy(stats = before.stats)).isEqualTo(before)
        return after.stats
    }

    @Test fun `each leap adds 2 happiness and costs 1 energy`() {
        assertThat(afterPlay(leaps = 5)).isEqualTo(PetStats(hunger = 40f, cleanliness = 40f, happiness = 60f, energy = 75f))
    }

    @Test fun `a round adds at most 20 happiness and costs at most 10 energy`() {
        assertThat(afterPlay(leaps = 15)).isEqualTo(PetStats(hunger = 40f, cleanliness = 40f, happiness = 70f, energy = 70f))
    }

    @Test fun `playing caps happiness at 100`() {
        assertThat(afterPlay(leaps = 10, happiness = 95f).happiness).isEqualTo(100f)
    }

    @Test fun `playing never takes energy below 30`() {
        assertThat(afterPlay(leaps = 10, energy = 33f).energy).isEqualTo(30f)
    }

    @Test fun `a cat already below 30 loses no energy`() {
        assertThat(afterPlay(leaps = 10, energy = 20f).energy).isEqualTo(20f)
    }

    private fun afterHideAndSeek(
        rounds: Int,
        happiness: Float = 50f,
        energy: Float = 80f,
    ): PetStats {
        val before = pet().copy(stats = PetStats(hunger = 40f, cleanliness = 40f, happiness = happiness, energy = energy))
        return StatAdjustments.hideAndSeek(before, rounds).stats
    }

    @Test fun `each round of hide and seek adds 5 happiness and costs 1 energy`() {
        assertThat(afterHideAndSeek(rounds = 1)).isEqualTo(PetStats(hunger = 40f, cleanliness = 40f, happiness = 55f, energy = 79f))
        assertThat(afterHideAndSeek(rounds = 3)).isEqualTo(PetStats(hunger = 40f, cleanliness = 40f, happiness = 65f, energy = 77f))
    }

    @Test fun `hide and seek has the same limits as the mouse`() {
        assertThat(afterHideAndSeek(rounds = 3, happiness = 95f).happiness).isEqualTo(100f)
        assertThat(afterHideAndSeek(rounds = 3, energy = 31f).energy).isEqualTo(30f)
        assertThat(afterHideAndSeek(rounds = 3, energy = 20f).energy).isEqualTo(20f)
    }

    @Test fun `a cat has room for a meal if none of it would be wasted`() {
        fun hasRoom(hunger: Float) =
            pet(level = 50f).let { StatAdjustments.hasRoomForMeal(it.copy(stats = it.stats.copy(hunger = hunger))) }
        assertThat(hasRoom(0f)).isTrue()
        assertThat(hasRoom(60f)).isTrue()
        assertThat(hasRoom(60.5f)).isFalse()
        assertThat(hasRoom(100f)).isFalse()
    }

    private fun afterWalk(
        searches: Int,
        energy: Float = 80f,
        happiness: Float = 50f,
    ) = StatAdjustments.walk(pet().copy(stats = PetStats(40f, 40f, happiness, energy)), searches).stats

    @Test fun `a walk costs 15 energy and gives 2 happiness for each place searched`() {
        assertThat(afterWalk(searches = 1)).isEqualTo(PetStats(hunger = 40f, cleanliness = 40f, happiness = 52f, energy = 65f))
        assertThat(afterWalk(searches = 6)).isEqualTo(PetStats(hunger = 40f, cleanliness = 40f, happiness = 62f, energy = 65f))
    }

    @Test fun `each fish it eats on a walk gives 15 food, and is no meal`() {
        val hungry = pet().copy(stats = PetStats(40f, 40f, 50f, 80f), lastFedAt = null)
        val after = StatAdjustments.walk(hungry, searches = 3, eaten = 2)
        assertThat(after.stats.hunger).isEqualTo(70f)
        assertThat(after.stats.happiness).isEqualTo(56f)
        assertThat(after.lastFedAt).isNull()
        assertThat(StatAdjustments.walk(hungry.copy(stats = PetStats(90f, 40f, 50f, 80f)), 6, eaten = 6).stats.hunger).isEqualTo(100f)
    }

    @Test fun `a walk without a search changes nothing`() {
        assertThat(afterWalk(searches = 0)).isEqualTo(PetStats(hunger = 40f, cleanliness = 40f, happiness = 50f, energy = 80f))
    }

    @Test fun `a walk never tires a cat below 30`() {
        assertThat(afterWalk(searches = 6, energy = 40f).energy).isEqualTo(30f)
        assertThat(afterWalk(searches = 6, energy = 20f).energy).isEqualTo(20f)
    }

    @Test fun `a cat needs 40 energy to go for a walk`() {
        fun canWalk(energy: Float) = StatAdjustments.canWalk(pet().copy(stats = PetStats(40f, 40f, 40f, energy)))
        assertThat(canWalk(40f)).isTrue()
        assertThat(canWalk(39.9f)).isFalse()
    }
}
