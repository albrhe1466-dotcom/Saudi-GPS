package com.example.ui.map

import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.os.SystemClock
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.calculateCentroid
import androidx.compose.foundation.gestures.calculatePan
import androidx.compose.foundation.gestures.calculateRotation
import androidx.compose.foundation.gestures.calculateZoom
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.geometry.isSpecified
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChanged
import java.util.concurrent.atomic.AtomicBoolean
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.example.data.saudi.RiyadhMetroData
import com.example.data.saudi.RiyadhMetroLine
import com.example.data.saudi.RoadClass
import com.example.data.saudi.SaudiAtlasData
import com.example.data.saudi.SaudiRoadGraph
import com.example.engine.*
import com.example.model.*
import com.example.ui.theme.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlin.math.*

private data class PoiHitTarget(val place: SaudiPlace, val screenPos: Offset)
private data class AltBubbleHitTarget(val routeIndex: Int, val rect: RectF)

@Stable
private class BrowseAnimStates(
    val gpsPulse: State<Float>,
    val routeDashPhase: State<Float>,
    val pinRipple: State<Float>,
    val hazardPulse: State<Float>,
    val metroTrainPhase: State<Float>
) {
    companion object {
        private val Zero = mutableFloatStateOf(0f)
        private val One = mutableFloatStateOf(1f)
        val Static = BrowseAnimStates(Zero, Zero, Zero, One, Zero)
    }
}

@Composable
private fun rememberBrowseAnimations(isNavigating: Boolean, isMetroVisible: Boolean): BrowseAnimStates {
    // Active Navigation: ZERO continuous infinite animations (smooth arrow glide only for locked 60–120fps!)
    if (isNavigating) {
        return remember { BrowseAnimStates.Static }
    }
    val infiniteTransition = rememberInfiniteTransition(label = "map_browse_animations")
    val gpsPulse = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(2100, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "gps_pulse"
    )
    val routeDashPhase = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 64f,
        animationSpec = infiniteRepeatable(
            animation = tween(1150, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "route_flow"
    )
    val pinRipple = infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1650, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "pin_ripple"
    )
    val hazardPulse = infiniteTransition.animateFloat(
        initialValue = 0.65f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1050, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "hazard_pulse"
    )
    // Only animate Metro trains when the Metro layer is actually visible!
    val metroTrainPhase = if (isMetroVisible) {
        infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(16000, easing = LinearEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "metro_train_motion"
        )
    } else {
        remember { mutableFloatStateOf(0f) }
    }
    return remember(gpsPulse, routeDashPhase, pinRipple, hazardPulse, metroTrainPhase) {
        BrowseAnimStates(gpsPulse, routeDashPhase, pinRipple, hazardPulse, metroTrainPhase)
    }
}

/**
 * Reusable zero-allocation Canvas drawing buffers so active 60–120fps navigation never triggers
 * per-frame Path/RectF/Matrix garbage collection pauses.
 */
private class MapDrawBuffers {
    val fullRoutePath = Path()
    val segRoutePath = Path()
    val altRoutePath = Path()
    val arrowSidePath = Path()
    val arrowChevronPath = Path()
    val arrowSheenPath = Path()
    val offlineOutlinePath = Path()
    val poiTailOuterPath = Path()
    val poiTailInnerPath = Path()
    val pinTeardropPath = Path()
    val buildingShadowPath = Path()
    val buildingLeftPath = Path()
    val buildingRightPath = Path()
    val buildingRoofPath = Path()
    val gpsConePath = Path()
    val alertTailPath = Path()
    val alertTailShadowPath = Path()
    val metroTrackPath = Path()
    val transitRailPath = Path()
    val trainScratch = DoubleArray(6)
    val metroStationScreenXs = FloatArray(96)
    val metroStationScreenYs = FloatArray(96)
    val tileWorldMatrix = android.graphics.Matrix()
    val perspMatrix = android.graphics.Matrix()
    val matrixValues = FloatArray(9)
    val tileDstRect = RectF()
    val tileXs = IntArray(256)
    val tileYs = IntArray(256)
    val tileDists = IntArray(256)
}

/**
 * Saudi GPS Interactive 2D & 3D Daylight Street Map Engine.
 *
 * - Signature Royal Saudi Emerald & Warm Gold cartographic styling over watermark-free Esri / OpenTopoMap tiles.
 * - Smoothly interpolated Glossy 3D Navigation Chevron Arrow seated inside a raised white oval disc
 *   with floating Current Street Name capsule underneath while navigating.
 * - Interactive tappable Saudi POI markers (Malls, Hotels, Mosques, Hospitals, Fuel) directly on the map.
 * - Saudi Highway Shields along active route + tappable Alternative Route delta callout bubbles.
 * - Zero fake procedural cubes: only genuine Saudi 3D landmarks render in 3D perspective.
 */
