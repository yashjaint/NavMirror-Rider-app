package com.navmirror.app.ui.secondary

import android.animation.ValueAnimator
import android.view.animation.LinearInterpolator
import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.CastConnected
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.DirectionsCar
import androidx.compose.material.icons.rounded.Flag
import androidx.compose.material.icons.rounded.LightMode
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.google.android.gms.maps.CameraUpdateFactory
import com.google.android.gms.maps.GoogleMap
import com.google.android.gms.maps.MapView
import com.google.android.gms.maps.model.CameraPosition
import com.google.android.gms.maps.model.JointType
import com.google.android.gms.maps.model.LatLng
import com.google.android.gms.maps.model.LatLngBounds
import com.google.android.gms.maps.model.MapStyleOptions
import com.google.android.gms.maps.model.Marker
import com.google.android.gms.maps.model.MarkerOptions
import com.google.android.gms.maps.model.Polyline
import com.google.android.gms.maps.model.PolylineOptions
import com.google.android.gms.maps.model.RoundCap
import com.navmirror.app.R
import com.navmirror.app.ui.theme.NavColors
import com.navmirror.domain.format.NavigationFormatters
import com.navmirror.domain.model.ClusterDisplayState
import com.navmirror.domain.model.ConnectionState
import com.navmirror.domain.model.DisplayInfo
import com.navmirror.domain.model.NavTelemetry
import com.navmirror.domain.model.StopReason
import kotlin.math.abs
import kotlin.math.roundToInt

private object TftPalette {
    val NightBg = Color(0xFF05080E)
    val NightSurface = Color(0xFF0B1320)
    val NightBorder = Color(0xFF1D2C42)
    val NightAccent = Color(0xFF00B4FF)
    val NightGreen = Color(0xFF00E676)
    val NightMuted = Color(0xFF9EB0C8)
    val NightInactiveSeg = Color(0xFF172336)

    val DayBg = Color(0xFFF8FAFC)
    val DaySurface = Color(0xFFFFFFFF)
    val DayBorder = Color(0xFFCBD5E1)
    val DayAccent = Color(0xFF1A73E8)
    val DayGreen = Color(0xFF15803D)
    val DayText = Color(0xFF0F172A)
    val DayMuted = Color(0xFF64748B)
    val DayInactiveSeg = Color(0xFFE2E8F0)
}

/**
 * Secondary Display Vehicle Instrument Cluster / Infotainment screen.
 * Styled after Bike TFT clusters with Night/Day mode toggle and live speed bar.
 */
@Composable
fun SecondaryScreen(
    onBackToRoles: () -> Unit,
    viewModel: SecondaryViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val configuration = LocalConfiguration.current
    val density = LocalDensity.current
    var isNightMode by rememberSaveable { mutableStateOf(true) }

    LaunchedEffect(Unit) {
        val widthPx = with(density) { configuration.screenWidthDp.dp.roundToPx() }
        val heightPx = with(density) { configuration.screenHeightDp.dp.roundToPx() }
        viewModel.startDisplayHosting(widthPx, heightPx)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isNightMode) TftPalette.NightBg else TftPalette.DayBg),
    ) {
        if (uiState.isMirroring) {
            ActiveClusterNavigationView(
                state = uiState,
                isNightMode = isNightMode,
                onToggleNightMode = { isNightMode = !isNightMode },
                onDisconnect = viewModel::terminateConnection,
            )
        } else {
            StandbyClusterView(
                state = uiState,
                isNightMode = isNightMode,
                onToggleNightMode = { isNightMode = !isNightMode },
                onBackToRoles = {
                    viewModel.stopDisplayHosting()
                    onBackToRoles()
                },
                onDisconnect = viewModel::terminateConnection,
            )
        }
    }
}

