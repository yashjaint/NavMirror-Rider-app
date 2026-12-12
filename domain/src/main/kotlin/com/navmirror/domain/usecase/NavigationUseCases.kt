package com.navmirror.domain.usecase

import com.navmirror.domain.repository.MirrorTransport
import com.navmirror.domain.repository.NavigationRepository

/** Starts real-time turn-by-turn navigation; connected display mirroring activates automatically. */
class StartMirroredNavigationUseCase(
    private val navigationRepository: NavigationRepository,
) {
    operator fun invoke(simulateAlongRoute: Boolean = false): Result<Unit> =
        navigationRepository.startGuidance(simulateAlongRoute)
}

/** Stops navigation on the primary phone and ensures mirroring terminates cleanly. */
class StopMirroredNavigationUseCase(
    private val navigationRepository: NavigationRepository,
) {
    operator fun invoke() {
        navigationRepository.stopGuidance()
    }
}

/** Terminates the secondary display connection without interrupting phone navigation. */
class DisconnectDisplayUseCase(
    private val mirrorTransport: MirrorTransport,
) {
    suspend operator fun invoke() {
        mirrorTransport.disconnect("Display disconnected by user")
    }
}
