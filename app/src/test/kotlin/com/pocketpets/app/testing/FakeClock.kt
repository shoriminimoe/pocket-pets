package com.pocketpets.app.testing

import kotlin.time.Clock
import kotlin.time.Instant

class FakeClock(
    initial: Instant,
) : Clock {
    private var current: Instant = initial

    override fun now(): Instant = current

    fun advanceBy(durationMs: Long) {
        current = Instant.fromEpochMilliseconds(current.toEpochMilliseconds() + durationMs)
    }

    fun setTo(instant: Instant) {
        current = instant
    }
}
