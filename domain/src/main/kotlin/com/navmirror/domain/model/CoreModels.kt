package com.navmirror.domain.model

import kotlinx.serialization.Serializable

/** Role selected for the current device instance. */
enum class DeviceRole {
    PRIMARY,
    SECONDARY,
}

/** Pure-Kotlin geographic coordinate. */
@Serializable
data class LatLngPoint(
    val latitude: Double,
    val longitude: Double,
)

/** Metadata representing a discoverable or manually entered secondary display. */
@Serializable
data class DisplayInfo(
    val id: String,
    val name: String,
    val host: String,
    val port: Int,
    val widthPx: Int = 0,
    val heightPx: Int = 0,
    val isManual: Boolean = false,
)

/** Lifecycle state of the primary-to-secondary mirroring transport link. */
sealed interface ConnectionState {
    data object Disconnected : ConnectionState
    data object Discovering : ConnectionState
    data class Connecting(val targetName: String) : ConnectionState
    data class Connected(val display: DisplayInfo) : ConnectionState
    data class Error(val message: String) : ConnectionState
}

/** Normalized automotive turn maneuvers mapped from Google Navigation SDK maneuver codes. */
@Serializable
enum class ManeuverType {
    STRAIGHT,
    SLIGHT_LEFT,
    SLIGHT_RIGHT,
    TURN_LEFT,
    TURN_RIGHT,
    SHARP_LEFT,
    SHARP_RIGHT,
    UTURN_LEFT,
    UTURN_RIGHT,
    MERGE,
    FORK_LEFT,
    FORK_RIGHT,
    RAMP_LEFT,
    RAMP_RIGHT,
    ROUNDABOUT_LEFT,
    ROUNDABOUT_RIGHT,
    DESTINATION,
    DEPART,
    UNKNOWN,
}

/** High-level navigation lifecycle state shared across primary and secondary displays. */
@Serializable
enum class NavSessionStatus {
    IDLE,
    ROUTE_PREVIEW,
    ENROUTE,
    REROUTING,
    ARRIVED,
    STOPPED,
}
