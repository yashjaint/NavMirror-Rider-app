package com.navmirror.domain.format

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.ZoneId

class NavigationFormattersTest {

    @Test
    fun `formatDistanceMeters formats meters and kilometers cleanly`() {
        assertEquals("45 m", NavigationFormatters.formatDistanceMeters(45))
        assertEquals("250 m", NavigationFormatters.formatDistanceMeters(248))
        assertEquals("1.4 km", NavigationFormatters.formatDistanceMeters(1420))
        assertEquals("18 km", NavigationFormatters.formatDistanceMeters(18250))
    }

    @Test
    fun `formatDurationSeconds formats minutes and hours`() {
        assertEquals("1 min", NavigationFormatters.formatDurationSeconds(20))
        assertEquals("14 min", NavigationFormatters.formatDurationSeconds(840))
        assertEquals("1 hr 15 min", NavigationFormatters.formatDurationSeconds(4500))
    }

    @Test
    fun `formatEtaClockTime formats deterministic UTC arrival time`() {
        val formatted = NavigationFormatters.formatEtaClockTime(
            remainingSeconds = 1800,
            nowMillis = 0L,
            zoneId = ZoneId.of("UTC"),
        )
        assertEquals("12:30 AM", formatted)
    }

    @Test
    fun `formatSpeedKmh converts mps to kmh`() {
        assertEquals(36, NavigationFormatters.formatSpeedKmh(10f))
        assertEquals(0, NavigationFormatters.formatSpeedKmh(-2f))
    }
}
