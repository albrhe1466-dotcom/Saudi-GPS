package com.example.auto

import android.content.Context
import android.content.Intent
import androidx.car.app.CarAppService
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.Session
import androidx.car.app.navigation.NavigationManager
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
        return SaudiCarNavigationScreen(carContext, ctrl)
    }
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
    private val voiceEngine = VoiceGuidanceEngine(appContext)
    private val connectivityObserver = ConnectivityObserver(appContext)
    private val database = SaudiGpsDatabase.getInstance(appContext)
    private val settingsStore = SettingsDataStore(appContext)

    private val _state = MutableStateFlow(SaudiNavigationBridge.snapshot.value)
    val state: StateFlow<CarNavigationSnapshot> = _state.asStateFlow()

    @Volatile
    private var isOnline: Boolean = true
    private var wrongWayTicks = 0
    private var lastRerouteMs = 0L
    private var navManagerStarted = false
    private var rerouteJob: Job? = null

    override fun onCreate(owner: LifecycleOwner) {
        LocalStreetGraph.init(appContext)
        OfflineRouteCache.init(appContext)
        mapRenderer.attach()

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
                _state.value = _state.value.copy(
                    language = settings.language,
                    distanceUnit = settings.distanceUnit
                )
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
            val chosen = routes.firstOrNull() ?: return@launch
            wrongWayTicks = 0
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

            if (!navSnap.isVoiceMuted) {
                chosen.steps.firstOrNull()?.instruction(navSnap.language)?.let { cue ->
                    voiceEngine.speak(cue, navSnap.language, isOnline, "car_start_${chosen.id}")
                }
            }
        }
    }

    fun stopNavigation() {
        rerouteJob?.cancel()
        if (SaudiNavigationBridge.isPhoneSessionAttached && SaudiNavigationBridge.onCarStopNavigation != null) {
            SaudiNavigationBridge.requestStopNavigation()
            return
        }
        wrongWayTicks = 0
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
            SaudiNavigationBridge.requestToggleVoiceMute()
            return
        }
        _state.value = _state.value.copy(isVoiceMuted = !_state.value.isVoiceMuted)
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
        val headingDiff = if (telemetry.isMoving && telemetry.gpsBearingDegrees != null) {
            kotlin.math.abs(GeoMath.normalizeAngleDiff(forwardHeading, telemetry.gpsBearingDegrees))
        } else 0f

        if (speedKmh >= 8f && headingDiff > 115f) {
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
            if (now - lastRerouteMs > 3_000L && rerouteJob?.isActive != true) {
                lastRerouteMs = now
                triggerAutonomousReroute(rawPos, route.destination, telemetry.gpsBearingDegrees)
            }
        }

        val avgSpeedMps = (route.totalDistanceMeters / route.totalDurationSeconds.coerceAtLeast(1.0)).coerceIn(2.0, 35.0)
        val remDur = (remDist / avgSpeedMps).coerceIn(60.0, 72.0 * 3600.0)
        val alerts = SaudiGpsViewModel.computeOnRouteAlerts(
            route = route,
            currentLocation = rawPos,
            currentSnap = rawSnap,
            reports = snap.communityReports,
            maxForwardMeters = 600.0
        )

        if (stepIdx != snap.currentStepIndex && !snap.isVoiceMuted) {
            route.steps.getOrNull(stepIdx)?.instruction(snap.language)?.let { cue ->
                voiceEngine.speak(cue, snap.language, isOnline, "car_step_$stepIdx")
            }
        }

        val next = snap.copy(
            currentLocation = rawSnap?.takeIf { it.distanceMeters <= 18.0 }?.snappedPoint ?: loc,
            headingDegrees = forwardHeading,
            speedKmh = speedKmh,
            currentStepIndex = stepIdx,
            remainingDistanceMeters = remDist,
            remainingDurationSeconds = remDur,
            distanceToNextStepMeters = distToStep,
            activeRoadAlert = alerts.firstOrNull()?.toProximityAlert(),
            onRouteAlerts = alerts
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
            val chosen = routes.firstOrNull() ?: return@launch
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