@Composable
private fun ActiveClusterNavigationView(
    state: ClusterDisplayState,
    isNightMode: Boolean,
    onToggleNightMode: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember { MapView(context) }

    var googleMap by remember { mutableStateOf<GoogleMap?>(null) }
    var vehicleMarker by remember { mutableStateOf<Marker?>(null) }
    var destinationMarker by remember { mutableStateOf<Marker?>(null) }
    var traveledPolyline by remember { mutableStateOf<Polyline?>(null) }
    var glowPolyline by remember { mutableStateOf<Polyline?>(null) }
    var routePolyline by remember { mutableStateOf<Polyline?>(null) }
    var activeAnimator by remember { mutableStateOf<ValueAnimator?>(null) }
    var lastRenderedPosition by remember { mutableStateOf<LatLng?>(null) }
    var lastRenderedBearing by remember { mutableStateOf(0f) }
    var lastRenderedZoom by remember { mutableStateOf(18.8f) }

    DisposableEffect(mapView) {
        mapView.keepScreenOn = true
        onDispose {
            mapView.keepScreenOn = false
            activeAnimator?.cancel()
        }
    }

    DisposableEffect(lifecycleOwner, mapView) {
        var created = false
        var started = false
        var resumed = false

        fun ensureCreated() {
            if (!created) {
                mapView.onCreate(null)
                created = true
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_CREATE -> ensureCreated()
                Lifecycle.Event.ON_START -> {
                    ensureCreated()
                    if (!started) {
                        mapView.onStart()
                        started = true
                    }
                }
                Lifecycle.Event.ON_RESUME -> {
                    ensureCreated()
                    if (!started) {
                        mapView.onStart()
                        started = true
                    }
                    if (!resumed) {
                        mapView.onResume()
                        resumed = true
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    if (resumed) {
                        mapView.onPause()
                        resumed = false
                    }
                }
                Lifecycle.Event.ON_STOP -> {
                    if (resumed) {
                        mapView.onPause()
                        resumed = false
                    }
                    if (started) {
                        mapView.onStop()
                        started = false
                    }
                }
                Lifecycle.Event.ON_DESTROY -> {
                    if (created) {
                        mapView.onDestroy()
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
            if (resumed) mapView.onPause()
            if (started) mapView.onStop()
            if (created) mapView.onDestroy()
        }
    }

    val density = LocalDensity.current
    val topHudPaddingPx = with(density) { 290.dp.roundToPx() }
    val bottomHudPaddingPx = with(density) { 105.dp.roundToPx() }

    LaunchedEffect(mapView) {
        mapView.getMapAsync { map ->
            map.setPadding(0, topHudPaddingPx, 0, bottomHudPaddingPx)
            map.uiSettings.apply {
                isCompassEnabled = false
                isZoomControlsEnabled = false
                isMyLocationButtonEnabled = false
                isMapToolbarEnabled = false
                isTiltGesturesEnabled = false
            }
            googleMap = map
        }
    }

    // Apply Night/Day map style live without recreating MapView.
    LaunchedEffect(googleMap, isNightMode) {
        val map = googleMap ?: return@LaunchedEffect
        runCatching {
            if (isNightMode) {
                map.setMapStyle(MapStyleOptions.loadRawResourceStyle(context, R.raw.cluster_map_style))
            } else {
                map.setMapStyle(null)
            }
        }
    }

    // Draw / update route guidance polyline and destination marker.
    LaunchedEffect(googleMap, state.routePoints, state.destinationLocation, isNightMode) {
        val map = googleMap ?: return@LaunchedEffect
        traveledPolyline?.remove()
        glowPolyline?.remove()
        routePolyline?.remove()
        destinationMarker?.remove()

        val traveledColor = if (isNightMode) {
            android.graphics.Color.argb(115, 100, 116, 139)
        } else {
            android.graphics.Color.argb(130, 148, 163, 184)
        }
        val glowColor = if (isNightMode) {
            android.graphics.Color.argb(95, 0, 180, 255)
        } else {
            android.graphics.Color.argb(65, 29, 78, 216)
        }
        val coreColor = if (isNightMode) {
            android.graphics.Color.rgb(34, 211, 238)
        } else {
            android.graphics.Color.rgb(26, 115, 232)
        }

        val latLngs = state.routePoints.map { LatLng(it.latitude, it.longitude) }
        val currentTelemetry = state.telemetry
        val (traveledPts, remainingPts) = if (currentTelemetry != null && latLngs.size >= 2) {
            splitRouteAtVehicle(latLngs, LatLng(currentTelemetry.lat, currentTelemetry.lng))
        } else {
            emptyList<LatLng>() to latLngs
        }

        if (latLngs.size >= 2) {
            traveledPolyline = map.addPolyline(
                PolylineOptions()
                    .addAll(traveledPts)
                    .width(13f)
                    .color(traveledColor)
                    .jointType(JointType.ROUND)
                    .startCap(RoundCap())
                    .endCap(RoundCap())
                    .zIndex(0.5f),
            )
            glowPolyline = map.addPolyline(
                PolylineOptions()
                    .addAll(remainingPts)
                    .width(26f)
                    .color(glowColor)
                    .jointType(JointType.ROUND)
                    .startCap(RoundCap())
                    .endCap(RoundCap())
                    .zIndex(1f),
            )
            routePolyline = map.addPolyline(
                PolylineOptions()
                    .addAll(remainingPts)
                    .width(17f)
                    .color(coreColor)
                    .jointType(JointType.ROUND)
                    .startCap(RoundCap())
                    .endCap(RoundCap())
                    .zIndex(2f),
            )
        }

        val dest = state.destinationLocation
        if (dest != null) {
            destinationMarker = map.addMarker(
                MarkerOptions()
                    .position(LatLng(dest.latitude, dest.longitude))
                    .title(state.destinationName)
                    .anchor(0.5f, 0.5f)
                    .icon(ClusterMarkerFactory.createDestinationMarkerDescriptor())
                    .zIndex(3f),
            )
        }
    }

    // Smoothly interpolate vehicle position, rotation, and 3D tilted camera between telemetry frames.
    LaunchedEffect(googleMap, state.telemetry) {
        val map = googleMap ?: return@LaunchedEffect
        val telemetry = state.telemetry ?: return@LaunchedEffect
        val targetPos = LatLng(telemetry.lat, telemetry.lng)
        val targetBearing = telemetry.bearing

        if (state.routePoints.size >= 2) {
            val allLatLngs = state.routePoints.map { LatLng(it.latitude, it.longitude) }
            val (traveledPts, remainingPts) = splitRouteAtVehicle(allLatLngs, targetPos)
            traveledPolyline?.points = traveledPts
            glowPolyline?.points = remainingPts
            routePolyline?.points = remainingPts
        }

        if (vehicleMarker == null) {
            vehicleMarker = map.addMarker(
                MarkerOptions()
                    .position(targetPos)
                    .rotation(targetBearing)
                    .flat(true)
                    .anchor(0.5f, 0.5f)
                    .icon(ClusterMarkerFactory.createVehiclePuckDescriptor())
                    .zIndex(5f),
            )
            val initialZoom = targetZoomForSpeedMps(telemetry.speedMps)
            lastRenderedPosition = targetPos
            lastRenderedBearing = targetBearing
            lastRenderedZoom = initialZoom
            map.moveCamera(
                CameraUpdateFactory.newCameraPosition(
                    CameraPosition.Builder()
                        .target(targetPos)
                        .zoom(initialZoom)
                        .tilt(58f)
                        .bearing(targetBearing)
                        .build(),
                ),
            )
            return@LaunchedEffect
        }

        val startPos = lastRenderedPosition ?: targetPos
        val startBearing = lastRenderedBearing
        val bearingDelta = shortestAngleDelta(startBearing, targetBearing)
        val startZoom = lastRenderedZoom
        val targetZoom = targetZoomForSpeedMps(telemetry.speedMps)

        activeAnimator?.cancel()
        val animator = ValueAnimator.ofFloat(0f, 1f).apply {
            duration = 680L
            interpolator = LinearInterpolator()
            addUpdateListener { anim ->
                val t = anim.animatedValue as Float
                val lat = startPos.latitude + (targetPos.latitude - startPos.latitude) * t
                val lng = startPos.longitude + (targetPos.longitude - startPos.longitude) * t
                val pos = LatLng(lat, lng)
                val bearing = (startBearing + bearingDelta * t + 360f) % 360f
                val zoom = startZoom + (targetZoom - startZoom) * t

                vehicleMarker?.position = pos
                vehicleMarker?.rotation = bearing
                lastRenderedPosition = pos
                lastRenderedBearing = bearing
                lastRenderedZoom = zoom

                map.moveCamera(
                    CameraUpdateFactory.newCameraPosition(
                        CameraPosition.Builder()
                            .target(pos)
                            .zoom(zoom)
                            .tilt(58f)
                            .bearing(bearing)
                            .build(),
                    ),
                )
            }
            start()
        }
        activeAnimator = animator
    }

    // Frame the full covered route when destination is reached.
    LaunchedEffect(googleMap, state.stopReason, state.isMirroring, state.routePoints) {
        val map = googleMap ?: return@LaunchedEffect
        if (!state.isMirroring && state.stopReason == StopReason.ARRIVED && state.routePoints.size >= 2) {
            activeAnimator?.cancel()
            vehicleMarker?.remove()
            vehicleMarker = null
            val allLatLngs = state.routePoints.map { LatLng(it.latitude, it.longitude) }
            traveledPolyline?.points = emptyList()
            glowPolyline?.points = allLatLngs
            routePolyline?.points = allLatLngs
            val boundsBuilder = LatLngBounds.Builder()
            allLatLngs.forEach(boundsBuilder::include)
            runCatching {
                map.animateCamera(CameraUpdateFactory.newLatLngBounds(boundsBuilder.build(), 72))
            }
        }
    }

    val telemetry = state.telemetry
    val isArrived = !state.isMirroring && state.stopReason == StopReason.ARRIVED
    val speedKmh = if (isArrived) 0 else NavigationFormatters.formatSpeedKmh(telemetry?.speedMps ?: 0f)

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(if (isNightMode) TftPalette.NightBg else TftPalette.DayBg),
    ) {
        // Top Bike-Style TFT Status + Segmented Speed Bar + Day/Night Switch
        TftTopHeaderBar(
            speedKmh = speedKmh,
            isNightMode = isNightMode,
            onToggleNightMode = onToggleNightMode,
        )

        // Map Viewport + Floating Turn HUD + Bottom Speedometer Strip
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            AndroidView(
                factory = { mapView },
                modifier = Modifier.fillMaxSize(),
            )

            // Top Cluster Turn Guidance Card
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 12.dp)
                    .align(Alignment.TopCenter),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (telemetry != null) {
                    TftTurnBanner(
                        telemetry = telemetry,
                        isNightMode = isNightMode,
                    )
                }
            }

            // Bottom Speedometer & ETA Strip (or Arrival Summary Card)
            if (isArrived) {
                TftArrivedFooter(
                    destinationName = state.destinationName,
                    tripEtaSeconds = state.tripEtaSeconds,
                    tripDistanceMeters = state.tripDistanceMeters,
                    isNightMode = isNightMode,
                    onDisconnect = onDisconnect,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(14.dp)
                        .align(Alignment.BottomCenter),
                )
            } else if (telemetry != null) {
                TftTelemetryFooter(
                    destinationName = state.destinationName,
                    telemetry = telemetry,
                    speedKmh = speedKmh,
                    isNightMode = isNightMode,
                    onDisconnect = onDisconnect,
                    modifier = Modifier
                        .fillMaxWidth()
                        .navigationBarsPadding()
                        .padding(14.dp)
                        .align(Alignment.BottomCenter),
                )
            }
        }
    }
}

