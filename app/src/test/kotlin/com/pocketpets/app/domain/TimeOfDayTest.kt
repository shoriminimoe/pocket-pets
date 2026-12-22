package com.pocketpets.app.domain

import com.google.common.truth.Truth.assertThat
import kotlinx.datetime.Instant
import kotlinx.datetime.TimeZone
import org.junit.Test

class TimeOfDayTest {
    private fun at(
        hour: Int,
        zone: TimeZone = TimeZone.UTC,
    ) = TimeOfDay.from(Instant.parse("2026-01-01T${hour.toString().padStart(2, '0')}:30:00Z"), zone)

    @Test
    fun `boundaries fall where the light changes`() {
        assertThat(listOf(5, 6, 7, 8, 16, 17, 19, 20, 0).map { at(it) })
            .containsExactly(
                TimeOfDay.NIGHT,
                TimeOfDay.DAWN,
                TimeOfDay.DAWN,
                TimeOfDay.DAY,
                TimeOfDay.DAY,
                TimeOfDay.DUSK,
                TimeOfDay.DUSK,
                TimeOfDay.NIGHT,
                TimeOfDay.NIGHT,
            ).inOrder()
    }

    @Test
    fun `uses the device zone`() {
        assertThat(at(12, TimeZone.of("Asia/Tokyo"))).isEqualTo(TimeOfDay.NIGHT)
    }
}
