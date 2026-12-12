package com.navmirror.app.data.navigation

import android.app.Application
import android.location.Location
import com.google.android.gms.maps.model.LatLng
import com.google.android.libraries.mapsplatform.turnbyturn.model.NavInfo
import com.google.android.libraries.navigation.DisplayOptions
import com.google.android.libraries.navigation.NavigationApi
import com.google.android.libraries.navigation.NavigationUpdatesOptions
import com.google.android.libraries.navigation.Navigator
import com.google.android.libraries.navigation.RoadSnappedLocationProvider
import com.google.android.libraries.navigation.RoutingOptions
import com.google.android.libraries.navigation.SimulationOptions
import com.google.android.libraries.navigation.Waypoint
import com.navmirror.domain.codec.PolylineCodec
import com.navmirror.domain.model.LatLngPoint
import com.navmirror.domain.model.ManeuverType
import com.navmirror.domain.model.NavSessionStatus
import com.navmirror.domain.model.NavTelemetry
import com.navmirror.domain.model.ResolvedPlace
import com.navmirror.domain.model.RouteOverview
import com.navmirror.domain.repository.NavigationRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

/** Lifecycle bridge binding an initialized SDK Navigator instance to the repository. */
interface NavigatorSessionBinder {
    fun attachNavigator(navigator: Navigator)
}

/**
 * Coordinates Google Navigation SDK routing, turn-by-turn guidance, road-snapped GPS,
 * route simulation, and NavInfo telemetry streaming.
 */