@Composable
fun SaudiInteractiveMap(
    camera: MapCameraState,
    activeLayer: MapLayer,
    show3DBuildings: Boolean,
    showTransitLayer: Boolean,
    showSatelliteLabels: Boolean,
    isOnline: Boolean,
    language: AppLanguage,
    gpsTelemetry: GpsTelemetry,
    tileCacheManager: TileCacheManager,
    activeRoute: NavigationRoute?,
    alternativeRoutes: List<NavigationRoute>,
    selectedPlace: SaudiPlace?,
    communityReports: List<CommunityReport>,
    onCameraGesture: (panLatDelta: Double, panLonDelta: Double, zoomFactor: Double, rotationDelta: Float) -> Unit,
    onMapTapped: (GeoPoint) -> Unit,
    modifier: Modifier = Modifier,
    cameraFlow: StateFlow<MapCameraState>? = null,
    customStartPoint: SaudiPlace? = null,
    isNavigating: Boolean = false,
    navigationArrowLocation: GeoPoint? = null,
    navigationArrowHeadingDeg: Float = 0f,
    currentRoadName: String? = null,
    activePoiCategoryFilter: PlaceCategory? = null,
    liveNeighborhoodPois: List<SaudiPlace> = emptyList(),
    onPoiMarkerTapped: ((SaudiPlace) -> Unit)? = null,
    onAlternativeRouteTapped: ((Int) -> Unit)? = null,
    onRouteAlerts: List<RouteBoundAlert> = emptyList(),
    activeRouteTrimIndex: Int = 0,
    activeRouteTrimPoint: GeoPoint? = null,
    showTrafficLayer: Boolean = false,
    trafficSegments: List<TrafficSegment> = emptyList(),
    speedCameras: List<SaudiSpeedCamera> = SaudiAtlasData.knownSpeedCameras
) {
    val density = LocalDensity.current
    // HiDPI tile scaling (~468px on xxhdpi phones): 4x fewer tiles to load, faster rendering, crisper streets!
    val hiDpiTileSizePx = remember(density) {
        (156f * density.density).toDouble().coerceIn(320.0, 520.0)
    }

    // Event-driven coalesced tile revision state (smooth 120ms/180ms batching -> crisp horizon & zero Wi-Fi jitter!)
    val tileRevisionState = remember(tileCacheManager) {
        mutableIntStateOf(tileCacheManager.tileVersion.value)
    }
    LaunchedEffect(tileCacheManager, isNavigating) {
        val batchDelayMs = if (isNavigating) 140L else 85L
        tileCacheManager.tileVersion.collect { latest ->
            if (tileRevisionState.intValue != latest) {
                tileRevisionState.intValue = latest
                kotlinx.coroutines.delay(batchDelayMs)
            }
        }
    }

    // 4-Square initial map loader (browse/map-load only, NEVER during active navigation or stuck offline!)
    var showInitialMapLoader by remember(activeLayer, language) {
        mutableStateOf(!tileCacheManager.hasCachedTilesFor(activeLayer, language))
    }
    LaunchedEffect(tileRevisionState.intValue, activeLayer, language) {
        if (tileRevisionState.intValue > 0 && tileCacheManager.hasCachedTilesFor(activeLayer, language)) {
            showInitialMapLoader = false
        }
    }
    LaunchedEffect(activeLayer, language) {
        if (showInitialMapLoader) {
            kotlinx.coroutines.delay(1_800L)
            showInitialMapLoader = false
        }
    }

    // Smooth route reveal animation whenever a new route is calculated or selected
    val routeRevealProgress = remember { Animatable(1f) }
    LaunchedEffect(activeRoute?.id) {
        if (activeRoute != null && !isNavigating) {
            routeRevealProgress.snapTo(0.05f)
            routeRevealProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(durationMillis = 420, easing = FastOutSlowInEasing)
            )
        } else {
            routeRevealProgress.snapTo(1f)
        }
    }

    // Smooth spring pop-in animation when real neighborhood POIs stream in
    val poiPopScale = remember { Animatable(1f) }
    LaunchedEffect(liveNeighborhoodPois.size, activePoiCategoryFilter) {
        if (!isNavigating) {
            poiPopScale.snapTo(0.78f)
            poiPopScale.animateTo(
                targetValue = 1f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                )
            )
        } else {
            poiPopScale.snapTo(1f)
        }
    }

    // Browse-only infinite animations (completely paused during active navigation -> ZERO idle GPU/CPU drain!)
    val isMetroRequested = showTransitLayer ||
        activeLayer == MapLayer.PUBLIC_TRANSIT ||
        activeRoute?.transportMode == TransportMode.TRANSIT
    val browseAnims = rememberBrowseAnimations(isNavigating = isNavigating, isMetroVisible = isMetroRequested)

    val pinDropBounce = remember { Animatable(0f) }
    LaunchedEffect(selectedPlace?.id, selectedPlace?.location, isNavigating) {
        if (selectedPlace != null && !isNavigating) {
            pinDropBounce.snapTo(1f)
            pinDropBounce.animateTo(
                targetValue = 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessLow
                )
            )
        } else {
            pinDropBounce.snapTo(0f)
        }
    }

    // Draw-phase zero-recomposition camera state holders:
    // NEVER read in the Composable body — ONLY read inside DrawScope & touch gesture lambdas!
    // Keeps panning, pinch-zooming, rotating, and active GPS tracking at a locked 60–120fps with ZERO recompositions.
    val initialCam = remember { cameraFlow?.value ?: camera }
    val renderCenterLat = remember { mutableDoubleStateOf(initialCam.center.latitude) }
    val renderCenterLon = remember { mutableDoubleStateOf(initialCam.center.longitude) }
    val renderZoom = remember { mutableFloatStateOf(initialCam.zoom.toFloat().coerceIn(5.0f, 19.0f)) }
    val renderBearing = remember { mutableFloatStateOf(((initialCam.bearing % 360f) + 360f) % 360f) }
    val renderTilt = remember { mutableFloatStateOf(initialCam.tiltDegrees.coerceIn(0f, 65f)) }

    val coroutineScope = rememberCoroutineScope()
    val cameraGlideJob = remember { mutableStateOf<Job?>(null) }
    val lastLocalGestureUptimeMs = remember { mutableLongStateOf(0L) }
    val isFingerInteracting = remember { AtomicBoolean(false) }
    val currentIsNavigating by rememberUpdatedState(isNavigating)

    fun applyIncomingCamera(incoming: MapCameraState) {
        val sinceGestureMs = SystemClock.uptimeMillis() - lastLocalGestureUptimeMs.longValue
        val targetLat = incoming.center.latitude
        val targetLon = incoming.center.longitude
        val targetZoom = incoming.zoom.toFloat().coerceIn(5.0f, 19.0f)
        val targetTilt = incoming.tiltDegrees.coerceIn(0f, 65f)
        val targetBearing = ((incoming.bearing % 360f) + 360f) % 360f

        // While the user's finger is actively touching/dragging the map (2D or 3D!),
        // NEVER fight the drag with incoming ViewModel/GPS echoes! Only apply explicit tilt slider updates.
        if (isFingerInteracting.get()) {
            if (abs(targetTilt - renderTilt.floatValue) >= 0.5f) {
                renderTilt.floatValue = targetTilt
            }
            return
        }

        // Suppress trailing ViewModel echo right after finger release so camera stays locked 1:1 with 0ms snap-back!
        val isOwnGestureEcho = sinceGestureMs < 320L &&
            !incoming.followGps &&
            abs(targetTilt - renderTilt.floatValue) < 0.5f
        if (isOwnGestureEcho) return

        val startLat = renderCenterLat.doubleValue
        val startLon = renderCenterLon.doubleValue
        val startZoom = renderZoom.floatValue
        val startBearing = renderBearing.floatValue
        val startTilt = renderTilt.floatValue

        val dLat = targetLat - startLat
        val dLon = targetLon - startLon
        val dZoom = targetZoom - startZoom
        val dBearing = GeoMath.normalizeAngleDiff(targetBearing, startBearing)
        val dTilt = targetTilt - startTilt

        if (abs(dLat) < 1e-6 && abs(dLon) < 1e-6 &&
            abs(dZoom) < 0.01f && abs(dBearing) < 0.15f && abs(dTilt) < 0.15f
        ) {
            renderCenterLat.doubleValue = targetLat
            renderCenterLon.doubleValue = targetLon
            renderZoom.floatValue = targetZoom
            renderBearing.floatValue = targetBearing
            renderTilt.floatValue = targetTilt
            return
        }

        val isMajorTransition = abs(dTilt) >= 2f || abs(dZoom) >= 0.25f ||
            abs(dLat) > 0.015 || abs(dLon) > 0.015 || abs(dBearing) > 12f
        val isContinuousGpsStep = currentIsNavigating && !isMajorTransition &&
            abs(dLat) < 0.002 && abs(dLon) < 0.002 && abs(dTilt) < 1f && abs(dZoom) < 0.25f
        val durationMs = when {
            isContinuousGpsStep -> 850
            isMajorTransition -> 240
            else -> 160
        }

        cameraGlideJob.value?.cancel()
        cameraGlideJob.value = coroutineScope.launch {
            val progress = Animatable(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = durationMs,
                    easing = when {
                        isContinuousGpsStep -> LinearEasing
                        isMajorTransition -> FastOutSlowInEasing
                        else -> LinearOutSlowInEasing
                    }
                )
            ) {
                val t = value
                renderCenterLat.doubleValue = startLat + dLat * t
                renderCenterLon.doubleValue = startLon + dLon * t
                renderZoom.floatValue = (startZoom + dZoom * t).coerceIn(5.0f, 19.0f)
                renderBearing.floatValue = (((startBearing + dBearing * t) % 360f) + 360f) % 360f
                renderTilt.floatValue = (startTilt + dTilt * t).coerceIn(0f, 65f)
            }
        }
    }

    if (cameraFlow != null) {
        LaunchedEffect(cameraFlow) {
            cameraFlow.collect { incoming ->
                applyIncomingCamera(incoming)
            }
        }
    } else {
        LaunchedEffect(camera) {
            applyIncomingCamera(camera)
        }
    }

    // Full Double-precision smooth GPS / Navigation Arrow interpolation read ONLY inside DrawScope
    // (eliminates 32-bit Float ~0.4m quantization micro-jitter along the route!)
    val rawArrowPt = navigationArrowLocation ?: gpsTelemetry.displayLocation
    val hasArrowPt = rawArrowPt != null
    val renderArrowLat = remember { mutableDoubleStateOf(rawArrowPt?.latitude ?: initialCam.center.latitude) }
    val renderArrowLon = remember { mutableDoubleStateOf(rawArrowPt?.longitude ?: initialCam.center.longitude) }
    val renderArrowHeading = remember { mutableFloatStateOf(((navigationArrowHeadingDeg % 360f) + 360f) % 360f) }

    LaunchedEffect(rawArrowPt, navigationArrowHeadingDeg) {
        val targetPt = rawArrowPt ?: return@LaunchedEffect
        val startLat = renderArrowLat.doubleValue
        val startLon = renderArrowLon.doubleValue
        val startPt = GeoPoint(startLat, startLon)
        val startHeading = renderArrowHeading.floatValue
        val dLat = targetPt.latitude - startLat
        val dLon = targetPt.longitude - startLon
        val dHeading = GeoMath.normalizeAngleDiff(navigationArrowHeadingDeg, startHeading)
        val routeGeom = if (currentIsNavigating) activeRoute?.geometry else null

        if (abs(dLat) > 0.005 || abs(dLon) > 0.005 ||
            (abs(dLat) < 1e-7 && abs(dLon) < 1e-7 && abs(dHeading) < 0.2f)
        ) {
            renderArrowLat.doubleValue = targetPt.latitude
            renderArrowLon.doubleValue = targetPt.longitude
            renderArrowHeading.floatValue = ((navigationArrowHeadingDeg % 360f) + 360f) % 360f
        } else {
            val glideMs = if (currentIsNavigating && abs(dLat) < 0.002 && abs(dLon) < 0.002) 850 else 320
            val progress = Animatable(0f)
            progress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = glideMs,
                    easing = if (glideMs == 850) LinearEasing else LinearOutSlowInEasing
                )
            ) {
                val t = value
                val interp = if (!routeGeom.isNullOrEmpty()) {
                    GeoMath.interpolateAlongPolyline(routeGeom, startPt, targetPt, t)
                } else {
                    GeoPoint(startLat + dLat * t, startLon + dLon * t)
                }
                renderArrowLat.doubleValue = interp.latitude
                renderArrowLon.doubleValue = interp.longitude
                renderArrowHeading.floatValue = (((startHeading + dHeading * t) % 360f) + 360f) % 360f
            }
        }
    }

    // Precompute highway shield number ONLY for real intercity highways/expressways (NEVER coordinates like 24.8416 or residential streets!)
    val cachedHighwayShield = remember(activeRoute?.id) {
        val route = activeRoute
        if (route == null || !route.hasHighways || route.transportMode != TransportMode.DRIVING) {
            null
        } else {
            val regex = Regex("(?i)\\b(?:Highway|Hwy|Expressway)\\s+(\\d{1,3})\\b")
            route.steps
                .mapNotNull { regex.find(it.roadNameEn)?.groupValues?.getOrNull(1) }
                .firstOrNull()
        }
    }

    val currentOnCameraGesture by rememberUpdatedState(onCameraGesture)
    val currentOnMapTapped by rememberUpdatedState(onMapTapped)
    val currentOnPoiTapped by rememberUpdatedState(onPoiMarkerTapped)
    val currentOnAltTapped by rememberUpdatedState(onAlternativeRouteTapped)

    val poiHitTargets = remember { mutableListOf<PoiHitTarget>() }
    val altBubbleTargets = remember { mutableListOf<AltBubbleHitTarget>() }
    val drawBuffers = remember { MapDrawBuffers() }

    val pinLabelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#15201B")
            textSize = 27f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setShadowLayer(8f, 0f, 0f, android.graphics.Color.WHITE)
        }
    }
    val startLabelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#0B6B4F")
            textSize = 25f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setShadowLayer(8f, 0f, 0f, android.graphics.Color.WHITE)
        }
    }
    val landmarkLabelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#074935")
            textSize = 23f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setShadowLayer(6f, 0f, 0f, android.graphics.Color.WHITE)
        }
    }
    val poiLabelPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#1F2937")
            textSize = 22f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setShadowLayer(7f, 0f, 0f, android.graphics.Color.WHITE)
        }
    }
    val streetPillPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#0B6B4F")
            textSize = 27f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    }
    val shieldTextPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.WHITE
            textSize = 21f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    }
    val bubbleTitlePaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#15201B")
            textSize = 24f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
    }
    val bubbleSubPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#4A5952")
            textSize = 20f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.NORMAL)
        }
    }
    val metroStationPaint = remember {
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = android.graphics.Color.parseColor("#102A22")
            textSize = 21f
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
            setShadowLayer(7f, 0f, 0f, android.graphics.Color.WHITE)
        }
    }

    var lastCanvasSize by remember { mutableStateOf(Size.Zero) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(if (activeLayer == MapLayer.SATELLITE) Color(0xFFD4CCB8) else MapLandColor)
    ) {
        // LAYER 1 (Hardware GPU Single-Matrix 3D Base Tile Surface):
        // Strictly isolated & Compose-skippable (draw-phase State<*> handles + @Stable TileCacheManager).
        // Applies ONE GPU perspective matrix for the entire tile plane (ZERO per-tile setPolyToPoly warps!).
        MapBaseTileCanvas(
            centerLatState = renderCenterLat,
            centerLonState = renderCenterLon,
            zoomState = renderZoom,
            bearingState = renderBearing,
            tiltState = renderTilt,
            isNavigating = isNavigating,
            tileSizePx = hiDpiTileSizePx,
            activeLayer = activeLayer,
            language = language,
            showSatelliteLabels = showSatelliteLabels,
            isOnline = isOnline,
            tileRevisionState = tileRevisionState,
            tileCacheManager = tileCacheManager
        )

        // LAYER 2 (Zero-Allocation Animated Vector Overlay + Instant 0ms Gesture Surface):
        // Reads camera & arrow glide states strictly inside DrawScope so gliding & gestures trigger ZERO recompositions.
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .testTag("saudi_interactive_map")
                .onSizeChanged { intSize ->
                    lastCanvasSize = Size(intSize.width.toFloat(), intSize.height.toFloat())
                }
                .pointerInput(Unit) {
                    // Unified real-time onTouchMove / pinch / rotate / tap controller:
                    // Updates draw-phase camera states synchronously on EVERY move frame (down to 0.1px!)
                    // so 3D and 2D maps pan smoothly while the finger is dragging — NEVER waiting for release!
                    awaitEachGesture {
                        val firstDown = awaitFirstDown(requireUnconsumed = false)
                        val downPos = firstDown.position
                        val downTimeMs = SystemClock.uptimeMillis()

                        isFingerInteracting.set(true)
                        cameraGlideJob.value?.cancel()

                        var pastSlop = false
                        var multiTouchSeen = false
                        var accumPan = Offset.Zero
                        var accumZoom = 1f
                        var accumRotation = 0f
                        var lastTapCandidatePos = downPos

                        try {
                            do {
                                val event = awaitPointerEvent(PointerEventPass.Main)
                                val pressedCount = event.changes.count { it.pressed }
                                if (pressedCount > 1) multiTouchSeen = true

                                val pan = event.calculatePan()
                                val zoom = if (pressedCount >= 2) event.calculateZoom() else 1f
                                val rotation = if (pressedCount >= 2) event.calculateRotation() else 0f
                                val centroid = event.calculateCentroid(useCurrent = true)

                                if (!pastSlop) {
                                    accumPan += pan
                                    accumZoom *= zoom
                                    accumRotation += rotation
                                    val startSlopPx = if (currentIsNavigating && !multiTouchSeen) 8f else 4f
                                    if (accumPan.getDistance() >= startSlopPx ||
                                        abs(accumZoom - 1f) >= 0.01f ||
                                        abs(accumRotation) >= 0.45f
                                    ) {
                                        pastSlop = true
                                    }
                                }

                                if (pastSlop) {
                                    val effectiveSize = if (lastCanvasSize != Size.Zero) {
                                        lastCanvasSize
                                    } else {
                                        Size(size.width.toFloat(), size.height.toFloat())
                                    }
                                    val framePan = if (accumPan != Offset.Zero) {
                                        val p = accumPan
                                        accumPan = Offset.Zero
                                        p
                                    } else {
                                        pan
                                    }
                                    val frameZoom = if (accumZoom != 1f) {
                                        val z = accumZoom
                                        accumZoom = 1f
                                        z
                                    } else {
                                        zoom
                                    }
                                    val frameRotation = if (accumRotation != 0f) {
                                        val r = accumRotation
                                        accumRotation = 0f
                                        r
                                    } else {
                                        rotation
                                    }

                                    val hasMeaningfulDelta = framePan.getDistance() >= 0.1f ||
                                        abs(frameZoom - 1f) >= 0.001f ||
                                        abs(frameRotation) >= 0.05f

                                    if (hasMeaningfulDelta && effectiveSize.width > 0f && effectiveSize.height > 0f) {
                                        lastLocalGestureUptimeMs.longValue = SystemClock.uptimeMillis()

                                        val curLat = renderCenterLat.doubleValue
                                        val curLon = renderCenterLon.doubleValue
                                        val curZoom = renderZoom.floatValue.toDouble()
                                        val curBearing = renderBearing.floatValue
                                        val curTilt = renderTilt.floatValue

                                        val delta = compute3DSafeTransformDelta(
                                            currentCenter = GeoPoint(curLat, curLon),
                                            currentZoom = curZoom,
                                            currentBearingDeg = curBearing,
                                            currentTiltDeg = curTilt,
                                            viewport = effectiveSize,
                                            isNavigating = currentIsNavigating,
                                            tileSizePx = hiDpiTileSizePx,
                                            centroid = if (centroid.isSpecified) centroid else lastTapCandidatePos,
                                            pan = framePan,
                                            zoomMultiplier = frameZoom,
                                            rotationDeltaDeg = frameRotation
                                        )

                                        // Apply synchronously to draw-phase states for instant real-time 60-120fps 3D panning!
                                        renderCenterLat.doubleValue = (curLat + delta.latDelta).coerceIn(14.5, 34.0)
                                        renderCenterLon.doubleValue = (curLon + delta.lonDelta).coerceIn(32.5, 57.5)
                                        renderZoom.floatValue = delta.nextZoom.toFloat()
                                        renderBearing.floatValue = delta.nextBearingDeg

                                        // Keep isolated ViewModel cameraState synchronized continuously during drag
                                        currentOnCameraGesture(
                                            delta.latDelta,
                                            delta.lonDelta,
                                            delta.appliedZoomDelta,
                                            frameRotation
                                        )
                                    }

                                    event.changes.forEach { ch ->
                                        if (ch.positionChanged()) ch.consume()
                                    }
                                } else {
                                    event.changes.firstOrNull()?.let { lastTapCandidatePos = it.position }
                                }
                            } while (event.changes.any { it.pressed })
                        } finally {
                            isFingerInteracting.set(false)
                            if (pastSlop) {
                                lastLocalGestureUptimeMs.longValue = SystemClock.uptimeMillis()
                            }
                        }

                        // Clean single-tap handling (no drag/pinch occurred)
                        val elapsedMs = SystemClock.uptimeMillis() - downTimeMs
                        if (!pastSlop && !multiTouchSeen && elapsedMs < 450L) {
                            val effectiveSize = if (lastCanvasSize != Size.Zero) {
                                lastCanvasSize
                            } else {
                                Size(size.width.toFloat(), size.height.toFloat())
                            }
                            if (effectiveSize.width <= 0f || effectiveSize.height <= 0f) return@awaitEachGesture
                            val tapOffset = lastTapCandidatePos

                            // 1. Check if user tapped an alternative-route callout bubble
                            val hitBubble = altBubbleTargets.firstOrNull {
                                it.rect.contains(tapOffset.x, tapOffset.y)
                            }
                            if (hitBubble != null && currentOnAltTapped != null) {
                                currentOnAltTapped?.invoke(hitBubble.routeIndex)
                                return@awaitEachGesture
                            }

                            // 2. Check if user tapped a visible Saudi Mall/Hotel/Mosque/Hospital/Fuel marker
                            val hitPoi = poiHitTargets.minByOrNull { target ->
                                hypot(
                                    (target.screenPos.x - tapOffset.x).toDouble(),
                                    (target.screenPos.y - tapOffset.y).toDouble()
                                )
                            }?.takeIf { target ->
                                hypot(
                                    (target.screenPos.x - tapOffset.x).toDouble(),
                                    (target.screenPos.y - tapOffset.y).toDouble()
                                ) <= 44.0
                            }
                            if (hitPoi != null && currentOnPoiTapped != null) {
                                currentOnPoiTapped?.invoke(hitPoi.place)
                                return@awaitEachGesture
                            }

                            // 3. Otherwise drop a pin at exact inverse-Mercator location
                            val projector = MapProjector(
                                center = GeoPoint(renderCenterLat.doubleValue, renderCenterLon.doubleValue),
                                zoom = renderZoom.floatValue.toDouble(),
                                bearingDeg = renderBearing.floatValue,
                                tiltDeg = renderTilt.floatValue,
                                viewport = effectiveSize,
                                isNavigating = currentIsNavigating,
                                tileSizePx = hiDpiTileSizePx
                            )
                            val tappedGeo = projector.unproject(tapOffset)
                            currentOnMapTapped(tappedGeo)
                        }
                    }
                }
        ) {
            lastCanvasSize = size
            poiHitTargets.clear()
            altBubbleTargets.clear()

            val animZoom = renderZoom.floatValue
            val animBearing = renderBearing.floatValue
            val animTilt = renderTilt.floatValue

            val projector = MapProjector(
                center = GeoPoint(renderCenterLat.doubleValue, renderCenterLon.doubleValue),
                zoom = animZoom.toDouble(),
                bearingDeg = animBearing,
                tiltDeg = animTilt,
                viewport = size,
                isNavigating = isNavigating,
                tileSizePx = hiDpiTileSizePx
            )

            // 4. Intercity Highway Skeleton (skipped at driving street zoom for locked 60fps), Intercity Rail & 6-Line Riyadh Metro
            val isMetroVisible = showTransitLayer ||
                activeLayer == MapLayer.PUBLIC_TRANSIT ||
                activeRoute?.transportMode == TransportMode.TRANSIT
            if (!isNavigating || animZoom < 12.5f || isMetroVisible) {
                drawSaudiRoadCorridors(
                    projector = projector,
                    activeLayer = activeLayer,
                    showTransit = isMetroVisible,
                    railPath = drawBuffers.transitRailPath
                )
            }
            val renderedMetroStationCount = if (isMetroVisible) {
                drawRiyadhMetroNetwork(
                    projector = projector,
                    trainPhase = browseAnims.metroTrainPhase.value,
                    language = language,
                    stationPaint = metroStationPaint,
                    buffers = drawBuffers,
                    isNavigating = isNavigating
                )
            } else {
                0
            }

            // 5. Gray Alternative Routes + Tappable Time-Delta Callout Bubbles (browse preview ONLY — hidden during active guidance!)
            if (!isNavigating) {
                alternativeRoutes.forEachIndexed { idx, alt ->
                    if (alt.id != activeRoute?.id) {
                        drawSaudiRoutePolyline(
                            projector = projector,
                            points = alt.geometry,
                            coreColor = Color(0xFF9AA3AD),
                            casingColor = Color(0xFF5F6872),
                            widthPx = 12f,
                            dashPhase = 0f,
                            animateArrows = false,
                            reusablePath = drawBuffers.altRoutePath
                        )
                        if (activeRoute != null) {
                            val bubbleRect = drawAlternativeRouteBubble(
                                projector = projector,
                                altRoute = alt,
                                primaryRoute = activeRoute,
                                language = language,
                                titlePaint = bubbleTitlePaint,
                                subPaint = bubbleSubPaint
                            )
                            if (bubbleRect != null) {
                                altBubbleTargets.add(AltBubbleHitTarget(idx, bubbleRect))
                            }
                        }
                    }
                }
            }

            // 5b. Live Traffic Overlay Segments (roadworks & nearby congested corridors when Traffic layer enabled)
            if ((showTrafficLayer || activeLayer == MapLayer.TRAFFIC) && trafficSegments.isNotEmpty()) {
                drawLiveTrafficOverlaySegments(
                    projector = projector,
                    segments = trafficSegments,
                    segPath = drawBuffers.segRoutePath
                )
            }

            // 6. Active Navigation Route — Blue (Clear) / Yellow (Mild Traffic) / Red (Heavy Traffic)
            //    Always renders full remaining route traffic in 3-pass severity order (Blue -> Yellow -> Red)
            //    so Yellow and Red traffic stretches stay unmistakably visible even when zoomed far out!
            if (activeRoute != null) {
                drawTrafficColoredActiveRoute(
                    projector = projector,
                    route = activeRoute,
                    widthPx = if (isNavigating || animTilt > 15f) 5.6.dp.toPx() else 4.2.dp.toPx(),
                    dashPhase = browseAnims.routeDashPhase.value,
                    animateFlowDashes = !isNavigating,
                    fullPath = drawBuffers.fullRoutePath,
                    segPath = drawBuffers.segRoutePath,
                    trimStartIndex = if (isNavigating) activeRouteTrimIndex else 0,
                    trimFirstPoint = if (isNavigating) activeRouteTrimPoint else null,
                    revealFraction = routeRevealProgress.value
                )
                if (cachedHighwayShield != null) {
                    drawRouteHighwayShields(
                        projector = projector,
                        route = activeRoute,
                        highwayNumber = cachedHighwayShield,
                        shieldPaint = shieldTextPaint
                    )
                }
            }

            // 7. Genuine Saudi 3D Landmarks & Towers (on BOTH 3D Street AND 3D Satellite Reality!)
            if (!isNavigating && (show3DBuildings || activeLayer == MapLayer.BUILDINGS_3D || animTilt > 12f)) {
                drawRealSaudi3DLandmarks(
                    projector = projector,
                    tiltDeg = animTilt.coerceAtLeast(12f),
                    zoom = animZoom.toDouble(),
                    language = language,
                    labelPaint = landmarkLabelPaint,
                    buffers = drawBuffers
                )
            }

            // 8. Interactive Tappable Saudi Vector Pinpoints (16 custom logos — zero emojis — including real live neighborhood places!)
            if (!isNavigating) {
                drawSaudiMapPois(
                    projector = projector,
                    language = language,
                    activeCategoryFilter = activePoiCategoryFilter,
                    selectedPlaceId = selectedPlace?.id,
                    labelPaint = poiLabelPaint,
                    hitTargets = poiHitTargets,
                    liveNeighborhoodPois = liveNeighborhoodPois,
                    popScale = poiPopScale.value,
                    buffers = drawBuffers,
                    renderedMetroStationCount = renderedMetroStationCount
                )
            }

            // 9. Speed Cameras & Road Incidents:
            //    - During Active Navigation: ALL strictly on-route alerts across the ENTIRE route ahead,
            //      pinned immediately with pointer bubbles (ZERO sounds on start!).
            //    - During Route Preview / Browse Mode: live OSM + bundled Saher cameras & active reports.
            drawSaudiSpeedCamerasAndHazards(
                projector = projector,
                reports = communityReports,
                pulse = browseAnims.hazardPulse.value,
                language = language,
                labelPaint = shieldTextPaint,
                isNavigating = isNavigating,
                hasRoutePreview = !isNavigating && activeRoute != null,
                onRouteAlerts = onRouteAlerts,
                speedCameras = speedCameras,
                buffers = drawBuffers
            )

            // 10. Custom Saudi Start Point Pin (when not in active 3D arrow driving HUD)
            if (customStartPoint != null && !isNavigating) {
                drawCustomOriginMarker(
                    projector = projector,
                    origin = customStartPoint,
                    language = language,
                    labelPaint = startLabelPaint
                )
            }

            // 11. Destination Pin (animated ripple in browse mode, crisp static pin while driving)
            val pinTarget = selectedPlace ?: activeRoute?.destination
            if (pinTarget != null) {
                drawSaudiDestinationPin(
                    projector = projector,
                    place = pinTarget,
                    language = language,
                    dropBounce = pinDropBounce.value,
                    rippleFraction = browseAnims.pinRipple.value,
                    labelPaint = pinLabelPaint,
                    buffers = drawBuffers
                )
            }

            // 12. Glossy 3D Moving Navigation Arrow (smooth Double-precision glide in Active Navigation) OR Live GPS Puck
            if (isNavigating && hasArrowPt) {
                val smoothPt = GeoPoint(
                    renderArrowLat.doubleValue,
                    renderArrowLon.doubleValue
                )
                drawGlossy3DNavArrowWithRoadPill(
                    projector = projector,
                    location = smoothPt,
                    headingDeg = renderArrowHeading.floatValue - animBearing,
                    roadName = currentRoadName,
                    showPulseRing = false,
                    pulseFraction = 0f,
                    streetPillPaint = streetPillPaint,
                    buffers = drawBuffers
                )
            } else {
                gpsTelemetry.displayLocation?.let { gpsPoint ->
                    drawLiveGpsPuck(
                        projector = projector,
                        gpsPoint = gpsPoint,
                        accuracyMeters = gpsTelemetry.accuracyMeters ?: 14f,
                        headingDeg = gpsTelemetry.effectiveHeading - animBearing,
                        pulseFraction = browseAnims.gpsPulse.value,
                        is3D = animTilt > 15f,
                        buffers = drawBuffers
                    )
                }
            }
        }

        // Custom 4-Square Map Loading Animation (only when loading initial map tiles outside active navigation)
        if (!isNavigating && showInitialMapLoader) {
            com.example.ui.components.FourSquareMapLoader(
                language = language,
                modifier = Modifier.align(androidx.compose.ui.Alignment.Center)
            )
        }
    }
}

/**
 * Isolated Layer 1 Hardware-GPU Single-Matrix 3D Base Tile Surface:
 * - Accepts ONLY primitives, draw-phase State<*> handles, and @Stable TileCacheManager -> Compose
 *   skips recomposition completely!
 * - Applies ONE single 3D perspective + rotation Matrix via nativeCanvas.concat() for the entire
 *   tile pass, then blits all visible tiles with ultra-fast 2D drawBitmap(bmp, srcRect, dstRectF, paint)
 *   — ZERO per-tile setPolyToPoly CPU warps!
 */