@Composable
private fun TftTopHeaderBar(
    speedKmh: Int,
    isNightMode: Boolean,
    onToggleNightMode: () -> Unit,
) {
    val bgColor = if (isNightMode) TftPalette.NightBg else Color.White
    val borderColor = if (isNightMode) TftPalette.NightBorder else TftPalette.DayBorder
    val accent = if (isNightMode) TftPalette.NightAccent else Color(0xFF0284C7)
    val greenDot = if (isNightMode) TftPalette.NightGreen else Color(0xFF16A34A)
    val inactiveSeg = if (isNightMode) TftPalette.NightInactiveSeg else TftPalette.DayInactiveSeg

    Surface(
        color = bgColor,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .background(greenDot, CircleShape),
                    )
                    Text(
                        text = "MIRRORING LIVE",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.ExtraBold,
                        letterSpacing = 0.8.sp,
                        color = accent,
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    TftDayNightTogglePill(
                        isNightMode = isNightMode,
                        onToggle = onToggleNightMode,
                    )
                    Surface(
                        color = accent.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                    ) {
                        Text(
                            text = "CLUSTER",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        )
                    }
                }
            }

            // 14-Segment Dynamic Speed Bar (Cyan -> Amber -> Red)
            val totalSegments = 14
            val activeSegments = if (speedKmh <= 0) {
                0
            } else {
                ((speedKmh / 120f) * totalSegments).roundToInt().coerceIn(1, totalSegments)
            }

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(10.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                for (i in 0 until totalSegments) {
                    val segColor = when {
                        i >= activeSegments -> inactiveSeg
                        i >= 11 -> NavColors.NavRed
                        i >= 8 -> NavColors.NavAmber
                        else -> TftPalette.NightAccent
                    }
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .background(segColor, RoundedCornerShape(3.dp)),
                    )
                }
            }
        }
    }
    HorizontalDivider(thickness = 1.dp, color = borderColor)
}

