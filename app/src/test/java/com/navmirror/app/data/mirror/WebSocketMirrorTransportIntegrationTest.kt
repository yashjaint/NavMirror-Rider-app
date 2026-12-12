package com.navmirror.app.data.mirror

import com.navmirror.domain.codec.PolylineCodec
import com.navmirror.domain.mirror.MirrorProtocolCodec
import com.navmirror.domain.model.ClusterDisplayState
import com.navmirror.domain.model.ConnectionState
import com.navmirror.domain.model.DisplayInfo
import com.navmirror.domain.model.LatLngPoint
import com.navmirror.domain.model.ManeuverType
import com.navmirror.domain.model.MirrorMessage
import com.navmirror.domain.model.NavTelemetry
import com.navmirror.domain.model.ResolvedPlace
import com.navmirror.domain.model.RouteOverview
import com.navmirror.domain.model.StopReason
import com.navmirror.domain.repository.NavigationRepository
import com.navmirror.domain.usecase.ClusterStateReducer
import com.navmirror.domain.usecase.MirrorSessionCoordinator
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class WebSocketMirrorTransportIntegrationTest {

    private val serverTransport = WebSocketMirrorTransport(
        nsdDiscovery = FakeDiscoveryBridge(),
        codec = MirrorProtocolCodec(),
        deviceNameProvider = { "TestClusterHost" },
    )

    private val clientTransport = WebSocketMirrorTransport(
        nsdDiscovery = FakeDiscoveryBridge(),
        codec = MirrorProtocolCodec(),
        deviceNameProvider = { "TestDriverPhone" },
    )

    @After
    fun tearDown() = runBlocking {
        clientTransport.disconnect("test cleanup")
        serverTransport.stopHosting()
    }

    @Test
    fun `full 10-step mirroring lifecycle works over real WebSocket loopback`() = runBlocking {
        val navRepo = FakeNavRepo()
        val coordinator = MirrorSessionCoordinator(navRepo, clientTransport)
        coordinator.start(this)

        var clusterState = ClusterDisplayState()
        val clusterCollector = launch {
            launch {
                serverTransport.connectionState.collect { conn ->
                    clusterState = ClusterStateReducer.onConnectionStateChanged(clusterState, conn)
                }
            }
            launch {
                serverTransport.incomingMessages.collect { env ->
                    clusterState = ClusterStateReducer.onMessageReceived(clusterState, env.payload)
                }
            }
        }

        // Step 4: Route calculated
        val poly = PolylineCodec.encode(
            listOf(LatLngPoint(28.6139, 77.2090), LatLngPoint(28.6315, 77.2167)),
        )
        navRepo.routeFlow.value = RouteOverview(
            destinationName = "Connaught Place",
            destinationAddress = "New Delhi",
            destination = LatLngPoint(28.6315, 77.2167),
            encodedPolyline = poly,
            totalDistanceMeters = 3200,
            etaSeconds = 480,
        )

        // Step 5: Start hosting on secondary & connect from primary
        val endpoint = serverTransport.startHosting("Demo Cluster", port = 0, widthPx = 1080, heightPx = 2400)
            .getOrThrow()
        val connectResult = clientTransport.connectToDisplay(endpoint.copy(host = "127.0.0.1"))
        assertTrue("Connect failed: ${connectResult.exceptionOrNull()}", connectResult.isSuccess)
        assertTrue(clientTransport.connectionState.value is ConnectionState.Connected)
        assertTrue(serverTransport.connectionState.value is ConnectionState.Connected)
        assertFalse(clusterState.isMirroring)

        // Step 6-8: Start navigation -> auto mirror starts on secondary
        navRepo.startGuidance()
        awaitCondition { clusterState.isMirroring && clusterState.routePoints.size == 2 }
        assertEquals("Connaught Place", clusterState.destinationName)

        // Step 9: Stream vehicle movement update
        navRepo.emitTelemetry(
            NavTelemetry(
                lat = 28.622,
                lng = 77.213,
                bearing = 35f,
                speedMps = 13.0f,
                maneuver = ManeuverType.TURN_LEFT,
                instruction = "Turn left onto Janpath",
                roadName = "Janpath",
                distanceToNextTurnMeters = 140,
                remainingDistanceMeters = 1200,
                remainingTimeSeconds = 180,
            ),
        )
        awaitCondition { clusterState.telemetry?.distanceToNextTurnMeters == 140 }
        assertEquals(ManeuverType.TURN_LEFT, clusterState.telemetry?.maneuver)
        assertEquals("Turn left onto Janpath", clusterState.telemetry?.instruction)

        // Step 10: Stop navigation -> mirroring stops immediately
        navRepo.stopGuidance()
        awaitCondition { !clusterState.isMirroring && clusterState.stopReason == StopReason.USER_STOPPED }
        assertTrue(clusterState.routePoints.isEmpty())

        // Disconnect closes both sides cleanly
        clientTransport.disconnect("Done")
        awaitCondition { serverTransport.connectionState.value is ConnectionState.Disconnected }
        assertTrue(clientTransport.connectionState.value is ConnectionState.Disconnected)

        coordinator.stop()
        clusterCollector.cancel()
    }

    private suspend fun awaitCondition(timeoutMs: Long = 3000L, predicate: () -> Boolean) {
        val start = System.currentTimeMillis()
        while (!predicate() && System.currentTimeMillis() - start < timeoutMs) {
            delay(25)
        }
        assertTrue("Condition timed out after ${timeoutMs}ms", predicate())
    }

    private class FakeDiscoveryBridge : DisplayDiscoveryBridge {
        override val discoveredDisplays = MutableStateFlow<List<DisplayInfo>>(emptyList()).asStateFlow()
        override fun registerService(displayName: String, port: Int, widthPx: Int, heightPx: Int) = Unit
        override fun unregisterService() = Unit
        override fun startDiscovery() = Unit
        override fun stopDiscovery() = Unit
    }

    private class FakeNavRepo : NavigationRepository {
        val routeFlow = MutableStateFlow<RouteOverview?>(null)
        val statusFlow = MutableStateFlow(com.navmirror.domain.model.NavSessionStatus.IDLE)
        private val telemetryShared = MutableSharedFlow<NavTelemetry>(extraBufferCapacity = 16)
        private val routeUpdatesShared = MutableSharedFlow<RouteOverview>(extraBufferCapacity = 8)

        override val isNavigatorReady = MutableStateFlow(true).asStateFlow()
        override val currentLocation = MutableStateFlow<LatLngPoint?>(null).asStateFlow()
        override val activeRoute = routeFlow.asStateFlow()
        override val navStatus = statusFlow.asStateFlow()
        override val telemetry: Flow<NavTelemetry> = telemetryShared.asSharedFlow()
        override val routePolylineUpdates: Flow<RouteOverview> = routeUpdatesShared.asSharedFlow()

        override suspend fun calculateRoute(destination: ResolvedPlace) =
            Result.failure<RouteOverview>(UnsupportedOperationException())

        override fun startGuidance(simulateAlongRoute: Boolean): Result<Unit> {
            statusFlow.value = com.navmirror.domain.model.NavSessionStatus.ENROUTE
            return Result.success(Unit)
        }

        override fun stopGuidance() {
            statusFlow.value = com.navmirror.domain.model.NavSessionStatus.STOPPED
            routeFlow.value = null
        }

        override fun clearRoute() {
            statusFlow.value = com.navmirror.domain.model.NavSessionStatus.IDLE
            routeFlow.value = null
        }

        override fun resetToRealLocation(location: LatLngPoint) = Unit

        fun emitTelemetry(item: NavTelemetry) {
            telemetryShared.tryEmit(item)
        }
    }
}
