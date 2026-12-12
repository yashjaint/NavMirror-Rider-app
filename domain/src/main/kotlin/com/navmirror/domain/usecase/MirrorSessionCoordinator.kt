package com.navmirror.domain.usecase

import com.navmirror.domain.model.ConnectionState
import com.navmirror.domain.model.MirrorMessage
import com.navmirror.domain.model.NavSessionStatus
import com.navmirror.domain.model.StopReason
import com.navmirror.domain.repository.MirrorTransport
import com.navmirror.domain.repository.NavigationRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Pure-Kotlin coordinator bridging [NavigationRepository] state & telemetry
 * to [MirrorTransport] so connected secondary displays mirror automatically.
 */
class MirrorSessionCoordinator(
    private val navigationRepository: NavigationRepository,
    private val mirrorTransport: MirrorTransport,
) {
    private var bridgeJob: Job? = null
    private var isMirroringActive: Boolean = false
    private var tripStartedAtMs: Long? = null

    fun start(scope: CoroutineScope) {
        if (bridgeJob?.isActive == true) return
        bridgeJob = scope.launch {
            // 1. React to connection establishment while navigation is already running.
            launch {
                mirrorTransport.connectionState
                    .collect { connState ->
                        when (connState) {
                            is ConnectionState.Connected -> {
                                val status = navigationRepository.navStatus.value
                                val route = navigationRepository.activeRoute.value
                                if ((status == NavSessionStatus.ENROUTE || status == NavSessionStatus.REROUTING) && route != null) {
                                    sendNavStarted(route)
                                }
                            }
                            is ConnectionState.Disconnected,
                            is ConnectionState.Error,
                            -> {
                                isMirroringActive = false
                            }
                            else -> Unit
                        }
                    }
            }

            // 2. React to navigation status transitions (start / arrival / stop).
            launch {
                navigationRepository.navStatus
                    .collect { status ->
                        when (status) {
                            NavSessionStatus.ENROUTE -> {
                                val route = navigationRepository.activeRoute.value
                                if (!isMirroringActive && route != null && isDisplayConnected()) {
                                    sendNavStarted(route)
                                }
                            }
                            NavSessionStatus.ARRIVED -> {
                                val elapsedSec = tripStartedAtMs?.let {
                                    ((System.currentTimeMillis() - it) / 1000L).toInt().coerceAtLeast(1)
                                } ?: 0
                                tripStartedAtMs = null
                                if (isMirroringActive && isDisplayConnected()) {
                                    mirrorTransport.send(
                                        MirrorMessage.NavStopped(
                                            reason = StopReason.ARRIVED,
                                            actualDurationSeconds = elapsedSec,
                                        ),
                                    )
                                }
                                isMirroringActive = false
                            }
                            NavSessionStatus.STOPPED,
                            NavSessionStatus.IDLE,
                            -> {
                                tripStartedAtMs = null
                                if (isMirroringActive && isDisplayConnected()) {
                                    mirrorTransport.send(MirrorMessage.NavStopped(StopReason.USER_STOPPED))
                                }
                                isMirroringActive = false
                            }
                            NavSessionStatus.ROUTE_PREVIEW,
                            NavSessionStatus.REROUTING,
                            -> Unit
                        }
                    }
            }

            // 3. Stream live telemetry updates while navigating & connected.
            launch {
                navigationRepository.telemetry.collect { frame ->
                    val status = navigationRepository.navStatus.value
                    val active = status == NavSessionStatus.ENROUTE || status == NavSessionStatus.REROUTING
                    if (active && isDisplayConnected()) {
                        if (!isMirroringActive) {
                            navigationRepository.activeRoute.value?.let { sendNavStarted(it) }
                        }
                        mirrorTransport.send(MirrorMessage.NavUpdate(frame))
                    }
                }
            }

            // 4. Forward reroute polyline updates cleanly.
            launch {
                navigationRepository.routePolylineUpdates.collect { updatedRoute ->
                    if (isMirroringActive && isDisplayConnected()) {
                        mirrorTransport.send(
                            MirrorMessage.RouteUpdated(
                                encodedPolyline = updatedRoute.encodedPolyline,
                                etaSeconds = updatedRoute.etaSeconds,
                                totalDistanceMeters = updatedRoute.totalDistanceMeters,
                            ),
                        )
                    }
                }
            }
        }
    }

    fun stop() {
        bridgeJob?.cancel()
        bridgeJob = null
        isMirroringActive = false
    }

    private fun isDisplayConnected(): Boolean =
        mirrorTransport.connectionState.value is ConnectionState.Connected

    private suspend fun sendNavStarted(route: com.navmirror.domain.model.RouteOverview) {
        val message = MirrorMessage.NavStarted(
            destinationName = route.destinationName,
            destinationLat = route.destination.latitude,
            destinationLng = route.destination.longitude,
            encodedPolyline = route.encodedPolyline,
            etaSeconds = route.etaSeconds,
            totalDistanceMeters = route.totalDistanceMeters,
        )
        mirrorTransport.send(message).onSuccess {
            isMirroringActive = true
            if (tripStartedAtMs == null) {
                tripStartedAtMs = System.currentTimeMillis()
            }
        }
    }
}