@Composable
private fun TftDayNightTogglePill(
    isNightMode: Boolean,
    onToggle: () -> Unit,
) {
    val bgColor = if (isNightMode) Color(0xFF152236) else Color(0xFFFEF3C7)
    val borderColor = if (isNightMode) Color(0xFF2B4263) else Color(0xFFF59E0B).copy(alpha = 0.55f)
    val contentColor = if (isNightMode) Color(0xFFCBD5E1) else Color(0xFFB45309)

    Surface(
        onClick = onToggle,
        color = bgColor,
        shape = RoundedCornerShape(50),
        border = BorderStroke(1.dp, borderColor),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp),
        ) {
            Icon(
                imageVector = if (isNightMode) Icons.Rounded.DarkMode else Icons.Rounded.LightMode,
                contentDescription = "Toggle Day or Night map mode",
                tint = contentColor,
                modifier = Modifier.size(14.dp),
            )
            Text(
                text = if (isNightMode) "Night" else "Day",
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = contentColor,
            )
        }
    }
}

@Composable
private fun TftTurnBanner(
    telemetry: NavTelemetry,
    isNightMode: Boolean,
) {
    val distanceText = NavigationFormatters.formatDistanceMeters(telemetry.distanceToNextTurnMeters)
    val accent = if (isNightMode) TftPalette.NightAccent else TftPalette.DayAccent
    val cardBg = if (isNightMode) TftPalette.NightSurface.copy(alpha = 0.96f) else TftPalette.DaySurface.copy(alpha = 0.96f)
    val titleColor = if (isNightMode) Color.White else TftPalette.DayText
    val subColor = if (isNightMode) TftPalette.NightMuted else TftPalette.DayMuted
    val iconBoxBg = if (isNightMode) accent.copy(alpha = 0.16f) else Color(0xFFE8F0FE)
    val thenBorder = if (isNightMode) TftPalette.NightBorder else TftPalette.DayBorder

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Surface(
            shape = RoundedCornerShape(18.dp),
            color = cardBg,
            border = BorderStroke(1.dp, accent.copy(alpha = 0.55f)),
            shadowElevation = 10.dp,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(IntrinsicSize.Min),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(6.dp)
                        .fillMaxHeight()
                        .background(accent),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    Surface(
                        color = iconBoxBg,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.35f)),
                    ) {
                        Icon(
                            imageVector = telemetry.maneuver.toClusterIcon(),
                            contentDescription = telemetry.maneuver.name,
                            tint = accent,
                            modifier = Modifier
                                .padding(10.dp)
                                .size(34.dp),
                        )
                    }

                    Column(modifier = Modifier.weight(1f)) {
                        AnimatedContent(
                            targetState = distanceText,
                            label = "distanceToTurn",
                        ) { dist ->
                            Text(
                                text = dist,
                                fontSize = 26.sp,
                                lineHeight = 28.sp,
                                fontWeight = FontWeight.Black,
                                color = accent,
                            )
                        }
                        Text(
                            text = telemetry.instruction,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = titleColor,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (telemetry.roadName.isNotBlank()) {
                            Text(
                                text = telemetry.roadName,
                                style = MaterialTheme.typography.bodySmall,
                                color = subColor,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }
                }
            }
        }

        if (telemetry.nextStepManeuver != null && !telemetry.nextStepInstruction.isNullOrBlank()) {
            Surface(
                color = cardBg,
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, thenBorder),
                shadowElevation = 4.dp,
                modifier = Modifier.fillMaxWidth(),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp, vertical = 7.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "THEN",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = if (isNightMode) NavColors.NavAmber else Color(0xFFD97706),
                    )
                    Icon(
                        imageVector = telemetry.nextStepManeuver!!.toClusterIcon(),
                        contentDescription = null,
                        tint = titleColor,
                        modifier = Modifier.size(18.dp),
                    )
                    Text(
                        text = telemetry.nextStepInstruction!!,
                        style = MaterialTheme.typography.bodySmall,
                        color = titleColor,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}

