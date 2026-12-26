package com.example.auto

import android.content.Context
import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.model.CarColor
import androidx.car.app.model.DateTimeWithZone
import androidx.car.app.navigation.NavigationManager
import androidx.car.app.navigation.NavigationManagerCallback
import androidx.car.app.navigation.model.Destination
import androidx.car.app.navigation.model.Step
import androidx.car.app.navigation.model.TravelEstimate
import androidx.car.app.navigation.model.Trip
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.example.data.local.SaudiGpsDatabase
import com.example.data.local.SettingsDataStore
import com.example.engine.*
import com.example.model.*
import com.example.viewmodel.SaudiGpsViewModel
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import java.util.TimeZone
import kotlin.math.roundToLong

/**
 * Real Android Auto Navigation App Service (`androidx.car.app.CarAppService`).
 *
 * Replaces the legacy media/podcast player UI with a true live street map Surface,
 * turn-by-turn `NavigationTemplate`, zoom/recenter controls, and native Google Voice Search.
 * Works both synced with the phone UI AND autonomously 100% offline!
 */
class SaudiCarAppService : CarAppService() {

    override fun createHostValidator(): HostValidator {
        return runCatching {
            val isDebuggable = (applicationInfo.flags and android.content.pm.ApplicationInfo.FLAG_DEBUGGABLE) != 0
            if (isDebuggable) {
                HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
            } else {
                HostValidator.Builder(applicationContext)
                    .addAllowedHosts(androidx.car.app.R.array.hosts_allowlist_sample)
                    .build()
            }
        }.getOrDefault(HostValidator.ALLOW_ALL_HOSTS_VALIDATOR)
    }

    override fun onCreateSession(): Session = SaudiCarSession()
}

class SaudiCarSession : Session() {
    private var controller: SaudiCarController? = null

    override fun onCreateScreen(intent: Intent): Screen {
        val ctrl = controller ?: SaudiCarController(carContext).also {
            controller = it
            lifecycle.addObserver(it)
        }
        ctrl.handleNavigationIntent(intent)
        return SaudiCarNavigationScreen(carContext, ctrl)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        controller?.handleNavigationIntent(intent)
    }
}

internal fun buildCarTrip(snap: CarNavigationSnapshot): Trip? {
    if (!snap.isNavigating) return null
    val route = snap.activeRoute ?: return null
    val lang = snap.language
    val currentStepData = route.steps.getOrNull(snap.currentStepIndex)
    val destination = Destination.Builder()
        .setName(route.destination.displayName(lang))
        .setAddress(route.destination.displaySubtitle(lang))
        .build()

    val etaSeconds = snap.remainingDurationSeconds.coerceAtLeast(30.0).roundToLong()
    val arrivalMs = System.currentTimeMillis() + etaSeconds * 1000L
    val tz = TimeZone.getDefault()

    val destEstimate = TravelEstimate.Builder(
        toCarDistance(snap.remainingDistanceMeters, snap.distanceUnit),
        DateTimeWithZone.create(arrivalMs, tz)
    )
        .setRemainingTimeSeconds(etaSeconds)
        .setRemainingTimeColor(CarColor.GREEN)
        .build()

    val stepDurationSec = currentStepData?.durationSeconds?.coerceAtLeast(5.0)?.roundToLong() ?: 15L
    val stepEstimate = TravelEstimate.Builder(
        toCarDistance(snap.distanceToNextStepMeters, snap.distanceUnit),
        DateTimeWithZone.create(System.currentTimeMillis() + stepDurationSec * 1000L, tz)
    )
        .setRemainingTimeSeconds(stepDurationSec)
        .build()

    val carStep = Step.Builder(
        currentStepData?.instruction(lang) ?: route.destination.displayName(lang)
    )
        .setManeuver(mapManeuver(currentStepData?.maneuver ?: ManeuverType.STRAIGHT))
        .apply {
            currentStepData?.roadName(lang)?.takeIf { it.isNotBlank() }?.let { setRoad(it) }
        }
        .build()

    val tripBuilder = Trip.Builder()
        .addDestination(destination, destEstimate)
        .addStep(carStep, stepEstimate)
    currentStepData?.roadName(lang)?.takeIf { it.isNotBlank() }?.let {
        tripBuilder.setCurrentRoad(it)
    }
    return tripBuilder.build()
}

