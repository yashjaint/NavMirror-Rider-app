package com.navmirror.domain.usecase

import com.navmirror.domain.codec.PolylineCodec
import com.navmirror.domain.model.ClusterDisplayState
import com.navmirror.domain.model.ConnectionState
import com.navmirror.domain.model.LatLngPoint
import com.navmirror.domain.model.ManeuverType
import com.navmirror.domain.model.MirrorMessage
import com.navmirror.domain.model.NavSessionStatus
import com.navmirror.domain.model.NavTelemetry
import com.navmirror.domain.model.StopReason

/**
 * Pure-Kotlin state reducer transforming incoming [MirrorMessage] protocol frames
 * and [ConnectionState] changes into [ClusterDisplayState].
 */
object ClusterStateReducer {

    fun onConnectionStateChanged(
        current: ClusterDisplayState,
        connectionState: ConnectionState,
    ): ClusterDisplayState {
        return when (connectionState) {
            is ConnectionState.Disconnected,
            is ConnectionState.Error,
            -> current.copy(
                connectionState = connectionState,
                isMirroring = false,
                routePoints = emptyList(),
                destinationLocation = null,
                destinationName = "",
                telemetry = null,
            )
            else -> current.copy(
                connectionState = connectionState,
                stopReason = null,
            )
        }
    }

    fun onMessageReceived(
        current: ClusterDisplayState,
        message: MirrorMessage,
    ): ClusterDisplayState {
        return when (message) {
            is MirrorMessage.NavStarted -> {
                val points = PolylineCodec.decode(message.encodedPolyline)
                val initialPoint = points.firstOrNull()
                    ?: LatLngPoint(message.destinationLat, message.destinationLng)
                current.copy(
                    isMirroring = true,
                    destinationName = message.destinationName,
                    destinationLocation = LatLngPoint(message.destinationLat, message.destinationLng),
                    routePoints = points,
                    tripDistanceMeters = message.totalDistanceMeters,
                    tripEtaSeconds = message.etaSeconds,
                    stopReason = null,
                    telemetry = current.telemetry ?: NavTelemetry(
                        lat = initialPoint.latitude,
                        lng = initialPoint.longitude,
                        bearing = 0f,
                        speedMps = 0f,
                        maneuver = ManeuverType.DEPART,
                        instruction = "Head toward ${message.destinationName}",
                        roadName = "",
                        distanceToNextTurnMeters = message.totalDistanceMeters,
                        remainingDistanceMeters = message.totalDistanceMeters,
                        remainingTimeSeconds = message.etaSeconds,
                        navState = NavSessionStatus.ENROUTE,
                    ),
                )
            }

            is MirrorMessage.RouteUpdated -> {
                val points = PolylineCodec.decode(message.encodedPolyline)
                current.copy(
                    routePoints = points,
                    tripDistanceMeters = message.totalDistanceMeters,
                    tripEtaSeconds = message.etaSeconds,
                    telemetry = current.telemetry?.copy(
                        remainingDistanceMeters = message.totalDistanceMeters,
                        remainingTimeSeconds = message.etaSeconds,
                        navState = NavSessionStatus.ENROUTE,
                    ),
                )
            }

            is MirrorMessage.NavUpdate -> {
                current.copy(
                    isMirroring = true,
                    telemetry = message.telemetry,
                )
            }

            is MirrorMessage.NavStopped -> {
                val isArrived = message.reason == StopReason.ARRIVED
                val resolvedDuration = when {
                    !isArrived -> 0
                    message.actualDurationSeconds > 0 -> message.actualDurationSeconds
                    else -> current.tripEtaSeconds
                }
                current.copy(
                    isMirroring = false,
                    routePoints = emptyList(),
                    destinationLocation = null,
                    destinationName = if (isArrived) current.destinationName else "",
                    tripDistanceMeters = if (isArrived) current.tripDistanceMeters else 0,
                    tripEtaSeconds = resolvedDuration,
                    telemetry = null,
                    stopReason = message.reason,
                )
            }

            is MirrorMessage.Disconnect -> {
                current.copy(
                    connectionState = ConnectionState.Disconnected,
                    isMirroring = false,
                    routePoints = emptyList(),
                    destinationLocation = null,
                    destinationName = "",
                    telemetry = null,
                )
            }

            is MirrorMessage.Hello,
            is MirrorMessage.Welcome,
            is MirrorMessage.Ping,
            is MirrorMessage.Pong,
            -> current
        }
    }
}