@Composable
private fun TftArrivedFooter(
    destinationName: String,
    tripEtaSeconds: Int,
    tripDistanceMeters: Int,
    isNightMode: Boolean,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardBg = if (isNightMode) TftPalette.NightSurface.copy(alpha = 0.95f) else TftPalette.DaySurface.copy(alpha = 0.96f)
    val accent = if (isNightMode) TftPalette.NightAccent else TftPalette.DayAccent
    val textPrimary = if (isNightMode) NavColors.TextPrimaryLight else TftPalette.DayText
    val textSecondary = if (isNightMode) TftPalette.NightMuted else TftPalette.DayMuted
    val greenAccent = if (isNightMode) TftPalette.NightGreen else TftPalette.DayGreen
    val summary = buildString {
        if (tripEtaSeconds > 0) append(NavigationFormatters.formatElapsedDuration(tripEtaSeconds))
        if (tripDistanceMeters > 0) {
            if (isNotEmpty()) append(" • ")
            append(NavigationFormatters.formatDistanceMeters(tripDistanceMeters))
        }
    }

    Surface(
        color = cardBg,
        border = BorderStroke(1.5.dp, accent.copy(alpha = 0.5f)),
        shape = RoundedCornerShape(22.dp),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Surface(
                color = accent.copy(alpha = 0.16f),
                border = BorderStroke(1.dp, accent),
                shape = CircleShape,
                modifier = Modifier.size(44.dp),
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.Flag,
                        contentDescription = null,
                        tint = accent,
                        modifier = Modifier.size(22.dp),
                    )
                }
            }
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                Text(
                    text = "DESTINATION REACHED",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 0.8.sp,
                    color = greenAccent,
                )
                Text(
                    text = destinationName.ifBlank { "Destination" },
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (summary.isNotEmpty()) {
                    Text(
                        text = summary,
                        style = MaterialTheme.typography.labelMedium,
                        color = textSecondary,
                    )
                }
            }
            IconButton(onClick = onDisconnect) {
                Icon(
                    imageVector = Icons.Rounded.LinkOff,
                    contentDescription = "Disconnect Display",
                    tint = NavColors.NavRed,
                )
            }
        }
    }
}