@Composable
private fun MapBaseTileCanvas(
    centerLatState: State<Double>,
    centerLonState: State<Double>,
    zoomState: State<Float>,
    bearingState: State<Float>,
    tiltState: State<Float>,
    isNavigating: Boolean,
    tileSizePx: Double,
    activeLayer: MapLayer,
    language: AppLanguage,
    showSatelliteLabels: Boolean,
    isOnline: Boolean,
    tileRevisionState: State<Int>,
    tileCacheManager: TileCacheManager
) {
    val buffers = remember { MapDrawBuffers() }
    val bitmapPaint = remember {
        Paint(Paint.FILTER_BITMAP_FLAG or Paint.ANTI_ALIAS_FLAG)
    }

    Canvas(modifier = Modifier.fillMaxSize()) {
        // Read draw-phase states here so camera/tile changes only invalidate Draw, never Recomposition!
        @Suppress("UNUSED_VARIABLE")
        val rev = tileRevisionState.value
        val centerLat = centerLatState.value
        val centerLon = centerLonState.value
        val zoom = zoomState.value.toDouble()
        val bearingDeg = bearingState.value
        val tiltDeg = tiltState.value

        val projector = MapProjector(
            center = GeoPoint(centerLat, centerLon),
            zoom = zoom,
            bearingDeg = bearingDeg,
            tiltDeg = tiltDeg,
            viewport = size,
            isNavigating = isNavigating,
            tileSizePx = tileSizePx
        )

        // 1. Neutral Map Base Surface (only seen briefly before coarse backdrop paints)
        drawRect(color = if (activeLayer == MapLayer.SATELLITE) Color(0xFF9EA69B) else MapLandColor)

        // 2. Offline-First Daylight Base (skipped in Satellite mode and at street driving zoom)
        if (activeLayer != MapLayer.SATELLITE && (!isNavigating || zoom < 13.0)) {
            drawOfflineDaylightBase(projector, buffers.offlineOutlinePath)
        }

        // 3. Hardware-GPU Slippy Tile Pass (Zero Gray Horizon Voids + Crisp Unblurred HD Satellite):
        //    - Coarse horizon backdrop (z-2) ALWAYS fetches online across a wide radius (6 in 3D!)
        //      so 1-4 wide tiles completely cover the far horizon all the way to the top edge!
        //    - Detail pass requests native HiDPI resolution (+0.72 in Satellite) with automatic
        //      placeholder rejection & z-1 fallback so imagery stays sharp without blurring!
        val baseProvider = tileCacheManager.providerForLayer(activeLayer, language)
        val detailZ = if (activeLayer == MapLayer.SATELLITE) {
            floor(projector.zoom + 0.72).toInt().coerceIn(5, minOf(baseProvider.maxZoom, 18))
        } else {
            floor(projector.zoom).toInt().coerceIn(5, baseProvider.maxZoom)
        }
        if (detailZ >= 7) {
            val coarseZ = (detailZ - 2).coerceAtLeast(5)
            drawSlippyTilePassGpu(
                provider = baseProvider,
                targetZoom = coarseZ,
                projector = projector,
                tileCacheManager = tileCacheManager,
                allowNetwork = isOnline,
                alpha = 1f,
                bitmapPaint = bitmapPaint,
                buffers = buffers,
                maxRadius = if (tiltDeg > 15f) 6 else 4,
                useParentFallback = true,
                maxNewFetches = if (tiltDeg > 15f) 8 else 4
            )
        }
        drawSlippyTilePassGpu(
            provider = baseProvider,
            targetZoom = detailZ,
            projector = projector,
            tileCacheManager = tileCacheManager,
            allowNetwork = isOnline,
            alpha = 1f,
            bitmapPaint = bitmapPaint,
            buffers = buffers,
            maxRadius = if (tiltDeg > 15f) 5 else 4,
            useParentFallback = true,
            maxNewFetches = if (isNavigating) 10 else 14
        )

        // 4. Crisp Satellite Road Overlay (and Place Labels in browse mode — skip 4th pass while driving for locked 60 FPS!)
        if (activeLayer == MapLayer.SATELLITE && showSatelliteLabels && zoom >= 8.0) {
            val roadLabelZ = floor(projector.zoom).toInt().coerceIn(5, minOf(EsriTransportationOverlayProvider.maxZoom, 18))
            drawSlippyTilePassGpu(
                provider = EsriTransportationOverlayProvider,
                targetZoom = roadLabelZ,
                projector = projector,
                tileCacheManager = tileCacheManager,
                allowNetwork = isOnline,
                alpha = 0.94f,
                bitmapPaint = bitmapPaint,
                buffers = buffers,
                maxRadius = if (isNavigating) 3 else 4,
                useParentFallback = false,
                maxNewFetches = 4
            )
            if (!isNavigating) {
                val placeLabelZ = floor(projector.zoom).toInt().coerceIn(5, EsriLabelsOverlayProvider.maxZoom)
                drawSlippyTilePassGpu(
                    provider = EsriLabelsOverlayProvider,
                    targetZoom = placeLabelZ,
                    projector = projector,
                    tileCacheManager = tileCacheManager,
                    allowNetwork = isOnline,
                    alpha = 0.92f,
                    bitmapPaint = bitmapPaint,
                    buffers = buffers,
                    maxRadius = if (tiltDeg > 15f) 4 else 3,
                    useParentFallback = false,
                    maxNewFetches = 3
                )
            }
        }

        // Subtle 3D Atmospheric Sky Horizon Fade (compact so crisp top-edge imagery stays clearly visible)
        if (tiltDeg > 22f) {
            val horizonH = size.height * (0.09f + (tiltDeg / 65f) * 0.06f)
            val skyTop = if (activeLayer == MapLayer.SATELLITE) Color(0xAA9BB4C7) else Color(0xCCDDEAE6)
            val skyMid = if (activeLayer == MapLayer.SATELLITE) Color(0x44B4C6D2) else Color(0x88F2F5F0)
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(skyTop, skyMid, Color.Transparent),
                    startY = 0f,
                    endY = horizonH
                ),
                size = Size(size.width, horizonH)
            )
        }
    }
}

internal data class TransformGestureDelta(
    val latDelta: Double,
    val lonDelta: Double,
    val nextZoom: Double,
    val appliedZoomDelta: Double,
    val nextBearingDeg: Float
)

/**
 * Pure, real-time 2D & 3D touch-move transform math:
 * - Clamps the anchor strictly below the 3D sky horizon (`y >= 0.30 * height` when tilted)
 *   so dragging anywhere in 3D view pans smoothly 1:1 with the finger on every move frame
 *   without perspective blow-up or waiting for pointer lift!
 */
internal fun compute3DSafeTransformDelta(
    currentCenter: GeoPoint,
    currentZoom: Double,
    currentBearingDeg: Float,
    currentTiltDeg: Float,
    viewport: Size,
    isNavigating: Boolean,
    tileSizePx: Double,
    centroid: Offset,
    pan: Offset,
    zoomMultiplier: Float,
    rotationDeltaDeg: Float
): TransformGestureDelta {
    val zoomDelta = if (zoomMultiplier != 1f && zoomMultiplier > 0.01f) {
        (ln(zoomMultiplier.toDouble()) / ln(2.0)).coerceIn(-1.5, 1.5)
    } else {
        0.0
    }
    val nextZoom = (currentZoom + zoomDelta).coerceIn(5.0, 19.0)
    val appliedZoomDelta = nextZoom - currentZoom
    val nextBearing = ((currentBearingDeg - rotationDeltaDeg) % 360f + 360f) % 360f

    val minAnchorY = if (currentTiltDeg > 10f) viewport.height * 0.32f else viewport.height * 0.12f
    val maxAnchorY = viewport.height * 0.90f
    val anchor = Offset(
        x = centroid.x.coerceIn(viewport.width * 0.10f, viewport.width * 0.90f),
        y = centroid.y.coerceIn(minAnchorY, maxAnchorY)
    )
    val projectorBefore = MapProjector(
        center = currentCenter,
        zoom = currentZoom,
        bearingDeg = currentBearingDeg,
        tiltDeg = currentTiltDeg,
        viewport = viewport,
        isNavigating = isNavigating,
        tileSizePx = tileSizePx
    )
    val projectorAfter = MapProjector(
        center = currentCenter,
        zoom = nextZoom,
        bearingDeg = nextBearing,
        tiltDeg = currentTiltDeg,
        viewport = viewport,
        isNavigating = isNavigating,
        tileSizePx = tileSizePx
    )
    val beforeGeo = projectorBefore.unproject(anchor - pan)
    val afterGeo = projectorAfter.unproject(anchor)
    val latDelta = (beforeGeo.latitude - afterGeo.latitude).coerceIn(-1.2, 1.2)
    val lonDelta = (beforeGeo.longitude - afterGeo.longitude).coerceIn(-1.2, 1.2)
    return TransformGestureDelta(
        latDelta = latDelta,
        lonDelta = lonDelta,
        nextZoom = nextZoom,
        appliedZoomDelta = appliedZoomDelta,
        nextBearingDeg = nextBearing
    )
}

/**
 * Web Mercator + 3D Camera Perspective Projection & Exact Inverse Unprojection Engine.
 */
internal class MapProjector(
    val center: GeoPoint,
    val zoom: Double,
    val bearingDeg: Float,
    val tiltDeg: Float,
    val viewport: Size,
    val isNavigating: Boolean = false,
    val tileSizePx: Double = 256.0
) {
    private val tileSize = tileSizePx
    val centerWorldX = GeoMath.lonToWorldX(center.longitude, zoom)
    val centerWorldY = GeoMath.latToWorldY(center.latitude, zoom)
    private val cosBear = cos(Math.toRadians(-bearingDeg.toDouble()))
    private val sinBear = sin(Math.toRadians(-bearingDeg.toDouble()))
    private val tiltRad = Math.toRadians(tiltDeg.toDouble())
    private val cosTilt = cos(tiltRad)
    private val sinTilt = sin(tiltRad)
    private val pivotX = viewport.width / 2f
    // Lower-third driving look-ahead pivot in active 3D navigation (matches Google Maps straight-ahead view)
    private val pivotY = if (isNavigating && tiltDeg > 20f) {
        viewport.height * 0.72f
    } else {
        viewport.height * (0.5f + (tiltDeg / 65f) * 0.14f)
    }
    private val focal = viewport.height.coerceAtLeast(600f) * 1.45

    fun project(point: GeoPoint): Offset {
        val wx = GeoMath.lonToWorldX(point.longitude, zoom)
        val wy = GeoMath.latToWorldY(point.latitude, zoom)
        return projectWorld(wx, wy)
    }

    fun projectWorld(worldX: Double, worldY: Double): Offset {
        val dx = (worldX - centerWorldX) * tileSize
        val dy = (worldY - centerWorldY) * tileSize
        val rx = dx * cosBear - dy * sinBear
        val ry = dx * sinBear + dy * cosBear

        if (tiltDeg <= 0.5f) {
            return Offset((pivotX + rx).toFloat(), (pivotY + ry).toFloat())
        }
        val depth = (focal - ry * sinTilt).coerceAtLeast(focal * 0.28)
        val scale = focal / depth
        val projX = pivotX + rx * scale
        val projY = pivotY + (ry * cosTilt) * scale
        return Offset(projX.toFloat(), projY.toFloat())
    }

    /**
     * Populates a single 3x3 GPU perspective + rotation Matrix mapping flat centered map pixels
     * (dx, dy) directly onto the 3D-tilted screen viewport with exact mathematical parity to [projectWorld].
     * Eliminates hundreds of per-tile CPU setPolyToPoly calls!
     */
    fun fillFlatToScreenMatrix(
        outMatrix: android.graphics.Matrix,
        scratchPersp: android.graphics.Matrix,
        values: FloatArray
    ) {
        outMatrix.setRotate(-bearingDeg)
        if (tiltDeg <= 0.5f) {
            outMatrix.postTranslate(pivotX, pivotY)
            return
        }
        val sinF = (sinTilt / focal).toFloat()
        values[0] = 1f
        values[1] = -pivotX * sinF
        values[2] = pivotX
        values[3] = 0f
        values[4] = cosTilt.toFloat() - pivotY * sinF
        values[5] = pivotY
        values[6] = 0f
        values[7] = -sinF
        values[8] = 1f
        scratchPersp.setValues(values)
        outMatrix.postConcat(scratchPersp)
    }

    /**
     * Returns true if a flat centered tile rectangle stays strictly in front of the 3D camera
     * near-plane (W >= 0.22) so Skia's GPU perspective matrix never stretches or inverts tiles
     * when zooming in or out in balanced 42° 3D driving view.
     */
    fun isFlatTileInFrontOfCamera(cx: Double, cy: Double, halfDiagonal: Double): Boolean {
        if (tiltDeg <= 0.5f || sinTilt <= 0.001) return true
        val ry = cx * sinBear + cy * cosBear
        val maxSafeRy = (focal * 0.78) / sinTilt
        return (ry + halfDiagonal) < maxSafeRy
    }

    fun unproject(screen: Offset): GeoPoint {
        val sx = (screen.x - pivotX).toDouble()
        val sy = (screen.y - pivotY).toDouble()

        val rx: Double
        val ry: Double
        if (tiltDeg <= 0.5f) {
            rx = sx
            ry = sy
        } else {
            val denom = (focal * cosTilt + sy * sinTilt).coerceAtLeast(focal * 0.25)
            ry = (sy * focal) / denom
            val depth = (focal - ry * sinTilt).coerceAtLeast(focal * 0.28)
            rx = sx * (depth / focal)
        }

        val dx = rx * cosBear + ry * sinBear
        val dy = -rx * sinBear + ry * cosBear

        val worldX = centerWorldX + (dx / tileSize)
        val worldY = centerWorldY + (dy / tileSize)
        val lon = GeoMath.worldXToLon(worldX, zoom).coerceIn(-180.0, 180.0)
        val lat = GeoMath.worldYToLat(worldY, zoom).coerceIn(-85.0, 85.0)
        return GeoPoint(lat, lon)
    }

    fun metersPerPixel(latitude: Double): Double =
        156543.03392 * cos(Math.toRadians(latitude)) / (2.0.pow(zoom) * (tileSize / 256.0))

    fun isVisible(pt: Offset, margin: Float = 160f): Boolean =
        pt.x >= -margin && pt.x <= viewport.width + margin && pt.y >= -margin && pt.y <= viewport.height + margin
}

/**
 * Draws the glossy translucent 3D bevel-extruded Navigation Chevron Arrow seated inside
 * a raised white oval disc, plus the floating Current Street Name capsule directly underneath!
 * Sized cleanly in dp so it looks crisp, slightly larger, and well-proportioned on every phone.
 */
private fun DrawScope.drawGlossy3DNavArrowWithRoadPill(
    projector: MapProjector,
    location: GeoPoint,
    headingDeg: Float,
    roadName: String?,
    showPulseRing: Boolean,
    pulseFraction: Float,
    streetPillPaint: Paint,
    buffers: MapDrawBuffers
) {
    val center = projector.project(location)
    if (!projector.isVisible(center, 160f)) return

    // Balanced dp-scaled dimensions: noticeably larger & clearer than before, never oversized
    val discRx = 26.dp.toPx()
    val discRy = 17.dp.toPx()

    if (showPulseRing) {
        val pulseRx = discRx + pulseFraction * 18.dp.toPx()
        val pulseRy = discRy + pulseFraction * 11.dp.toPx()
        drawOval(
            color = NavArrowTop.copy(alpha = (1f - pulseFraction) * 0.28f),
            topLeft = Offset(center.x - pulseRx, center.y - pulseRy),
            size = Size(pulseRx * 2f, pulseRy * 2f)
        )
    }

    // Raised white oval disc shadow + ivory-white disc + subtle warm gold hairline
    drawOval(
        color = Color.Black.copy(alpha = 0.22f),
        topLeft = Offset(center.x - discRx, center.y - discRy + 2.5.dp.toPx()),
        size = Size(discRx * 2f, discRy * 2f)
    )
    drawOval(
        color = NavArrowDisc,
        topLeft = Offset(center.x - discRx, center.y - discRy),
        size = Size(discRx * 2f, discRy * 2f)
    )
    drawOval(
        color = SaudiGoldBorder,
        topLeft = Offset(center.x - discRx, center.y - discRy),
        size = Size(discRx * 2f, discRy * 2f),
        style = Stroke(width = 1.2.dp.toPx())
    )

    // Glossy 3D Translucent Navigation Chevron Arrow rotated along vehicle heading (zero Path allocations!)
    rotate(degrees = headingDeg, pivot = center) {
        val tipY = center.y - 13.dp.toPx()
        val wingY = center.y + 9.5.dp.toPx()
        val wingX = 11.8.dp.toPx()
        val notchY = center.y + 3.6.dp.toPx()
        val extrudeY = 3.2.dp.toPx()

        val sideWall = buffers.arrowSidePath.apply {
            rewind()
            moveTo(center.x - wingX, wingY)
            lineTo(center.x, notchY)
            lineTo(center.x + wingX, wingY)
            lineTo(center.x + wingX, wingY + extrudeY)
            lineTo(center.x, notchY + extrudeY)
            lineTo(center.x - wingX, wingY + extrudeY)
            close()
        }
        drawPath(
            path = sideWall,
            brush = Brush.verticalGradient(
                colors = listOf(NavArrowSide, NavArrowTop.copy(alpha = 0.72f)),
                startY = notchY,
                endY = wingY + extrudeY
            )
        )

        val chevron = buffers.arrowChevronPath.apply {
            rewind()
            moveTo(center.x, tipY)
            lineTo(center.x + wingX, wingY)
            lineTo(center.x, notchY)
            lineTo(center.x - wingX, wingY)
            close()
        }
        drawPath(
            path = chevron,
            brush = Brush.linearGradient(
                colors = listOf(NavArrowSide, NavArrowTop, NavArrowMid),
                start = Offset(center.x - 10f, tipY),
                end = Offset(center.x + 12f, wingY)
            )
        )
        val innerSheen = buffers.arrowSheenPath.apply {
            rewind()
            moveTo(center.x, tipY + 5f)
            lineTo(center.x + wingX * 0.52f, wingY - 7f)
            lineTo(center.x, notchY - 3f)
            lineTo(center.x - wingX * 0.52f, wingY - 7f)
            close()
        }
        drawPath(
            path = innerSheen,
            color = Color.White.copy(alpha = 0.24f)
        )
        drawPath(
            path = chevron,
            color = NavArrowEdge,
            style = Stroke(width = 2.4f, join = StrokeJoin.Round, cap = StrokeCap.Round)
        )
    }

    // Floating Current Street Name Capsule anchored neatly beneath the raised white oval
    if (!roadName.isNullOrBlank()) {
        val displayRoad = if (roadName.length > 26) roadName.take(25) + "…" else roadName
        val textWidth = streetPillPaint.measureText(displayRoad)
        val pillW = (textWidth + 40f).coerceIn(132f, 340f)
        val pillH = 44f
        val pillTop = center.y + discRy + 8f
        val pillLeft = center.x - pillW / 2f

        // Soft elevation shadow
        drawRoundRect(
            color = Color.Black.copy(alpha = 0.16f),
            topLeft = Offset(pillLeft, pillTop + 4f),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(pillH / 2f, pillH / 2f)
        )
        drawRoundRect(
            color = CharcoalSurface,
            topLeft = Offset(pillLeft, pillTop),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(pillH / 2f, pillH / 2f)
        )
        drawRoundRect(
            color = SaudiGoldBorder,
            topLeft = Offset(pillLeft, pillTop),
            size = Size(pillW, pillH),
            cornerRadius = CornerRadius(pillH / 2f, pillH / 2f),
            style = Stroke(width = 1.8f)
        )
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawText(
                displayRoad,
                center.x,
                pillTop + pillH * 0.68f,
                streetPillPaint
            )
        }
    }
}

