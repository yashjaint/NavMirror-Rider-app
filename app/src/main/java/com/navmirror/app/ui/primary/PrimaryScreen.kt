package com.navmirror.app.ui.primary

import android.Manifest
import android.annotation.SuppressLint
import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.content.Intent
import android.content.pm.PackageManager
import android.location.LocationManager
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.LocationOn
import androidx.compose.material.icons.rounded.MyLocation
import androidx.compose.material.icons.rounded.Navigation
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.WifiOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.app.ActivityCompat
import androidx.core.content.ContextCompat
import androidx.core.location.LocationManagerCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.model.JointType
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.Polyline
import com.google.android.gms.maps.model.PolylineOptions
import com.google.android.gms.maps.model.RoundCap
import com.google.android.libraries.navigation.NavigationApi
import com.google.android.libraries.navigation.NavigationView
import com.google.android.libraries.navigation.Navigator
import com.google.android.libraries.navigation.TermsAndConditionsCheckOption
import com.navmirror.app.ui.theme.NavColors
import com.navmirror.domain.codec.PolylineCodec
import com.navmirror.domain.format.NavigationFormatters
import com.navmirror.domain.model.ConnectionState
import com.navmirror.domain.model.LatLngPoint
import com.navmirror.domain.model.NavSessionStatus
import com.navmirror.domain.model.PlaceSuggestion
import com.navmirror.domain.model.RouteOverview

