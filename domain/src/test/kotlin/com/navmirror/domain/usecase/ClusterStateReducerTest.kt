package com.navmirror.domain.usecase

import com.navmirror.domain.codec.PolylineCodec
import com.navmirror.domain.model.ClusterDisplayState
import com.navmirror.domain.model.ConnectionState
import com.navmirror.domain.model.DisplayInfo
import com.navmirror.domain.model.LatLngPoint
import com.navmirror.domain.model.ManeuverType
import com.navmirror.domain.model.MirrorMessage
import com.navmirror.domain.model.NavTelemetry
import com.navmirror.domain.model.StopReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ClusterStateReducerTest {

    private val poly = PolylineCodec.encode(
        listOf(
            LatLngPoint(28.6139, 77.2090),
            LatLngPoint(28.6200, 77.2150),
        ),
    )

    @Test
    fun `NavStarted enables mirroring and decodes route geometry`() {
        val state = ClusterStateReducer.onMessageReceived(
            ClusterDisplayState(),
            MirrorMessage.NavStarted(
                destinationName = "Connaught Place",
                destinationLat = 28.6315,
                destinationLng = 77.2167,
                encodedPolyline = poly,
                etaSeconds = 420,
                totalDistanceMeters = 2800,
            ),
        )

        assertTrue(state.isMirroring)
        assertEquals("Connaught Place", state.destinationName)
        assertEquals(2, state.routePoints.size)
        assertEquals(2800, state.telemetry?.distanceToNextTurnMeters)
    }

    @Test
    fun `NavUpdate continuously updates telemetry while mirroring`() {
        val started = ClusterStateReducer.onMessageReceived(
            ClusterDisplayState(),
            MirrorMessage.NavStarted("CP", 28.63, 77.21, poly, 420, 2800),
        )
        val update = NavTelemetry(
            lat = 28.618,
            lng = 77.212,
            bearing = 45f,
            speedMps = 12f,
            maneuver = ManeuverType.TURN_RIGHT,
            instruction = "Turn right onto Sansad Marg",
            roadName = "Sansad Marg",
            distanceToNextTurnMeters = 190,
            remainingDistanceMeters = 1500,
            remainingTimeSeconds = 240,
        )

        val updated = ClusterStateReducer.onMessageReceived(
            started,
            MirrorMessage.NavUpdate(update),
        )
        assertTrue(updated.isMirroring)
        assertEquals(190, updated.telemetry?.distanceToNextTurnMeters)
        assertEquals(ManeuverType.TURN_RIGHT, updated.telemetry?.maneuver)
    }

    @Test
    fun `NavStopped and connection drop both terminate mirroring immediately`() {
        val active = ClusterStateReducer.onMessageReceived(
            ClusterDisplayState(
                connectionState = ConnectionState.Connected(
                    DisplayInfo("p1", "Phone", "192.168.1.5", 1234),
                ),
            ),
            MirrorMessage.NavStarted("CP", 28.63, 77.21, poly, 420, 2800),
        )

        val stopped = ClusterStateReducer.onMessageReceived(
            active,
            MirrorMessage.NavStopped(StopReason.USER_STOPPED),
        )
        assertFalse(stopped.isMirroring)
        assertTrue(stopped.routePoints.isEmpty())
        assertNull(stopped.telemetry)
        assertEquals(StopReason.USER_STOPPED, stopped.stopReason)

        val disconnected = ClusterStateReducer.onConnectionStateChanged(
            active,
            ConnectionState.Disconnected,
        )
        assertFalse(disconnected.isMirroring)
        assertTrue(disconnected.routePoints.isEmpty())
        assertNull(disconnected.telemetry)
    }
}