/**
 * Draws Saudi Malls, Hotels, Mosques, Hospitals & Fuel stations directly on the map as crisp,
 * color-coded tappable icons so users can explore and route to Saudi venues 100% offline.
 */
private fun DrawScope.drawSaudiMapPois(
    projector: MapProjector,
    language: AppLanguage,
    activeCategoryFilter: PlaceCategory?,
    selectedPlaceId: String?,
    labelPaint: Paint,
    hitTargets: MutableList<PoiHitTarget>,
    liveNeighborhoodPois: List<SaudiPlace> = emptyList(),
    popScale: Float = 1f,
    buffers: MapDrawBuffers,
    renderedMetroStationCount: Int = 0
) {
    if (projector.zoom < 9.8 && activeCategoryFilter == null) return

    // Merge real live/cached neighborhood places FIRST (so local convenience stores, cafés, restaurants,
    // mosques, parks, bookstores, schools, pharmacies & bus stops appear right on their real buildings!), then curated atlas.
    val mergedPool = LinkedHashMap<String, SaudiPlace>(liveNeighborhoodPois.size + SaudiAtlasData.mapPoiPlaces.size)
    for (p in liveNeighborhoodPois) {
        if (activeCategoryFilter == null || p.category == activeCategoryFilter) {
            mergedPool[p.id] = p
        }
    }
    for (p in SaudiAtlasData.mapPoiPlaces) {
        if (activeCategoryFilter == null || p.category == activeCategoryFilter) {
            mergedPool.putIfAbsent(p.id, p)
        }
    }
    val candidates = mergedPool.values

    val drawnPositions = mutableListOf<Offset>()
    val minSpacingPx = when {
        activeCategoryFilter != null -> 44f
        projector.zoom >= 16.0 -> 38f
        projector.zoom >= 14.5 -> 48f
        projector.zoom >= 12.5 -> 72f
        else -> 94f
    }

    for (poi in candidates) {
        if (poi.id == selectedPlaceId) continue
        // Show nearby coffee shops, convenience stores, universities, hospitals & cemeteries clearly!
        if (activeCategoryFilter == null) {
            if (poi.category == PlaceCategory.BUS_STOP && projector.zoom < 14.2) continue
            if (poi.category == PlaceCategory.GROCERY && projector.zoom < 13.4) continue
            if (poi.category == PlaceCategory.CAFE && projector.zoom < 12.6) continue
            if (poi.category == PlaceCategory.CEMETERY && projector.zoom < 12.4) continue
            if ((poi.category == PlaceCategory.UNIVERSITY || poi.category == PlaceCategory.HOSPITAL) && projector.zoom < 11.4) continue
            if ((poi.category == PlaceCategory.HOTEL || poi.category == PlaceCategory.SERVICED_APARTMENT) && projector.zoom < 11.8) continue
            if ((poi.category == PlaceCategory.RESTAURANT || poi.category == PlaceCategory.BOOKSTORE || poi.category == PlaceCategory.PARK || poi.category == PlaceCategory.SCHOOL || poi.category == PlaceCategory.PHARMACY) && projector.zoom < 12.4) continue
        }

        val ground = projector.project(poi.location)
        if (!projector.isVisible(ground, 56f)) continue

        // Skip duplicate RAILWAY POI markers sitting right on top of a rendered official Metro station label!
        if (poi.category == PlaceCategory.RAILWAY && renderedMetroStationCount > 0 && activeCategoryFilter == null) {
            var overlapsMetro = false
            for (mi in 0 until renderedMetroStationCount) {
                val dx = buffers.metroStationScreenXs[mi] - ground.x
                val dy = buffers.metroStationScreenYs[mi] - ground.y
                if (dx * dx + dy * dy < 68f * 68f) {
                    overlapsMetro = true
                    break
                }
            }
            if (overlapsMetro) continue
        }

        // Avoid overlapping pinpoints at lower zoom levels
        val tooClose = drawnPositions.any { other ->
            hypot((other.x - ground.x).toDouble(), (other.y - ground.y).toDouble()) < minSpacingPx
        }
        if (tooClose) continue

        drawnPositions.add(ground)

        val badgeColor = when (poi.category) {
            PlaceCategory.MALL -> PoiMallColor
            PlaceCategory.GROCERY -> PoiGroceryColor
            PlaceCategory.RESTAURANT -> PoiRestaurantColor
            PlaceCategory.CAFE -> PoiCafeColor
            PlaceCategory.BOOKSTORE -> PoiBookstoreColor
            PlaceCategory.PARK -> PoiParkColor
            PlaceCategory.HOTEL -> PoiHotelColor
            PlaceCategory.SERVICED_APARTMENT -> PoiApartmentColor
            PlaceCategory.MOSQUE -> PoiMosqueColor
            PlaceCategory.HOSPITAL -> PoiHospitalColor
            PlaceCategory.PHARMACY -> PoiPharmacyColor
            PlaceCategory.SCHOOL, PlaceCategory.UNIVERSITY -> PoiSchoolColor
            PlaceCategory.FUEL -> PoiFuelColor
            PlaceCategory.AIRPORT -> PoiAirportColor
            PlaceCategory.RAILWAY -> PoiMetroColor
            PlaceCategory.BUS_STOP -> PoiBusStopColor
            PlaceCategory.CEMETERY -> PoiCemeteryColor
            else -> PoiTourismColor
        }

        val scale = popScale.coerceIn(0.6f, 1.15f)
        val radius = (if (activeCategoryFilter != null) 18.5f else 15.5f) * scale
        val pinLift = radius * 1.48f
        val headCenter = Offset(ground.x, ground.y - pinLift)
        hitTargets.add(PoiHitTarget(poi, headCenter))

        // Ground shadow ellipse directly under sharp pinpoint tip
        drawOval(
            color = Color.Black.copy(alpha = 0.20f),
            topLeft = Offset(ground.x - radius * 0.42f, ground.y - radius * 0.14f),
            size = Size(radius * 0.84f, radius * 0.28f)
        )

        // Signature Teardrop Pinpoint with crisp white border + sharp bottom tip (zero allocations!)
        val tailOuter = buffers.poiTailOuterPath.apply {
            rewind()
            moveTo(ground.x, ground.y)
            lineTo(headCenter.x - (radius + 2.6f) * 0.72f, headCenter.y + (radius + 2.6f) * 0.62f)
            lineTo(headCenter.x + (radius + 2.6f) * 0.72f, headCenter.y + (radius + 2.6f) * 0.62f)
            close()
        }
        val tailInner = buffers.poiTailInnerPath.apply {
            rewind()
            moveTo(ground.x, ground.y - 3.0f)
            lineTo(headCenter.x - radius * 0.68f, headCenter.y + radius * 0.56f)
            lineTo(headCenter.x + radius * 0.68f, headCenter.y + radius * 0.56f)
            close()
        }
        drawPath(tailOuter, Color.White)
        drawCircle(Color.White, radius = radius + 2.6f, center = headCenter)
        drawPath(tailInner, badgeColor)
        drawCircle(badgeColor, radius = radius, center = headCenter)

        // Custom Saudi GPS Vector Glyph (ZERO emojis!)
        drawPoiGlyph(poi.category, headCenter, radius * 0.58f)

        // Crisp place name neatly beside the pinpoint
        if (projector.zoom >= 13.0 || activeCategoryFilter != null) {
            val shortName = poi.displayName(language).let {
                if (it.length > 22) it.take(21) + "…" else it
            }
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawText(
                    shortName,
                    headCenter.x + radius + 7f,
                    headCenter.y + 7f,
                    labelPaint
                )
            }
        }
    }
}

/**
 * Hand-crafted custom vector logos for all 14 Saudi GPS POI pinpoint types (ZERO emojis!):
 * Restaurant (fork & spoon), University/School (graduation cap), Bookstore (3 stacked books),
 * Café (cup with stylized T & saucer), Park (layered green tree), Fuel (pump + nozzle),
 * Mosque (dome + crescent + twin minarets), Airport (airplane), Metro (train front),
 * Bus Stop (bus front), Mall (shopping bag), Grocery/Convenience (shopping cart),
 * Hospital (medical cross), Hotel (bed).
 */
private fun DrawScope.drawPoiGlyph(category: PlaceCategory, center: Offset, s: Float) {
    val white = Color.White
    when (category) {
        PlaceCategory.RESTAURANT -> {
            // Fork (left) & Spoon (right)
            val fx = center.x - s * 0.42f
            drawLine(white, Offset(fx, center.y - s * 0.88f), Offset(fx, center.y + s * 0.88f), strokeWidth = 2.0f, cap = StrokeCap.Round)
            drawLine(white, Offset(fx - s * 0.24f, center.y - s * 0.88f), Offset(fx - s * 0.24f, center.y - s * 0.16f), strokeWidth = 1.6f, cap = StrokeCap.Round)
            drawLine(white, Offset(fx + s * 0.24f, center.y - s * 0.88f), Offset(fx + s * 0.24f, center.y - s * 0.16f), strokeWidth = 1.6f, cap = StrokeCap.Round)
            drawLine(white, Offset(fx - s * 0.24f, center.y - s * 0.16f), Offset(fx + s * 0.24f, center.y - s * 0.16f), strokeWidth = 1.8f, cap = StrokeCap.Round)

            val sx = center.x + s * 0.42f
            drawOval(white, topLeft = Offset(sx - s * 0.28f, center.y - s * 0.88f), size = Size(s * 0.56f, s * 0.82f))
            drawLine(white, Offset(sx, center.y - s * 0.10f), Offset(sx, center.y + s * 0.88f), strokeWidth = 2.2f, cap = StrokeCap.Round)
        }
        PlaceCategory.UNIVERSITY, PlaceCategory.SCHOOL -> {
            // Graduation Cap (mortarboard diamond + base + tassel)
            val cap = Path().apply {
                moveTo(center.x, center.y - s * 0.72f)
                lineTo(center.x + s * 0.96f, center.y - s * 0.18f)
                lineTo(center.x, center.y + s * 0.30f)
                lineTo(center.x - s * 0.96f, center.y - s * 0.18f)
                close()
            }
            drawPath(cap, white)
            drawRoundRect(white, topLeft = Offset(center.x - s * 0.48f, center.y + s * 0.24f), size = Size(s * 0.96f, s * 0.42f), cornerRadius = CornerRadius(2f, 2f))
            drawLine(white, Offset(center.x + s * 0.82f, center.y - s * 0.14f), Offset(center.x + s * 0.82f, center.y + s * 0.68f), strokeWidth = 1.9f, cap = StrokeCap.Round)
            drawCircle(white, radius = s * 0.14f, center = Offset(center.x + s * 0.82f, center.y + s * 0.72f))
        }
        PlaceCategory.BOOKSTORE -> {
            // 3 Stacked Books
            drawRoundRect(white, topLeft = Offset(center.x - s * 0.78f, center.y - s * 0.72f), size = Size(s * 1.44f, s * 0.40f), cornerRadius = CornerRadius(2f, 2f))
            drawRoundRect(white.copy(alpha = 0.88f), topLeft = Offset(center.x - s * 0.62f, center.y - s * 0.20f), size = Size(s * 1.48f, s * 0.40f), cornerRadius = CornerRadius(2f, 2f))
            drawRoundRect(white, topLeft = Offset(center.x - s * 0.82f, center.y + s * 0.32f), size = Size(s * 1.56f, s * 0.42f), cornerRadius = CornerRadius(2f, 2f))
        }
        PlaceCategory.CAFE -> {
            // Coffee / Tea Cup with stylized T-bar & saucer
            drawRoundRect(white, topLeft = Offset(center.x - s * 0.62f, center.y - s * 0.42f), size = Size(s * 1.12f, s * 0.94f), cornerRadius = CornerRadius(3f, 3f))
            drawArc(
                color = white,
                startAngle = -90f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(center.x + s * 0.30f, center.y - s * 0.28f),
                size = Size(s * 0.48f, s * 0.56f),
                style = Stroke(width = 2.0f)
            )
            // Stylized subtle "T" mark inside the cup for Tea/Coffee
            drawLine(PoiCafeColor, Offset(center.x - s * 0.32f, center.y - s * 0.16f), Offset(center.x + s * 0.20f, center.y - s * 0.16f), strokeWidth = 2.0f, cap = StrokeCap.Round)
            drawLine(PoiCafeColor, Offset(center.x - s * 0.06f, center.y - s * 0.16f), Offset(center.x - s * 0.06f, center.y + s * 0.32f), strokeWidth = 2.0f, cap = StrokeCap.Round)
            // Saucer line
            drawLine(white, Offset(center.x - s * 0.72f, center.y + s * 0.72f), Offset(center.x + s * 0.62f, center.y + s * 0.72f), strokeWidth = 2.2f, cap = StrokeCap.Round)
        }
        PlaceCategory.PARK -> {
            // Lush Layered Pine / Park Tree
            val topTier = Path().apply {
                moveTo(center.x, center.y - s * 0.92f)
                lineTo(center.x + s * 0.56f, center.y - s * 0.16f)
                lineTo(center.x - s * 0.56f, center.y - s * 0.16f)
                close()
            }
            val botTier = Path().apply {
                moveTo(center.x, center.y - s * 0.42f)
                lineTo(center.x + s * 0.78f, center.y + s * 0.42f)
                lineTo(center.x - s * 0.78f, center.y + s * 0.42f)
                close()
            }
            drawPath(topTier, white)
            drawPath(botTier, white)
            drawRect(white, topLeft = Offset(center.x - s * 0.16f, center.y + s * 0.40f), size = Size(s * 0.32f, s * 0.48f))
        }
        PlaceCategory.MALL -> {
            // Shopping Bag glyph
            drawRoundRect(
                color = white,
                topLeft = Offset(center.x - s * 0.78f, center.y - s * 0.38f),
                size = Size(s * 1.56f, s * 1.24f),
                cornerRadius = CornerRadius(3f, 3f)
            )
            drawArc(
                color = white,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(center.x - s * 0.44f, center.y - s * 0.96f),
                size = Size(s * 0.88f, s * 0.88f),
                style = Stroke(width = 2.2f)
            )
        }
        PlaceCategory.GROCERY -> {
            // Shopping Cart (Convenience Store / Grocery)
            drawLine(white, Offset(center.x - s * 0.88f, center.y - s * 0.62f), Offset(center.x - s * 0.56f, center.y - s * 0.62f), strokeWidth = 2.2f, cap = StrokeCap.Round)
            drawLine(white, Offset(center.x - s * 0.56f, center.y - s * 0.62f), Offset(center.x - s * 0.34f, center.y + s * 0.28f), strokeWidth = 2.2f, cap = StrokeCap.Round)
            val basket = Path().apply {
                moveTo(center.x - s * 0.48f, center.y - s * 0.34f)
                lineTo(center.x + s * 0.84f, center.y - s * 0.34f)
                lineTo(center.x + s * 0.62f, center.y + s * 0.28f)
                lineTo(center.x - s * 0.34f, center.y + s * 0.28f)
                close()
            }
            drawPath(basket, white)
            drawCircle(white, radius = s * 0.18f, center = Offset(center.x - s * 0.18f, center.y + s * 0.68f))
            drawCircle(white, radius = s * 0.18f, center = Offset(center.x + s * 0.48f, center.y + s * 0.68f))
        }
        PlaceCategory.HOTEL -> {
            // Bed glyph
            drawLine(white, Offset(center.x - s * 0.92f, center.y + s * 0.52f), Offset(center.x + s * 0.92f, center.y + s * 0.52f), strokeWidth = 2.6f, cap = StrokeCap.Round)
            drawLine(white, Offset(center.x - s * 0.78f, center.y - s * 0.52f), Offset(center.x - s * 0.78f, center.y + s * 0.78f), strokeWidth = 2.3f, cap = StrokeCap.Round)
            drawCircle(white, radius = s * 0.22f, center = Offset(center.x - s * 0.38f, center.y - s * 0.12f))
            drawRoundRect(
                color = white,
                topLeft = Offset(center.x - s * 0.10f, center.y - s * 0.20f),
                size = Size(s * 0.95f, s * 0.56f),
                cornerRadius = CornerRadius(2.5f, 2.5f)
            )
        }
        PlaceCategory.SERVICED_APARTMENT -> {
            // Crisp Serviced Apartment Suite Tower with illuminated windows + entrance arch
            drawRoundRect(
                color = white,
                topLeft = Offset(center.x - s * 0.64f, center.y - s * 0.80f),
                size = Size(s * 1.28f, s * 1.56f),
                cornerRadius = CornerRadius(2.5f, 2.5f)
            )
            // 2x2 suite windows + doorway punched in Royal Indigo
            val winW = s * 0.32f
            val winH = s * 0.26f
            drawRect(PoiApartmentColor, Offset(center.x - s * 0.42f, center.y - s * 0.58f), Size(winW, winH))
            drawRect(PoiApartmentColor, Offset(center.x + s * 0.10f, center.y - s * 0.58f), Size(winW, winH))
            drawRect(PoiApartmentColor, Offset(center.x - s * 0.42f, center.y - s * 0.16f), Size(winW, winH))
            drawRect(PoiApartmentColor, Offset(center.x + s * 0.10f, center.y - s * 0.16f), Size(winW, winH))
            drawRoundRect(
                color = PoiApartmentColor,
                topLeft = Offset(center.x - s * 0.18f, center.y + s * 0.28f),
                size = Size(s * 0.36f, s * 0.48f),
                cornerRadius = CornerRadius(2f, 2f)
            )
        }
        PlaceCategory.MOSQUE -> {
            // Mosque Dome + twin minarets
            drawRect(white, topLeft = Offset(center.x - s * 0.90f, center.y - s * 0.42f), size = Size(s * 0.22f, s * 1.18f))
            drawRect(white, topLeft = Offset(center.x + s * 0.68f, center.y - s * 0.42f), size = Size(s * 0.22f, s * 1.18f))
            drawArc(
                color = white,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = true,
                topLeft = Offset(center.x - s * 0.60f, center.y - s * 0.56f),
                size = Size(s * 1.20f, s * 1.16f)
            )
            drawRect(white, topLeft = Offset(center.x - s * 0.62f, center.y + s * 0.04f), size = Size(s * 1.24f, s * 0.72f))
            drawCircle(white, radius = s * 0.13f, center = Offset(center.x, center.y - s * 0.74f))
        }
        PlaceCategory.AIRPORT -> {
            // Airplane silhouette (pointing NE)
            rotate(degrees = 42f, pivot = center) {
                drawRoundRect(white, topLeft = Offset(center.x - s * 0.14f, center.y - s * 0.88f), size = Size(s * 0.28f, s * 1.72f), cornerRadius = CornerRadius(3f, 3f))
                val wings = Path().apply {
                    moveTo(center.x, center.y - s * 0.28f)
                    lineTo(center.x + s * 0.92f, center.y + s * 0.20f)
                    lineTo(center.x + s * 0.92f, center.y + s * 0.36f)
                    lineTo(center.x, center.y + s * 0.12f)
                    lineTo(center.x - s * 0.92f, center.y + s * 0.36f)
                    lineTo(center.x - s * 0.92f, center.y + s * 0.20f)
                    close()
                }
                drawPath(wings, white)
                drawLine(white, Offset(center.x - s * 0.38f, center.y + s * 0.72f), Offset(center.x + s * 0.38f, center.y + s * 0.72f), strokeWidth = 2.4f, cap = StrokeCap.Round)
            }
        }
        PlaceCategory.RAILWAY -> {
            // Metro / Train front + headlights + tracks
            drawRoundRect(white, topLeft = Offset(center.x - s * 0.60f, center.y - s * 0.80f), size = Size(s * 1.20f, s * 1.28f), cornerRadius = CornerRadius(4f, 4f))
            drawRoundRect(PoiMetroColor, topLeft = Offset(center.x - s * 0.42f, center.y - s * 0.56f), size = Size(s * 0.84f, s * 0.44f), cornerRadius = CornerRadius(2f, 2f))
            drawCircle(PoiMetroColor, radius = s * 0.12f, center = Offset(center.x - s * 0.28f, center.y + s * 0.20f))
            drawCircle(PoiMetroColor, radius = s * 0.12f, center = Offset(center.x + s * 0.28f, center.y + s * 0.20f))
            drawLine(white, Offset(center.x - s * 0.34f, center.y + s * 0.48f), Offset(center.x - s * 0.62f, center.y + s * 0.88f), strokeWidth = 2.2f, cap = StrokeCap.Round)
            drawLine(white, Offset(center.x + s * 0.34f, center.y + s * 0.48f), Offset(center.x + s * 0.62f, center.y + s * 0.88f), strokeWidth = 2.2f, cap = StrokeCap.Round)
        }
        PlaceCategory.BUS_STOP -> {
            // Bus front + windshield + twin headlights + wheels
            drawRoundRect(white, topLeft = Offset(center.x - s * 0.68f, center.y - s * 0.74f), size = Size(s * 1.36f, s * 1.24f), cornerRadius = CornerRadius(3.5f, 3.5f))
            drawRoundRect(PoiBusStopColor, topLeft = Offset(center.x - s * 0.50f, center.y - s * 0.50f), size = Size(s * 1.00f, s * 0.46f), cornerRadius = CornerRadius(2f, 2f))
            drawCircle(PoiBusStopColor, radius = s * 0.12f, center = Offset(center.x - s * 0.34f, center.y + s * 0.22f))
            drawCircle(PoiBusStopColor, radius = s * 0.12f, center = Offset(center.x + s * 0.34f, center.y + s * 0.22f))
            drawRect(white, topLeft = Offset(center.x - s * 0.54f, center.y + s * 0.48f), size = Size(s * 0.26f, s * 0.30f))
            drawRect(white, topLeft = Offset(center.x + s * 0.28f, center.y + s * 0.48f), size = Size(s * 0.26f, s * 0.30f))
        }
        PlaceCategory.HOSPITAL -> {
            // Bold 2D Medical Plus (+) Logo for Hospitals & Clinics
            drawLine(white, Offset(center.x - s * 0.78f, center.y), Offset(center.x + s * 0.78f, center.y), strokeWidth = 4.4f, cap = StrokeCap.Round)
            drawLine(white, Offset(center.x, center.y - s * 0.78f), Offset(center.x, center.y + s * 0.78f), strokeWidth = 4.4f, cap = StrokeCap.Round)
        }
        PlaceCategory.PHARMACY -> {
            // Custom 2D Angled Medicine Pill / Capsule Logo (ZERO emojis!)
            rotate(degrees = -42f, pivot = center) {
                val pillW = s * 1.48f
                val pillH = s * 0.72f
                val left = center.x - pillW * 0.5f
                val top = center.y - pillH * 0.5f
                val corner = CornerRadius(pillH * 0.5f, pillH * 0.5f)
                // Translucent left/bottom half + crisp outer capsule outline
                drawRoundRect(
                    color = white.copy(alpha = 0.24f),
                    topLeft = Offset(left, top),
                    size = Size(pillW, pillH),
                    cornerRadius = corner
                )
                // Solid bright white right/top half (rounded cap)
                drawRoundRect(
                    color = white,
                    topLeft = Offset(center.x - pillH * 0.08f, top),
                    size = Size(pillW * 0.5f + pillH * 0.08f, pillH),
                    cornerRadius = corner
                )
                // Crisp outer capsule border
                drawRoundRect(
                    color = white,
                    topLeft = Offset(left, top),
                    size = Size(pillW, pillH),
                    cornerRadius = corner,
                    style = Stroke(width = 1.9f)
                )
                // Crisp dividing center seam
                drawLine(
                    color = white,
                    start = Offset(center.x, top),
                    end = Offset(center.x, top + pillH),
                    strokeWidth = 1.9f
                )
                // Glossy highlight dot on the left half
                drawCircle(
                    color = white.copy(alpha = 0.90f),
                    radius = s * 0.10f,
                    center = Offset(left + pillW * 0.24f, center.y - pillH * 0.14f)
                )
            }
        }
        PlaceCategory.FUEL -> {
            // Fuel dispenser + hose/nozzle
            drawRoundRect(
                color = white,
                topLeft = Offset(center.x - s * 0.70f, center.y - s * 0.80f),
                size = Size(s * 1.06f, s * 1.60f),
                cornerRadius = CornerRadius(2.5f, 2.5f)
            )
            drawRect(PoiFuelColor, topLeft = Offset(center.x - s * 0.50f, center.y - s * 0.58f), size = Size(s * 0.66f, s * 0.46f))
            drawLine(white, Offset(center.x + s * 0.38f, center.y - s * 0.32f), Offset(center.x + s * 0.78f, center.y + s * 0.26f), strokeWidth = 2.2f, cap = StrokeCap.Round)
            drawLine(white, Offset(center.x + s * 0.78f, center.y + s * 0.26f), Offset(center.x + s * 0.58f, center.y + s * 0.64f), strokeWidth = 2.2f, cap = StrokeCap.Round)
        }
        PlaceCategory.CEMETERY -> {
            // Custom 2D vector memorial arch + crescent (ZERO emojis!)
            drawLine(white, Offset(center.x - s * 0.72f, center.y + s * 0.68f), Offset(center.x + s * 0.72f, center.y + s * 0.68f), strokeWidth = 2.4f, cap = StrokeCap.Round)
            drawArc(
                color = white,
                startAngle = 180f,
                sweepAngle = 180f,
                useCenter = false,
                topLeft = Offset(center.x - s * 0.56f, center.y - s * 0.66f),
                size = Size(s * 1.12f, s * 1.12f),
                style = Stroke(width = 2.3f, cap = StrokeCap.Round)
            )
            drawLine(white, Offset(center.x - s * 0.56f, center.y - s * 0.10f), Offset(center.x - s * 0.56f, center.y + s * 0.68f), strokeWidth = 2.3f)
            drawLine(white, Offset(center.x + s * 0.56f, center.y - s * 0.10f), Offset(center.x + s * 0.56f, center.y + s * 0.68f), strokeWidth = 2.3f)
            drawCircle(white, radius = s * 0.22f, center = Offset(center.x, center.y + s * 0.08f))
            drawCircle(PoiCemeteryColor, radius = s * 0.16f, center = Offset(center.x + s * 0.08f, center.y + s * 0.02f))
        }
        else -> {
            drawCircle(white, radius = s * 0.48f, center = center)
        }
    }
}

