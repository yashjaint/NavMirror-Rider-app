package com.navmirror.domain.model

/** Immutable state rendered by the Secondary Vehicle Cluster / Infotainment screen. */
data class ClusterDisplayState(
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val hostingEndpoint: DisplayInfo? = null,
    val isMirroring: Boolean = false,
    val destinationName: String = "",
    val destinationLocation: LatLngPoint? = null,
    val routePoints: List<LatLngPoint> = emptyList(),
    val tripDistanceMeters: Int = 0,
    val tripEtaSeconds: Int = 0,
    val telemetry: NavTelemetry? = null,
    val stopReason: StopReason? = null,
)
