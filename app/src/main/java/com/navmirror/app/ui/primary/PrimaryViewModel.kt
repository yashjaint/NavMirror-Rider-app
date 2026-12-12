package com.navmirror.app.ui.primary

import android.annotation.SuppressLint
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.google.android.gms.location.FusedLocationProviderClient
import com.google.android.gms.location.Priority
import com.google.android.gms.tasks.CancellationTokenSource
import com.google.android.libraries.navigation.Navigator
import com.navmirror.app.data.navigation.NavigatorSessionBinder
import com.navmirror.domain.model.ConnectionState
import com.navmirror.domain.model.DisplayInfo
import com.navmirror.domain.model.LatLngPoint
import com.navmirror.domain.model.NavSessionStatus
import com.navmirror.domain.model.NavTelemetry
import com.navmirror.domain.model.PlaceSuggestion
import com.navmirror.domain.model.ResolvedPlace
import com.navmirror.domain.model.RouteOverview
import com.navmirror.domain.repository.MirrorTransport
import com.navmirror.domain.repository.NavigationRepository
import com.navmirror.domain.repository.PlaceSearchRepository
import com.navmirror.domain.usecase.DisconnectDisplayUseCase
import com.navmirror.domain.usecase.MirrorSessionCoordinator
import com.navmirror.domain.usecase.StartMirroredNavigationUseCase
import com.navmirror.domain.usecase.StopMirroredNavigationUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull
import java.util.Locale
import javax.inject.Inject

/** UI state for the Primary Driver Phone screen. */
data class PrimaryUiState(
    val hasLocationPermission: Boolean = false,
    val isNavigatorReady: Boolean = false,
    val statusMessage: String = "Checking location permission...",
    val errorMessage: String? = null,
    val currentLocation: LatLngPoint? = null,
    val searchQuery: String = "",
    val isSearching: Boolean = false,
    val suggestions: List<PlaceSuggestion> = emptyList(),
    val isCalculatingRoute: Boolean = false,
    val routeOverview: RouteOverview? = null,
    val navStatus: NavSessionStatus = NavSessionStatus.IDLE,
    val arrivedDurationSeconds: Int? = null,
    val latestTelemetry: NavTelemetry? = null,
    val simulateDrive: Boolean = true,
    val connectionState: ConnectionState = ConnectionState.Disconnected,
    val discoveredDisplays: List<DisplayInfo> = emptyList(),
    val isConnectSheetOpen: Boolean = false,
) {
    val isNavigating: Boolean
        get() = navStatus == NavSessionStatus.ENROUTE || navStatus == NavSessionStatus.REROUTING
}