@Singleton
class GoogleNavigationRepository @Inject constructor(
    private val application: Application,
) : NavigationRepository, NavigationTelemetrySink, NavigatorSessionBinder {

    private var navigator: Navigator? = null
    private var locationProvider: RoadSnappedLocationProvider? = null
    private var activeDestination: ResolvedPlace? = null

    private var latestLatLng: LatLngPoint? = null
    private var latestBearing: Float = 0f
    private var latestSpeedMps: Float = 0f
    private var lastNavInfo: NavInfo? = null
    private var lastTelemetryEmitMs: Long = 0L
    private var lastEmittedManeuver: ManeuverType? = null
    private var isSimulatingRoute: Boolean = false
    private var hasSimulatorOverride: Boolean = false
    private var ignoreRoadSnappedUntilMs: Long = 0L

    private val _isNavigatorReady = MutableStateFlow(false)
    override val isNavigatorReady: StateFlow<Boolean> = _isNavigatorReady.asStateFlow()

    private val _currentLocation = MutableStateFlow<LatLngPoint?>(null)
    override val currentLocation: StateFlow<LatLngPoint?> = _currentLocation.asStateFlow()

    private val _activeRoute = MutableStateFlow<RouteOverview?>(null)
    override val activeRoute: StateFlow<RouteOverview?> = _activeRoute.asStateFlow()

    private val _navStatus = MutableStateFlow(NavSessionStatus.IDLE)
    override val navStatus: StateFlow<NavSessionStatus> = _navStatus.asStateFlow()

    private val _telemetry = MutableSharedFlow<NavTelemetry>(replay = 1, extraBufferCapacity = 32)
    override val telemetry: Flow<NavTelemetry> = _telemetry.asSharedFlow()

    private val _routePolylineUpdates = MutableSharedFlow<RouteOverview>(extraBufferCapacity = 8)
    override val routePolylineUpdates: Flow<RouteOverview> = _routePolylineUpdates.asSharedFlow()

    private val arrivalListener = Navigator.ArrivalListener {
        _navStatus.value = NavSessionStatus.ARRIVED
        emitLatestTelemetry(force = true)
        isSimulatingRoute = false
        navigator?.stopGuidance()
        navigator?.clearDestinations()
    }

    private val routeChangedListener = Navigator.RouteChangedListener {
        val overview = buildRouteOverview() ?: return@RouteChangedListener
        _activeRoute.value = overview
        _routePolylineUpdates.tryEmit(overview)
    }

    private val remainingTimeOrDistanceListener =
        Navigator.RemainingTimeOrDistanceChangedListener {
            if (_navStatus.value == NavSessionStatus.ENROUTE || _navStatus.value == NavSessionStatus.REROUTING) {
                emitLatestTelemetry(force = false)
            }
        }

    private val roadSnappedLocationListener = object : RoadSnappedLocationProvider.LocationListener {
        override fun onLocationChanged(location: Location) {
            handleLocationUpdate(location)
        }

        override fun onRawLocationUpdate(location: Location) {
            if (latestLatLng == null) {
                handleLocationUpdate(location)
            }
        }
    }

    /** Attaches an initialized [Navigator] and wires SDK listeners + TurnByTurn service. */
    override fun attachNavigator(instance: Navigator) {
        if (navigator === instance && _isNavigatorReady.value) return
        detachListeners()

        navigator = instance
        instance.addArrivalListener(arrivalListener)
        instance.addRouteChangedListener(routeChangedListener)
        instance.addRemainingTimeOrDistanceChangedListener(10, 25, remainingTimeOrDistanceListener)

        val updatesOptions = NavigationUpdatesOptions.builder()
            .setNumNextStepsToPreview(1)
            .setGeneratedStepImagesType(NavigationUpdatesOptions.GeneratedStepImagesType.NONE)
            .setDisplayMetrics(application.resources.displayMetrics)
            .build()
        instance.registerServiceForNavUpdates(
            application.packageName,
            NavInfoReceivingService::class.java.name,
            updatesOptions,
        )

        locationProvider = NavigationApi.getRoadSnappedLocationProvider(application)?.also {
            it.addLocationListener(roadSnappedLocationListener)
        }

        _isNavigatorReady.value = true
    }

    fun detachListeners() {
        navigator?.let { nav ->
            nav.removeArrivalListener(arrivalListener)
            nav.removeRouteChangedListener(routeChangedListener)
            nav.removeRemainingTimeOrDistanceChangedListener(remainingTimeOrDistanceListener)
            nav.unregisterServiceForNavUpdates()
        }
        locationProvider?.removeLocationListener(roadSnappedLocationListener)
        locationProvider = null
    }

    override suspend fun calculateRoute(destination: ResolvedPlace): Result<RouteOverview> {
        val nav = navigator ?: return Result.failure(
            IllegalStateException("Google Navigation SDK is not ready yet."),
        )

        activeDestination = destination
        val waypoint = Waypoint.builder()
            .setLatLng(destination.location.latitude, destination.location.longitude)
            .setTitle(destination.name)
            .build()

        val routeStatus = suspendCancellableCoroutine { cont ->
            val pending = nav.setDestination(waypoint, RoutingOptions(), DisplayOptions())
            pending.setOnResultListener { status ->
                if (cont.isActive) {
                    cont.resume(status)
                }
            }
        }

        return when (routeStatus) {
            Navigator.RouteStatus.OK -> {
                val overview = buildRouteOverview()
                    ?: return Result.failure(IllegalStateException("Route geometry unavailable."))
                _activeRoute.value = overview
                _navStatus.value = NavSessionStatus.ROUTE_PREVIEW
                Result.success(overview)
            }
            Navigator.RouteStatus.NO_ROUTE_FOUND ->
                Result.failure(IllegalStateException("No driving route found to ${destination.name}."))
            Navigator.RouteStatus.NETWORK_ERROR ->
                Result.failure(IllegalStateException("Network error while calculating route."))
            Navigator.RouteStatus.ROUTE_CANCELED ->
                Result.failure(IllegalStateException("Route calculation was canceled."))
            Navigator.RouteStatus.QUOTA_CHECK_FAILED ->
                Result.failure(IllegalStateException("Navigation SDK quota/API key check failed."))
            Navigator.RouteStatus.LOCATION_DISABLED ->
                Result.failure(IllegalStateException("Device GPS/Location is turned off."))
            Navigator.RouteStatus.LOCATION_UNKNOWN ->
                Result.failure(IllegalStateException("Waiting for GPS location fix—try again in a moment."))
            Navigator.RouteStatus.WAYPOINT_ERROR ->
                Result.failure(IllegalStateException("Invalid destination coordinates for driving route."))
            else ->
                Result.failure(IllegalStateException("Route calculation failed ($routeStatus)."))
        }
    }

    override fun startGuidance(simulateAlongRoute: Boolean): Result<Unit> {
        val nav = navigator ?: return Result.failure(
            IllegalStateException("Google Navigation SDK is not ready yet."),
        )
        if (_activeRoute.value == null) {
            return Result.failure(IllegalStateException("Calculate a route before starting navigation."))
        }

        if (simulateAlongRoute) {
            isSimulatingRoute = true
            hasSimulatorOverride = true
            nav.simulator.simulateLocationsAlongExistingRoute(
                SimulationOptions().speedMultiplier(3.0f),
            )
        } else {
            isSimulatingRoute = false
            hasSimulatorOverride = false
            nav.simulator.unsetUserLocation()
        }

        nav.startGuidance()
        _navStatus.value = NavSessionStatus.ENROUTE
        emitLatestTelemetry(force = true)
        return Result.success(Unit)
    }

    override fun stopGuidance() {
        isSimulatingRoute = false
        ignoreRoadSnappedUntilMs = System.currentTimeMillis() + 1000L
        navigator?.let { nav ->
            nav.stopGuidance()
            nav.clearDestinations()
            nav.simulator.unsetUserLocation()
        }
        lastNavInfo = null
        activeDestination = null
        _activeRoute.value = null
        _navStatus.value = NavSessionStatus.STOPPED
    }

    override fun clearRoute() {
        isSimulatingRoute = false
        ignoreRoadSnappedUntilMs = System.currentTimeMillis() + 1000L
        navigator?.let { nav ->
            nav.clearDestinations()
            nav.simulator.unsetUserLocation()
        }
        lastNavInfo = null
        activeDestination = null
        _activeRoute.value = null
        _navStatus.value = NavSessionStatus.IDLE
    }

    /**
     * Immediately resets both our repository state and the Navigation SDK's internal location
     * back to the real physical GPS point after stopping simulation mid-route.
     */
    override fun resetToRealLocation(location: LatLngPoint) {
        if (isSimulatingRoute) return
        latestLatLng = location
        latestBearing = 0f
        latestSpeedMps = 0f
        _currentLocation.value = location
        if (hasSimulatorOverride) {
            navigator?.simulator?.setUserLocation(LatLng(location.latitude, location.longitude))
        }
    }

    override fun onNavInfoReceived(navInfo: NavInfo) {
        lastNavInfo = navInfo
        val mappedStatus = ManeuverMapper.mapNavState(navInfo.navState)
        if (_navStatus.value == NavSessionStatus.ENROUTE || _navStatus.value == NavSessionStatus.REROUTING) {
            _navStatus.value = mappedStatus
        }
        val currentStepManeuver = navInfo.currentStep?.let { ManeuverMapper.mapManeuver(it.maneuver) }
        val maneuverChanged = currentStepManeuver != null && currentStepManeuver != lastEmittedManeuver
        emitLatestTelemetry(force = maneuverChanged)
    }

    private fun handleLocationUpdate(location: Location) {
        // Ignore late simulated callbacks queued right as guidance stops.
        if (!isSimulatingRoute && System.currentTimeMillis() < ignoreRoadSnappedUntilMs) {
            return
        }
        val point = LatLngPoint(location.latitude, location.longitude)
        latestLatLng = point
        if (location.hasBearing()) {
            latestBearing = location.bearing
        }
        if (location.hasSpeed()) {
            latestSpeedMps = location.speed
        }
        _currentLocation.value = point

        if (_navStatus.value == NavSessionStatus.ENROUTE || _navStatus.value == NavSessionStatus.REROUTING) {
            emitLatestTelemetry(force = false)
        }
    }

    private fun buildRouteOverview(): RouteOverview? {
        val nav = navigator ?: return null
        val dest = activeDestination ?: return null
        val segment = nav.currentRouteSegment ?: return null
        val points = segment.latLngs.map { LatLngPoint(it.latitude, it.longitude) }
        val encoded = PolylineCodec.encode(points)
        val timeAndDistance = nav.currentTimeAndDistance
        return RouteOverview(
            destinationName = dest.name,
            destinationAddress = dest.address,
            destination = dest.location,
            encodedPolyline = encoded,
            totalDistanceMeters = timeAndDistance?.meters ?: 0,
            etaSeconds = timeAndDistance?.seconds ?: 0,
        )
    }

    private fun emitLatestTelemetry(force: Boolean) {
        val now = System.currentTimeMillis()
        if (!force && now - lastTelemetryEmitMs < TELEMETRY_THROTTLE_MS) return

        val loc = latestLatLng
            ?: _currentLocation.value
            ?: _activeRoute.value?.let { PolylineCodec.decode(it.encodedPolyline).firstOrNull() }
            ?: return
        val navInfo = lastNavInfo
        val currentStep = navInfo?.currentStep
        val nextStep = navInfo?.remainingSteps?.firstOrNull()
        val timeAndDistance = navigator?.currentTimeAndDistance

        val maneuver = currentStep?.let { ManeuverMapper.mapManeuver(it.maneuver) } ?: ManeuverType.STRAIGHT
        lastEmittedManeuver = maneuver
        lastTelemetryEmitMs = now

        val telemetryFrame = NavTelemetry(
            lat = loc.latitude,
            lng = loc.longitude,
            bearing = latestBearing,
            speedMps = latestSpeedMps,
            maneuver = maneuver,
            instruction = currentStep?.fullInstructionText
                ?: activeDestination?.let { "Head toward ${it.name}" }
                ?: "Proceed along route",
            roadName = currentStep?.simpleRoadName
                ?: currentStep?.fullRoadName
                ?: "",
            distanceToNextTurnMeters = navInfo?.distanceToCurrentStepMeters
                ?: timeAndDistance?.meters
                ?: 0,
            remainingDistanceMeters = navInfo?.distanceToFinalDestinationMeters
                ?: timeAndDistance?.meters
                ?: 0,
            remainingTimeSeconds = navInfo?.timeToFinalDestinationSeconds
                ?: timeAndDistance?.seconds
                ?: 0,
            nextStepManeuver = nextStep?.let { ManeuverMapper.mapManeuver(it.maneuver) },
            nextStepInstruction = nextStep?.fullInstructionText,
            navState = _navStatus.value,
            timestampMs = now,
        )
        _telemetry.tryEmit(telemetryFrame)
    }

    companion object {
        private const val TELEMETRY_THROTTLE_MS = 750L
    }
}
