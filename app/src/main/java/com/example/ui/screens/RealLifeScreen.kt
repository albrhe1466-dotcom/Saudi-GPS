package com.example.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.engine.TileCacheManager
import com.example.model.*
import com.example.ui.ar.ArWalkingNavigator
import com.example.ui.components.GpsStatusChip
import com.example.ui.map.SaudiInteractiveMap
import com.example.ui.theme.*
import com.example.viewmodel.SaudiGpsUiState
import kotlinx.coroutines.flow.StateFlow
import androidx.lifecycle.compose.collectAsStateWithLifecycle

/**
 * REAL LIFE MODE — Signature Experience of Saudi GPS (100% Keyless & Street-Level).
 * - MODE A: 3D Navigation (tilted street cockpit, extruded 3D buildings, animated cyan route)
 * - MODE B: Satellite Reality (genuine Esri/Maxar satellite imagery + road/label overlays)
 * - MODE C: AR Walking (CameraX live viewfinder + compass/pitch floating 3D directional arrows)
 */
@Composable
fun RealLifeScreen(
    uiState: SaudiGpsUiState,
    cameraState: StateFlow<MapCameraState>,
    tileCacheManager: TileCacheManager,
    hasCompassSensor: Boolean,
    onSelectMode: (RealLifeMode) -> Unit,
    onRequestLocationPermission: () -> Unit,
    onCameraGesture: (Double, Double, Double, Float) -> Unit,
    onMapTapped: (GeoPoint) -> Unit,
    onSetTilt: (Float) -> Unit,
    onZoomBy: (Double) -> Unit,
    onResetCompass: () -> Unit,
    onRecenterGps: () -> Unit,
    onToggleSatelliteLabels: () -> Unit,
    onFallbackFromAr: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isAr = uiState.settings.language == AppLanguage.ARABIC

    Box(modifier = modifier.fillMaxSize().background(CharcoalVoid).testTag("real_life_screen")) {
        AnimatedContent(
            targetState = uiState.realLifeMode,
            transitionSpec = { fadeIn() togetherWith fadeOut() },
            label = "real_life_mode_switch"
        ) { mode ->
            when (mode) {
                RealLifeMode.REALISTIC_3D -> {
                    SaudiInteractiveMap(
                        camera = uiState.camera,
                        cameraFlow = cameraState,
                        activeLayer = MapLayer.BUILDINGS_3D,
                        show3DBuildings = true,
                        showTransitLayer = uiState.showTransitOverlay,
                        showSatelliteLabels = true,
                        isOnline = uiState.isEffectivelyOnline,
                        language = uiState.settings.language,
                        gpsTelemetry = uiState.gpsTelemetry,
                        tileCacheManager = tileCacheManager,
                        activeRoute = uiState.activeSession?.activeRoute ?: uiState.selectedRoute,
                        alternativeRoutes = uiState.calculatedRoutes,
                        selectedPlace = uiState.selectedPlace,
                        communityReports = uiState.communityReports,
                        liveNeighborhoodPois = uiState.liveNeighborhoodPois,
                        onCameraGesture = onCameraGesture,
                        onMapTapped = onMapTapped,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                RealLifeMode.SATELLITE_REALITY -> {
                    SaudiInteractiveMap(
                        camera = uiState.camera,
                        cameraFlow = cameraState,
                        activeLayer = MapLayer.SATELLITE,
                        show3DBuildings = true,
                        showTransitLayer = false,
                        showSatelliteLabels = uiState.showSatelliteLabels,
                        isOnline = uiState.isEffectivelyOnline,
                        language = uiState.settings.language,
                        gpsTelemetry = uiState.gpsTelemetry,
                        tileCacheManager = tileCacheManager,
                        activeRoute = uiState.activeSession?.activeRoute ?: uiState.selectedRoute,
                        alternativeRoutes = uiState.calculatedRoutes,
                        selectedPlace = uiState.selectedPlace,
                        communityReports = uiState.communityReports,
                        liveNeighborhoodPois = uiState.liveNeighborhoodPois,
                        onCameraGesture = onCameraGesture,
                        onMapTapped = onMapTapped,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                RealLifeMode.AR_WALKING -> {
                    ArWalkingNavigator(
                        gpsTelemetry = uiState.gpsTelemetry,
                        devicePitchDegrees = uiState.devicePitchDegrees,
                        activeSession = uiState.activeSession,
                        selectedPlace = uiState.selectedPlace ?: uiState.destinationPlace,
                        language = uiState.settings.language,
                        distanceUnit = uiState.settings.distanceUnit,
                        hasCompassSensor = hasCompassSensor,
                        onFallbackToStandardWalking = onFallbackFromAr,
                        modifier = Modifier.fillMaxSize()
                    )
                }
            }
        }

        // Top Segmented Real Life Switcher
        Column(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .fillMaxWidth()
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = CharcoalSurface.copy(alpha = 0.93f),
                shape = RoundedCornerShape(22.dp),
                border = BorderStroke(1.dp, CharcoalBorder),
                shadowElevation = 8.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(4.dp),
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    val items = listOf(
                        Triple(RealLifeMode.REALISTIC_3D, Icons.Default.LocationCity, if (isAr) "ثلاثي الأبعاد" else "3D Nav"),
                        Triple(RealLifeMode.SATELLITE_REALITY, Icons.Default.SatelliteAlt, if (isAr) "الأقمار" else "Satellite"),
                        Triple(RealLifeMode.AR_WALKING, Icons.AutoMirrored.Filled.DirectionsWalk, if (isAr) "مشي معزز" else "AR Walk")
                    )
                    for ((mode, icon, label) in items) {
                        val selected = uiState.realLifeMode == mode
                        Surface(
                            onClick = { onSelectMode(mode) },
                            color = if (selected) ElectricCyan else androidx.compose.ui.graphics.Color.Transparent,
                            shape = RoundedCornerShape(18.dp),
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp)
                                .testTag("reallife_mode_${mode.id}")
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.Center,
                                modifier = Modifier.padding(horizontal = 6.dp)
                            ) {
                                Icon(icon, contentDescription = label, tint = if (selected) NavWhite else TextSecondary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(5.dp))
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) NavWhite else TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            if (uiState.realLifeMode != RealLifeMode.AR_WALKING) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    GpsStatusChip(
                        telemetry = uiState.gpsTelemetry,
                        isOnline = uiState.isEffectivelyOnline,
                        language = uiState.settings.language,
                        onRequestPermission = onRequestLocationPermission
                    )
                    if (uiState.realLifeMode == RealLifeMode.SATELLITE_REALITY) {
                        FilterChip(
                            selected = uiState.showSatelliteLabels,
                            onClick = onToggleSatelliteLabels,
                            label = { Text(if (isAr) "تسميات الطرق" else "Road Labels") },
                            colors = FilterChipDefaults.filterChipColors(
                                containerColor = CharcoalSurface.copy(alpha = 0.88f),
                                selectedContainerColor = ElectricCyanGlow,
                                selectedLabelColor = ElectricCyan
                            )
                        )
                    }
                }
            }
        }

        // Mode A / Mode B Bottom Controls (No city jump clutter!)
        if (uiState.realLifeMode != RealLifeMode.AR_WALKING) {
            Row(
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                Surface(
                    color = CharcoalSurface.copy(alpha = 0.92f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, CharcoalBorder),
                    modifier = Modifier.weight(1f)
                ) {
                    Column(modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp)) {
                        val liveCam by cameraState.collectAsStateWithLifecycle()
                        val isSat = uiState.realLifeMode == RealLifeMode.SATELLITE_REALITY
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = if (isSat) Icons.Default.SatelliteAlt else Icons.Default.LocationCity,
                                contentDescription = null,
                                tint = ElectricCyan,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = when {
                                    isSat && isAr -> "قمر صناعي ثلاثي الأبعاد (${liveCam.tiltDegrees.toInt()}°)"
                                    isSat -> "3D Satellite & Towers (${liveCam.tiltDegrees.toInt()}°)"
                                    isAr -> "زاوية الكاميرا ثلاثية الأبعاد (${liveCam.tiltDegrees.toInt()}°)"
                                    else -> "3D Street Tilt (${liveCam.tiltDegrees.toInt()}°)"
                                },
                                style = MaterialTheme.typography.labelMedium,
                                color = ElectricCyan,
                                fontWeight = FontWeight.Bold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            IconButton(
                                onClick = { onSetTilt((liveCam.tiltDegrees - 8f).coerceIn(0f, 58f)) },
                                modifier = Modifier.size(48.dp).testTag("reallife_tilt_down")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowDown,
                                    contentDescription = if (isAr) "خفض المنظور" else "Tilt down",
                                    tint = TextPrimary
                                )
                            }
                            Slider(
                                value = liveCam.tiltDegrees.coerceIn(0f, 58f),
                                onValueChange = onSetTilt,
                                valueRange = 0f..58f,
                                colors = SliderDefaults.colors(
                                    thumbColor = ElectricCyan,
                                    activeTrackColor = ElectricCyan
                                ),
                                modifier = Modifier.weight(1f).testTag("reallife_tilt_slider")
                            )
                            IconButton(
                                onClick = { onSetTilt((liveCam.tiltDegrees + 8f).coerceIn(0f, 58f)) },
                                modifier = Modifier.size(48.dp).testTag("reallife_tilt_up")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.KeyboardArrowUp,
                                    contentDescription = if (isAr) "رفع المنظور ثلاثي الأبعاد" else "Tilt up 3D",
                                    tint = ElectricCyan
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.width(10.dp))

                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        onClick = onResetCompass,
                        color = CharcoalSurface.copy(alpha = 0.92f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, CharcoalBorder),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Explore, contentDescription = "North", tint = ElectricCyan)
                        }
                    }
                    Surface(
                        onClick = { onZoomBy(1.0) },
                        color = CharcoalSurface.copy(alpha = 0.92f),
                        shape = CircleShape,
                        border = BorderStroke(1.dp, CharcoalBorder),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Add, contentDescription = "Zoom in", tint = TextPrimary)
                        }
                    }
                    Surface(
                        onClick = onRecenterGps,
                        color = ElectricCyan,
                        shape = CircleShape,
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.MyLocation, contentDescription = "Center GPS", tint = NavWhite)
                        }
                    }
                }
            }
        }
    }
}
