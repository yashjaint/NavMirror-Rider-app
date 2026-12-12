package com.navmirror.domain.format

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** Pure-Kotlin distance and ETA formatting shared across primary and secondary displays. */
object NavigationFormatters {

    private val clockFormatter = DateTimeFormatter.ofPattern("h:mm a", Locale.US)

    fun formatDistanceMeters(meters: Int): String {
        val safe = meters.coerceAtLeast(0)
        return when {
            safe < 1000 -> {
                val rounded = if (safe >= 100) ((safe + 5) / 10) * 10 else safe
                "$rounded m"
            }
            safe < 10_000 -> String.format(Locale.US, "%.1f km", safe / 1000.0)
            else -> "${(safe / 1000.0).roundToInt()} km"
        }
    }

    fun formatDurationSeconds(seconds: Int): String {
        val totalMinutes = (seconds.coerceAtLeast(0) + 30) / 60
        val hours = totalMinutes / 60
        val minutes = totalMinutes % 60
        return when {
            hours > 0 && minutes > 0 -> "$hours hr $minutes min"
            hours > 0 -> "$hours hr"
            else -> "${minutes.coerceAtLeast(1)} min"
        }
    }

    fun formatElapsedDuration(seconds: Int): String {
        val safe = seconds.coerceAtLeast(1)
        return if (safe < 60) "$safe sec" else formatDurationSeconds(safe)
    }

    fun formatEtaClockTime(
        remainingSeconds: Int,
        nowMillis: Long = System.currentTimeMillis(),
        zoneId: ZoneId = ZoneId.systemDefault(),
    ): String {
        val arrival = Instant.ofEpochMilli(nowMillis + remainingSeconds.coerceAtLeast(0) * 1000L)
        return clockFormatter.format(arrival.atZone(zoneId))
    }

    fun formatSpeedKmh(speedMps: Float): Int = (speedMps.coerceAtLeast(0f) * 3.6f).roundToInt()
}
