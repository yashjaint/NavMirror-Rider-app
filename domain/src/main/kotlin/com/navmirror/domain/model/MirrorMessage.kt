package com.navmirror.domain.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/** Versioned envelope wrapping every JSON frame exchanged over the mirroring WebSocket. */
@Serializable
data class MirrorEnvelope(
    val protocolVersion: Int = PROTOCOL_VERSION,
    val seq: Long,
    val timestampMs: Long = System.currentTimeMillis(),
    val payload: MirrorMessage,
) {
    companion object {
        const val PROTOCOL_VERSION = 1
    }
}

/** Wire protocol messages for handshake, route sync, live telemetry, heartbeat, and teardown. */
@Serializable
sealed interface MirrorMessage {

    @Serializable
    @SerialName("HELLO")
    data class Hello(
        val deviceName: String,
        val protocolVersion: Int = MirrorEnvelope.PROTOCOL_VERSION,
    ) : MirrorMessage

    @Serializable
    @SerialName("WELCOME")
    data class Welcome(
        val displayName: String,
        val widthPx: Int,
        val heightPx: Int,
        val protocolVersion: Int = MirrorEnvelope.PROTOCOL_VERSION,
    ) : MirrorMessage

    @Serializable
    @SerialName("NAV_STARTED")
    data class NavStarted(
        val destinationName: String,
        val destinationLat: Double,
        val destinationLng: Double,
        val encodedPolyline: String,
        val etaSeconds: Int,
        val totalDistanceMeters: Int,
    ) : MirrorMessage

    @Serializable
    @SerialName("ROUTE_UPDATED")
    data class RouteUpdated(
        val encodedPolyline: String,
        val etaSeconds: Int,
        val totalDistanceMeters: Int,
    ) : MirrorMessage

    @Serializable
    @SerialName("NAV_UPDATE")
    data class NavUpdate(
        val telemetry: NavTelemetry,
    ) : MirrorMessage

    @Serializable
    @SerialName("NAV_STOPPED")
    data class NavStopped(
        val reason: StopReason,
        val actualDurationSeconds: Int = 0,
    ) : MirrorMessage

    @Serializable
    @SerialName("PING")
    data class Ping(
        val sentAtMs: Long = System.currentTimeMillis(),
    ) : MirrorMessage

    @Serializable
    @SerialName("PONG")
    data class Pong(
        val echoedAtMs: Long,
    ) : MirrorMessage

    @Serializable
    @SerialName("DISCONNECT")
    data class Disconnect(
        val reason: String,
    ) : MirrorMessage
}

@Serializable
enum class StopReason {
    USER_STOPPED,
    ARRIVED,
    CONNECTION_TERMINATED,
}
