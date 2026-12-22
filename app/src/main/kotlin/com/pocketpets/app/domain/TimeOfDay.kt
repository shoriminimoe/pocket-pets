package com.pocketpets.app.domain

import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import kotlinx.datetime.toLocalDateTime

/** Coarse device-local time, used to light the room and pick the view outside. */
enum class TimeOfDay {
    DAWN,
    DAY,
    DUSK,
    NIGHT,
    ;

    companion object {
        fun from(
            now: Instant,
            zone: TimeZone,
        ): TimeOfDay =
            when (now.toLocalDateTime(zone).hour) {
                in 6..7 -> DAWN
                in 8..16 -> DAY
                in 17..19 -> DUSK
                else -> NIGHT
            }
    }
}