@Composable
private fun TftTelemetryFooter(
    destinationName: String,
    telemetry: NavTelemetry,
    speedKmh: Int,
    isNightMode: Boolean,
    onDisconnect: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val remainingTime = NavigationFormatters.formatDurationSeconds(telemetry.remainingTimeSeconds)
    val remainingDist = NavigationFormatters.formatDistanceMeters(telemetry.remainingDistanceMeters)
    val etaClock = NavigationFormatters.formatEtaClockTime(telemetry.remainingTimeSeconds)

    val cardBg = if (isNightMode) TftPalette.NightSurface.copy(alpha = 0.96f) else TftPalette.DaySurface.copy(alpha = 0.96f)
    val borderColor = if (isNightMode) TftPalette.NightBorder else TftPalette.DayBorder
    val speedColor = if (isNightMode) Color.White else TftPalette.DayText
    val subColor = if (isNightMode) TftPalette.NightMuted else TftPalette.DayMuted
    val etaColor = if (isNightMode) TftPalette.NightGreen else TftPalette.DayGreen

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(1.dp, borderColor),
        elevation = CardDefaults.cardElevation(defaultElevation = 10.dp),
        modifier = modifier,
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = remainingTime,
                    fontSize = 24.sp,
                    lineHeight = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    color = etaColor,
                )
                Text(
                    text = "$remainingDist • $etaClock • $destinationName",
                    style = MaterialTheme.typography.bodySmall,
                    color = subColor,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }

            val speedAccent = if (isNightMode) TftPalette.NightAccent else TftPalette.DayAccent
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = speedAccent.copy(alpha = 0.12f),
                border = BorderStroke(1.dp, speedAccent.copy(alpha = 0.35f)),
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 11.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = speedKmh.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.ExtraBold,
                        color = speedColor,
                    )
                    Text(
                        text = "km/h",
                        fontSize = 10.sp,
                        lineHeight = 11.sp,
                        fontWeight = FontWeight.Bold,
                        color = speedAccent,
                    )
                }
            }

            Surface(
                onClick = onDisconnect,
                shape = RoundedCornerShape(10.dp),
                color = NavColors.NavRed.copy(alpha = 0.14f),
                border = BorderStroke(1.dp, NavColors.NavRed.copy(alpha = 0.4f)),
            ) {
                Icon(
                    imageVector = Icons.Rounded.LinkOff,
                    contentDescription = "Disconnect display",
                    tint = NavColors.NavRed,
                    modifier = Modifier
                        .padding(8.dp)
                        .size(18.dp),
                )
            }
        }
    }
}