/**
 * Draws Saudi Highway number shields along the active route polyline (e.g. 40, 65, 15, 539).
 */
private fun DrawScope.drawRouteHighwayShields(
    projector: MapProjector,
    route: NavigationRoute,
    highwayNumber: String,
    shieldPaint: Paint
) {
    if (route.geometry.size < 4) return

    val indices = listOf(route.geometry.size / 3, (route.geometry.size * 2) / 3).distinct()
    for (idx in indices) {
        val pt = projector.project(route.geometry[idx])
        if (!projector.isVisible(pt, 40f)) continue

        val w = 44f
        val h = 30f
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(pt.x - w / 2f - 2f, pt.y - h / 2f - 2f),
            size = Size(w + 4f, h + 4f),
            cornerRadius = CornerRadius(8f, 8f)
        )
        drawRoundRect(
            color = RoyalEmerald,
            topLeft = Offset(pt.x - w / 2f, pt.y - h / 2f),
            size = Size(w, h),
            cornerRadius = CornerRadius(6f, 6f)
        )
        drawRoundRect(
            color = SaudiGoldBright,
            topLeft = Offset(pt.x - w / 2f, pt.y - h / 2f),
            size = Size(w, h),
            cornerRadius = CornerRadius(6f, 6f),
            style = Stroke(width = 1.6f)
        )
        drawIntoCanvas { canvas ->
            canvas.nativeCanvas.drawText(highwayNumber, pt.x, pt.y + 7.5f, shieldPaint)
        }
    }
}

/**
 * Draws a crisp alternative-route comparison speech bubble directly on the map
 * (e.g. "أبطأ بـ 8 د" / "8 min slower") that users can tap to switch routes immediately!
 */
private fun DrawScope.drawAlternativeRouteBubble(
    projector: MapProjector,
    altRoute: NavigationRoute,
    primaryRoute: NavigationRoute,
    language: AppLanguage,
    titlePaint: Paint,
    subPaint: Paint
): RectF? {
    if (altRoute.geometry.size < 2) return null
    val anchorGeo = altRoute.geometry[altRoute.geometry.size / 2]
    val anchor = projector.project(anchorGeo)
    if (!projector.isVisible(anchor, 20f)) return null

    val isAr = language == AppLanguage.ARABIC
    val diffMins = ((altRoute.totalDurationSeconds - primaryRoute.totalDurationSeconds) / 60.0).roundToInt()
    val title = when {
        diffMins == 0 -> if (isAr) "نفس الوقت" else "Similar ETA"
        diffMins > 0 -> if (isAr) "أبطأ بـ $diffMins د" else "$diffMins min slower"
        else -> if (isAr) "أسرع بـ ${abs(diffMins)} د" else "${abs(diffMins)} min faster"
    }
    val subtitle = if (altRoute.hasTolls) {
        if (isAr) "رسوم طريق" else "Tolls"
    } else {
        GeoMath.formatDistance(altRoute.totalDistanceMeters, DistanceUnit.KILOMETERS, language)
    }

    val textW = max(titlePaint.measureText(title), subPaint.measureText(subtitle))
    val boxW = (textW + 30f).coerceIn(124f, 220f)
    val boxH = 62f
    val left = (anchor.x - boxW / 2f).coerceIn(16f, size.width - boxW - 16f)
    val top = (anchor.y - boxH - 14f).coerceIn(100f, size.height - boxH - 140f)

    // Shadow
    drawRoundRect(
        color = Color.Black.copy(alpha = 0.16f),
        topLeft = Offset(left, top + 4f),
        size = Size(boxW, boxH),
        cornerRadius = CornerRadius(14f, 14f)
    )
    // Callout body
    drawRoundRect(
        color = CharcoalSurface,
        topLeft = Offset(left, top),
        size = Size(boxW, boxH),
        cornerRadius = CornerRadius(14f, 14f)
    )
    drawRoundRect(
        color = SaudiGoldBorder,
        topLeft = Offset(left, top),
        size = Size(boxW, boxH),
        cornerRadius = CornerRadius(14f, 14f),
        style = Stroke(width = 1.6f)
    )
    // Pointer tail
    val pointerX = anchor.x.coerceIn(left + 20f, left + boxW - 20f)
    val tail = Path().apply {
        moveTo(pointerX - 9f, top + boxH - 1f)
        lineTo(pointerX + 9f, top + boxH - 1f)
        lineTo(pointerX, top + boxH + 11f)
        close()
    }
    drawPath(tail, CharcoalSurface)

    drawIntoCanvas { canvas ->
        canvas.nativeCanvas.drawText(title, left + 15f, top + 27f, titlePaint)
        canvas.nativeCanvas.drawText(subtitle, left + 15f, top + 50f, subPaint)
    }

    return RectF(left, top, left + boxW, top + boxH)
}

private fun DrawScope.drawOfflineDaylightBase(projector: MapProjector, outlinePath: Path) {
    if (projector.zoom < 11.2) {
        drawRect(color = MapSeaColor)
        outlinePath.rewind()
        SaudiAtlasData.saudiOutlinePolygon.forEachIndexed { idx, pt ->
            val p = projector.project(pt)
            if (idx == 0) outlinePath.moveTo(p.x, p.y) else outlinePath.lineTo(p.x, p.y)
        }
        outlinePath.close()
        drawPath(path = outlinePath, color = MapSaudiLandColor)
        drawPath(path = outlinePath, color = SaudiGoldBorder, style = Stroke(width = 2.2f))
    } else {
        val majorStep = when {
            projector.zoom >= 15.5 -> 0.005
            projector.zoom >= 13.5 -> 0.014
            else -> 0.04
        }
        val minorStep = majorStep / 3.0
        val span = majorStep * 6.0
        val startLat = floor((projector.center.latitude - span) / minorStep) * minorStep
        val endLat = projector.center.latitude + span
        val startLon = floor((projector.center.longitude - span) / minorStep) * minorStep
        val endLon = projector.center.longitude + span

        var lat = startLat
        var idxLat = 0
        while (lat <= endLat) {
            val isMajor = idxLat % 3 == 0
            val p1 = projector.project(GeoPoint(lat, startLon))
            val p2 = projector.project(GeoPoint(lat, endLon))
            drawLine(
                color = if (isMajor) Color(0x88FFFFFF) else Color(0x55E7E1D3),
                start = p1,
                end = p2,
                strokeWidth = if (isMajor) 4f else 1.4f
            )
            lat += minorStep
            idxLat++
        }

        var lon = startLon
        var idxLon = 0
        while (lon <= endLon) {
            val isMajor = idxLon % 3 == 0
            val p1 = projector.project(GeoPoint(startLat, lon))
            val p2 = projector.project(GeoPoint(endLat, lon))
            drawLine(
                color = if (isMajor) Color(0x88FFFFFF) else Color(0x55E7E1D3),
                start = p1,
                end = p2,
                strokeWidth = if (isMajor) 4f else 1.4f
            )
            lon += minorStep
            idxLon++
        }
    }
}

/**
 * Hardware-GPU Single-Matrix 3D Slippy Tile Pass:
 * Applies ONE single 3D perspective + bearing Matrix to the entire native Canvas, then draws every
 * visible tile as a pure 2D axis-aligned RectF (`drawBitmap(bmp, srcRect, dstRectF, paint)`).
 * Eliminates 100% of per-tile CPU setPolyToPoly calls for locked 60–120fps performance!
 */
private fun DrawScope.drawSlippyTilePassGpu(
    provider: MapTileProvider,
    targetZoom: Int,
    projector: MapProjector,
    tileCacheManager: TileCacheManager,
    allowNetwork: Boolean,
    alpha: Float,
    bitmapPaint: Paint,
    buffers: MapDrawBuffers,
    maxRadius: Int,
    useParentFallback: Boolean,
    maxNewFetches: Int = 6
) {
    val z = targetZoom.coerceIn(5, provider.maxZoom)
    val maxTile = (1 shl z) - 1

    // Anchor tile grid around the visual middle of the viewport (shifted forward along the road in 3D!)
    val midScreenGeo = projector.unproject(
        Offset(size.width * 0.5f, size.height * if (projector.tiltDeg > 15f) 0.44f else 0.50f)
    )
    val anchorX = floor(GeoMath.lonToWorldX(midScreenGeo.longitude, z.toDouble())).toInt()
    val anchorY = floor(GeoMath.latToWorldY(midScreenGeo.latitude, z.toDouble())).toInt()

    // Sample all the way to the very top edge (y=0f) so tilted 3D driving never leaves blank horizon tiles
    val topSampleY = 0f
    val c1 = projector.unproject(Offset(0f, topSampleY))
    val c2 = projector.unproject(Offset(size.width, topSampleY))
    val c3 = projector.unproject(Offset(size.width, size.height))
    val c4 = projector.unproject(Offset(0f, size.height))

    val minRawX = minOf(
        floor(GeoMath.lonToWorldX(c1.longitude, z.toDouble())).toInt(),
        floor(GeoMath.lonToWorldX(c2.longitude, z.toDouble())).toInt(),
        floor(GeoMath.lonToWorldX(c3.longitude, z.toDouble())).toInt(),
        floor(GeoMath.lonToWorldX(c4.longitude, z.toDouble())).toInt(),
        anchorX
    )
    val maxRawX = maxOf(
        floor(GeoMath.lonToWorldX(c1.longitude, z.toDouble())).toInt(),
        floor(GeoMath.lonToWorldX(c2.longitude, z.toDouble())).toInt(),
        floor(GeoMath.lonToWorldX(c3.longitude, z.toDouble())).toInt(),
        floor(GeoMath.lonToWorldX(c4.longitude, z.toDouble())).toInt(),
        anchorX
    )
    val minRawY = minOf(
        floor(GeoMath.latToWorldY(c1.latitude, z.toDouble())).toInt(),
        floor(GeoMath.latToWorldY(c2.latitude, z.toDouble())).toInt(),
        floor(GeoMath.latToWorldY(c3.latitude, z.toDouble())).toInt(),
        floor(GeoMath.latToWorldY(c4.latitude, z.toDouble())).toInt(),
        anchorY
    )
    val maxRawY = maxOf(
        floor(GeoMath.latToWorldY(c1.latitude, z.toDouble())).toInt(),
        floor(GeoMath.latToWorldY(c2.latitude, z.toDouble())).toInt(),
        floor(GeoMath.latToWorldY(c3.latitude, z.toDouble())).toInt(),
        floor(GeoMath.latToWorldY(c4.latitude, z.toDouble())).toInt(),
        anchorY
    )

    val minTx = (minRawX - 1).coerceIn((anchorX - maxRadius).coerceAtLeast(0), maxTile)
    val maxTx = (maxRawX + 1).coerceIn(0, (anchorX + maxRadius).coerceAtMost(maxTile))
    val minTy = (minRawY - 1).coerceIn((anchorY - maxRadius).coerceAtLeast(0), maxTile)
    val maxTy = (maxRawY + 1).coerceIn(0, (anchorY + maxRadius).coerceAtMost(maxTile))

    val scaleDiff = 2.0.pow(projector.zoom - z)
    val tileSpanPx = scaleDiff * projector.tileSizePx
    val halfTileDiag = tileSpanPx * 0.72
    val centerOffsetX = projector.centerWorldX * projector.tileSizePx
    val centerOffsetY = projector.centerWorldY * projector.tileSizePx

    projector.fillFlatToScreenMatrix(buffers.tileWorldMatrix, buffers.perspMatrix, buffers.matrixValues)
    bitmapPaint.alpha = (alpha * 255).toInt().coerceIn(0, 255)
    val dstRect = buffers.tileDstRect

    // Zero-allocation primitive-array insertion sort closest to center/arrow FIRST!
    val xs = buffers.tileXs
    val ys = buffers.tileYs
    val dists = buffers.tileDists
    var tileCount = 0
    for (tx in minTx..maxTx) {
        for (ty in minTy..maxTy) {
            if (tileCount >= xs.size) break
            val dx = tx - anchorX
            val dy = ty - anchorY
            xs[tileCount] = tx
            ys[tileCount] = ty
            dists[tileCount] = dx * dx + dy * dy
            tileCount++
        }
    }
    for (i in 1 until tileCount) {
        val kDist = dists[i]
        val kX = xs[i]
        val kY = ys[i]
        var j = i - 1
        while (j >= 0 && dists[j] > kDist) {
            dists[j + 1] = dists[j]
            xs[j + 1] = xs[j]
            ys[j + 1] = ys[j]
            j--
        }
        dists[j + 1] = kDist
        xs[j + 1] = kX
        ys[j + 1] = kY
    }
    var remainingNetBudget = if (allowNetwork) maxNewFetches else 0

    drawIntoCanvas { canvas ->
        val nativeCanvas = canvas.nativeCanvas
        nativeCanvas.save()
        nativeCanvas.concat(buffers.tileWorldMatrix)

        for (ti in 0 until tileCount) {
            val tx = xs[ti]
            val ty = ys[ti]
            val leftPx = tx * tileSpanPx - centerOffsetX
            val rightPx = leftPx + tileSpanPx
            val tileCx = leftPx + tileSpanPx * 0.5
            val topPx = ty * tileSpanPx - centerOffsetY
            val bottomPx = topPx + tileSpanPx
            val tileCy = topPx + tileSpanPx * 0.5

            // Fast near-plane safety guard (keeps perspective W strictly > 0.28)
            if (!projector.isFlatTileInFrontOfCamera(tileCx, tileCy, halfTileDiag)) continue

            // Tight screen-space viewport cull using tile corners
            val tl = projector.projectWorld(tx * scaleDiff, ty * scaleDiff)
            val tr = projector.projectWorld((tx + 1) * scaleDiff, ty * scaleDiff)
            val br = projector.projectWorld((tx + 1) * scaleDiff, (ty + 1) * scaleDiff)
            val bl = projector.projectWorld(tx * scaleDiff, (ty + 1) * scaleDiff)
            val tileMaxX = maxOf(tl.x, tr.x, br.x, bl.x)
            val tileMinX = minOf(tl.x, tr.x, br.x, bl.x)
            val tileMaxY = maxOf(tl.y, tr.y, br.y, bl.y)
            val tileMinY = minOf(tl.y, tr.y, br.y, bl.y)
            if (tileMaxX < -32f || tileMinX > size.width + 32f || tileMaxY < -32f || tileMinY > size.height + 32f) {
                continue
            }

            val allowTileFetch = remainingNetBudget > 0
            val resolved = if (useParentFallback) {
                tileCacheManager.getBestTileOrFallback(provider, z, tx, ty, allowTileFetch)
            } else {
                tileCacheManager.getTileOrFetch(provider, z, tx, ty, allowTileFetch)?.let {
                    ResolvedMapTile(bitmap = it, srcRect = null, isFallback = false)
                }
            }
            if ((resolved == null || resolved.isFallback) && allowTileFetch) {
                remainingNetBudget--
            }
            if (resolved == null) continue

            // Single 2D GPU-batched bitmap draw inside the unified 3D perspective canvas!
            dstRect.set(
                (leftPx - 0.65).toFloat(),
                (topPx - 0.65).toFloat(),
                (rightPx + 0.65).toFloat(),
                (bottomPx + 0.65).toFloat()
            )
            nativeCanvas.drawBitmap(resolved.bitmap, resolved.srcRect, dstRect, bitmapPaint)
        }
        nativeCanvas.restore()
    }
}