/**
 * Lifecycle-scoped autonomous Android Auto controller.
 * - Uses phone [SaudiNavigationBridge] live state whenever the phone app is active.
 * - Seamlessly falls back to its own GPS, `TileCacheManager`, `HybridRoutingEngine` (heading-aware
 *   online + offline `LocalStreetGraph` / `OfflineRouteCache` / `SaudiRoadGraph`), `SaudiPlaceSearchEngine`,
 *   and `VoiceGuidanceEngine` so Android Auto works completely independently & offline!
 */
class SaudiCarController(private val carContext: CarContext) : DefaultLifecycleObserver {

    private val appContext: Context = carContext.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    val tileCacheManager = TileCacheManager(appContext)
    val mapRenderer = SaudiCarMapRenderer(carContext, tileCacheManager) { isOnline }
    private val locationEngine = SaudiLocationEngine(appContext)
    private val routingEngine = HybridRoutingEngine()
    val searchEngine = SaudiPlaceSearchEngine()
    private val trafficEngine = LiveTrafficEngine()
    private val voiceEngine = VoiceGuidanceEngine(appContext)
    private val connectivityObserver = ConnectivityObserver(appContext)
    private val database = SaudiGpsDatabase.getInstance(appContext)
    private val settingsStore = SettingsDataStore(appContext)

    private val _state = MutableStateFlow(SaudiNavigationBridge.snapshot.value)
    val state: StateFlow<CarNavigationSnapshot> = _state.asStateFlow()

    @Volatile
    private var isOnline: Boolean = true
    private var wrongWayTicks = 0
    private var carSlowTrafficTicks = 0
    private val announcedCarRadarIds = HashSet<String>()
    private var lastCarAlertId: String? = null
    private var lastRerouteMs = 0L
    private var navManagerStarted = false
    private var rerouteJob: Job? = null
    private val navManagerCallback = object : NavigationManagerCallback {
        override fun onStopNavigation() {
            stopNavigation()
        }

        override fun onAutoDriveEnabled() {
            // Live GPS stays primary on real devices; no-op satisfies Car App Library contract.
        }
    }

    override fun onCreate(owner: LifecycleOwner) {
        LocalStreetGraph.init(appContext)
        OfflineRouteCache.init(appContext)
        SaudiSpeedLimitEngine.ensureLoadedFromDisk(appContext)
        trafficEngine.bindContext(appContext)
        mapRenderer.onSurfaceRecenterClick = { recenterMap() }
        mapRenderer.attach()
        runCatching {
            carContext.getCarService(NavigationManager::class.java)
                .setNavigationManagerCallback(navManagerCallback)
        }

        scope.launch {
            connectivityObserver.isOnline.collect { online ->
                isOnline = online
                mapRenderer.requestRedraw()
            }
        }
        scope.launch {
            tileCacheManager.tileVersion.collect {
                mapRenderer.requestRedraw()
            }
        }
        scope.launch {
            settingsStore.settingsFlow.collect { settings ->
                val updated = _state.value.copy(
                    language = settings.language,
                    distanceUnit = settings.distanceUnit,
                    realisticModeEnabled = settings.realisticModeEnabled,
                    defaultMapLayer = settings.defaultMapLayer
                )
                _state.value = updated
                mapRenderer.updateSnapshot(updated)
                voiceEngine.configureVoice(settings.selectedVoiceId, settings.voiceStylePreset)
            }
        }
        scope.launch {
            database.savedPlaceDao().observeAll().collect { saved ->
                if (!SaudiNavigationBridge.isPhoneSessionAttached) {
                    _state.value = _state.value.copy(savedPlaces = saved.map { it.toDomain() })
                }
            }
        }
        scope.launch {
            SaudiNavigationBridge.snapshot.collect { bridgeSnap ->
                if (SaudiNavigationBridge.isPhoneSessionAttached) {
                    _state.value = bridgeSnap
                    mapRenderer.updateSnapshot(bridgeSnap)
                    syncNavigationManager(bridgeSnap)
                }
            }
        }

        // Autonomous GPS tracking when phone Activity isn't open
        if (locationEngine.hasLocationPermission()) {
            locationEngine.startTracking()
        }
        scope.launch {
            locationEngine.telemetry.collect { telemetry ->
                if (SaudiNavigationBridge.isPhoneSessionAttached) return@collect
                val loc = telemetry.displayLocation ?: return@collect
                if (!GeoMath.isInsideSaudiArabia(loc)) return@collect
                handleAutonomousLocation(loc, telemetry)
            }
        }
    }