@Composable
private fun StandbyClusterView(
    state: ClusterDisplayState,
    isNightMode: Boolean,
    onToggleNightMode: () -> Unit,
    onBackToRoles: () -> Unit,
    onDisconnect: () -> Unit,
) {
    val isConnected = state.connectionState is ConnectionState.Connected
    val endpoint: DisplayInfo? = state.hostingEndpoint

    val textPrimary = if (isNightMode) NavColors.TextPrimaryLight else TftPalette.DayText
    val textSecondary = if (isNightMode) NavColors.TextSecondaryLight else TftPalette.DayMuted
    val accent = if (isNightMode) TftPalette.NightAccent else TftPalette.DayAccent
    val cardBg = if (isNightMode) TftPalette.NightSurface else TftPalette.DaySurface
    val cardBorder = if (isNightMode) TftPalette.NightBorder else TftPalette.DayBorder

    Box(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(24.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .align(Alignment.TopCenter),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBackToRoles) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                    contentDescription = "Back to role selection",
                    tint = textPrimary,
                )
            }
            TftDayNightTogglePill(
                isNightMode = isNightMode,
                onToggle = onToggleNightMode,
            )
        }

        Column(
            modifier = Modifier.align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            val isArrived = state.stopReason == StopReason.ARRIVED
            val arrivedAccent = if (isNightMode) TftPalette.NightGreen else TftPalette.DayGreen

            if (isArrived) {
                Surface(
                    color = cardBg,
                    border = BorderStroke(1.5.dp, accent.copy(alpha = 0.55f)),
                    shape = RoundedCornerShape(24.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 24.dp, vertical = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Surface(
                            color = accent.copy(alpha = 0.16f),
                            border = BorderStroke(1.5.dp, accent),
                            shape = CircleShape,
                            modifier = Modifier.size(64.dp),
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Rounded.Flag,
                                    contentDescription = null,
                                    tint = accent,
                                    modifier = Modifier.size(32.dp),
                                )
                            }
                        }
                        Text(
                            text = "DESTINATION REACHED",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 1.sp,
                            color = textPrimary,
                        )
                        Text(
                            text = state.destinationName.ifBlank { "Navigation completed. Ready for your next trip." },
                            style = MaterialTheme.typography.bodyMedium,
                            color = textSecondary,
                        )
                        val tripSummary = buildString {
                            if (state.tripEtaSeconds > 0) {
                                append(NavigationFormatters.formatElapsedDuration(state.tripEtaSeconds))
                            }
                            if (state.tripDistanceMeters > 0) {
                                if (isNotEmpty()) append(" • ")
                                append(NavigationFormatters.formatDistanceMeters(state.tripDistanceMeters))
                            }
                        }
                        if (tripSummary.isNotEmpty()) {
                            Text(
                                text = tripSummary,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = arrivedAccent,
                            )
                        }
                        Text(
                            text = if (isConnected) {
                                "Mirroring ended • Connected for next trip"
                            } else {
                                "Mirroring ended"
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = textSecondary,
                        )
                    }
                }
            } else {
                Surface(
                    color = (if (isConnected) TftPalette.NightGreen else accent).copy(alpha = 0.16f),
                    shape = CircleShape,
                    border = BorderStroke(
                        2.dp,
                        (if (isConnected) TftPalette.NightGreen else accent).copy(alpha = 0.55f),
                    ),
                ) {
                    Icon(
                        imageVector = if (isConnected) Icons.Rounded.CastConnected else Icons.Rounded.DirectionsCar,
                        contentDescription = null,
                        tint = if (isConnected) arrivedAccent else accent,
                        modifier = Modifier
                            .padding(22.dp)
                            .size(52.dp),
                    )
                }

                Text(
                    text = when (val conn = state.connectionState) {
                        is ConnectionState.Connected -> "Connected to ${conn.display.name}"
                        else -> "TFT Cluster Ready"
                    },
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold,
                    color = textPrimary,
                )

                Text(
                    text = when {
                        isConnected -> "Standby — mirroring starts automatically when you click Start Navigation on the phone."
                        state.stopReason == StopReason.USER_STOPPED -> "Navigation stopped. Ready for next trip."
                        else -> "Tap Connect Display on your Driver Phone to link with this screen."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = textSecondary,
                )
            }

            if (endpoint != null && !isConnected) {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = cardBg),
                    border = BorderStroke(1.dp, cardBorder),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp),
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Wifi,
                                contentDescription = null,
                                tint = if (isNightMode) TftPalette.NightGreen else TftPalette.DayGreen,
                                modifier = Modifier.size(18.dp),
                            )
                            Text(
                                text = "Ready to Mirror (Wi-Fi NSD / USB)",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = textPrimary,
                            )
                        }
                        Text(
                            text = "Display Name: ${endpoint.name}",
                            style = MaterialTheme.typography.bodySmall,
                            color = textSecondary,
                        )
                        Text(
                            text = "Manual IP : Port  →  ${endpoint.host}:${endpoint.port}",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                        )
                    }
                }
            } else if (!isConnected) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = accent,
                    )
                    Text(
                        text = "Starting display server...",
                        style = MaterialTheme.typography.bodySmall,
                        color = textSecondary,
                    )
                }
            }

            if (isConnected) {
                Spacer(Modifier.height(4.dp))
                OutlinedButton(
                    onClick = onDisconnect,
                    border = BorderStroke(1.dp, NavColors.NavRed),
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = NavColors.NavRed),
                    shape = RoundedCornerShape(14.dp),
                ) {
                    Icon(Icons.Rounded.LinkOff, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Disconnect Display")
                }
            }
        }
    }
}