/** Primary Driver Phone screen hosting Google NavigationView, search, Connect Display, and guidance controls. */
@Composable
fun PrimaryScreen(
    onBackToRoles: () -> Unit,
    viewModel: PrimaryViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val activity = remember(context) { context.findActivity() }
    val lifecycleOwner = LocalLifecycleOwner.current
    val focusManager = LocalFocusManager.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var permissionPermanentlyDenied by remember { mutableStateOf(false) }
    var showEnableGpsPrompt by remember { mutableStateOf(false) }
    var awaitingLocationEnable by remember { mutableStateOf(false) }
    val isInternetAvailable = rememberIsInternetAvailable()

    val requiredPermissions = remember {
        buildList {
            add(Manifest.permission.ACCESS_FINE_LOCATION)
            add(Manifest.permission.ACCESS_COARSE_LOCATION)
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                add(Manifest.permission.POST_NOTIFICATIONS)
            }
        }.toTypedArray()
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions(),
    ) { result ->
        val fineOrCoarse = result[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            result[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        if (fineOrCoarse) {
            permissionPermanentlyDenied = false
        } else if (activity != null) {
            val canAskFine = ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.ACCESS_FINE_LOCATION,
            )
            val canAskCoarse = ActivityCompat.shouldShowRequestPermissionRationale(
                activity,
                Manifest.permission.ACCESS_COARSE_LOCATION,
            )
            if (!canAskFine && !canAskCoarse) {
                permissionPermanentlyDenied = true
            }
        }
        viewModel.onPermissionResult(fineOrCoarse)
    }

    val initialLocationGranted = remember(context) { context.hasLocationPermission() }

    LaunchedEffect(Unit) {
        if (initialLocationGranted) {
            viewModel.onPermissionResult(true)
        } else {
            permissionLauncher.launch(requiredPermissions)
        }
    }

    DisposableEffect(lifecycleOwner, context) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                if (context.hasLocationPermission()) {
                    permissionPermanentlyDenied = false
                    viewModel.onPermissionResult(true)
                }
                if (awaitingLocationEnable && context.isDeviceLocationEnabled()) {
                    awaitingLocationEnable = false
                    viewModel.recenterToCurrentLocation()
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    if (!uiState.hasLocationPermission && !initialLocationGranted) {
        PermissionRequiredScreen(
            permanentlyDenied = permissionPermanentlyDenied,
            onRequestPermission = {
                if (permissionPermanentlyDenied) {
                    val intent = Intent(
                        Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", context.packageName, null),
                    )
                    context.startActivity(intent)
                } else {
                    permissionLauncher.launch(requiredPermissions)
                }
            },
            onBack = onBackToRoles,
        )
        return
    }

    var googleMapRef by remember { mutableStateOf<GoogleMap?>(null) }
    var arrivedMarker by remember { mutableStateOf<Marker?>(null) }
    var arrivedPolyline by remember { mutableStateOf<Polyline?>(null) }
    var hasCenteredInitially by remember { mutableStateOf(false) }
    var topOverlayHeightPx by remember { mutableIntStateOf(0) }
    var bottomOverlayHeightPx by remember { mutableIntStateOf(0) }
    val density = LocalDensity.current
    val routeBoundsEdgePaddingPx = with(density) { 44.dp.roundToPx() }

    val navigationView = remember { NavigationView(context) }

    DisposableEffect(navigationView, uiState.isNavigating) {
        navigationView.keepScreenOn = uiState.isNavigating
        onDispose { navigationView.keepScreenOn = false }
    }

    DisposableEffect(lifecycleOwner, navigationView) {
        var created = false
        var started = false
        var resumed = false

        fun ensureCreated() {
            if (!created) {
                navigationView.onCreate(null)
                created = true
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_CREATE -> ensureCreated()
                Lifecycle.Event.ON_START -> {
                    ensureCreated()
                    if (!started) {
                        navigationView.onStart()
                        started = true
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    ensureCreated()
                    if (!started) {
                        navigationView.onStart()
                        started = true
                    }
                    if (!resumed) {
                        navigationView.onResume()
                        resumed = true
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    if (resumed) {
                        navigationView.onPause()
                        resumed = false
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    if (resumed) {
                        navigationView.onPause()
                        resumed = false
                    }
                    if (started) {
                        navigationView.onStop()
                        started = false
                    }
                }
                Lifecycle.Event.ON_DESTROY -> {
                    if (created) {
                        navigationView.onDestroy()
                        created = false
                    }
                }
                else -> Unit
            }
        }

        ensureCreated()
        lifecycleOwner.lifecycle.addObserver(observer)

        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            if (resumed) navigationView.onPause()
            if (started) navigationView.onStop()
            if (created) navigationView.onDestroy()
        }
    }

    LaunchedEffect(activity, navigationView) {
        if (activity == null) {
            viewModel.onNavigatorError("Unable to resolve host Activity for Navigation SDK.")
            return@LaunchedEffect
        }

        navigationView.getMapAsync { map ->
            googleMapRef = map
            configureMap(map) { latLng ->
                viewModel.onMapLongPressed(LatLngPoint(latLng.latitude, latLng.longitude))
            }
        }

        NavigationApi.showTermsAndConditionsDialog(
            activity,
            "NavMirror",
            "Google Navigation Terms",
            null,
            { accepted ->
                if (accepted) {
                    NavigationApi.getNavigator(
                        activity,
                        object : NavigationApi.NavigatorListener {
                            override fun onNavigatorReady(navigator: Navigator) {
                                viewModel.onNavigatorReady(navigator)
                            }

                            override fun onError(@NavigationApi.ErrorCode errorCode: Int) {
                                viewModel.onNavigatorError(
                                    "Navigation SDK init failed (code=$errorCode). Check API key & billing.",
                                )
                            }
                        },
                        TermsAndConditionsCheckOption.ENABLED,
                    )
                } else {
                    viewModel.onNavigatorError("Google Navigation Terms must be accepted to continue.")
                }
            },
            TermsAndConditionsCheckOption.ENABLED,
        )
    }

    LaunchedEffect(googleMapRef, uiState.currentLocation) {
        val map = googleMapRef ?: return@LaunchedEffect
        val loc = uiState.currentLocation ?: return@LaunchedEffect
        if (!hasCenteredInitially) {
            hasCenteredInitially = true
            map.animateCamera(
                CameraUpdateFactory.newLatLngZoom(LatLng(loc.latitude, loc.longitude), 15.5f),
            )
        }
    }

    LaunchedEffect(googleMapRef, uiState.navStatus, uiState.routeOverview) {
        val map = googleMapRef ?: return@LaunchedEffect
        arrivedMarker?.remove()
        arrivedMarker = null
        arrivedPolyline?.remove()
        arrivedPolyline = null
        val route = uiState.routeOverview
        if (uiState.navStatus == NavSessionStatus.ARRIVED && route != null) {
            val points = PolylineCodec.decode(route.encodedPolyline)
                .map { LatLng(it.latitude, it.longitude) }
            if (points.size >= 2) {
                arrivedPolyline = map.addPolyline(
                    PolylineOptions()
                        .addAll(points)
                        .width(14f)
                        .color(android.graphics.Color.rgb(26, 115, 232))
                        .jointType(JointType.ROUND)
                        .startCap(RoundCap())
                        .endCap(RoundCap())
                        .zIndex(2f),
                )
                val boundsBuilder = LatLngBounds.Builder()
                points.forEach(boundsBuilder::include)
                runCatching {
                    map.animateCamera(
                        CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), routeBoundsEdgePaddingPx),
                    )
                }
            }
            arrivedMarker = map.addMarker(
                MarkerOptions()
                    .position(LatLng(route.destination.latitude, route.destination.longitude))
                    .title(route.destinationName),
            )
        }
    }

    LaunchedEffect(googleMapRef) {
        val map = googleMapRef ?: return@LaunchedEffect
        viewModel.recenterTarget.collect { realLoc ->
            map.animateCamera(
                CameraUpdateFactory.newLatLngZoom(
                    LatLng(realLoc.latitude, realLoc.longitude),
                    16f,
                ),
            )
        }
    }

    BackHandler(enabled = uiState.isNavigating) {
        viewModel.stopNavigation()
    }

    // Frame the full route cleanly inside the unobstructed map window between top and bottom overlays.
    LaunchedEffect(
        googleMapRef,
        uiState.routeOverview,
        uiState.isNavigating,
        topOverlayHeightPx,
        bottomOverlayHeightPx,
    ) {
        val map = googleMapRef ?: return@LaunchedEffect
        val route = uiState.routeOverview
        if (!uiState.isNavigating && route != null) {
            map.setPadding(0, topOverlayHeightPx, 0, bottomOverlayHeightPx)
            val points = PolylineCodec.decode(route.encodedPolyline)
            if (points.size >= 2) {
                val boundsBuilder = LatLngBounds.Builder()
                points.forEach { boundsBuilder.include(LatLng(it.latitude, it.longitude)) }
                boundsBuilder.include(LatLng(route.destination.latitude, route.destination.longitude))
                runCatching {
                    map.animateCamera(
                        CameraUpdateFactory.newLatLngBounds(
                            boundsBuilder.build(),
                            routeBoundsEdgePaddingPx,
                        ),
                    )
                }
            }
        } else {
            map.setPadding(0, 0, 0, 0)
        }
    }

    LaunchedEffect(navigationView, uiState.isNavigating) {
        navigationView.isNavigationUiEnabled = uiState.isNavigating
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(NavColors.CockpitBg)
            .systemBarsPadding(),
    ) {
        // Docked cleanly above NavigationView during active guidance so Google's Turn Card & ETA bar never overlap.
        AnimatedVisibility(visible = uiState.isNavigating) {
            ActiveNavigationTopBar(
                connectionState = uiState.connectionState,
                onOpenConnectSheet = viewModel::openConnectDisplaySheet,
                onStopNavigation = viewModel::stopNavigation,
            )
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            AndroidView(
                factory = { navigationView },
                modifier = Modifier.fillMaxSize(),
            )

            // Top overlay: Search bar + Display Status pill (only shown when browsing / previewing)
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .onGloballyPositioned { coords -> topOverlayHeightPx = coords.size.height }
                    .padding(horizontal = 14.dp, vertical = 10.dp)
                    .align(Alignment.TopCenter),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (!uiState.isNavigating) {
                    SearchDestinationCard(
                        query = uiState.searchQuery,
                        isSearching = uiState.isSearching,
                        isNavigatorReady = uiState.isNavigatorReady,
                        onQueryChange = viewModel::onSearchQueryChanged,
                        onClear = {
                            viewModel.clearSearch()
                            focusManager.clearFocus()
                        },
                        onBack = {
                            if (uiState.isNavigating) viewModel.stopNavigation()
                            onBackToRoles()
                        },
                        onRecenter = {
                            if (context.isDeviceLocationEnabled()) {
                                viewModel.recenterToCurrentLocation()
                            } else {
                                showEnableGpsPrompt = true
                            }
                        },
                    )

                    AnimatedVisibility(visible = !isInternetAvailable) {
                        Surface(
                            color = NavColors.CockpitSurface.copy(alpha = 0.94f),
                            border = BorderStroke(1.dp, NavColors.NavAmber.copy(alpha = 0.55f)),
                            shape = RoundedCornerShape(14.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.WifiOff,
                                    contentDescription = null,
                                    tint = NavColors.NavAmber,
                                    modifier = Modifier.size(16.dp),
                                )
                                Text(
                                    text = "No internet connection — map & search need internet",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = NavColors.TextPrimaryLight,
                                )
                            }
                        }
                    }

                    AnimatedVisibility(visible = uiState.suggestions.isNotEmpty()) {
                        SuggestionsDropdown(
                            suggestions = uiState.suggestions,
                            onSelect = { suggestion ->
                                focusManager.clearFocus()
                                viewModel.onSuggestionSelected(suggestion)
                            },
                        )
                    }

                    val showTopDisplayChip = uiState.routeOverview == null ||
                        uiState.connectionState is ConnectionState.Connected ||
                        uiState.connectionState is ConnectionState.Connecting
                    if (showTopDisplayChip) {
                        DisplayConnectionStatusChip(
                            connectionState = uiState.connectionState,
                            isMirroring = false,
                            onClick = viewModel::openConnectDisplaySheet,
                        )
                    }
                }

                if (uiState.errorMessage != null) {
                    Surface(
                        color = NavColors.NavRed,
                        shape = RoundedCornerShape(14.dp),
                        shadowElevation = 6.dp,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = uiState.errorMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = NavColors.TextPrimaryLight,
                                modifier = Modifier.weight(1f),
                            )
                            IconButton(
                                onClick = viewModel::dismissError,
                                modifier = Modifier.size(28.dp),
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Dismiss error",
                                    tint = NavColors.TextPrimaryLight,
                                )
                            }
                        }
                    }
                }
            }

            // Bottom controls (hidden during active guidance so Google's native ETA bar is completely unobstructed)
            if (!uiState.isNavigating) {
                val isRouteSheet = !uiState.isCalculatingRoute && uiState.routeOverview != null
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .onGloballyPositioned { coords -> bottomOverlayHeightPx = coords.size.height }
                        .then(if (isRouteSheet) Modifier else Modifier.padding(16.dp))
                        .align(Alignment.BottomCenter),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    when {
                        uiState.isCalculatingRoute -> {
                            Card(
                                shape = RoundedCornerShape(20.dp),
                                elevation = CardDefaults.cardElevation(defaultElevation = 8.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(18.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 3.dp)
                                    Text(
                                        text = "Calculating route and ETA...",
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                }
                            }
                        }

                        uiState.navStatus == NavSessionStatus.ARRIVED -> {
                            ArrivalSummaryCard(
                                route = uiState.routeOverview,
                                actualDurationSeconds = uiState.arrivedDurationSeconds,
                                onDone = viewModel::clearRoute,
                            )
                        }

                        uiState.routeOverview != null -> {
                            RoutePreviewCard(
                                route = uiState.routeOverview!!,
                                simulateDrive = uiState.simulateDrive,
                                connectionState = uiState.connectionState,
                                onToggleSimulate = viewModel::onSimulateDriveToggled,
                                onConnectDisplay = viewModel::openConnectDisplaySheet,
                                onStartNavigation = viewModel::startNavigation,
                                onClearRoute = viewModel::clearRoute,
                            )
                        }

                        else -> {
                            Card(
                                shape = RoundedCornerShape(18.dp),
                                elevation = CardDefaults.cardElevation(defaultElevation = 6.dp),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    text = if (uiState.isNavigatorReady) {
                                        "Search a destination above—or long-press anywhere on the map—to calculate a route."
                                    } else {
                                        uiState.statusMessage
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(16.dp),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showEnableGpsPrompt) {
        AlertDialog(
            onDismissRequest = { showEnableGpsPrompt = false },
            title = { Text("Turn On Location") },
            text = {
                Text("Device GPS / Location is turned off. Please enable Location to find and recenter on your current position.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        showEnableGpsPrompt = false
                        awaitingLocationEnable = true
                        context.startActivity(Intent(Settings.ACTION_LOCATION_SOURCE_SETTINGS))
                    },
                ) {
                    Text("Enable Location")
                }
            },
            dismissButton = {
                TextButton(onClick = { showEnableGpsPrompt = false }) {
                    Text("Cancel")
                }
            },
        )
    }

    if (uiState.isConnectSheetOpen) {
        ConnectDisplaySheet(
            connectionState = uiState.connectionState,
            discoveredDisplays = uiState.discoveredDisplays,
            onDismiss = viewModel::closeConnectDisplaySheet,
            onRefreshDiscovery = viewModel::refreshDisplayDiscovery,
            onSelectDisplay = viewModel::connectToDisplay,
            onConnectManual = viewModel::connectManually,
            onDisconnect = viewModel::disconnectDisplay,
        )
    }
}

@Composable
private fun DisplayConnectionStatusChip(
    connectionState: ConnectionState,
    isMirroring: Boolean,
    onClick: () -> Unit,
) {
    val (bgColor, textColor, icon, label) = when (connectionState) {
        is ConnectionState.Connected -> {
            val prefix = if (isMirroring) "Mirroring to" else "Connected:"
            QuadChip(
                bgColor = NavColors.NavGreen,
                textColor = NavColors.TextPrimaryLight,
                icon = Icons.Rounded.CastConnected,
                label = "$prefix ${connectionState.display.name}",
            )
        }
        is ConnectionState.Connecting -> QuadChip(
            bgColor = NavColors.NavAmber,
            textColor = NavColors.CockpitBg,
            icon = Icons.Rounded.Cast,
            label = "Connecting to ${connectionState.targetName}...",
        )
        else -> QuadChip(
            bgColor = NavColors.CockpitSurface,
            textColor = NavColors.TextPrimaryLight,
            icon = Icons.Rounded.Cast,
            label = "No Display Connected • Tap to Connect",
        )
    }

    Surface(
        onClick = onClick,
        color = bgColor,
        shape = RoundedCornerShape(50),
        shadowElevation = 4.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = textColor,
                modifier = Modifier.size(16.dp),
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = textColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

private data class QuadChip(
    val bgColor: androidx.compose.ui.graphics.Color,
    val textColor: androidx.compose.ui.graphics.Color,
    val icon: androidx.compose.ui.graphics.vector.ImageVector,
    val label: String,
)

@Composable
private fun SearchDestinationCard(
    query: String,
    isSearching: Boolean,
    isNavigatorReady: Boolean,
    onQueryChange: (String) -> Unit,
    onClear: () -> Unit,
    onBack: () -> Unit,
    onRecenter: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(50),
        color = Color.White,
        border = BorderStroke(1.dp, Color(0xFFE2E8F0)),
        shadowElevation = 6.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 2.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back",
                    tint = Color(0xFF334155),
                )
            }
            TextField(
                value = query,
                onValueChange = onQueryChange,
                enabled = isNavigatorReady,
                placeholder = {
                    Text(
                        text = "Search destination...",
                        color = Color(0xFF64748B),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                singleLine = true,
                leadingIcon = {
                    if (isSearching) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = Color(0xFF1A73E8),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Search,
                            contentDescription = null,
                            tint = Color(0xFF475569),
                        )
                    }
                },
                trailingIcon = {
                    if (query.isNotEmpty()) {
                        IconButton(onClick = onClear) {
                            Icon(
                                imageVector = Icons.Rounded.Close,
                                contentDescription = "Clear search",
                                tint = Color(0xFF64748B),
                            )
                        }
                    }
                },
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    disabledContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    disabledIndicatorColor = Color.Transparent,
                    focusedTextColor = Color(0xFF0F172A),
                    unfocusedTextColor = Color(0xFF0F172A),
                ),
                modifier = Modifier.weight(1f),
            )
            Surface(
                onClick = onRecenter,
                shape = CircleShape,
                color = Color(0xFFE8F0FE),
                modifier = Modifier
                    .padding(end = 4.dp)
                    .size(40.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.MyLocation,
                        contentDescription = "My location",
                        tint = Color(0xFF1A73E8),
                        modifier = Modifier.size(20.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun SuggestionsDropdown(
    suggestions: List<PlaceSuggestion>,
    onSelect: (PlaceSuggestion) -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        tonalElevation = 8.dp,
        shadowElevation = 8.dp,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 260.dp),
    ) {
        LazyColumn {
            items(suggestions, key = { it.placeId }) { item ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onSelect(item) }
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = item.primaryText,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (item.secondaryText.isNotBlank()) {
                            Text(
                                text = item.secondaryText,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
                HorizontalDivider(thickness = 0.5.dp)
            }
        }
    }
}

@Composable
private fun RoutePreviewCard(
    route: RouteOverview,
    simulateDrive: Boolean,
    connectionState: ConnectionState,
    onToggleSimulate: (Boolean) -> Unit,
    onConnectDisplay: () -> Unit,
    onStartNavigation: () -> Unit,
    onClearRoute: () -> Unit,
) {
    val etaDuration = NavigationFormatters.formatDurationSeconds(route.etaSeconds)
    val etaClock = NavigationFormatters.formatEtaClockTime(route.etaSeconds)
    val totalDistance = NavigationFormatters.formatDistanceMeters(route.totalDistanceMeters)
    val connectedDisplay = (connectionState as? ConnectionState.Connected)?.display
    val isConnected = connectedDisplay != null

    Surface(
        shape = RoundedCornerShape(topStart = 28.dp, topEnd = 28.dp),
        color = Color.White,
        shadowElevation = 16.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            // Option 5 Tinted Green Hero Time Strip
            Surface(
                color = Color(0xFFECFDF3),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .padding(bottom = 10.dp)
                            .width(38.dp)
                            .height(4.dp)
                            .background(Color(0xFF86EFAC), RoundedCornerShape(50)),
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = etaDuration,
                                fontSize = 32.sp,
                                lineHeight = 36.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = Color(0xFF15803D),
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                text = "$totalDistance  •  Arrive by $etaClock",
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.SemiBold,
                                color = Color(0xFF166534),
                            )
                        }

                        Surface(
                            onClick = onClearRoute,
                            shape = CircleShape,
                            color = Color.White,
                            shadowElevation = 2.dp,
                            modifier = Modifier.size(34.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Close,
                                    contentDescription = "Clear route",
                                    tint = Color(0xFF475569),
                                    modifier = Modifier.size(18.dp),
                                )
                            }
                        }
                    }
                }
            }

            HorizontalDivider(thickness = 1.dp, color = Color(0xFFBBF7D0))

            // Option 5 Destination Row + Option 1 Compact Chips & Full-Width Start Navigation CTA
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.LocationOn,
                        contentDescription = null,
                        tint = Color(0xFFDC2626),
                        modifier = Modifier.size(20.dp),
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = route.destinationName,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = Color(0xFF0F172A),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (route.destinationAddress.isNotBlank()) {
                            Text(
                                text = route.destinationAddress,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF64748B),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Single-line compact Simulate & Connect Display chips (Option 1)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Surface(
                        onClick = { onToggleSimulate(!simulateDrive) },
                        shape = RoundedCornerShape(50),
                        color = if (simulateDrive) Color(0xFFE8F0FE) else Color(0xFFF1F5F9),
                        border = BorderStroke(
                            1.dp,
                            if (simulateDrive) Color(0xFF1A73E8).copy(alpha = 0.45f) else Color(0xFFCBD5E1),
                        ),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(
                                        color = if (simulateDrive) Color(0xFF1A73E8) else Color(0xFF94A3B8),
                                        shape = CircleShape,
                                    ),
                            )
                            Text(
                                text = if (simulateDrive) "Simulate: ON" else "Simulate: OFF",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (simulateDrive) Color(0xFF1A73E8) else Color(0xFF475569),
                                maxLines = 1,
                            )
                        }
                    }

                    Surface(
                        onClick = onConnectDisplay,
                        shape = RoundedCornerShape(50),
                        color = if (isConnected) Color(0xFFDCFCE7) else Color(0xFFF8FAFC),
                        border = BorderStroke(
                            1.dp,
                            if (isConnected) Color(0xFF16A34A).copy(alpha = 0.5f) else Color(0xFFCBD5E1),
                        ),
                        modifier = Modifier.weight(1f),
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 9.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.Center,
                        ) {
                            Icon(
                                imageVector = if (isConnected) Icons.Rounded.CastConnected else Icons.Rounded.Cast,
                                contentDescription = null,
                                tint = if (isConnected) Color(0xFF15803D) else Color(0xFF334155),
                                modifier = Modifier.size(16.dp),
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = if (connectedDisplay != null) {
                                    "Ready: ${connectedDisplay.name}"
                                } else {
                                    "Connect Display"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isConnected) Color(0xFF15803D) else Color(0xFF0F172A),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }

                // Full-width Google Maps Blue Start Navigation CTA (Option 1)
                Button(
                    onClick = onStartNavigation,
                    shape = RoundedCornerShape(50),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = Color(0xFF1A73E8),
                        contentColor = Color.White,
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Navigation,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = "Start Navigation",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

@Composable
private fun ActiveNavigationTopBar(
    connectionState: ConnectionState,
    onOpenConnectSheet: () -> Unit,
    onStopNavigation: () -> Unit,
) {
    Surface(
        color = NavColors.CockpitBg,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(modifier = Modifier.weight(1f)) {
                DisplayConnectionStatusChip(
                    connectionState = connectionState,
                    isMirroring = connectionState is ConnectionState.Connected,
                    onClick = onOpenConnectSheet,
                )
            }
            Button(
                onClick = onStopNavigation,
                colors = ButtonDefaults.buttonColors(containerColor = NavColors.NavRed),
                shape = RoundedCornerShape(50),
            ) {
                Icon(Icons.Rounded.Stop, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(Modifier.width(4.dp))
                Text("Stop")
            }
        }
    }
}

@SuppressLint("MissingPermission")
private fun configureMap(
    map: GoogleMap,
    onMapLongClick: (LatLng) -> Unit,
) {
    try {
        map.isMyLocationEnabled = true
        map.uiSettings.isMyLocationButtonEnabled = false
        map.uiSettings.isCompassEnabled = true
        map.setOnMapLongClickListener(onMapLongClick)
    } catch (_: SecurityException) {
        // Permission check handled at screen entry.
    }
}

@Composable
private fun ArrivalSummaryCard(
    route: com.navmirror.domain.model.RouteOverview?,
    actualDurationSeconds: Int?,
    onDone: () -> Unit,
) {
    val destinationName = route?.destinationName
    val durationSec = actualDurationSeconds ?: route?.etaSeconds
    val tripSummary = route?.let {
        val timeText = durationSec?.let { sec -> NavigationFormatters.formatElapsedDuration(sec) }
            ?: NavigationFormatters.formatDurationSeconds(it.etaSeconds)
        "$timeText • ${NavigationFormatters.formatDistanceMeters(it.totalDistanceMeters)}"
    }
    Card(
        shape = RoundedCornerShape(22.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, NavColors.NavGreen.copy(alpha = 0.45f)),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Surface(
                    color = NavColors.NavGreen.copy(alpha = 0.16f),
                    border = BorderStroke(1.5.dp, NavColors.NavGreen),
                    shape = CircleShape,
                    modifier = Modifier.size(44.dp),
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Rounded.Check,
                            contentDescription = null,
                            tint = NavColors.NavGreen,
                            modifier = Modifier.size(24.dp),
                        )
                    }
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "You've arrived!",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    if (!destinationName.isNullOrBlank()) {
                        Text(
                            text = destinationName,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    if (!tripSummary.isNullOrBlank()) {
                        Text(
                            text = tripSummary,
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = NavColors.NavGreen,
                        )
                    }
                }
            }

            Button(
                onClick = onDone,
                shape = RoundedCornerShape(14.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = NavColors.NavGreen,
                    contentColor = Color.White,
                ),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp),
            ) {
                Text(
                    text = "Done",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                )
            }
        }
    }
}