    override fun onDestroy(owner: LifecycleOwner) {
        rerouteJob?.cancel()
        stopNavigationManagerIfNeeded()
        runCatching {
            carContext.getCarService(NavigationManager::class.java).clearNavigationManagerCallback()
        }
        locationEngine.stopTracking()
        connectivityObserver.unregister()
        voiceEngine.shutdown()
        tileCacheManager.close()
        scope.cancel()
    }

    fun startNavigationTo(place: SaudiPlace) {
        mapRenderer.setPreviewPin(null)
        if (SaudiNavigationBridge.isPhoneSessionAttached && SaudiNavigationBridge.onCarStartNavigationToPlace != null) {
            SaudiNavigationBridge.requestStartNavigation(place)
            return
        }
        scope.launch {
            val snap = _state.value
            val origin = snap.currentLocation
            val settings = runCatching { settingsStore.settingsFlow.first() }.getOrDefault(AppSettings())
            val routes = runCatching {
                routingEngine.calculateRoutes(
                    origin = origin,
                    originName = if (snap.language == AppLanguage.ARABIC) "موقعي الحالي" else "Current GPS",
                    destination = place,
                    options = RouteOptions(transportMode = TransportMode.DRIVING, preference = settings.defaultRoutePreference),
                    allowOnline = isOnline && !settings.forceOfflineMode,
                    driverHeadingDeg = snap.headingDegrees.takeIf { snap.speedKmh >= 5f }
                )
            }.getOrDefault(emptyList())
            val rawChosen = routes.firstOrNull() ?: return@launch
            val reportsNow = snap.communityReports + trafficEngine.liveRoadReports.value
            val chosen = enrichCarRouteWithTraffic(rawChosen, reportsNow)
            val allowNet = isOnline && !settings.forceOfflineMode
            wrongWayTicks = 0
            carSlowTrafficTicks = 0
            announcedCarRadarIds.clear()
            lastCarAlertId = null
            val navSnap = snap.copy(
                isNavigating = true,
                activeRoute = chosen,
                currentStepIndex = 0,
                remainingDistanceMeters = chosen.totalDistanceMeters,
                remainingDurationSeconds = chosen.totalDurationSeconds,
                distanceToNextStepMeters = chosen.steps.firstOrNull()?.distanceMeters ?: 0.0,
                onRouteAlerts = emptyList()
            )
            _state.value = navSnap
            mapRenderer.updateSnapshot(navSnap)
            syncNavigationManager(navSnap)
            refreshCarRouteCorridorTrafficAsync(chosen.id, chosen.geometry, allowNet)

            if (!navSnap.isVoiceMuted) {
                chosen.steps.firstOrNull()?.instruction(navSnap.language)?.let { cue ->
                    voiceEngine.speak(cue, navSnap.language, isOnline, "car_start_${chosen.id}")
                }
            }
        }
    }