private fun shortestAngleDelta(fromDegrees: Float, toDegrees: Float): Float {
    val diff = ((toDegrees - fromDegrees + 540f) % 360f) - 180f
    return if (abs(diff) > 180f) 0f else diff
}

/**
 * Dynamic speed-dependent auto-zoom for 3D heading-up TFT cluster perspective:
 * tightest at low city speeds for sharp turns, smoothly zooming out at highway speeds.
 */
private fun targetZoomForSpeedMps(speedMps: Float): Float {
    val speedKmh = (speedMps * 3.6f).coerceAtLeast(0f)
    return when {
        speedKmh <= 15f -> 19.1f
        speedKmh <= 45f -> 19.1f - ((speedKmh - 15f) / 30f) * 0.8f
        speedKmh <= 80f -> 18.3f - ((speedKmh - 45f) / 35f) * 1.1f
        else -> 17.2f
    }
}

/**
 * Projects [vehicle] onto the closest segment of [routePoints] so the covered path behind
 * the vehicle dims smoothly without cutting diagonally across upcoming turns.
 */
private fun splitRouteAtVehicle(
    routePoints: List<LatLng>,
    vehicle: LatLng,
): Pair<List<LatLng>, List<LatLng>> {
    if (routePoints.size < 2) return emptyList<LatLng>() to routePoints
    var bestSegIdx = 0
    var bestProj = routePoints[0]
    var minDistSq = Double.MAX_VALUE
    for (i in 0 until routePoints.lastIndex) {
        val a = routePoints[i]
        val b = routePoints[i + 1]
        val dLat = b.latitude - a.latitude
        val dLng = b.longitude - a.longitude
        val lenSq = dLat * dLat + dLng * dLng
        val t = if (lenSq > 0.0) {
            (((vehicle.latitude - a.latitude) * dLat + (vehicle.longitude - a.longitude) * dLng) / lenSq)
                .coerceIn(0.0, 1.0)
        } else {
            0.0
        }
        val projLat = a.latitude + t * dLat
        val projLng = a.longitude + t * dLng
        val eLat = vehicle.latitude - projLat
        val eLng = vehicle.longitude - projLng
        val distSq = eLat * eLat + eLng * eLng
        if (distSq < minDistSq) {
            minDistSq = distSq
            bestSegIdx = i
            bestProj = LatLng(projLat, projLng)
        }
    }
    val traveled = routePoints.subList(0, bestSegIdx + 1) + bestProj
    val remaining = listOf(bestProj) + routePoints.subList(bestSegIdx + 1, routePoints.size)
    return traveled to remaining
}