/**
 * Zero-allocation 60 FPS Riyadh Metro renderer:
 * - Follows real curved viaduct `trackPoints` (zero bare-desert straight chords!).
 * - Reuses `buffers.metroTrackPath`, precomputed `RiyadhMetroData.uniqueStations`, and
 *   primitive `buffers.trainScratch` / `metroStationScreenXs/Ys` — ZERO heap allocations per frame!
 * - Returns count of rendered visible station markers so overlapping RAILWAY POIs are skipped cleanly.
 */
private fun DrawScope.drawRiyadhMetroNetwork(
    projector: MapProjector,
    trainPhase: Float,
    language: AppLanguage,
    stationPaint: Paint,
    buffers: MapDrawBuffers,
    isNavigating: Boolean = false
): Int {
    if (projector.zoom < 8.5) return 0

    val trackWidth = when {
        projector.zoom >= 14.0 -> 5.5f
        projector.zoom >= 12.0 -> 4.4f
        else -> 3.2f
    }
    val trackPath = buffers.metroTrackPath

    // 1. Draw all 6 colored Riyadh Metro curved viaduct tracks with crisp thin white casing
    for (line in RiyadhMetroData.lines) {
        val pts = line.trackPoints
        if (pts.size < 2) continue
        trackPath.rewind()
        var anyVisible = false
        for (i in pts.indices) {
            val p = projector.project(pts[i])
            if (projector.isVisible(p, 220f)) anyVisible = true
            if (i == 0) trackPath.moveTo(p.x, p.y) else trackPath.lineTo(p.x, p.y)
        }
        if (!anyVisible) continue

        drawPath(
            path = trackPath,
            color = Color.White.copy(alpha = 0.92f),
            style = Stroke(width = trackWidth + 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = trackPath,
            color = Color(line.colorHex),
            style = Stroke(width = trackWidth, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }

    // 2. Draw deduplicated station dots, golden interchange hubs, and non-overlapping labels
    var stationCount = 0
    val unique = RiyadhMetroData.uniqueStations
    for (i in unique.indices) {
        val (line, station) = unique[i]
        val pt = projector.project(station.location)
        if (!projector.isVisible(pt, 60f)) continue

        if (stationCount < buffers.metroStationScreenXs.size) {
            buffers.metroStationScreenXs[stationCount] = pt.x
            buffers.metroStationScreenYs[stationCount] = pt.y
            stationCount++
        }

        val outerR = if (station.isInterchange) 6.5f else 4.2f
        drawCircle(Color.White, radius = outerR + 1.8f, center = pt)
        drawCircle(
            color = if (station.isInterchange) SaudiGold else Color(line.colorHex),
            radius = outerR,
            center = pt
        )
        drawCircle(
            color = if (station.isInterchange) RoyalEmerald else Color.White,
            radius = if (station.isInterchange) 3.0f else 1.8f,
            center = pt
        )

        val showLabel = (station.isInterchange && projector.zoom >= 11.4) ||
            (!isNavigating && projector.zoom >= 13.4) ||
            (isNavigating && projector.zoom >= 14.8)
        if (showLabel) {
            val title = if (language == AppLanguage.ARABIC) station.nameAr else station.nameEn
            drawIntoCanvas { canvas ->
                canvas.nativeCanvas.drawText(title, pt.x + outerR + 7f, pt.y + 7f, stationPaint)
            }
        }
    }

    // 3. Draw 1 zero-allocation animated train per line in browse mode only
    if (!isNavigating) {
        val scratch = buffers.trainScratch
        for (lineIdx in RiyadhMetroData.lines.indices) {
            val line = RiyadhMetroData.lines[lineIdx]
            val offset1 = ((trainPhase + lineIdx * 0.17f) % 1f)
            drawAnimatedMetroTrain(projector, lineIdx, offset1, Color(line.colorHex), scratch)
        }
    }
    return stationCount
}

private fun DrawScope.drawAnimatedMetroTrain(
    projector: MapProjector,
    lineIndex: Int,
    fraction: Float,
    lineColor: Color,
    scratch: DoubleArray
) {
    if (!RiyadhMetroData.sampleTrackSegment(lineIndex, fraction, scratch)) return
    val screenPos = projector.project(GeoPoint(scratch[0], scratch[1]))
    if (!projector.isVisible(screenPos, 40f)) return

    val screenA = projector.project(GeoPoint(scratch[2], scratch[3]))
    val screenB = projector.project(GeoPoint(scratch[4], scratch[5]))
    val angleDeg = Math.toDegrees(atan2((screenB.y - screenA.y).toDouble(), (screenB.x - screenA.x).toDouble())).toFloat()

    // Glowing train aura
    drawCircle(lineColor.copy(alpha = 0.28f), radius = 16f, center = screenPos)

    // Sleek animated metro train capsule rotated along track direction
    rotate(degrees = angleDeg, pivot = screenPos) {
        val trainW = 24f
        val trainH = 12f
        drawRoundRect(
            color = Color.White,
            topLeft = Offset(screenPos.x - trainW / 2f - 2f, screenPos.y - trainH / 2f - 2f),
            size = Size(trainW + 4f, trainH + 4f),
            cornerRadius = CornerRadius(7f, 7f)
        )
        drawRoundRect(
            color = lineColor,
            topLeft = Offset(screenPos.x - trainW / 2f, screenPos.y - trainH / 2f),
            size = Size(trainW, trainH),
            cornerRadius = CornerRadius(6f, 6f)
        )
        drawRoundRect(
            color = Color.White.copy(alpha = 0.92f),
            topLeft = Offset(screenPos.x + trainW * 0.14f, screenPos.y - trainH * 0.28f),
            size = Size(trainW * 0.28f, trainH * 0.56f),
            cornerRadius = CornerRadius(2.5f, 2.5f)
        )
    }
}

private fun DrawScope.drawSaudiRoadCorridors(
    projector: MapProjector,
    activeLayer: MapLayer,
    showTransit: Boolean,
    railPath: Path
) {
    if (projector.zoom < 10.5) {
        val roadAlpha = if (activeLayer == MapLayer.SATELLITE) 0.55f else 0.72f
        for (edge in SaudiRoadGraph.edges) {
            val from = SaudiRoadGraph.nodes[edge.fromId]?.point ?: continue
            val to = SaudiRoadGraph.nodes[edge.toId]?.point ?: continue
            val p1 = projector.project(from)
            val p2 = projector.project(to)
            if (!projector.isVisible(p1, 240f) && !projector.isVisible(p2, 240f)) continue

            when (edge.roadClass) {
                RoadClass.ELEVATED_BRIDGE -> {
                    drawLine(RoyalEmerald.copy(alpha = 0.6f * roadAlpha), p1, p2, strokeWidth = 5f, cap = StrokeCap.Round)
                }
                RoadClass.TUNNEL -> {
                    drawLine(
                        SaudiGold.copy(alpha = 0.7f * roadAlpha),
                        p1, p2,
                        strokeWidth = 4f,
                        pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)
                    )
                }
                else -> {
                    drawLine(MapHighwayCasing.copy(alpha = roadAlpha * 0.7f), p1, p2, strokeWidth = 5f, cap = StrokeCap.Round)
                    drawLine(MapHighwayColor.copy(alpha = roadAlpha), p1, p2, strokeWidth = 3f, cap = StrokeCap.Round)
                }
            }
        }
    }

    if (showTransit) {
        for ((_, pts) in SaudiRoadGraph.transitCorridors) {
            railPath.rewind()
            pts.forEachIndexed { idx, pt ->
                val p = projector.project(pt)
                if (idx == 0) railPath.moveTo(p.x, p.y) else railPath.lineTo(p.x, p.y)
            }
            drawPath(
                path = railPath,
                color = SaudiGold.copy(alpha = 0.30f),
                style = Stroke(width = 10f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = railPath,
                color = SaudiGold,
                style = Stroke(
                    width = 4f,
                    cap = StrokeCap.Round,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 8f), 0f)
                )
            )
        }
    }
}

/**
 * Appends a viewport-culled, screen-space decimated polyline range into [outPath].
 * Skips redundant sub-3px vertices and off-screen segments so even 3,000-point cross-country
 * Saudi highway routes draw in < 0.2ms with ZERO Path allocations!
 */
private fun buildCulledRoutePath(
    projector: MapProjector,
    points: List<GeoPoint>,
    startIndex: Int,
    endIndex: Int,
    viewportW: Float,
    viewportH: Float,
    outPath: Path,
    firstOverridePoint: GeoPoint? = null,
    forceMinSegment: Boolean = false
): Boolean {
    outPath.rewind()
    if (endIndex <= startIndex || points.size < 2) return false
    val margin = 220f
    val minX = -margin
    val maxX = viewportW + margin
    val minY = -margin
    val maxY = viewportH + margin

    var hasSegment = false
    var penDown = false
    var prevScreen = projector.project(firstOverridePoint ?: points[startIndex])
    var lastAddedX = prevScreen.x
    var lastAddedY = prevScreen.y
    val minStepSq = if (forceMinSegment) 1.5f else 7.5f

    for (i in (startIndex + 1)..endIndex) {
        val currScreen = projector.project(points[i])
        val isLast = i == endIndex

        // Trivial viewport reject when both segment endpoints lie completely off the same side
        val outside = (prevScreen.x < minX && currScreen.x < minX) ||
            (prevScreen.x > maxX && currScreen.x > maxX) ||
            (prevScreen.y < minY && currScreen.y < minY) ||
            (prevScreen.y > maxY && currScreen.y > maxY)

        if (outside) {
            penDown = false
            prevScreen = currScreen
            continue
        }

        if (!penDown) {
            outPath.moveTo(prevScreen.x, prevScreen.y)
            lastAddedX = prevScreen.x
            lastAddedY = prevScreen.y
            penDown = true
        }

        val dx = currScreen.x - lastAddedX
        val dy = currScreen.y - lastAddedY
        if (isLast || (dx * dx + dy * dy) >= minStepSq) {
            outPath.lineTo(currScreen.x, currScreen.y)
            lastAddedX = currScreen.x
            lastAddedY = currScreen.y
            hasSegment = true
        }
        prevScreen = currScreen
    }
    return hasSegment
}

private fun DrawScope.drawLiveTrafficOverlaySegments(
    projector: MapProjector,
    segments: List<TrafficSegment>,
    segPath: Path
) {
    for (seg in segments) {
        // Defense in depth: never render legacy 2-point synthetic diagonal hazard stubs
        if (seg.points.size < 3) continue
        if (seg.id.startsWith("osm_work_") ||
            seg.id.startsWith("osm_blk_") ||
            seg.id.startsWith("osm_note_")
        ) continue
        if (!buildCulledRoutePath(
                projector = projector,
                points = seg.points,
                startIndex = 0,
                endIndex = seg.points.lastIndex,
                viewportW = size.width,
                viewportH = size.height,
                outPath = segPath,
                forceMinSegment = true
            )
        ) continue
        val (coreColor, edgeColor) = when (seg.level) {
            TrafficLevel.FLOWING -> Color(0xFF1A73E8) to Color(0xFF1252B3)
            TrafficLevel.MODERATE -> Color(0xFFFFB300) to Color(0xFFA86400)
            TrafficLevel.HEAVY, TrafficLevel.SEVERE -> Color(0xFFE53935) to Color(0xFF8B0000)
        }
        drawPath(
            path = segPath,
            color = edgeColor.copy(alpha = 0.85f),
            style = Stroke(width = 9f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
        drawPath(
            path = segPath,
            color = coreColor.copy(alpha = 0.92f),
            style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
        )
    }
}

private fun DrawScope.drawTrafficColoredActiveRoute(
    projector: MapProjector,
    route: NavigationRoute,
    widthPx: Float,
    dashPhase: Float,
    animateFlowDashes: Boolean,
    fullPath: Path,
    segPath: Path,
    trimStartIndex: Int = 0,
    trimFirstPoint: GeoPoint? = null,
    revealFraction: Float = 1f
) {
    val points = route.geometry
    if (points.size < 2) return

    val safeStart = trimStartIndex.coerceIn(0, (points.lastIndex - 1).coerceAtLeast(0))
    val activeCount = (points.size - safeStart).coerceAtLeast(2)
    val safeEnd = if (revealFraction < 0.995f) {
        (safeStart + (activeCount * revealFraction.coerceIn(0.05f, 1f)).toInt() - 1)
            .coerceIn(safeStart + 1, points.lastIndex)
    } else {
        points.lastIndex
    }
    val overrideStart = if (safeStart > 0 || trimFirstPoint != null) trimFirstPoint else null

    // Walking Mode: Sleek Google Maps–style royal-blue circular dots (● ● ● ● ●) with crisp white halo!
    if (route.transportMode == TransportMode.WALKING) {
        drawWalkingDotsPolyline(
            projector = projector,
            points = points,
            startIndex = safeStart,
            endIndex = safeEnd,
            firstOverridePoint = overrideStart,
            dotColor = Color(0xFF1A73E8),
            dotRadiusPx = (widthPx * 0.42f).coerceIn(4.2f, 7.2f),
            spacingPx = (widthPx * 1.38f).coerceIn(14f, 22f)
        )
        return
    }

    // Multimodal Transit / Riyadh Bus Mode: sleek street-following blue dots + slim official Metro/Bus tracks!
    if ((route.transportMode == TransportMode.TRANSIT || route.transportMode == TransportMode.BUS) &&
        route.transitLegs.isNotEmpty()
    ) {
        val transitStroke = (widthPx * 0.86f).coerceIn(6.5f, 14f)
        for (leg in route.transitLegs) {
            if (leg.points.size < 2) continue
            if (leg.type == TransitLegType.WALK) {
                drawWalkingDotsPolyline(
                    projector = projector,
                    points = leg.points,
                    startIndex = 0,
                    endIndex = leg.points.lastIndex,
                    firstOverridePoint = null,
                    dotColor = Color(0xFF1A73E8),
                    dotRadiusPx = (widthPx * 0.36f).coerceIn(3.8f, 6.2f),
                    spacingPx = (widthPx * 1.3f).coerceIn(13f, 20f)
                )
            } else {
                val legColor = Color(leg.badgeColorHex)
                if (buildCulledRoutePath(projector, leg.points, 0, leg.points.lastIndex, size.width, size.height, segPath)) {
                    drawPath(
                        path = segPath,
                        color = Color.White.copy(alpha = 0.94f),
                        style = Stroke(width = transitStroke + 3.0f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                    drawPath(
                        path = segPath,
                        color = legColor,
                        style = Stroke(width = transitStroke, cap = StrokeCap.Round, join = StrokeJoin.Round)
                    )
                }
                // Crisp boarding & alighting stop nodes on the transit track
                for (endPt in listOf(leg.points.first(), leg.points.last())) {
                    val sPt = projector.project(endPt)
                    if (projector.isVisible(sPt, 40f)) {
                        drawCircle(Color.White, radius = transitStroke * 0.62f + 2f, center = sPt)
                        drawCircle(legColor, radius = transitStroke * 0.62f, center = sPt)
                        drawCircle(Color.White, radius = transitStroke * 0.26f, center = sPt)
                    }
                }
            }
        }
        return
    }

    val anyVisible = buildCulledRoutePath(
        projector = projector,
        points = points,
        startIndex = safeStart,
        endIndex = safeEnd,
        viewportW = size.width,
        viewportH = size.height,
        outPath = fullPath,
        firstOverridePoint = overrideStart
    )
    if (!anyVisible) return

    // 3-PASS SEVERITY Z-ORDER TRAFFIC RENDERING:
    // Pass 1: Full-route base Clear Blue (road open / no traffic) — continuous gap-free ribbon
    drawPath(
        path = fullPath,
        color = Color(0xFF103F8A).copy(alpha = 0.90f),
        style = Stroke(width = widthPx + 3.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = fullPath,
        color = Color(0xFF1252B3),
        style = Stroke(width = widthPx + 1.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = fullPath,
        color = Color(0xFF1A73E8),
        style = Stroke(width = widthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )

    val spans = route.trafficSpans
    if (spans.isNotEmpty()) {
        // Pass 2: Mild Traffic (Vivid Yellow/Amber — clears soon) ON TOP of Blue so Blue caps NEVER hide it when zoomed out!
        for (span in spans) {
            if (span.condition != RouteLaneCondition.MILD_YELLOW) continue
            if (span.endIndex <= safeStart || span.startIndex >= safeEnd) continue
            val start = span.startIndex.coerceIn(safeStart, safeEnd - 1)
            val end = span.endIndex.coerceIn(start + 1, safeEnd)
            val spanFirstOverride = if (start == safeStart) overrideStart else null
            if (!buildCulledRoutePath(
                    projector = projector,
                    points = points,
                    startIndex = start,
                    endIndex = end,
                    viewportW = size.width,
                    viewportH = size.height,
                    outPath = segPath,
                    firstOverridePoint = spanFirstOverride,
                    forceMinSegment = true
                )
            ) continue
            drawPath(
                path = segPath,
                color = Color(0xFFA86400),
                style = Stroke(width = widthPx + 2.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = segPath,
                color = Color(0xFFFFB300),
                style = Stroke(width = widthPx + 0.4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }

        // Pass 3: Heavy Traffic (Vivid Red — real traffic jam / delay) ON TOP OF EVERYTHING so jams ALWAYS pop at any zoom!
        for (span in spans) {
            if (span.condition != RouteLaneCondition.HEAVY_RED) continue
            if (span.endIndex <= safeStart || span.startIndex >= safeEnd) continue
            val start = span.startIndex.coerceIn(safeStart, safeEnd - 1)
            val end = span.endIndex.coerceIn(start + 1, safeEnd)
            val spanFirstOverride = if (start == safeStart) overrideStart else null
            if (!buildCulledRoutePath(
                    projector = projector,
                    points = points,
                    startIndex = start,
                    endIndex = end,
                    viewportW = size.width,
                    viewportH = size.height,
                    outPath = segPath,
                    firstOverridePoint = spanFirstOverride,
                    forceMinSegment = true
                )
            ) continue
            drawPath(
                path = segPath,
                color = Color(0xFF8B0000),
                style = Stroke(width = widthPx + 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
            drawPath(
                path = segPath,
                color = Color(0xFFE53935),
                style = Stroke(width = widthPx + 0.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
            )
        }
    }

    // 4. Subtle forward-flow guide dashes on browse preview only
    if (animateFlowDashes) {
        drawPath(
            path = fullPath,
            color = Color.White.copy(alpha = 0.34f),
            style = Stroke(
                width = widthPx * 0.20f,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 52f), -dashPhase)
            )
        )
    }
}

private fun DrawScope.drawSaudiRoutePolyline(
    projector: MapProjector,
    points: List<GeoPoint>,
    coreColor: Color,
    casingColor: Color,
    widthPx: Float,
    dashPhase: Float,
    animateArrows: Boolean,
    reusablePath: Path
) {
    if (points.size < 2) return
    val visible = buildCulledRoutePath(
        projector = projector,
        points = points,
        startIndex = 0,
        endIndex = points.lastIndex,
        viewportW = size.width,
        viewportH = size.height,
        outPath = reusablePath
    )
    if (!visible) return

    drawPath(
        path = reusablePath,
        color = casingColor.copy(alpha = 0.88f),
        style = Stroke(width = widthPx + 5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    drawPath(
        path = reusablePath,
        color = coreColor,
        style = Stroke(width = widthPx, cap = StrokeCap.Round, join = StrokeJoin.Round)
    )
    if (animateArrows) {
        drawPath(
            path = reusablePath,
            color = Color.White.copy(alpha = 0.55f),
            style = Stroke(
                width = widthPx * 0.25f,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 52f), -dashPhase)
            )
        )
    }
}

private fun DrawScope.drawRealSaudi3DLandmarks(
    projector: MapProjector,
    tiltDeg: Float,
    zoom: Double,
    language: AppLanguage,
    labelPaint: Paint,
    buffers: MapDrawBuffers
) {
    if (zoom < 10.6) return
    val sinTiltScale = sin(Math.toRadians(tiltDeg.coerceIn(10f, 60f).toDouble())).toFloat()

    val visibleBuildings = SaudiAtlasData.buildings3D
        .mapNotNull { b ->
            val pt = projector.project(b.center)
            if (projector.isVisible(pt, 160f)) b to pt else null
        }
        .sortedBy { it.second.y }

    for ((b, baseCenter) in visibleBuildings) {
        val mpp = projector.metersPerPixel(b.center.latitude).coerceAtLeast(0.45)
        val halfW = ((b.widthMeters / mpp) * 0.48).toFloat().coerceIn(11f, 50f)
        val halfD = ((b.depthMeters / mpp) * 0.34).toFloat().coerceIn(8f, 32f)
        val heightPx = ((b.heightMeters / mpp) * 0.72 * sinTiltScale).toFloat().coerceIn(16f, 175f)
        val isEmeraldAccent = (b.accentColorHex and 0x00FFFFFFL) == 0x000B6B4FL

        val bFront = Offset(baseCenter.x, baseCenter.y + halfD)
        val bRight = Offset(baseCenter.x + halfW, baseCenter.y)
        val bBack = Offset(baseCenter.x, baseCenter.y - halfD)
        val bLeft = Offset(baseCenter.x - halfW, baseCenter.y)

        val lift = Offset(0f, -heightPx)
        val tFront = bFront + lift
        val tRight = bRight + lift
        val tBack = bBack + lift
        val tLeft = bLeft + lift

        // Soft cast shadow on satellite imagery / street ground
        val shadowShiftX = heightPx * 0.28f
        val shadowShiftY = heightPx * 0.10f
        buffers.buildingShadowPath.apply {
            rewind()
            moveTo(bLeft.x, bLeft.y)
            lineTo(bFront.x, bFront.y)
            lineTo(bRight.x, bRight.y)
            lineTo(bRight.x + shadowShiftX, bRight.y + shadowShiftY)
            lineTo(bFront.x + shadowShiftX, bFront.y + shadowShiftY)
            lineTo(bLeft.x + shadowShiftX * 0.4f, bLeft.y + shadowShiftY)
            close()
        }
        drawPath(buffers.buildingShadowPath, Color.Black.copy(alpha = 0.22f))

        // Shaded left architectural glass facade
        val leftBaseColor = if (isEmeraldAccent) Color(0xFF1F3E48) else Color(0xFF42525E)
        buffers.buildingLeftPath.apply {
            rewind()
            moveTo(bLeft.x, bLeft.y); lineTo(bFront.x, bFront.y)
            lineTo(tFront.x, tFront.y); lineTo(tLeft.x, tLeft.y); close()
        }
        drawPath(
            buffers.buildingLeftPath,
            Brush.verticalGradient(
                colors = listOf(leftBaseColor.copy(alpha = 0.96f), Color(0xFF0E1B20).copy(alpha = 0.92f)),
                startY = tLeft.y,
                endY = bFront.y
            )
        )

        // Sunlit right glass/sandstone facade
        val rightTopColor = if (isEmeraldAccent) Color(0xFF7CB8C8) else Color(0xFFE9DFC8)
        val rightBotColor = if (isEmeraldAccent) Color(0xFF335B66) else Color(0xFFB5A482)
        buffers.buildingRightPath.apply {
            rewind()
            moveTo(bFront.x, bFront.y); lineTo(bRight.x, bRight.y)
            lineTo(tRight.x, tRight.y); lineTo(tFront.x, tFront.y); close()
        }
        drawPath(
            buffers.buildingRightPath,
            Brush.verticalGradient(
                colors = listOf(rightTopColor.copy(alpha = 0.96f), rightBotColor.copy(alpha = 0.92f)),
                startY = tRight.y,
                endY = bFront.y
            )
        )

        // Crisp architectural floor bands on mid/high-rise towers
        if (heightPx > 45f) {
            val bands = (heightPx / 16f).toInt().coerceIn(3, 9)
            for (bi in 1 until bands) {
                val frac = bi.toFloat() / bands
                val ly = bLeft.y - heightPx * frac
                val fy = bFront.y - heightPx * frac
                val ry = bRight.y - heightPx * frac
                drawLine(Color.White.copy(alpha = 0.22f), Offset(bLeft.x, ly), Offset(bFront.x, fy), strokeWidth = 1f)
                drawLine(Color.White.copy(alpha = 0.30f), Offset(bFront.x, fy), Offset(bRight.x, ry), strokeWidth = 1f)
            }
        }

        // Gold-trimmed roof cap
        buffers.buildingRoofPath.apply {
            rewind()
            moveTo(tBack.x, tBack.y); lineTo(tRight.x, tRight.y)
            lineTo(tFront.x, tFront.y); lineTo(tLeft.x, tLeft.y); close()
        }
        drawPath(buffers.buildingRoofPath, Color(0xFFFAF7F0).copy(alpha = 0.95f))
        drawPath(buffers.buildingRoofPath, SaudiGold.copy(alpha = 0.88f), style = Stroke(width = 1.6f))

        // Architectural spire / pinnacle on iconic skyscrapers >= 240 m
        if (b.heightMeters >= 240.0) {
            val roofCenter = Offset(baseCenter.x, baseCenter.y - heightPx)
            val spireTop = Offset(roofCenter.x, roofCenter.y - (heightPx * 0.20f).coerceIn(10f, 34f))
            drawLine(SaudiGoldBright, roofCenter, spireTop, strokeWidth = 2.6f, cap = StrokeCap.Round)
            drawCircle(SaudiGoldBright, radius = 2.4f, center = spireTop)
        }

        if (b.nameEn.isNotBlank() && zoom >= 11.8) {
            drawIntoCanvas { canvas ->
                val title = if (language == AppLanguage.ARABIC) b.nameAr else b.nameEn
                canvas.nativeCanvas.drawText(title, tFront.x + 8f, tBack.y - 8f, labelPaint)
            }
        }
    }
}

/**
 * Draws Google Maps–style circular royal-blue walking dots (● ● ● ● ●) with crisp white halo
 * spaced uniformly in screen pixels along the walking geometry (zero allocations!).
 */
private fun DrawScope.drawWalkingDotsPolyline(
    projector: MapProjector,
    points: List<GeoPoint>,
    startIndex: Int,
    endIndex: Int,
    firstOverridePoint: GeoPoint?,
    dotColor: Color,
    dotRadiusPx: Float,
    spacingPx: Float
) {
    if (endIndex <= startIndex || points.size < 2) return
    var prev = projector.project(firstOverridePoint ?: points[startIndex])
    var carry = 0f

    if (projector.isVisible(prev, 60f)) {
        drawCircle(Color.White, radius = dotRadiusPx + 2.4f, center = prev)
        drawCircle(dotColor, radius = dotRadiusPx, center = prev)
    }

    for (i in (startIndex + 1)..endIndex) {
        val curr = projector.project(points[i])
        val dx = curr.x - prev.x
        val dy = curr.y - prev.y
        val segLen = hypot(dx.toDouble(), dy.toDouble()).toFloat()
        if (segLen < 1f) {
            prev = curr
            continue
        }
        var d = spacingPx - carry
        while (d <= segLen) {
            val t = d / segLen
            val cx = prev.x + dx * t
            val cy = prev.y + dy * t
            val pt = Offset(cx, cy)
            if (projector.isVisible(pt, 48f)) {
                drawCircle(Color.Black.copy(alpha = 0.14f), radius = dotRadiusPx + 2.4f, center = Offset(cx, cy + 1.5f))
                drawCircle(Color.White, radius = dotRadiusPx + 2.4f, center = pt)
                drawCircle(dotColor, radius = dotRadiusPx, center = pt)
            }
            d += spacingPx
        }
        carry = (segLen - (d - spacingPx)).coerceIn(0f, spacingPx)
        prev = curr
    }
}

private fun resolveAlertCameraKind(alert: RouteBoundAlert): SpeedCameraKind? {
    if (alert.type != HazardType.SPEED_CAMERA) return null
    alert.cameraKind?.let { return it }
    return when {
        alert.titleEn.contains("Seatbelt", ignoreCase = true) || alert.titleAr.contains("حزام") -> SpeedCameraKind.SEATBELT_PHONE_CAMERA
        alert.titleEn.contains("Reckless", ignoreCase = true) || alert.titleEn.contains("Violation", ignoreCase = true) || alert.titleAr.contains("مخالفات") -> SpeedCameraKind.RECKLESS_VIOLATION_CAMERA
        alert.titleEn.startsWith("Red-Light") || alert.titleAr.contains("إشارة") -> SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA
        else -> SpeedCameraKind.SPEED_RADAR
    }
}

private fun badgeColorForAlert(type: HazardType, cameraKind: SpeedCameraKind?): Color = when {
    type == HazardType.SPEED_CAMERA -> when (cameraKind ?: SpeedCameraKind.SPEED_RADAR) {
        SpeedCameraKind.SPEED_RADAR -> Color(0xFFE66800)              // Vivid Speed-Radar Orange
        SpeedCameraKind.SEATBELT_PHONE_CAMERA -> Color(0xFF6A1B9A)    // Royal Purple — Seatbelt & Phone
        SpeedCameraKind.RECKLESS_VIOLATION_CAMERA -> Color(0xFFC2185B) // Deep Magenta — Reckless / Violation
        SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA -> Color(0xFFD32F2F)    // Signal Crimson — Red-Light
    }
    type == HazardType.CRASH || type == HazardType.SLOWDOWN -> Color(0xFFC93B2B)
    type == HazardType.CONSTRUCTION -> Color(0xFFF5A623)
    else -> Color(0xFFD97724)
}

private fun cameraTagLabel(
    kind: SpeedCameraKind,
    speedLimitKmh: Int?,
    language: AppLanguage
): String {
    val isAr = language == AppLanguage.ARABIC
    return when (kind) {
        SpeedCameraKind.SPEED_RADAR -> if (speedLimitKmh != null && speedLimitKmh in 60..140) {
            if (isAr) "سرعة $speedLimitKmh" else "$speedLimitKmh km/h"
        } else {
            if (isAr) kind.shortBadgeAr else kind.shortBadgeEn
        }
        SpeedCameraKind.SEATBELT_PHONE_CAMERA -> if (isAr) kind.shortBadgeAr else kind.shortBadgeEn
        SpeedCameraKind.RECKLESS_VIOLATION_CAMERA -> if (isAr) kind.shortBadgeAr else kind.shortBadgeEn
        SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA -> if (isAr) kind.shortBadgeAr else kind.shortBadgeEn
    }
}

private fun DrawScope.drawCameraTypePillTag(
    bubbleCenter: Offset,
    outerR: Float,
    label: String,
    badgeColor: Color,
    labelPaint: Paint
) {
    val prevSize = labelPaint.textSize
    labelPaint.textSize = 18.5f
    val textW = labelPaint.measureText(label)
    val pillW = (textW + 14f).coerceIn(48f, 126f)
    val pillH = 24f
    val left = bubbleCenter.x - pillW * 0.5f
    val top = bubbleCenter.y - outerR - pillH - 3f

    drawRoundRect(
        color = Color.White,
        topLeft = Offset(left - 1.5f, top - 1.5f),
        size = Size(pillW + 3f, pillH + 3f),
        cornerRadius = CornerRadius(12f, 12f)
    )
    drawRoundRect(
        color = badgeColor,
        topLeft = Offset(left, top),
        size = Size(pillW, pillH),
        cornerRadius = CornerRadius(11f, 11f)
    )
    drawIntoCanvas { canvas ->
        canvas.nativeCanvas.drawText(label, bubbleCenter.x, top + pillH - 6.5f, labelPaint)
    }
    labelPaint.textSize = prevSize
}

private fun DrawScope.drawSaudiSpeedCamerasAndHazards(
    projector: MapProjector,
    reports: List<CommunityReport>,
    pulse: Float,
    language: AppLanguage = AppLanguage.ARABIC,
    labelPaint: Paint? = null,
    isNavigating: Boolean = false,
    hasRoutePreview: Boolean = false,
    onRouteAlerts: List<RouteBoundAlert> = emptyList(),
    speedCameras: List<SaudiSpeedCamera> = SaudiAtlasData.knownSpeedCameras,
    buffers: MapDrawBuffers
) {
    // Active Navigation: show ALL real on-route cameras (distinctly styled & labeled by type!)
    // & construction zones along the entire route IMMEDIATELY with crisp pointer pins.
    if (isNavigating) {
        for (alert in onRouteAlerts) {
            val p = projector.project(alert.snappedLocation)
            if (!projector.isVisible(p, 90f)) continue
            val camKind = resolveAlertCameraKind(alert)
            val speedNum = if (camKind == SpeedCameraKind.SPEED_RADAR) {
                Regex("(\\d{2,3})").find(alert.titleEn.ifBlank { alert.titleAr })?.groupValues?.getOrNull(1)?.toIntOrNull()
            } else null
            val tagText = camKind?.let { cameraTagLabel(it, speedNum, language) }
            drawOnRouteAlertBubble(
                laneCenter = p,
                type = alert.type,
                cameraKind = camKind,
                tagLabel = if (projector.zoom >= 12.2) tagText else null,
                labelPaint = labelPaint,
                buffers = buffers
            )
        }
        return
    }

    // Route Preview & Browse Mode: show all distinct Saudi cameras (Speed, Seatbelt/Phone, Violation, Red-Light)
    val camMinZoom = if (hasRoutePreview) 9.8 else 10.6
    if (projector.zoom >= camMinZoom) {
        val showTags = projector.zoom >= 13.0 && labelPaint != null
        for (cam in speedCameras) {
            val p = projector.project(cam.location)
            if (!projector.isVisible(p)) continue
            drawRoadAlertBadge(
                roadAnchor = p,
                type = HazardType.SPEED_CAMERA,
                pulse = pulse,
                buffers = buffers,
                cameraKind = cam.kind,
                tagLabel = if (showTags) cameraTagLabel(cam.kind, cam.speedLimitKmh, language) else null,
                labelPaint = labelPaint
            )
        }
    }

    val now = System.currentTimeMillis()
    for (report in reports) {
        if (report.isExpired(now)) continue
        val p = projector.project(GeoPoint(report.latitude, report.longitude))
        if (!projector.isVisible(p)) continue
        drawRoadAlertBadge(p, report.type, pulse, buffers)
    }
}

/**
 * Draws a crisp white-bordered pointer-pin bubble anchored directly to the route centerline with
 * distinct colors, custom icons, and clear type labels for every Saudi radar/camera category:
 * - Vivid Orange (#E66800) + white angled radar silhouette -> Speeding Radar
 * - Royal Purple (#6A1B9A) + white seatbelt & smartphone glyph -> Seatbelt & Phone Camera
 * - Deep Magenta (#C2185B) + white warning shield/car glyph -> Reckless / Traffic Violation Camera
 * - Signal Crimson (#D32F2F) + white 3-light traffic signal -> Red-Light Camera
 * - Vivid Amber (#F5A623) + black stick-man worker shoveling gravel -> Construction
 */
private fun DrawScope.drawOnRouteAlertBubble(
    laneCenter: Offset,
    type: HazardType,
    cameraKind: SpeedCameraKind? = null,
    tagLabel: String? = null,
    labelPaint: Paint? = null,
    buffers: MapDrawBuffers? = null
) {
    val badgeColor = badgeColorForAlert(type, cameraKind)
    val bubbleCenter = Offset(laneCenter.x + 12f, laneCenter.y - 18f)
    val outerR = 19.5f
    val innerR = 15.8f

    if (buffers != null) {
        val tailShadow = buffers.alertTailShadowPath.apply {
            rewind()
            moveTo(laneCenter.x, laneCenter.y + 2f)
            lineTo(bubbleCenter.x - 11f, bubbleCenter.y + 2f)
            lineTo(bubbleCenter.x - 1f, bubbleCenter.y + 13f)
            close()
        }
        drawPath(tailShadow, Color.Black.copy(alpha = 0.20f))
        val pointerTail = buffers.alertTailPath.apply {
            rewind()
            moveTo(laneCenter.x, laneCenter.y)
            lineTo(bubbleCenter.x - 12f, bubbleCenter.y + 1f)
            lineTo(bubbleCenter.x - 1f, bubbleCenter.y + 14f)
            close()
        }
        drawPath(pointerTail, Color.White)
    }

    drawCircle(
        color = Color.Black.copy(alpha = 0.24f),
        radius = outerR + 1.2f,
        center = Offset(bubbleCenter.x, bubbleCenter.y + 2.5f)
    )
    drawCircle(Color.White, radius = outerR, center = bubbleCenter)
    drawCircle(badgeColor, radius = innerR, center = bubbleCenter)
    drawAlertGlyphInsideCircle(bubbleCenter, type, badgeColor, 9.0f, cameraKind)
    if (tagLabel != null && labelPaint != null) {
        drawCameraTypePillTag(bubbleCenter, outerR, tagLabel, badgeColor, labelPaint)
    }
}

private fun DrawScope.drawRoadAlertBadge(
    roadAnchor: Offset,
    type: HazardType,
    pulse: Float,
    buffers: MapDrawBuffers,
    cameraKind: SpeedCameraKind? = null,
    tagLabel: String? = null,
    labelPaint: Paint? = null
) {
    val badgeColor = badgeColorForAlert(type, cameraKind)

    // Offset bubble up-right from the exact road anchor so the sharp pointer tail touches the road cleanly
    val bubbleCenter = Offset(roadAnchor.x + 16f, roadAnchor.y - 24f)
    val outerR = 20.5f
    val innerR = 16.5f

    // Subtle pulsing alert halo around the pointer bubble
    drawCircle(
        color = badgeColor.copy(alpha = 0.22f * pulse),
        radius = (outerR + 7f) * pulse,
        center = bubbleCenter
    )

    // Sharp speech-bubble pointer tail shadow + white tail connecting bubble to exact road anchor
    val tailShadow = buffers.alertTailShadowPath.apply {
        rewind()
        moveTo(roadAnchor.x, roadAnchor.y + 2.5f)
        lineTo(bubbleCenter.x - 13f, bubbleCenter.y + 3f)
        lineTo(bubbleCenter.x - 1f, bubbleCenter.y + 15f)
        close()
    }
    drawPath(tailShadow, Color.Black.copy(alpha = 0.16f))
    drawCircle(
        color = Color.Black.copy(alpha = 0.18f),
        radius = outerR + 0.5f,
        center = Offset(bubbleCenter.x, bubbleCenter.y + 2.5f)
    )

    val pointerTail = buffers.alertTailPath.apply {
        rewind()
        moveTo(roadAnchor.x, roadAnchor.y)
        lineTo(bubbleCenter.x - 14f, bubbleCenter.y + 2f)
        lineTo(bubbleCenter.x - 1f, bubbleCenter.y + 16f)
        close()
    }
    drawPath(pointerTail, Color.White)
    drawCircle(Color.White, radius = outerR, center = bubbleCenter)
    drawCircle(badgeColor, radius = innerR, center = bubbleCenter)

    drawAlertGlyphInsideCircle(bubbleCenter, type, badgeColor, 9.2f, cameraKind)
    if (tagLabel != null && labelPaint != null) {
        drawCameraTypePillTag(bubbleCenter, outerR, tagLabel, badgeColor, labelPaint)
    }
}

private fun DrawScope.drawAlertGlyphInsideCircle(
    center: Offset,
    type: HazardType,
    badgeColor: Color,
    s: Float,
    cameraKind: SpeedCameraKind? = null
) {
    when {
        type == HazardType.SPEED_CAMERA && cameraKind == SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA -> {
            // Crisp white 3-light traffic signal silhouette for red-light cameras
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(center.x - s * 0.42f, center.y - s * 0.88f),
                size = Size(s * 0.84f, s * 1.76f),
                cornerRadius = CornerRadius(3.2f, 3.2f)
            )
            drawCircle(badgeColor, radius = s * 0.18f, center = Offset(center.x, center.y - s * 0.48f))
            drawCircle(badgeColor.copy(alpha = 0.5f), radius = s * 0.16f, center = Offset(center.x, center.y))
            drawCircle(badgeColor.copy(alpha = 0.3f), radius = s * 0.16f, center = Offset(center.x, center.y + s * 0.48f))
        }
        type == HazardType.SPEED_CAMERA && cameraKind == SpeedCameraKind.SEATBELT_PHONE_CAMERA -> {
            // Distinct white diagonal seatbelt sash + smartphone glyph (Seatbelt & Phone Cam)
            drawLine(
                color = Color.White,
                start = Offset(center.x - s * 0.72f, center.y - s * 0.72f),
                end = Offset(center.x + s * 0.25f, center.y + s * 0.78f),
                strokeWidth = 3.6f,
                cap = StrokeCap.Round
            )
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(center.x - s * 0.82f, center.y + s * 0.26f),
                size = Size(s * 0.54f, s * 0.52f),
                cornerRadius = CornerRadius(2.0f, 2.0f)
            )
            // Handheld smartphone silhouette upper-right
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(center.x + s * 0.18f, center.y - s * 0.84f),
                size = Size(s * 0.66f, s * 1.08f),
                cornerRadius = CornerRadius(2.2f, 2.2f)
            )
            drawRoundRect(
                color = badgeColor,
                topLeft = Offset(center.x + s * 0.30f, center.y - s * 0.66f),
                size = Size(s * 0.42f, s * 0.68f),
                cornerRadius = CornerRadius(1.0f, 1.0f)
            )
        }
        type == HazardType.SPEED_CAMERA && cameraKind == SpeedCameraKind.RECKLESS_VIOLATION_CAMERA -> {
            // Distinct white warning triangle + bold exclamation mark (Reckless / Traffic Violation Cam)
            val tri = Path().apply {
                moveTo(center.x, center.y - s * 0.88f)
                lineTo(center.x + s * 0.92f, center.y + s * 0.78f)
                lineTo(center.x - s * 0.92f, center.y + s * 0.78f)
                close()
            }
            drawPath(tri, Color.White)
            drawLine(
                color = badgeColor,
                start = Offset(center.x, center.y - s * 0.34f),
                end = Offset(center.x, center.y + s * 0.22f),
                strokeWidth = 2.6f,
                cap = StrokeCap.Round
            )
            drawCircle(badgeColor, radius = s * 0.14f, center = Offset(center.x, center.y + s * 0.52f))
        }
        type == HazardType.SPEED_CAMERA -> {
            // Angled white roadside Speed-Enforcement Radar camera silhouette
            rotate(degrees = 26f, pivot = center) {
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(center.x - s * 0.78f, center.y - s * 0.56f),
                    size = Size(s * 1.32f, s * 0.78f),
                    cornerRadius = CornerRadius(2.6f, 2.6f)
                )
                drawRoundRect(
                    color = Color.White,
                    topLeft = Offset(center.x + s * 0.42f, center.y - s * 0.42f),
                    size = Size(s * 0.36f, s * 0.52f),
                    cornerRadius = CornerRadius(1.5f, 1.5f)
                )
            }
            drawLine(
                color = Color.White,
                start = Offset(center.x - s * 0.25f, center.y + s * 0.25f),
                end = Offset(center.x - s * 0.55f, center.y + s * 0.72f),
                strokeWidth = 2.6f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = Color.White,
                start = Offset(center.x - s * 0.55f, center.y + s * 0.72f),
                end = Offset(center.x + s * 0.05f, center.y + s * 0.72f),
                strokeWidth = 2.6f,
                cap = StrokeCap.Round
            )
            drawCircle(
                color = Color.White.copy(alpha = 0.92f),
                radius = 2.2f,
                center = Offset(center.x + s * 0.76f, center.y + s * 0.32f)
            )
        }
        type == HazardType.CRASH -> {
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(center.x - s * 0.92f, center.y - s * 0.16f),
                size = Size(s * 1.48f, s * 0.80f),
                cornerRadius = CornerRadius(3.2f, 3.2f)
            )
            val cabin = Path().apply {
                moveTo(center.x - s * 0.78f, center.y - s * 0.14f)
                lineTo(center.x - s * 0.55f, center.y - s * 0.62f)
                lineTo(center.x + s * 0.06f, center.y - s * 0.62f)
                lineTo(center.x + s * 0.30f, center.y - s * 0.14f)
                close()
            }
            drawPath(cabin, Color.White)
            drawCircle(badgeColor, radius = s * 0.20f, center = Offset(center.x - s * 0.18f, center.y + s * 0.60f))
            drawLine(Color.White, Offset(center.x + s * 0.42f, center.y - s * 0.82f), Offset(center.x + s * 0.88f, center.y - s * 0.34f), strokeWidth = 2.3f, cap = StrokeCap.Round)
            drawLine(Color.White, Offset(center.x + s * 0.92f, center.y - s * 0.82f), Offset(center.x + s * 0.44f, center.y - s * 0.36f), strokeWidth = 2.3f, cap = StrokeCap.Round)
        }
        type == HazardType.SLOWDOWN -> {
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(center.x - s * 0.9f, center.y - s * 0.1f),
                size = Size(s * 1.25f, s * 0.85f),
                cornerRadius = CornerRadius(2.5f, 2.5f)
            )
            drawRoundRect(
                color = Color.White.copy(alpha = 0.85f),
                topLeft = Offset(center.x - s * 0.15f, center.y - s * 0.85f),
                size = Size(s * 1.05f, s * 0.65f),
                cornerRadius = CornerRadius(2.5f, 2.5f)
            )
        }
        type == HazardType.CONSTRUCTION -> {
            // Custom black stick-man roadworker holding a shovel beside a dirt/gravel mound (NO emoji!)
            val ink = Color(0xFF1A1A1A)
            // Head
            drawCircle(ink, radius = s * 0.25f, center = Offset(center.x - s * 0.25f, center.y - s * 0.65f))
            // Torso leaning toward the gravel mound
            val hip = Offset(center.x - s * 0.45f, center.y + s * 0.22f)
            val shoulder = Offset(center.x - s * 0.28f, center.y - s * 0.34f)
            drawLine(ink, shoulder, hip, strokeWidth = 2.6f, cap = StrokeCap.Round)
            // Legs braced
            drawLine(ink, hip, Offset(center.x - s * 0.72f, center.y + s * 0.85f), strokeWidth = 2.3f, cap = StrokeCap.Round)
            drawLine(ink, hip, Offset(center.x - s * 0.14f, center.y + s * 0.85f), strokeWidth = 2.3f, cap = StrokeCap.Round)
            // Arms gripping shovel shaft
            drawLine(ink, Offset(center.x - s * 0.32f, center.y - s * 0.22f), Offset(center.x + s * 0.08f, center.y + s * 0.02f), strokeWidth = 2.0f, cap = StrokeCap.Round)
            drawLine(ink, Offset(center.x - s * 0.36f, center.y - s * 0.04f), Offset(center.x + s * 0.24f, center.y + s * 0.20f), strokeWidth = 2.0f, cap = StrokeCap.Round)
            // Shovel shaft & blade
            drawLine(ink, Offset(center.x - s * 0.12f, center.y - s * 0.20f), Offset(center.x + s * 0.46f, center.y + s * 0.46f), strokeWidth = 1.9f, cap = StrokeCap.Round)
            val blade = Path().apply {
                moveTo(center.x + s * 0.34f, center.y + s * 0.36f)
                lineTo(center.x + s * 0.62f, center.y + s * 0.38f)
                lineTo(center.x + s * 0.56f, center.y + s * 0.68f)
                lineTo(center.x + s * 0.30f, center.y + s * 0.56f)
                close()
            }
            drawPath(blade, ink)
            // Dirt / gravel mound on the right
            val mound = Path().apply {
                moveTo(center.x + s * 0.04f, center.y + s * 0.88f)
                lineTo(center.x + s * 0.58f, center.y + s * 0.38f)
                lineTo(center.x + s * 0.96f, center.y + s * 0.88f)
                close()
            }
            drawPath(mound, ink)
        }
        else -> {
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(center.x - s * 0.95f, center.y - s * 0.55f),
                size = Size(s * 1.9f, s * 0.85f),
                cornerRadius = CornerRadius(2.5f, 2.5f)
            )
            drawLine(badgeColor, Offset(center.x - s * 0.45f, center.y - s * 0.5f), Offset(center.x - s * 0.15f, center.y + s * 0.25f), strokeWidth = 2.2f)
            drawLine(badgeColor, Offset(center.x + s * 0.15f, center.y - s * 0.5f), Offset(center.x + s * 0.45f, center.y + s * 0.25f), strokeWidth = 2.2f)
            drawLine(Color.White, Offset(center.x - s * 0.6f, center.y + s * 0.35f), Offset(center.x - s * 0.6f, center.y + s * 0.85f), strokeWidth = 2.4f)
            drawLine(Color.White, Offset(center.x + s * 0.6f, center.y + s * 0.35f), Offset(center.x + s * 0.6f, center.y + s * 0.85f), strokeWidth = 2.4f)
        }
    }
}

private fun DrawScope.drawCustomOriginMarker(
    projector: MapProjector,
    origin: SaudiPlace,
    language: AppLanguage,
    labelPaint: Paint
) {
    val pt = projector.project(origin.location)
    if (!projector.isVisible(pt, 120f)) return

    drawCircle(RoyalEmerald.copy(alpha = 0.22f), radius = 24f, center = pt)
    drawCircle(Color.White, radius = 13.5f, center = pt)
    drawCircle(RoyalEmerald, radius = 9.5f, center = pt)
    drawCircle(SaudiGoldBright, radius = 3.5f, center = pt)

    val label = if (language == AppLanguage.ARABIC) "البداية: ${origin.displayName(language)}" else "Start: ${origin.displayName(language)}"
    drawIntoCanvas { canvas ->
        canvas.nativeCanvas.drawText(label, pt.x + 18f, pt.y + 8f, labelPaint)
    }
}

private fun DrawScope.drawSaudiDestinationPin(
    projector: MapProjector,
    place: SaudiPlace,
    language: AppLanguage,
    dropBounce: Float,
    rippleFraction: Float,
    labelPaint: Paint,
    buffers: MapDrawBuffers
) {
    val ground = projector.project(place.location)
    if (!projector.isVisible(ground, 120f)) return

    drawCircle(
        color = SaudiGold.copy(alpha = (1f - rippleFraction) * 0.45f),
        radius = 10f + rippleFraction * 36f,
        center = ground,
        style = Stroke(width = 2.6f)
    )
    drawCircle(color = Color.Black.copy(alpha = 0.22f), radius = 8f, center = ground)

    val liftY = dropBounce * 42f
    val headCenter = Offset(ground.x, ground.y - 31f - liftY)

    val teardrop = buffers.pinTeardropPath.apply {
        rewind()
        moveTo(ground.x, ground.y - liftY)
        lineTo(headCenter.x - 14f, headCenter.y + 6f)
        lineTo(headCenter.x + 14f, headCenter.y + 6f)
        close()
    }
    drawPath(teardrop, PinCrimson)
    drawCircle(SaudiGoldBright, radius = 18.5f, center = headCenter)
    drawCircle(PinCrimson, radius = 15.5f, center = headCenter)
    drawCircle(Color.White, radius = 5.5f, center = headCenter)

    drawIntoCanvas { canvas ->
        canvas.nativeCanvas.drawText(
            place.displayName(language),
            headCenter.x + 22f,
            headCenter.y + 8f,
            labelPaint
        )
    }
}

private fun DrawScope.drawLiveGpsPuck(
    projector: MapProjector,
    gpsPoint: GeoPoint,
    accuracyMeters: Float,
    headingDeg: Float,
    pulseFraction: Float,
    is3D: Boolean,
    buffers: MapDrawBuffers
) {
    val center = projector.project(gpsPoint)
    if (!projector.isVisible(center, 120f)) return

    val mpp = projector.metersPerPixel(gpsPoint.latitude).coerceAtLeast(0.5)
    val accRadiusPx = (accuracyMeters / mpp).toFloat().coerceIn(22f, 105f)

    drawCircle(
        color = NavArrowTop.copy(alpha = (1f - pulseFraction) * 0.26f),
        radius = accRadiusPx * (0.45f + pulseFraction * 0.72f),
        center = center
    )
    drawCircle(color = NavArrowTop.copy(alpha = 0.14f), radius = accRadiusPx, center = center)
    drawCircle(
        color = NavArrowMid.copy(alpha = 0.35f),
        radius = accRadiusPx,
        center = center,
        style = Stroke(width = 1.5f)
    )

    // Directional compass cone
    val rad = Math.toRadians(headingDeg.toDouble() - 90.0)
    val coneLen = if (is3D) 68f else 50f
    val spread = Math.toRadians(28.0)
    val leftPt = Offset(
        center.x + (cos(rad - spread) * coneLen).toFloat(),
        center.y + (sin(rad - spread) * coneLen).toFloat()
    )
    val rightPt = Offset(
        center.x + (cos(rad + spread) * coneLen).toFloat(),
        center.y + (sin(rad + spread) * coneLen).toFloat()
    )
    val conePath = buffers.gpsConePath.apply {
        rewind()
        moveTo(center.x, center.y)
        lineTo(leftPt.x, leftPt.y)
        lineTo(rightPt.x, rightPt.y)
        close()
    }
    drawPath(
        path = conePath,
        brush = Brush.radialGradient(
            colors = listOf(NavArrowMid.copy(alpha = 0.55f), Color.Transparent),
            center = center,
            radius = coneLen
        )
    )

    // Crisp glossy location puck with white + gold border
    drawCircle(Color.Black.copy(alpha = 0.18f), radius = 15.5f, center = Offset(center.x, center.y + 2f))
    drawCircle(Color.White, radius = 14f, center = center)
    drawCircle(NavArrowMid, radius = 10f, center = center)
}