    fun stopNavigation() {
        voiceEngine.stopSpeaking()
        rerouteJob?.cancel()
        if (SaudiNavigationBridge.isPhoneSessionAttached && SaudiNavigationBridge.onCarStopNavigation != null) {
            SaudiNavigationBridge.requestStopNavigation()
            return
        }
        wrongWayTicks = 0
        carSlowTrafficTicks = 0
        announcedCarRadarIds.clear()
        lastCarAlertId = null
        val next = _state.value.copy(
            isNavigating = false,
            activeRoute = null,
            currentStepIndex = 0,
            remainingDistanceMeters = 0.0,
            remainingDurationSeconds = 0.0,
            distanceToNextStepMeters = 0.0,
            activeRoadAlert = null,
            onRouteAlerts = emptyList()
        )
        _state.value = next
        mapRenderer.updateSnapshot(next)
        stopNavigationManagerIfNeeded()
    }

    fun rerouteNow() {
        if (SaudiNavigationBridge.isPhoneSessionAttached && SaudiNavigationBridge.onCarReroute != null) {
            SaudiNavigationBridge.requestReroute()
            return
        }
        val snap = _state.value
        val route = snap.activeRoute ?: return
        triggerAutonomousReroute(snap.currentLocation, route.destination, snap.headingDegrees.takeIf { snap.speedKmh >= 5f })
    }

    fun toggleVoiceMute() {
        if (SaudiNavigationBridge.isPhoneSessionAttached && SaudiNavigationBridge.onCarToggleVoiceMute != null) {
            voiceEngine.stopSpeaking()
            SaudiNavigationBridge.requestToggleVoiceMute()
            return
        }
        val nextMuted = !_state.value.isVoiceMuted
        if (nextMuted) voiceEngine.stopSpeaking()
        _state.value = _state.value.copy(isVoiceMuted = nextMuted)
    }

    fun recenterMap() {
        if (SaudiNavigationBridge.isPhoneSessionAttached && SaudiNavigationBridge.onCarRecenter != null) {
            SaudiNavigationBridge.requestRecenter()
        } else {
            val liveLoc = locationEngine.telemetry.value.displayLocation
                ?.takeIf { GeoMath.isInsideSaudiArabia(it) }
            if (liveLoc != null) {
                val updated = _state.value.copy(currentLocation = liveLoc)
                _state.value = updated
                mapRenderer.updateSnapshot(updated)
            }
        }
        mapRenderer.recenter()
    }

    fun handleNavigationIntent(intent: Intent?) {
        if (intent == null) return
        if (intent.action != CarContext.ACTION_NAVIGATE) return
        val uri = intent.data ?: return
        if (uri.scheme != "geo") return
        val ssp = uri.schemeSpecificPart ?: return
        val parts = ssp.split("?", limit = 2)
        val coordsPart = parts[0].trim()
        val queryPart = parts.getOrNull(1)
            ?.split("&")
            ?.firstOrNull { it.startsWith("q=") }
            ?.removePrefix("q=")
            ?.let { runCatching { java.net.URLDecoder.decode(it, "UTF-8") }.getOrDefault(it) }
            ?.trim()

        val latLon = coordsPart.split(",")
        val lat = latLon.getOrNull(0)?.toDoubleOrNull()
        val lon = latLon.getOrNull(1)?.toDoubleOrNull()
        if (lat != null && lon != null && !(lat == 0.0 && lon == 0.0)) {
            val point = GeoPoint(lat, lon)
            val label = queryPart?.takeIf { it.isNotBlank() }
                ?: if (_state.value.language == AppLanguage.ARABIC) "وجهة صوتية" else "Voice Destination"
            val place = SaudiPlace(
                id = "car_geo_${lat}_${lon}",
                nameEn = label,
                nameAr = label,
                subtitleEn = "${"%.4f".format(lat)}, ${"%.4f".format(lon)}",
                subtitleAr = "${"%.4f".format(lat)}, ${"%.4f".format(lon)}",
                regionEn = "Saudi Arabia",
                regionAr = "المملكة العربية السعودية",
                category = PlaceCategory.DISTRICT,
                location = point
            )
            startNavigationTo(place)
        } else if (!queryPart.isNullOrBlank()) {
            scope.launch {
                val snap = _state.value
                val match = searchEngine.searchCombined(
                    query = queryPart,
                    language = snap.language,
                    allowOnline = isOnline,
                    categoryFilter = null,
                    cachedPlaces = snap.savedPlaces,
                    biasLocation = snap.currentLocation
                ).firstOrNull()
                if (match != null) {
                    startNavigationTo(match)
                }
            }
        }
    }

