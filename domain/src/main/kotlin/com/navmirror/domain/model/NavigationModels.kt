package com.navmirror.domain.model

import kotlinx.serialization.Serializable

/** Autocomplete candidate returned by place search. */
data class PlaceSuggestion(
    val placeId: String,
    val primaryText: String,
    val secondaryText: String,
)

/** Resolved destination coordinate ready for route calculation. */
data class ResolvedPlace(
    val placeId: String,
    val name: String,
    val address: String,
    val location: LatLngPoint,
)

/** Route summary computed before and during active guidance. */
@Serializable
data class RouteOverview(
    val destinationName: String,
    val destinationAddress: String,
    val destination: LatLngPoint,
    val encodedPolyline: String,
    val totalDistanceMeters: Int,
    val etaSeconds: Int,
)

/** Live navigation snapshot emitted continuously (~1 Hz) during guidance. */
@Serializable
data class NavTelemetry(
    val lat: Double,
    val lng: Double,
    val bearing: Float,
    val speedMps: Float,
    val maneuver: ManeuverType,
    val instruction: String,
    val roadName: String,
    val distanceToNextTurnMeters: Int,
    val remainingDistanceMeters: Int,
    val remainingTimeSeconds: Int,
    val nextStepManeuver: ManeuverType? = null,
    val nextStepInstruction: String? = null,
    val navState: NavSessionStatus = NavSessionStatus.ENROUTE,
    val timestampMs: Long = System.currentTimeMillis(),
)
