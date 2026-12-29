package com.pocketpets.app.domain

import com.google.common.truth.Truth.assertThat
import com.pocketpets.app.domain.Coat
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TimeZoneContext
import org.junit.Test
import kotlin.time.Instant

class StatDecayTest {
    private val t0 = Instant.parse("2026-01-01T12:00:00Z")

    /** UTC-6 in January. */
    private val chicago = TimeZoneContext.System.get("America/Chicago")

    private fun pet(
        hunger: Float = 100f,
        cleanliness: Float = 100f,
        happiness: Float = 100f,
        energy: Float = 100f,
        poopCount: Int = 0,
        lastTickAt: Instant = t0,
        lastFedAt: Instant? = null,
    ) = Pet(
        id = 1,
        name = "Test",
        species = Species.CAT,
        coat = Coat.Ginger,
        bornAt = t0,
        stats = PetStats(hunger, cleanliness, happiness, energy),
        lastTickAt = lastTickAt,
        isActive = true,
        poopCount = poopCount,
        lastFedAt = lastFedAt,
    )

    private fun Instant.plusHours(h: Int) = Instant.fromEpochMilliseconds(toEpochMilliseconds() + h * 3_600_000L)

    @Test fun `no time elapsed = no change`() {
        val p = pet()
        val out = StatDecay.tick(p, t0, TimeZone.UTC)
        assertThat(out.stats).isEqualTo(p.stats)
        assertThat(out.lastTickAt).isEqualTo(t0)
    }

    @Test fun `hunger decays 8 per hour`() {
        val out = StatDecay.tick(pet(), t0.plusHours(1), TimeZone.UTC)
        assertThat(out.stats.hunger).isWithin(0.01f).of(92f)
    }

    @Test fun `cleanliness decays 3 per hour with no poops`() {
        val out = StatDecay.tick(pet(poopCount = 0), t0.plusHours(2), TimeZone.UTC)
        assertThat(out.stats.cleanliness).isWithin(0.01f).of(94f)
    }

    @Test fun `cleanliness decays faster with poops`() {
        // 3 base + 5 per poop * 2 poops = 13/hr
        val out = StatDecay.tick(pet(poopCount = 2), t0.plusHours(1), TimeZone.UTC)
        assertThat(out.stats.cleanliness).isWithin(0.01f).of(87f)
    }

    @Test fun `happiness decays 2 per hour`() {
        val out = StatDecay.tick(pet(), t0.plusHours(3), TimeZone.UTC)
        assertThat(out.stats.happiness).isWithin(0.01f).of(94f)
    }

    @Test fun `energy decays 4 per hour while awake`() {
        // t0 = noon UTC, +1h = 1pm — awake.
        val out = StatDecay.tick(pet(), t0.plusHours(1), TimeZone.UTC)
        assertThat(out.stats.energy).isWithin(0.01f).of(96f)
    }

    @Test fun `energy recovers during the local night even when it is day in UTC`() {
        val fiveAm = Instant.parse("2026-01-02T11:00:00Z")
        val out = StatDecay.tick(pet(energy = 50f, lastTickAt = fiveAm), fiveAm.plusHours(1), chicago)
        assertThat(out.stats.energy).isWithin(0.01f).of(62f)
    }

    /** Half-hourly, as the worker does it. */
    private fun live(
        from: Pet,
        hours: Int,
    ) = (1..hours * 2).fold(from) { pet, half ->
        StatDecay.tick(pet, Instant.fromEpochMilliseconds(from.lastTickAt.toEpochMilliseconds() + half * 1_800_000L), TimeZone.UTC)
    }

    @Test fun `a night's sleep refills even an exhausted cat`() {
        val bedtime = Instant.parse("2026-01-01T22:00:00Z")
        assertThat(live(pet(energy = 0f, lastTickAt = bedtime), hours = 9).stats.energy).isEqualTo(100f)
    }