    private fun handleAutonomousLocation(loc: GeoPoint, telemetry: GpsTelemetry) {
        val snap = _state.value
        val speedKmh = telemetry.speedKmh ?: 0f
        val route = snap.activeRoute
        if (!snap.isNavigating || route == null) {
            val next = snap.copy(
                currentLocation = loc,
                headingDegrees = telemetry.effectiveHeading,
                speedKmh = speedKmh
            )
            _state.value = next
            mapRenderer.updateSnapshot(next)
            return
        }

        val rawPos = telemetry.rawLocation ?: loc
        val distToDest = GeoMath.distanceMeters(rawPos, route.destination.location)
        val rawSnap = GeoMath.snapToPolyline(rawPos, route.geometry)
        var remDist = 0.0
        if (rawSnap != null && rawSnap.segmentIndex < route.geometry.lastIndex) {
            remDist += GeoMath.distanceMeters(rawSnap.snappedPoint, route.geometry[rawSnap.segmentIndex + 1])
            for (i in (rawSnap.segmentIndex + 1) until route.geometry.lastIndex) {
                remDist += GeoMath.distanceMeters(route.geometry[i], route.geometry[i + 1])
            }
        } else {
            remDist = distToDest
        }

        if (distToDest <= 18.0 || (distToDest <= 23.0 && remDist <= 25.0)) {
            if (!snap.isVoiceMuted) {
                val destName = route.destination.displayName(snap.language)
                val msg = if (snap.language == AppLanguage.ARABIC) {
                    "لقد وصلت بنجاح إلى $destName"
                } else {
                    "You have arrived successfully at $destName"
                }
                voiceEngine.speak(msg, snap.language, isOnline, "car_arrived_${route.id}")
            }
            stopNavigation()
            return
        }

        val (stepIdx, distToStep) = SaudiGpsViewModel.computeActiveStepIndex(
            route = route,
            currentSnap = rawSnap,
            currentStepIndex = snap.currentStepIndex,
            rawPos = rawPos
        )
        val forwardHeading = SaudiGpsViewModel.computeRouteForwardHeading(
            route = route,
            currentPos = rawPos,
            currentStepIndex = stepIdx,
            telemetry = telemetry,
            precomputedSnap = rawSnap
        )
        val routeTangent = SaudiGpsViewModel.computeRouteTangentDegrees(
            route = route,
            currentPos = rawPos,
            currentStepIndex = stepIdx,
            precomputedSnap = rawSnap
        )
        val headingDiff = if (telemetry.isMoving && telemetry.gpsBearingDegrees != null && routeTangent != null) {
            kotlin.math.abs(GeoMath.normalizeAngleDiff(routeTangent, telemetry.gpsBearingDegrees))
        } else 0f

        if (speedKmh >= 8f && headingDiff > 112f) {
            wrongWayTicks++
        } else if (headingDiff < 75f) {
            wrongWayTicks = 0
        }

        val offRoute = rawSnap != null && SaudiGpsViewModel.isOffRouteOrWrongWay(
            snapDistanceMeters = rawSnap.distanceMeters,
            headingDiffDeg = headingDiff,
            speedKmh = speedKmh,
            isWalking = false,
            consecutiveWrongWayTicks = wrongWayTicks
        )
        if (offRoute) {
            val now = System.currentTimeMillis()
            if (now - lastRerouteMs > 2_000L && rerouteJob?.isActive != true) {
                lastRerouteMs = now
                triggerAutonomousReroute(rawPos, route.destination, telemetry.gpsBearingDegrees)
            }
        }

        val avgSpeedMps = (route.totalDistanceMeters / route.totalDurationSeconds.coerceAtLeast(1.0)).coerceIn(2.0, 35.0)
        val remDur = (remDist / avgSpeedMps).coerceIn(60.0, 72.0 * 3600.0)

        carSlowTrafficTicks = when {
            route.transportMode == TransportMode.DRIVING && speedKmh in 0.5f..24f -> carSlowTrafficTicks + 1
            speedKmh >= 28f -> 0
            else -> carSlowTrafficTicks
        }
        val updatedRoute = if (route.transportMode == TransportMode.DRIVING && rawSnap != null) {
            val probedSpans = com.example.data.saudi.SaudiRoadGraph.applyLiveGpsTrafficProbe(
                geometry = route.geometry,
                currentSpans = route.trafficSpans,
                currentStep = route.steps.getOrNull(stepIdx),
                snappedSegmentIndex = rawSnap.segmentIndex,
                realGpsSpeedKmh = speedKmh,
                consecutiveSlowTicks = carSlowTrafficTicks,
                distanceToNextStepMeters = distToStep
            )
            if (probedSpans != route.trafficSpans) route.copy(trafficSpans = probedSpans) else route
        } else {
            route
        }

        val alerts = SaudiGpsViewModel.computeOnRouteAlerts(
            route = updatedRoute,
            currentLocation = rawPos,
            currentSnap = rawSnap,
            reports = snap.communityReports + trafficEngine.liveRoadReports.value,
            maxForwardMeters = SaudiGpsViewModel.fullRouteScanMeters(updatedRoute),
            maxLateralMeters = 65.0,
            speedCameras = trafficEngine.allKnownSpeedCameras()
        )
        val topAlert = alerts.firstOrNull {
            it.forwardDistanceMeters <= SaudiGpsViewModel.alertTriggerRadiusMeters(it.type)
        }?.toProximityAlert()
        if (topAlert != null && topAlert.id != lastCarAlertId) {
            lastCarAlertId = topAlert.id
            val shouldBeep = if (topAlert.type == HazardType.SPEED_CAMERA) {
                announcedCarRadarIds.add(topAlert.id)
            } else {
                true
            }
            if (shouldBeep) {
                voiceEngine.playHazardAlert(
                    type = topAlert.type,
                    distanceMeters = topAlert.distanceMeters,
                    language = snap.language,
                    speakVoice = !snap.isVoiceMuted && topAlert.type != HazardType.SPEED_CAMERA,
                    dedupeKey = "car_prox_${topAlert.id}"
                )
            }
        } else if (topAlert == null) {
            lastCarAlertId = null
        }

        if (stepIdx != snap.currentStepIndex && !snap.isVoiceMuted) {
            updatedRoute.steps.getOrNull(stepIdx)?.instruction(snap.language)?.let { cue ->
                voiceEngine.speak(cue, snap.language, isOnline, "car_step_$stepIdx")
            }
        }

        val carSpeedLimit = SaudiSpeedLimitEngine.resolveCurrentSpeedLimit(
            location = rawSnap?.takeIf { it.distanceMeters <= 24.0 }?.snappedPoint ?: loc,
            currentStep = updatedRoute.steps.getOrNull(stepIdx),
            nearbyCameras = trafficEngine.allKnownSpeedCameras(),
            activeAlert = topAlert
        )
        val next = snap.copy(
            currentLocation = rawSnap?.takeIf { it.distanceMeters <= 18.0 }?.snappedPoint ?: loc,
            headingDegrees = forwardHeading,
            speedKmh = speedKmh,
            activeRoute = updatedRoute,
            currentStepIndex = stepIdx,
            remainingDistanceMeters = remDist,
            remainingDurationSeconds = remDur,
            distanceToNextStepMeters = distToStep,
            activeRoadAlert = topAlert,
            onRouteAlerts = alerts,
            currentSpeedLimitKmh = carSpeedLimit.limitKmh
        )
        _state.value = next
        mapRenderer.updateSnapshot(next)
        syncNavigationManager(next)
    }

