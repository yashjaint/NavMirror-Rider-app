package com.navmirror.domain.usecase

import com.navmirror.domain.model.ConnectionState
import com.navmirror.domain.model.DisplayInfo
import com.navmirror.domain.model.LatLngPoint
import com.navmirror.domain.model.ManeuverType
import com.navmirror.domain.model.MirrorEnvelope
import com.navmirror.domain.model.MirrorMessage
import com.navmirror.domain.model.NavSessionStatus
import com.navmirror.domain.model.NavTelemetry
import com.navmirror.domain.model.ResolvedPlace
import com.navmirror.domain.model.RouteOverview
import com.navmirror.domain.model.StopReason
import com.navmirror.domain.repository.MirrorTransport
import com.navmirror.domain.repository.NavigationRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class MirrorSessionCoordinatorTest {

    private val testRoute = RouteOverview(
        destinationName = "India Gate",
        destinationAddress = "New Delhi",
        destination = LatLngPoint(28.6129, 77.2295),
        encodedPolyline = "_p~iF~ps|U_ulLnnqC",
        totalDistanceMeters = 4500,
        etaSeconds = 600,
    )

    @Test
    fun `navigating while connected emits NavStarted, NavUpdate, and NavStopped`() =
        runTest(UnconfinedTestDispatcher()) {
            val navRepo = FakeNavigationRepository()
            val transport = FakeMirrorTransport()
            val coordinator = MirrorSessionCoordinator(navRepo, transport)

            coordinator.start(backgroundScope)

            // Step 4-5: Route ready & Display connected
            navRepo.activeRouteFlow.value = testRoute
            navRepo.navStatusFlow.value = NavSessionStatus.ROUTE_PREVIEW
            transport.connectionStateFlow.value = ConnectionState.Connected(
                DisplayInfo("id1", "Cluster", "192.168.1.10", 8765),
            )
            advanceUntilIdle()
            assertTrue(transport.sentMessages.isEmpty())

            // Step 6-8: Start navigation -> auto NavStarted
            navRepo.startGuidance()
            advanceUntilIdle()
            assertEquals(1, transport.sentMessages.size)
            assertTrue(transport.sentMessages[0] is MirrorMessage.NavStarted)

            // Step 9: Emit telemetry update
            navRepo.emitTelemetry(
                NavTelemetry(
                    lat = 28.61,
                    lng = 77.22,
                    bearing = 90f,
                    speedMps = 10f,
                    maneuver = ManeuverType.TURN_RIGHT,
                    instruction = "Turn right",
                    roadName = "Kartavya Path",
                    distanceToNextTurnMeters = 150,
                    remainingDistanceMeters = 2000,
                    remainingTimeSeconds = 300,
                ),
            )
            advanceUntilIdle()
            assertTrue(transport.sentMessages[1] is MirrorMessage.NavUpdate)

            // Step 10: Stop navigation -> NavStopped
            navRepo.stopGuidance()
            advanceUntilIdle()
            val last = transport.sentMessages.last() as MirrorMessage.NavStopped
            assertEquals(StopReason.USER_STOPPED, last.reason)

            coordinator.stop()
        }

    @Test
    fun `connecting display mid-navigation automatically sends NavStarted`() =
        runTest(UnconfinedTestDispatcher()) {
            val navRepo = FakeNavigationRepository()
            val transport = FakeMirrorTransport()
            val coordinator = MirrorSessionCoordinator(navRepo, transport)

            coordinator.start(backgroundScope)

            navRepo.activeRouteFlow.value = testRoute
            navRepo.startGuidance()
            advanceUntilIdle()
            assertTrue(transport.sentMessages.isEmpty())

            transport.connectionStateFlow.value = ConnectionState.Connected(
                DisplayInfo("id2", "Cluster 2", "192.168.1.20", 8765),
            )
            advanceUntilIdle()
            assertTrue(transport.sentMessages.firstOrNull() is MirrorMessage.NavStarted)

            coordinator.stop()
        }

    @Test
    fun `reroute emits RouteUpdated when mirroring is active`() =
        runTest(UnconfinedTestDispatcher()) {
            val navRepo = FakeNavigationRepository()
            val transport = FakeMirrorTransport()
            val coordinator = MirrorSessionCoordinator(navRepo, transport)

            coordinator.start(backgroundScope)

            navRepo.activeRouteFlow.value = testRoute
            transport.connectionStateFlow.value = ConnectionState.Connected(
                DisplayInfo("id3", "Cluster 3", "192.168.1.30", 8765),
            )
            navRepo.startGuidance()
            advanceUntilIdle()

            val rerouted = testRoute.copy(encodedPolyline = "new_poly", etaSeconds = 720)
            navRepo.emitRouteUpdate(rerouted)
            advanceUntilIdle()

            val routeUpdate = transport.sentMessages.last() as MirrorMessage.RouteUpdated
            assertEquals("new_poly", routeUpdate.encodedPolyline)
            assertEquals(720, routeUpdate.etaSeconds)

            coordinator.stop()
        }

    private class FakeNavigationRepository : NavigationRepository {
        val activeRouteFlow = MutableStateFlow<RouteOverview?>(null)
        val navStatusFlow = MutableStateFlow(NavSessionStatus.IDLE)
        private val telemetryFlow = MutableSharedFlow<NavTelemetry>(extraBufferCapacity = 8)
        private val routeUpdatesFlow = MutableSharedFlow<RouteOverview>(extraBufferCapacity = 8)

        override val isNavigatorReady = MutableStateFlow(true).asStateFlow()
        override val currentLocation = MutableStateFlow<LatLngPoint?>(null).asStateFlow()
        override val activeRoute = activeRouteFlow.asStateFlow()
        override val navStatus = navStatusFlow.asStateFlow()
        override val telemetry: Flow<NavTelemetry> = telemetryFlow.asSharedFlow()
        override val routePolylineUpdates: Flow<RouteOverview> = routeUpdatesFlow.asSharedFlow()

        override suspend fun calculateRoute(destination: ResolvedPlace): Result<RouteOverview> =
            Result.failure(UnsupportedOperationException())

        override fun startGuidance(simulateAlongRoute: Boolean): Result<Unit> {
            navStatusFlow.value = NavSessionStatus.ENROUTE
            return Result.success(Unit)
        }

        override fun stopGuidance() {
            navStatusFlow.value = NavSessionStatus.STOPPED
            activeRouteFlow.value = null
        }

        override fun clearRoute() {
            navStatusFlow.value = NavSessionStatus.IDLE
            activeRouteFlow.value = null
        }

        override fun resetToRealLocation(location: LatLngPoint) = Unit

        fun emitTelemetry(item: NavTelemetry) {
            telemetryFlow.tryEmit(item)
        }

        fun emitRouteUpdate(route: RouteOverview) {
            routeUpdatesFlow.tryEmit(route)
        }
    }

    private class FakeMirrorTransport : MirrorTransport {
        val connectionStateFlow = MutableStateFlow<ConnectionState>(ConnectionState.Disconnected)
        val sentMessages = mutableListOf<MirrorMessage>()

        override val connectionState = connectionStateFlow.asStateFlow()
        override val discoveredDisplays = MutableStateFlow<List<DisplayInfo>>(emptyList()).asStateFlow()
        override val incomingMessages: Flow<MirrorEnvelope> = MutableSharedFlow<MirrorEnvelope>().asSharedFlow()
        override val hostingEndpoint = MutableStateFlow<DisplayInfo?>(null).asStateFlow()

        override fun startDiscovery() = Unit
        override fun stopDiscovery() = Unit
        override suspend fun connectToDisplay(display: DisplayInfo) = Result.success(Unit)
        override suspend fun startHosting(displayName: String, port: Int, widthPx: Int, heightPx: Int) =
            Result.failure<DisplayInfo>(UnsupportedOperationException())

        override fun stopHosting() = Unit
        override suspend fun send(message: MirrorMessage): Result<Unit> {
            sentMessages.add(message)
            return Result.success(Unit)
        }

        override suspend fun disconnect(reason: String) {
            connectionStateFlow.value = ConnectionState.Disconnected
        }
    }
}