    @Test fun `a cat is as lively after a month as on its first day`() {
        val morning = Instant.parse("2026-01-01T07:00:00Z")

        fun eveningAfter(days: Int) = live(pet(lastTickAt = morning), hours = days * 24 + 15).stats.energy
        assertThat(eveningAfter(days = 30)).isWithin(0.1f).of(eveningAfter(days = 0))
        assertThat(eveningAfter(days = 30)).isAtLeast(30f)
    }

    @Test fun `energy after one long gap counts every day and every night in it`() {
        val morning = Instant.parse("2026-01-01T08:00:00Z")

        fun energyAfter(hours: Int) = StatDecay.tick(pet(lastTickAt = morning), morning.plusHours(hours), TimeZone.UTC).stats.energy
        // Down to 44 by 22:00, full again at 7:00, and an hour of the next day.
        assertThat(energyAfter(24)).isWithin(0.01f).of(96f)
        assertThat(energyAfter(36)).isWithin(0.01f).of(48f)
        assertThat(energyAfter(72)).isWithin(0.01f).of(96f)
    }

    @Test fun `the night the clocks go forward is an hour shorter`() {
        val bedtime = Instant.parse("2026-03-08T04:00:00Z")
        // 8 hours of sleep until 7:00, and an hour awake.
        val out = StatDecay.tick(pet(energy = 0f, lastTickAt = bedtime), bedtime.plusHours(9), chicago)
        assertThat(out.stats.energy).isWithin(0.01f).of(92f)
    }

    @Test fun `energy drains in the local evening even when it is night in UTC`() {
        val fivePm = Instant.parse("2026-01-01T23:00:00Z")
        val out = StatDecay.tick(pet(energy = 50f, lastTickAt = fivePm), fivePm.plusHours(1), chicago)
        assertThat(out.stats.energy).isWithin(0.01f).of(46f)
    }

    @Test fun `stats clamp at 0`() {
        val out = StatDecay.tick(pet(hunger = 5f), t0.plusHours(2), TimeZone.UTC)
        assertThat(out.stats.hunger).isEqualTo(0f)
    }

    @Test fun `lastTickAt advances`() {
        val later = t0.plusHours(5)
        val out = StatDecay.tick(pet(), later, TimeZone.UTC)
        assertThat(out.lastTickAt).isEqualTo(later)
    }

    @Test fun `poop spawns 30 minutes after feeding when none scheduled`() {
        val fed = t0
        val now = Instant.fromEpochMilliseconds(t0.toEpochMilliseconds() + 35 * 60_000L)
        val out = StatDecay.tick(pet(poopCount = 0, lastFedAt = fed), now, TimeZone.UTC)
        assertThat(out.poopCount).isEqualTo(1)
        assertThat(out.lastFedAt).isNull()
    }

    @Test fun `poop does not spawn before 30 min`() {
        val fed = t0
        val now = Instant.fromEpochMilliseconds(t0.toEpochMilliseconds() + 25 * 60_000L)
        val out = StatDecay.tick(pet(poopCount = 0, lastFedAt = fed), now, TimeZone.UTC)
        assertThat(out.poopCount).isEqualTo(0)
    }

    @Test fun `poop count caps at MAX_POOPS`() {
        val fed = t0
        val now = Instant.fromEpochMilliseconds(t0.toEpochMilliseconds() + 24 * 3_600_000L)
        val out = StatDecay.tick(pet(poopCount = Pet.MAX_POOPS, lastFedAt = fed), now, TimeZone.UTC)
        assertThat(out.poopCount).isEqualTo(Pet.MAX_POOPS)
    }

    @Test fun `going backwards in time is a no-op`() {
        val earlier = Instant.fromEpochMilliseconds(t0.toEpochMilliseconds() - 1000)
        val out = StatDecay.tick(pet(), earlier, TimeZone.UTC)
        assertThat(out).isEqualTo(pet())
    }
}