    private fun triggerAutonomousReroute(from: GeoPoint, destination: SaudiPlace, headingDeg: Float?) {
        rerouteJob?.cancel()
        rerouteJob = scope.launch {
            val snap = _state.value
            val routes = runCatching {
                routingEngine.calculateRoutes(
                    origin = from,
                    originName = if (snap.language == AppLanguage.ARABIC) "موقعي الحالي" else "Live GPS",
                    destination = destination,
                    options = RouteOptions(transportMode = TransportMode.DRIVING),
                    allowOnline = isOnline,
                    activeRouteHint = snap.activeRoute,
                    driverHeadingDeg = headingDeg
                )
            }.getOrDefault(emptyList())
            val rawChosen = routes.firstOrNull() ?: return@launch
            val chosen = enrichCarRouteWithTraffic(
                rawChosen,
                snap.communityReports + trafficEngine.liveRoadReports.value
            )
            wrongWayTicks = 0
            val next = _state.value.copy(
                activeRoute = chosen,
                currentStepIndex = 0,
                remainingDistanceMeters = chosen.totalDistanceMeters,
                remainingDurationSeconds = chosen.totalDurationSeconds,
                distanceToNextStepMeters = chosen.steps.firstOrNull()?.distanceMeters ?: 0.0
            )
            _state.value = next
            mapRenderer.updateSnapshot(next)
            syncNavigationManager(next)
            refreshCarRouteCorridorTrafficAsync(chosen.id, chosen.geometry, isOnline)
        }
    }

