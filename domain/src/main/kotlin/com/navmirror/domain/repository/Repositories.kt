package com.navmirror.domain.repository

import com.navmirror.domain.model.ConnectionState
import com.navmirror.domain.model.DisplayInfo
import com.navmirror.domain.model.LatLngPoint
import com.navmirror.domain.model.MirrorEnvelope
import com.navmirror.domain.model.MirrorMessage
import com.navmirror.domain.model.NavSessionStatus
import com.navmirror.domain.model.NavTelemetry
import com.navmirror.domain.model.PlaceSuggestion
import com.navmirror.domain.model.ResolvedPlace
import com.navmirror.domain.model.RouteOverview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow

/** Abstraction over Google Navigation SDK routing, guidance, and live telemetry. */
interface NavigationRepository {
    val isNavigatorReady: StateFlow<Boolean>
    val currentLocation: StateFlow<LatLngPoint?>
    val activeRoute: StateFlow<RouteOverview?>
    val navStatus: StateFlow<NavSessionStatus>
    val telemetry: Flow<NavTelemetry>
    val routePolylineUpdates: Flow<RouteOverview>

    suspend fun calculateRoute(destination: ResolvedPlace): Result<RouteOverview>
    fun startGuidance(simulateAlongRoute: Boolean = false): Result<Unit>
    fun stopGuidance()
    fun clearRoute()
    fun resetToRealLocation(location: LatLngPoint)
}

/** Abstraction over destination autocomplete search and place resolution. */
interface PlaceSearchRepository {
    suspend fun searchPlaces(query: String, bias: LatLngPoint? = null): Result<List<PlaceSuggestion>>
    suspend fun resolvePlace(placeId: String): Result<ResolvedPlace>
}

/** Abstraction over the primary-to-secondary mirroring connection & message stream. */
interface MirrorTransport {
    val connectionState: StateFlow<ConnectionState>
    val discoveredDisplays: StateFlow<List<DisplayInfo>>
    val incomingMessages: Flow<MirrorEnvelope>
    val hostingEndpoint: StateFlow<DisplayInfo?>

    // Primary-side discovery & client connection
    fun startDiscovery()
    fun stopDiscovery()
    suspend fun connectToDisplay(display: DisplayInfo): Result<Unit>

    // Secondary-side server hosting & mDNS advertisement
    suspend fun startHosting(displayName: String, port: Int, widthPx: Int, heightPx: Int): Result<DisplayInfo>
    fun stopHosting()

    // Bidirectional transport send & teardown
    suspend fun send(message: MirrorMessage): Result<Unit>
    suspend fun disconnect(reason: String = "Disconnected by user")
}
