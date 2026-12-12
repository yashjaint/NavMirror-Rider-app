package com.navmirror.domain.mirror

import com.navmirror.domain.model.ManeuverType
import com.navmirror.domain.model.MirrorEnvelope
import com.navmirror.domain.model.MirrorMessage
import com.navmirror.domain.model.NavSessionStatus
import com.navmirror.domain.model.NavTelemetry
import com.navmirror.domain.model.StopReason
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MirrorProtocolCodecTest {

    private val codec = MirrorProtocolCodec()

    @Test
    fun `round trip preserves all protocol message types and increments seq`() {
        val messages = listOf(
            MirrorMessage.Hello(deviceName = "Pixel 8"),
            MirrorMessage.Welcome(displayName = "Cluster Tab", widthPx = 1920, heightPx = 1080),
            MirrorMessage.NavStarted(
                destinationName = "Airport",
                destinationLat = 28.5562,
                destinationLng = 77.1000,
                encodedPolyline = "_p~iF~ps|U_ulLnnqC",
                etaSeconds = 900,
                totalDistanceMeters = 12000,
            ),
            MirrorMessage.RouteUpdated(
                encodedPolyline = "_p~iF~ps|U_mqNvxq`@",
                etaSeconds = 850,
                totalDistanceMeters = 11500,
            ),
            MirrorMessage.NavUpdate(
                telemetry = NavTelemetry(
                    lat = 28.55,
                    lng = 77.10,
                    bearing = 120f,
                    speedMps = 14.5f,
                    maneuver = ManeuverType.TURN_LEFT,
                    instruction = "Turn left onto NH-48",
                    roadName = "NH-48",
                    distanceToNextTurnMeters = 240,
                    remainingDistanceMeters = 8400,
                    remainingTimeSeconds = 610,
                    nextStepManeuver = ManeuverType.MERGE,
                    nextStepInstruction = "Merge onto Airport Exp",
                    navState = NavSessionStatus.ENROUTE,
                    timestampMs = 123456L,
                ),
            ),
            MirrorMessage.NavStopped(reason = StopReason.USER_STOPPED),
            MirrorMessage.Ping(sentAtMs = 5000L),
            MirrorMessage.Pong(echoedAtMs = 5000L),
            MirrorMessage.Disconnect(reason = "User closed"),
        )

        messages.forEachIndexed { index, msg ->
            val raw = codec.encode(msg, timestampMs = 999L)
            val decoded = codec.decode(raw)
            assertTrue("Failed decoding $msg: ${decoded.exceptionOrNull()}", decoded.isSuccess)
            val envelope: MirrorEnvelope = decoded.getOrThrow()
            assertEquals((index + 1).toLong(), envelope.seq)
            assertEquals(MirrorEnvelope.PROTOCOL_VERSION, envelope.protocolVersion)
            assertEquals(msg, envelope.payload)
        }
    }
}