    private fun enrichCarRouteWithTraffic(
        route: NavigationRoute,
        reports: List<CommunityReport>
    ): NavigationRoute {
        val classified = com.example.data.saudi.SaudiRoadGraph.classifyTrafficSpans(
            geometry = route.geometry,
            steps = route.steps,
            activeReports = reports
        )
        val merged = com.example.data.saudi.SaudiRoadGraph.mergeTrafficSpans(
            geometrySize = route.geometry.size,
            base = route.trafficSpans,
            overlay = classified
        )
        return if (merged != route.trafficSpans) route.copy(trafficSpans = merged) else route
    }

    private fun refreshCarRouteCorridorTrafficAsync(
        routeId: String,
        geometry: List<GeoPoint>,
        allowNet: Boolean
    ) {
        if (!allowNet || geometry.size < 2) return
        scope.launch(Dispatchers.IO) {
            val corridorReports = trafficEngine.refreshFullRouteCorridor(geometry, isOnline = true)
            val current = _state.value
            val active = current.activeRoute ?: return@launch
            if (active.id != routeId) return@launch
            val allReports = current.communityReports + corridorReports
            val updated = enrichCarRouteWithTraffic(active, allReports)
            val refreshedAlerts = SaudiGpsViewModel.computeOnRouteAlerts(
                route = updated,
                currentLocation = current.currentLocation,
                reports = allReports,
                maxForwardMeters = SaudiGpsViewModel.fullRouteScanMeters(updated),
                maxLateralMeters = 65.0,
                speedCameras = trafficEngine.allKnownSpeedCameras()
            )
            val topAlert = refreshedAlerts.firstOrNull {
                it.forwardDistanceMeters <= SaudiGpsViewModel.alertTriggerRadiusMeters(it.type)
            }?.toProximityAlert()
            val next = current.copy(
                activeRoute = updated,
                onRouteAlerts = refreshedAlerts,
                activeRoadAlert = topAlert ?: current.activeRoadAlert
            )
            _state.value = next
            mapRenderer.updateSnapshot(next)
        }
    }

    private fun syncNavigationManager(snap: CarNavigationSnapshot) {
        runCatching {
            val manager = carContext.getCarService(NavigationManager::class.java)
            if (snap.isNavigating && snap.activeRoute != null) {
                if (!navManagerStarted) {
                    manager.navigationStarted()
                    navManagerStarted = true
                }
                buildCarTrip(snap)?.let { trip ->
                    manager.updateTrip(trip)
                }
            } else {
                stopNavigationManagerIfNeeded()
            }
        }
    }

    private fun stopNavigationManagerIfNeeded() {
        if (!navManagerStarted) return
        navManagerStarted = false
        runCatching {
            carContext.getCarService(NavigationManager::class.java).navigationEnded()
        }
    }
}