/** Coordinates destination search, route calculation, turn-by-turn guidance, and display mirroring. */
@HiltViewModel
class PrimaryViewModel @Inject constructor(
    private val fusedLocationClient: FusedLocationProviderClient,
    private val navigationRepository: NavigationRepository,
    private val navigatorSessionBinder: NavigatorSessionBinder,
    private val placeSearchRepository: PlaceSearchRepository,
    private val mirrorTransport: MirrorTransport,
    private val mirrorSessionCoordinator: MirrorSessionCoordinator,
    private val startMirroredNavigation: StartMirroredNavigationUseCase,
    private val stopMirroredNavigation: StopMirroredNavigationUseCase,
    private val disconnectDisplayUseCase: DisconnectDisplayUseCase,
) : ViewModel() {

    private val _uiState = MutableStateFlow(PrimaryUiState())
    val uiState: StateFlow<PrimaryUiState> = _uiState.asStateFlow()

    private val _recenterTarget = MutableSharedFlow<LatLngPoint>(extraBufferCapacity = 4)
    val recenterTarget: SharedFlow<LatLngPoint> = _recenterTarget.asSharedFlow()

    private var searchJob: Job? = null
    private var lastPhysicalLocation: LatLngPoint? = null
    private var tripStartedAtMs: Long? = null

    init {
        // Ensure coordinator singleton is initialized when Primary screen opens.
        mirrorSessionCoordinator
        observeNavigationState()
        observeMirrorState()
    }

    private fun observeNavigationState() {
        viewModelScope.launch {
            combine(
                navigationRepository.isNavigatorReady,
                navigationRepository.currentLocation,
                navigationRepository.activeRoute,
                navigationRepository.navStatus,
            ) { ready, navLoc, route, status ->
                Quadruple(ready, navLoc, route, status)
            }.collect { (ready, navLoc, route, status) ->
                _uiState.update { current ->
                    val effectiveLocation = if (status == NavSessionStatus.ENROUTE || status == NavSessionStatus.REROUTING) {
                        navLoc ?: current.currentLocation
                    } else {
                        lastPhysicalLocation ?: navLoc ?: current.currentLocation
                    }
                    val arrivedDuration = when {
                        status == NavSessionStatus.ARRIVED && current.navStatus != NavSessionStatus.ARRIVED -> {
                            tripStartedAtMs?.let {
                                ((System.currentTimeMillis() - it) / 1000L).toInt().coerceAtLeast(1)
                            }
                        }
                        status == NavSessionStatus.ARRIVED -> current.arrivedDurationSeconds
                        else -> null
                    }
                    if (status != NavSessionStatus.ENROUTE && status != NavSessionStatus.REROUTING && status != NavSessionStatus.ARRIVED) {
                        tripStartedAtMs = null
                    }
                    current.copy(
                        isNavigatorReady = ready,
                        currentLocation = effectiveLocation,
                        routeOverview = route,
                        navStatus = status,
                        arrivedDurationSeconds = arrivedDuration,
                        statusMessage = when {
                            status == NavSessionStatus.ENROUTE -> "Live turn-by-turn navigation active"
                            status == NavSessionStatus.REROUTING -> "Rerouting..."
                            status == NavSessionStatus.ARRIVED -> "Arrived at destination"
                            route != null -> "Route ready — ${route.destinationName}"
                            ready -> "Navigation SDK Ready"
                            else -> current.statusMessage
                        },
                    )
                }
            }
        }

        viewModelScope.launch {
            navigationRepository.telemetry.collect { telemetry ->
                _uiState.update { it.copy(latestTelemetry = telemetry) }
            }
        }
    }

    private fun observeMirrorState() {
        viewModelScope.launch {
            combine(
                mirrorTransport.connectionState,
                mirrorTransport.discoveredDisplays,
            ) { conn, displays -> conn to displays }
                .collect { (conn, displays) ->
                    _uiState.update {
                        it.copy(
                            connectionState = conn,
                            discoveredDisplays = displays,
                        )
                    }
                }
        }
    }

    fun onPermissionResult(granted: Boolean) {
        _uiState.update {
            it.copy(
                hasLocationPermission = granted,
                statusMessage = if (granted) {
                    "Initializing Google Navigation SDK..."
                } else {
                    "Location permission is required to show your current position and navigate."
                },
                errorMessage = null,
            )
        }
        if (granted) {
            fetchCurrentLocation()
        }
    }

    fun onNavigatorReady(navigator: Navigator) {
        navigatorSessionBinder.attachNavigator(navigator)
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun onNavigatorError(message: String) {
        _uiState.update {
            it.copy(
                isNavigatorReady = false,
                errorMessage = message,
                statusMessage = "Navigation SDK unavailable",
            )
        }
    }

    fun onSearchQueryChanged(query: String) {
        _uiState.update { it.copy(searchQuery = query, errorMessage = null) }
        searchJob?.cancel()

        if (query.trim().length < 2) {
            _uiState.update { it.copy(suggestions = emptyList(), isSearching = false) }
            return
        }

        searchJob = viewModelScope.launch {
            delay(300L)
            _uiState.update { it.copy(isSearching = true) }
            val bias = lastPhysicalLocation ?: _uiState.value.currentLocation
            placeSearchRepository.searchPlaces(query, bias)
                .onSuccess { list ->
                    _uiState.update { it.copy(suggestions = list, isSearching = false) }
                }
                .onFailure { err ->
                    _uiState.update {
                        it.copy(
                            isSearching = false,
                            suggestions = emptyList(),
                            errorMessage = err.message ?: "Place search failed.",
                        )
                    }
                }
        }
    }

    fun clearSearch() {
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                searchQuery = "",
                suggestions = emptyList(),
                isSearching = false,
                errorMessage = null,
            )
        }
    }

    fun onSuggestionSelected(suggestion: PlaceSuggestion) {
        searchJob?.cancel()
        _uiState.update {
            it.copy(
                searchQuery = suggestion.primaryText,
                suggestions = emptyList(),
                isCalculatingRoute = true,
                errorMessage = null,
            )
        }
        viewModelScope.launch {
            val resolved = placeSearchRepository.resolvePlace(suggestion.placeId)
                .getOrElse { err ->
                    _uiState.update {
                        it.copy(
                            isCalculatingRoute = false,
                            errorMessage = err.message ?: "Could not resolve selected destination.",
                        )
                    }
                    return@launch
                }
            calculateRouteTo(resolved)
        }
    }

    fun onMapLongPressed(point: LatLngPoint) {
        if (_uiState.value.isNavigating) return
        val label = String.format(Locale.US, "Pin (%.4f, %.4f)", point.latitude, point.longitude)
        val destination = ResolvedPlace(
            placeId = "pin_${point.latitude}_${point.longitude}",
            name = label,
            address = "Dropped map pin",
            location = point,
        )
        _uiState.update {
            it.copy(
                searchQuery = label,
                suggestions = emptyList(),
                isCalculatingRoute = true,
                errorMessage = null,
            )
        }
        viewModelScope.launch {
            calculateRouteTo(destination)
        }
    }

    private suspend fun calculateRouteTo(destination: ResolvedPlace) {
        // Ensure any prior simulated coordinate is cleared so routes always start from real GPS.
        val realLoc = resolveFreshPhysicalLocation() ?: lastPhysicalLocation
        if (realLoc != null) {
            navigationRepository.resetToRealLocation(realLoc)
        }

        navigationRepository.calculateRoute(destination)
            .onSuccess {
                _uiState.update { it.copy(isCalculatingRoute = false, errorMessage = null) }
            }
            .onFailure { err ->
                _uiState.update {
                    it.copy(
                        isCalculatingRoute = false,
                        errorMessage = err.message ?: "Failed to calculate route.",
                    )
                }
            }
    }

    fun onSimulateDriveToggled(enabled: Boolean) {
        _uiState.update { it.copy(simulateDrive = enabled) }
    }

    fun openConnectDisplaySheet() {
        _uiState.update { it.copy(isConnectSheetOpen = true) }
        mirrorTransport.startDiscovery()
    }

    fun refreshDisplayDiscovery() {
        mirrorTransport.startDiscovery()
    }

    fun closeConnectDisplaySheet() {
        mirrorTransport.stopDiscovery()
        _uiState.update { it.copy(isConnectSheetOpen = false) }
    }

    fun connectToDisplay(display: DisplayInfo) {
        viewModelScope.launch {
            mirrorTransport.connectToDisplay(display)
                .onSuccess {
                    _uiState.update { it.copy(isConnectSheetOpen = false) }
                }
        }
    }

    fun connectManually(host: String, port: Int) {
        val manualDisplay = DisplayInfo(
            id = "manual_${host}_$port",
            name = "Display ($host)",
            host = host,
            port = port,
            isManual = true,
        )
        connectToDisplay(manualDisplay)
    }

    fun disconnectDisplay() {
        viewModelScope.launch {
            disconnectDisplayUseCase()
        }
    }

    fun startNavigation() {
        tripStartedAtMs = System.currentTimeMillis()
        _uiState.update { it.copy(arrivedDurationSeconds = null) }
        startMirroredNavigation(simulateAlongRoute = _uiState.value.simulateDrive)
            .onFailure { err ->
                tripStartedAtMs = null
                _uiState.update {
                    it.copy(errorMessage = err.message ?: "Unable to start navigation.")
                }
            }
    }

    fun stopNavigation() {
        tripStartedAtMs = null
        stopMirroredNavigation()
        _uiState.update { it.copy(latestTelemetry = null, arrivedDurationSeconds = null) }
        snapBackToRealLocation(recenterCamera = true)
    }

    fun clearRoute() {
        tripStartedAtMs = null
        navigationRepository.clearRoute()
        _uiState.update {
            it.copy(
                searchQuery = "",
                suggestions = emptyList(),
                latestTelemetry = null,
                arrivedDurationSeconds = null,
                errorMessage = null,
            )
        }
        snapBackToRealLocation(recenterCamera = true)
    }

    fun recenterToCurrentLocation() {
        val cached = lastPhysicalLocation
        if (cached != null && !_uiState.value.isNavigating) {
            navigationRepository.resetToRealLocation(cached)
            _recenterTarget.tryEmit(cached)
        }
        snapBackToRealLocation(recenterCamera = true)
    }

    fun dismissError() {
        _uiState.update { it.copy(errorMessage = null) }
    }

    fun fetchCurrentLocation() {
        viewModelScope.launch {
            resolveFreshPhysicalLocation()
        }
    }

    private fun snapBackToRealLocation(recenterCamera: Boolean) {
        if (!_uiState.value.isNavigating) {
            lastPhysicalLocation?.let { navigationRepository.resetToRealLocation(it) }
        }
        viewModelScope.launch {
            val fresh = resolveFreshPhysicalLocation() ?: lastPhysicalLocation ?: return@launch
            if (!_uiState.value.isNavigating) {
                navigationRepository.resetToRealLocation(fresh)
            }
            if (recenterCamera) {
                _recenterTarget.tryEmit(fresh)
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun resolveFreshPhysicalLocation(): LatLngPoint? {
        return try {
            val last = fusedLocationClient.lastLocation.await()
            if (last != null) {
                val point = LatLngPoint(last.latitude, last.longitude)
                lastPhysicalLocation = point
                _uiState.update { it.copy(currentLocation = point) }
            }
            val tokenSource = CancellationTokenSource()
            val fresh = withTimeoutOrNull(1800L) {
                fusedLocationClient
                    .getCurrentLocation(Priority.PRIORITY_HIGH_ACCURACY, tokenSource.token)
                    .await()
            } ?: run {
                tokenSource.cancel()
                null
            }
            if (fresh != null) {
                val point = LatLngPoint(fresh.latitude, fresh.longitude)
                lastPhysicalLocation = point
                _uiState.update { it.copy(currentLocation = point) }
                point
            } else {
                lastPhysicalLocation
            }
        } catch (_: Exception) {
            lastPhysicalLocation
        }
    }

    override fun onCleared() {
        mirrorTransport.stopDiscovery()
        if (_uiState.value.isNavigating) {
            stopMirroredNavigation()
        }
        kotlinx.coroutines.CoroutineScope(kotlinx.coroutines.Dispatchers.IO).launch {
            mirrorTransport.disconnect("Driver phone closed")
        }
        super.onCleared()
    }

    private data class Quadruple<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)
}
