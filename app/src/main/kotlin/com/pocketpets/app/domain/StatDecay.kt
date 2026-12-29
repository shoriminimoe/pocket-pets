package com.pocketpets.app.domain

import kotlinx.datetime.DateTimeUnit
import kotlinx.datetime.LocalDateTime
import kotlinx.datetime.LocalTime
import kotlinx.datetime.TimeZone
import kotlinx.datetime.TransitionHandler
import kotlinx.datetime.plus
import kotlinx.datetime.toInstant
import kotlinx.datetime.toLocalDateTime
import kotlin.time.DurationUnit
import kotlin.time.Instant

object StatDecay {
    private const val HUNGER_PER_HOUR = 8f
    private const val CLEAN_PER_HOUR = 3f
    private const val CLEAN_PER_POOP_HOUR = 5f
    private const val HAPPINESS_PER_HOUR = 2f
    private const val ENERGY_PER_HOUR = 4f

    /** Enough for a night (22:00 to 7:00) to refill any cat. Less, and it gets a little more tired every day. */
    private const val ENERGY_RECOVER_PER_HOUR = 12f

    private const val POOP_DELAY_MS = 30L * 60 * 1000

    fun tick(
        pet: Pet,
        now: Instant,
        zone: TimeZone,
    ): Pet {
        val elapsedMs = now.toEpochMilliseconds() - pet.lastTickAt.toEpochMilliseconds()
        if (elapsedMs <= 0) return pet
        val hours = elapsedMs / 3_600_000.0

        val newHunger = clamp(pet.stats.hunger - (HUNGER_PER_HOUR * hours).toFloat())
        val cleanRate = CLEAN_PER_HOUR + CLEAN_PER_POOP_HOUR * pet.poopCount
        val newCleanliness = clamp(pet.stats.cleanliness - (cleanRate * hours).toFloat())
        val newHappiness = clamp(pet.stats.happiness - (HAPPINESS_PER_HOUR * hours).toFloat())

        // Poop scheduling: spawn one at most when 30 min have passed since lastFedAt.
        // Setting lastFedAt to null after consuming this feeding's poop ensures we
        // don't spawn repeatedly for one feeding.
        val (newPoopCount, newLastFedAt) =
            if (
                pet.lastFedAt != null &&
                now.toEpochMilliseconds() - pet.lastFedAt.toEpochMilliseconds() >= POOP_DELAY_MS
            ) {
                if (pet.poopCount < Pet.MAX_POOPS) {
                    (pet.poopCount + 1) to null
                } else {
                    pet.poopCount to null // drop the feeding without spawning if at cap
                }
            } else {
                pet.poopCount to pet.lastFedAt
            }

        return pet.copy(
            stats = PetStats(newHunger, newCleanliness, newHappiness, energyAt(now, pet, zone)),
            lastTickAt = now,
            poopCount = newPoopCount,
            lastFedAt = newLastFedAt,
        )
    }

    /**
     * Goes from one bedtime or morning to the next. A gap can hold several, if the
     * phone was off or Android held the worker back, and a full cat gains nothing more.
     */
    private fun energyAt(
        now: Instant,
        pet: Pet,
        zone: TimeZone,
    ): Float {
        var energy = pet.stats.energy
        var at = pet.lastTickAt
        while (at < now) {
            val until = minOf(now, nextTurn(at, zone))
            val perHour = if (Mood.isBedtime(at, zone)) ENERGY_RECOVER_PER_HOUR else -ENERGY_PER_HOUR
            energy = clamp(energy + (perHour * (until - at).toDouble(DurationUnit.HOURS)).toFloat())
            at = until
        }
        return energy
    }

    /** When a cat next falls asleep or wakes up after [at]. */
    private fun nextTurn(
        at: Instant,
        zone: TimeZone,
    ): Instant {
        val today = at.toLocalDateTime(zone).date
        return listOf(
            LocalDateTime(today, LocalTime(Mood.WAKE_HOUR, 0)),
            LocalDateTime(today, LocalTime(Mood.SLEEP_START_HOUR, 0)),
            LocalDateTime(today.plus(1, DateTimeUnit.DAY), LocalTime(Mood.WAKE_HOUR, 0)),
        ).map { it.toInstant(zone, TransitionHandler.FIND_EARLIEST_VALID_TIME) }.first { it > at }
    }

    private fun clamp(v: Float): Float = v.coerceIn(0f, 100f)
}