@Composable
private fun PermissionRequiredScreen(
    permanentlyDenied: Boolean,
    onRequestPermission: () -> Unit,
    onBack: () -> Unit,
) {
    androidx.compose.material3.Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background,
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            verticalArrangement = Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = "Location Permission Needed",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onBackground,
            )
            Spacer(Modifier.height(10.dp))
            Text(
                text = if (permanentlyDenied) {
                    "Location access was denied. Enable Location permission in App Settings to display your position and run turn-by-turn navigation."
                } else {
                    "NavMirror needs precise location access to display your position and run Google Navigation SDK turn-by-turn guidance."
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(20.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Button(onClick = onBack) {
                    Text("Back")
                }
                Button(onClick = onRequestPermission) {
                    Text(if (permanentlyDenied) "Open App Settings" else "Grant Location")
                }
            }
        }
    }
}

private fun Context.hasLocationPermission(): Boolean =
    ContextCompat.checkSelfPermission(
        this,
        Manifest.permission.ACCESS_FINE_LOCATION,
    ) == PackageManager.PERMISSION_GRANTED ||
        ContextCompat.checkSelfPermission(
            this,
            Manifest.permission.ACCESS_COARSE_LOCATION,
        ) == PackageManager.PERMISSION_GRANTED

private fun Context.isDeviceLocationEnabled(): Boolean {
    val lm = getSystemService(Context.LOCATION_SERVICE) as? LocationManager ?: return false
    return LocationManagerCompat.isLocationEnabled(lm)
}

@Composable
private fun rememberIsInternetAvailable(): Boolean {
    val context = LocalContext.current
    var isConnected by remember { mutableStateOf(context.checkInternetNow()) }

    DisposableEffect(context) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        if (cm == null) {
            onDispose { }
        } else {
            val callback = object : ConnectivityManager.NetworkCallback() {
                override fun onAvailable(network: Network) {
                    isConnected = context.checkInternetNow()
                }

                override fun onLost(network: Network) {
                    isConnected = context.checkInternetNow()
                }

                override fun onCapabilitiesChanged(
                    network: Network,
                    networkCapabilities: NetworkCapabilities,
                ) {
                    isConnected = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
                        networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
                }
            }
            runCatching { cm.registerDefaultNetworkCallback(callback) }
            onDispose { runCatching { cm.unregisterNetworkCallback(callback) } }
        }
    }

    return isConnected
}

private fun Context.checkInternetNow(): Boolean {
    val cm = getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val network = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(network) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET) &&
        caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_VALIDATED)
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
