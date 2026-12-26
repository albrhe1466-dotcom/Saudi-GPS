package com.example.viewmodel

import android.app.Application
import android.content.Intent
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.auto.CarNavigationSnapshot
import com.example.auto.SaudiNavigationBridge
import com.example.data.local.*
import com.example.data.saudi.SaudiAtlasData
import com.example.data.saudi.SaudiRoadGraph
import com.example.engine.*
import com.example.model.*
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max

enum class MainSection(val route: String) {
    MAP("map"),
    REAL_LIFE("real_life"),
    SAVED("saved"),
    SETTINGS("settings")
}

data class SaudiGpsUiState(
    val currentSection: MainSection = MainSection.MAP,
    val settings: AppSettings = AppSettings(),
    val isDeviceOnline: Boolean = true,
    val gpsTelemetry: GpsTelemetry = GpsTelemetry(),
    val devicePitchDegrees: Float = 0f,
    val camera: MapCameraState = MapCameraState(),
    val isCameraFollowingGps: Boolean = true,
    val is3DMode: Boolean = false,
    val activeLayer: MapLayer = MapLayer.SATELLITE,
    val show3DBuildings: Boolean = false,
    val showTrafficOverlay: Boolean = false,
    val showTransitOverlay: Boolean = false,
    val showSatelliteLabels: Boolean = true,
    val realLifeMode: RealLifeMode = RealLifeMode.SATELLITE_REALITY,
    val customStartPoint: SaudiPlace? = null,
    val isPickingOriginOnMap: Boolean = false,
    val activePoiCategoryFilter: PlaceCategory? = null,
    val selectedPlace: SaudiPlace? = null,
    val selectedPlacePhotos: List<PlacePhoto> = emptyList(),
    val destinationPlace: SaudiPlace? = null,
    val routeOptions: RouteOptions = RouteOptions(transportMode = TransportMode.DRIVING),
    val calculatedRoutes: List<NavigationRoute> = emptyList(),
    val selectedRouteIndex: Int = 0,
    val isCalculatingRoute: Boolean = false,
    val routeError: String? = null,
    val activeSession: ActiveNavigationSession? = null,
    val searchQuery: String = "",
    val searchResults: List<SaudiPlace> = emptyList(),
    val isSearching: Boolean = false,
    val trafficStatus: TrafficStatus = TrafficStatus.Idle,
    val savedPlaces: List<SavedPlaceEntity> = emptyList(),
    val savedRoutes: List<SavedRouteEntity> = emptyList(),
    val recentSearches: List<String> = emptyList(),
    val communityReports: List<CommunityReport> = emptyList(),
    val liveRoadReports: List<CommunityReport> = emptyList(),
    val liveSpeedCameras: List<SaudiSpeedCamera> = emptyList(),
    val offlineRegions: List<OfflineRegionPack> = SaudiAtlasData.offlineRegions,
    val liveNeighborhoodPois: List<SaudiPlace> = emptyList(),
    val cacheSizeBytes: Long = 0L,
    val voiceMode: VoiceEngineMode = VoiceEngineMode.OFFLINE_GPS_ARABIC_TTS,
    val availableVoices: List<VoiceOption> = emptyList(),
    val lastVoiceError: String? = null,
    val currentSpeedLimit: RoadSpeedLimitInfo? = null,
    val availableUpdate: AppUpdateInfo? = null,
    val statusSnackbar: String? = null
) {
    val allRoadReports: List<CommunityReport>
        get() = if (liveRoadReports.isEmpty()) communityReports else communityReports + liveRoadReports

    val allSpeedCameras: List<SaudiSpeedCamera>
        get() {
            val base = SaudiAtlasData.knownSpeedCameras
            if (liveSpeedCameras.isEmpty()) return base
            val merged = ArrayList<SaudiSpeedCamera>(base.size + liveSpeedCameras.size)
            merged.addAll(base)
            for (cam in liveSpeedCameras) {
                if (base.none { GeoMath.distanceMeters(it.location, cam.location) < 80.0 }) {
                    merged.add(cam)
                }
            }
            return merged
        }

    val isEffectivelyOnline: Boolean
        get() = isDeviceOnline && !settings.forceOfflineMode

    val selectedRoute: NavigationRoute?
        get() = calculatedRoutes.getOrNull(selectedRouteIndex)

    val is3DViewActive: Boolean
        get() = is3DMode || camera.tiltDegrees > 15f

    val isGpsOutsideSaudi: Boolean
        get() {
            val loc = gpsTelemetry.displayLocation ?: return false
            return !GeoMath.isInsideSaudiArabia(loc)
        }

    /**
     * Resolves the active origin point for distance readouts, nearby POIs, and routing:
     * 1. Custom picked Saudi start point (if user chose one)
     * 2. Live GPS (ONLY if inside Saudi Arabia — prevents 12,038 km California emulator routes!)
     * 3. Current Saudi map viewport center
     */
    val effectiveOriginPoint: GeoPoint
        get() = customStartPoint?.location
            ?: gpsTelemetry.displayLocation?.takeIf { GeoMath.isInsideSaudiArabia(it) }
            ?: camera.center

    /**
     * 100% Offline nearby Saudi POIs (Malls, Hotels, Mosques, Hospitals, Fuel) sorted by distance
     * from live GPS (or active Saudi start origin).
     */
    val nearbyFilteredPois: List<SaudiPlace>
        get() {
            val filter = activePoiCategoryFilter ?: return emptyList()
            val ref = effectiveOriginPoint
            val combined = LinkedHashMap<String, SaudiPlace>()
            liveNeighborhoodPois.filter { it.category == filter }.forEach { combined[it.id] = it }
            SaudiAtlasData.mapPoiPlaces.filter { it.category == filter }.forEach { combined.putIfAbsent(it.id, it) }
            return combined.values
                .sortedBy { GeoMath.distanceMeters(ref, it.location) }
                .take(16)
        }

    /**
     * Exact position for the glossy 3D Moving Navigation Arrow during active guidance.
     * Strictly prioritizes the road-snapped lane coordinate ([ActiveNavigationSession.snappedArrowPoint])
     * so the navigation arrow stays locked onto actual road geometry and never drifts onto buildings!
     */
    val navigationArrowLocation: GeoPoint?
        get() {
            val session = activeSession ?: return gpsTelemetry.displayLocation
            if (customStartPoint == null) {
                session.snappedArrowPoint?.let { return it }
                val liveGps = gpsTelemetry.displayLocation
                if (liveGps != null && GeoMath.isInsideSaudiArabia(liveGps)) {
                    return liveGps
                }
            }
            val route = session.activeRoute
            return route.steps.getOrNull(session.currentStepIndex)?.location
                ?: route.geometry.firstOrNull()
                ?: effectiveOriginPoint
        }

    /**
     * Smooth straight-ahead heading in degrees for the glossy 3D Moving Navigation Arrow.
     * Reads the precomputed [ActiveNavigationSession.cachedHeadingDeg] in O(1) time so UI
     * recompositions and Android Auto NEVER run polyline snapping on the main thread!
     */
    val navigationArrowHeadingDeg: Float
        get() = activeSession?.cachedHeadingDeg ?: gpsTelemetry.effectiveHeading

    /**
     * Current street / road name displayed in the floating capsule under the 3D arrow.
     */
    fun currentNavigationRoadName(): String? {
        val session = activeSession ?: return null
        val step = session.activeRoute.steps.getOrNull(session.currentStepIndex)
        return step?.roadName(settings.language)?.takeIf { it.isNotBlank() }
            ?: session.activeRoute.destination.displayName(settings.language)
    }

    fun effectiveOriginLabel(language: AppLanguage): String {
        val isAr = language == AppLanguage.ARABIC
        customStartPoint?.let {
            return if (isAr) "البداية: ${it.displayName(language)}" else "Start: ${it.displayName(language)}"
        }
        val liveGps = gpsTelemetry.displayLocation
        if (liveGps != null && GeoMath.isInsideSaudiArabia(liveGps)) {
            return if (isAr) "موقعي الحالي" else "Current GPS"
        }
        return if (isAr) "مركز الخريطة (الرياض)" else "Map View Center"
    }
}

class SaudiGpsViewModel(application: Application) : AndroidViewModel(application) {

    private val database = SaudiGpsDatabase.getInstance(application)
    private val settingsStore = SettingsDataStore(application)
    val locationEngine = SaudiLocationEngine(application)
    val tileCacheManager = TileCacheManager(application)
    private val routingEngine = HybridRoutingEngine()
    private val searchEngine = SaudiPlaceSearchEngine()
    private val trafficEngine = LiveTrafficEngine()
    private val livePoiEngine = LiveNeighborhoodPoiEngine(application)
    private val placePhotoEngine = PlacePhotoEngine(application)
    private val voiceEngine = VoiceGuidanceEngine(application)
    private val connectivityObserver = ConnectivityObserver(application)

    private val _uiState = MutableStateFlow(SaudiGpsUiState())
    val uiState: StateFlow<SaudiGpsUiState> = _uiState.asStateFlow()

    /**
     * Dedicated high-frequency Map Camera stream strictly isolated from [uiState].
     * Pinching, zooming, panning, rotating, and GPS tracking mutate ONLY this flow so
     * MainActivity, HomeScreen, and the Driving HUD NEVER recompose during gestures!
     */
    private val _cameraState = MutableStateFlow(MapCameraState())
    val cameraState: StateFlow<MapCameraState> = _cameraState.asStateFlow()

    private var searchJob: Job? = null
    private var photoFetchJob: Job? = null
    private var rerouteJob: Job? = null
    private var navProgressJob: Job? = null
    private var arrivalCloseJob: Job? = null
    private val downloadJobs = HashMap<String, Job>()
    private var lastAutoRerouteMillis = 0L
    private var lastProcessedFixMillis = 0L
    private var hasCenteredOnFirstGpsFix = false
    private var consecutiveWrongWayTicks = 0
    private var consecutiveTrafficSlowTicks = 0
    private var recentPeakHighwaySpeedKmh: Float = 0f
    @Volatile private var liveClearHorizonSegIdx: Int = -1
    private var lastConsumedExternalIntentSignature: String? = null
    private val announcedRadarIds = mutableSetOf<String>()

    private var lastAppliedRealisticMode: Boolean? = null
    private var lastAppliedDefaultMapLayer: MapLayer? = null

    private inline fun updateCamera(transform: (MapCameraState) -> MapCameraState): MapCameraState {
        val next = transform(_cameraState.value)
        _cameraState.value = next
        val next3D = next.tiltDegrees > 15f
        val cur = _uiState.value
        if (cur.isCameraFollowingGps != next.followGps || cur.is3DMode != next3D) {
            _uiState.update {
                it.copy(
                    isCameraFollowingGps = next.followGps,
                    is3DMode = next3D
                )
            }
        }
        return next
    }

    init {
        OfflineRouteCache.init(application)
        LocalStreetGraph.init(application)
        SaudiSpeedLimitEngine.ensureLoadedFromDisk(application)
        trafficEngine.bindContext(application)
        observeSettings()
        observeConnectivity()
        observeLocation()
        observeDatabase()
        observeLiveNeighborhoodPois()
        observeVoiceEngine()
        setupAndroidAutoBridge()
        refreshCacheSize()
        refreshTrafficIfNeeded()
        checkForAppUpdate()
    }

    private var dismissedUpdateVersionCode: Int = 0

    private fun checkForAppUpdate() {
        viewModelScope.launch {
            val persistedDismissed = runCatching {
                settingsStore.dismissedUpdateVersionCodeFlow.first()
            }.getOrDefault(dismissedUpdateVersionCode)
            dismissedUpdateVersionCode = max(dismissedUpdateVersionCode, persistedDismissed)
            val online = _uiState.value.isDeviceOnline
            val update = AppUpdateChecker.checkForUpdate(
                currentVersionCode = com.example.BuildConfig.VERSION_CODE,
                currentVersionName = com.example.BuildConfig.VERSION_NAME,
                isOnline = online
            )
            if (update != null && update.versionCode > dismissedUpdateVersionCode) {
                // Immediately flush a fresh triple-mirror vault backup before showing any update news!
                SavedDataVault.syncFullSnapshot(
                    context = getApplication(),
                    places = _uiState.value.savedPlaces,
                    routes = _uiState.value.savedRoutes
                )
                _uiState.update { it.copy(availableUpdate = update) }
            }
        }
    }

    fun checkForAppUpdateManual() {
        viewModelScope.launch {
            val state = _uiState.value
            val isAr = state.settings.language == AppLanguage.ARABIC
            val online = state.isDeviceOnline
            if (!online) {
                showSnackbar(if (isAr) "اتصل بالإنترنت للتحقق من التحديثات" else "Connect to the internet to check for updates")
                return@launch
            }
            val update = AppUpdateChecker.checkForUpdate(
                currentVersionCode = com.example.BuildConfig.VERSION_CODE,
                currentVersionName = com.example.BuildConfig.VERSION_NAME,
                isOnline = true
            )
            if (update != null) {
                _uiState.update { it.copy(availableUpdate = update) }
            } else {
                showSnackbar(
                    if (isAr) "أنت تستخدم أحدث إصدار بالفعل (v${com.example.BuildConfig.VERSION_NAME})"
                    else "You are already on the latest version (v${com.example.BuildConfig.VERSION_NAME})"
                )
            }
        }
    }

    fun dismissUpdateDialog() {
        _uiState.value.availableUpdate?.let { info ->
            dismissedUpdateVersionCode = max(dismissedUpdateVersionCode, info.versionCode)
            val codeToSave = dismissedUpdateVersionCode
            viewModelScope.launch {
                runCatching { settingsStore.updateDismissedUpdateVersionCode(codeToSave) }
            }
        }
        _uiState.update { it.copy(availableUpdate = null) }
    }

    private fun observeLiveNeighborhoodPois() {
        viewModelScope.launch {
            livePoiEngine.pois.collect { discovered ->
                _uiState.update { it.copy(liveNeighborhoodPois = discovered) }
            }
        }
        viewModelScope.launch {
            trafficEngine.liveSpeedCameras.collect { cams ->
                _uiState.update { it.copy(liveSpeedCameras = cams) }
            }
        }
        viewModelScope.launch {
            trafficEngine.liveRoadReports.collect { reports ->
                _uiState.update { it.copy(liveRoadReports = reports) }
            }
        }
    }

    private fun setupAndroidAutoBridge() {
        SaudiNavigationBridge.isPhoneSessionAttached = true
        SaudiNavigationBridge.onCarStartNavigationToPlace = { place ->
            planRouteTo(place, switchToMap = true)
            viewModelScope.launch {
                delay(350L)
                if (_uiState.value.selectedRoute != null && _uiState.value.activeSession == null) {
                    startNavigation()
                }
            }
        }
        SaudiNavigationBridge.onCarStopNavigation = {
            stopNavigation()
        }
        SaudiNavigationBridge.onCarReroute = {
            rerouteNow()
        }
        SaudiNavigationBridge.onCarToggleVoiceMute = {
            toggleNavigationVoiceMute()
        }
        SaudiNavigationBridge.onCarRecenter = {
            recenterOnGps()
        }
        // Strictly off the UI main thread (Dispatchers.Default) so Android Auto & Home Widget
        // Binder IPC NEVER stalls map gestures or active 60fps driving!
        viewModelScope.launch(Dispatchers.Default) {
            var lastWidgetSyncKey: String? = null
            var lastWidgetSyncMs = 0L
            _uiState.collect { state ->
                val session = state.activeSession
                SaudiNavigationBridge.publish(
                    CarNavigationSnapshot(
                        language = state.settings.language,
                        distanceUnit = state.settings.distanceUnit,
                        currentLocation = state.navigationArrowLocation ?: state.gpsTelemetry.displayLocation ?: _cameraState.value.center,
                        headingDegrees = state.navigationArrowHeadingDeg,
                        speedKmh = state.gpsTelemetry.speedKmh ?: 0f,
                        isNavigating = session != null,
                        isVoiceMuted = session?.voiceMuted ?: !state.settings.voiceGuidanceEnabled,
                        activeRoute = session?.activeRoute ?: state.selectedRoute,
                        currentStepIndex = session?.currentStepIndex ?: 0,
                        remainingDistanceMeters = session?.remainingDistanceMeters ?: 0.0,
                        remainingDurationSeconds = session?.remainingDurationSeconds ?: 0.0,
                        distanceToNextStepMeters = session?.distanceToNextStepMeters ?: 0.0,
                        activeRoadAlert = session?.activeRoadAlert,
                        onRouteAlerts = session?.onRouteAlerts.orEmpty(),
                        savedPlaces = state.savedPlaces.map { it.toDomain() },
                        liveNeighborhoodPois = state.liveNeighborhoodPois.take(40),
                        communityReports = state.allRoadReports,
                        realisticModeEnabled = state.settings.realisticModeEnabled,
                        defaultMapLayer = state.settings.defaultMapLayer,
                        currentSpeedLimitKmh = state.currentSpeedLimit?.limitKmh
                    )
                )
                val now = System.currentTimeMillis()
                val widgetKey = "${session != null}|${session?.currentStepIndex}|${((session?.distanceToNextStepMeters ?: 0.0) / 50.0).toInt()}|${((session?.remainingDurationSeconds ?: 0.0) / 30.0).toInt()}|${state.settings.language}|${state.settings.distanceUnit}"
                if (widgetKey != lastWidgetSyncKey && (now - lastWidgetSyncMs >= 1_200L || lastWidgetSyncKey == null)) {
                    lastWidgetSyncKey = widgetKey
                    lastWidgetSyncMs = now
                    com.example.widget.SaudiGpsMiniWidgetProvider.updateAllWidgets(getApplication(), state)
                    if (session != null) {
                        com.example.service.SaudiNavigationForegroundService.startOrUpdate(getApplication(), state)
                    } else {
                        com.example.service.SaudiNavigationForegroundService.stop(getApplication())
                    }
                }
                delay(350L)
            }
        }
    }

    private fun observeVoiceEngine() {
        viewModelScope.launch {
            voiceEngine.lastUsedMode.collect { mode ->
                _uiState.update { it.copy(voiceMode = mode) }
            }
        }
        viewModelScope.launch {
            voiceEngine.availableVoices.collect { voices ->
                _uiState.update { it.copy(availableVoices = voices) }
            }
        }
    }

    private fun observeSettings() {
        viewModelScope.launch {
            settingsStore.settingsFlow.collect { settings ->
                voiceEngine.configureVoice(
                    voiceId = settings.selectedVoiceId,
                    stylePreset = settings.voiceStylePreset
                )
                val realisticChanged = lastAppliedRealisticMode != settings.realisticModeEnabled
                val defaultLayerChanged = lastAppliedDefaultMapLayer != settings.defaultMapLayer
                lastAppliedRealisticMode = settings.realisticModeEnabled
                lastAppliedDefaultMapLayer = settings.defaultMapLayer
                _uiState.update { state ->
                    val nextLayer = when {
                        realisticChanged && settings.realisticModeEnabled -> MapLayer.SATELLITE
                        realisticChanged && !settings.realisticModeEnabled ->
                            if (state.activeSession != null && settings.defaultMapLayer != MapLayer.SATELLITE) {
                                MapLayer.NAVIGATION
                            } else {
                                settings.defaultMapLayer
                            }
                        defaultLayerChanged && !settings.realisticModeEnabled -> settings.defaultMapLayer
                        else -> state.activeLayer
                    }
                    val next3D = when {
                        realisticChanged && settings.realisticModeEnabled -> true
                        realisticChanged && !settings.realisticModeEnabled && state.activeSession == null -> false
                        else -> state.show3DBuildings
                    }
                    val nextTraffic = if (realisticChanged && settings.realisticModeEnabled) true else state.showTrafficOverlay
                    val curTilt = _cameraState.value.tiltDegrees
                    val nextTilt = when {
                        realisticChanged && settings.realisticModeEnabled -> max(curTilt, 42f)
                        realisticChanged && !settings.realisticModeEnabled && state.activeSession == null -> 0f
                        else -> curTilt
                    }
                    if (nextTilt != curTilt) {
                        _cameraState.value = _cameraState.value.copy(tiltDegrees = nextTilt)
                    }
                    state.copy(
                        settings = settings,
                        activeLayer = nextLayer,
                        show3DBuildings = next3D,
                        showTrafficOverlay = nextTraffic,
                        is3DMode = nextTilt > 15f,
                        routeOptions = state.routeOptions.copy(preference = settings.defaultRoutePreference)
                    )
                }
                locationEngine.updateMapMatchingContext(
                    routeGeometry = _uiState.value.activeSession?.activeRoute?.geometry.orEmpty(),
                    enabled = settings.mapMatchingEnabled
                )
            }
        }
    }

    private fun observeConnectivity() {
        viewModelScope.launch {
            connectivityObserver.isOnline.collect { online ->
                _uiState.update { it.copy(isDeviceOnline = online) }
                refreshTrafficIfNeeded()
                if (online && _uiState.value.availableUpdate == null) {
                    checkForAppUpdate()
                }
            }
        }
    }

    private fun observeLocation() {
        viewModelScope.launch {
            locationEngine.telemetry.collect { telemetry ->
                val isNewGpsFix = telemetry.lastFixTimestampMillis > 0L &&
                    telemetry.lastFixTimestampMillis != lastProcessedFixMillis
                if (isNewGpsFix) {
                    lastProcessedFixMillis = telemetry.lastFixTimestampMillis
                }

                val currentState = _uiState.value
                val loc = telemetry.displayLocation
                val locInsideSaudi = loc != null && GeoMath.isInsideSaudiArabia(loc)
                val isNavigating = currentState.activeSession != null

                if (isNavigating && isNewGpsFix && loc != null && locInsideSaudi && currentState.customStartPoint == null) {
                    // Immediate lightweight telemetry update (speedometer/GPS pill), then offload
                    // all polyline snapping, forward-heading & ETA math to Dispatchers.Default!
                    _uiState.update { it.copy(gpsTelemetry = telemetry) }
                    scheduleActiveNavigationProgress(loc, telemetry)
                } else {
                    val curCam = _cameraState.value
                    val shouldCenter = !isNavigating && locInsideSaudi &&
                        currentState.customStartPoint == null &&
                        (curCam.followGps || !hasCenteredOnFirstGpsFix)

                    val wasFirstGpsFix = !hasCenteredOnFirstGpsFix
                    if (locInsideSaudi && !hasCenteredOnFirstGpsFix) {
                        hasCenteredOnFirstGpsFix = true
                    }

                    if (shouldCenter && loc != null) {
                        val targetZoom = computeAutoZoom(currentState, telemetry)
                        val targetBearing = if (
                            curCam.tiltDegrees > 15f &&
                            telemetry.isMoving &&
                            (telemetry.speedKmh ?: 0f) >= 5f &&
                            telemetry.gpsBearingDegrees != null
                        ) {
                            telemetry.gpsBearingDegrees
                        } else {
                            curCam.bearing
                        }
                        updateCamera {
                            it.copy(
                                center = loc,
                                zoom = targetZoom,
                                bearing = targetBearing,
                                followGps = true
                            )
                        }
                    }
                    val freeDriveLimit = if (locInsideSaudi && loc != null && !isNavigating) {
                        SaudiSpeedLimitEngine.resolveCurrentSpeedLimit(
                            location = loc,
                            currentStep = null,
                            nearbyCameras = trafficEngine.allKnownSpeedCameras(),
                            activeAlert = null
                        )
                    } else {
                        currentState.currentSpeedLimit
                    }
                    _uiState.update { state ->
                        state.copy(
                            gpsTelemetry = telemetry,
                            currentSpeedLimit = freeDriveLimit
                        )
                    }
                    if (locInsideSaudi && loc != null) {
                        if (curCam.zoom >= 13.4) {
                            livePoiEngine.requestPoisAround(loc, currentState.settings.language, currentState.isEffectivelyOnline)
                        }
                        if (!isNavigating) {
                            LocalStreetGraph.warmAreaAround(loc, currentState.isEffectivelyOnline)
                            tileCacheManager.warmLocalBackdrop(loc, currentState.isEffectivelyOnline, currentState.settings.language)
                        }
                    }
                    // Re-anchor any previewed route immediately to the first real GPS fix so origin/end never misalign
                    if (wasFirstGpsFix && locInsideSaudi && currentState.destinationPlace != null &&
                        currentState.activeSession == null && currentState.customStartPoint == null
                    ) {
                        calculateCurrentRoutes()
                    }
                }
            }
        }
        viewModelScope.launch {
            locationEngine.devicePitchDegrees.collect { pitch ->
                if (_uiState.value.currentSection == MainSection.REAL_LIFE &&
                    _uiState.value.realLifeMode == RealLifeMode.AR_WALKING
                ) {
                    _uiState.update { it.copy(devicePitchDegrees = pitch) }
                }
            }
        }
    }

    private fun computeAutoZoom(state: SaudiGpsUiState, telemetry: GpsTelemetry): Double {
        val cam = _cameraState.value
        if (state.activeSession == null && cam.tiltDegrees < 15f) {
            return cam.zoom.coerceIn(14.5, 17.6)
        }
        val mode = state.activeSession?.activeRoute?.transportMode ?: state.routeOptions.transportMode
        if (mode == TransportMode.WALKING) {
            return 17.8
        }
        val speedKmh = telemetry.speedKmh ?: return max(cam.zoom, 17.4)
        return when {
            speedKmh > 95f -> 16.5
            speedKmh > 60f -> 17.0
            speedKmh > 25f -> 17.4
            else -> 17.6
        }
    }

    private fun observeDatabase() {
        // First reconcile & resurrect any saved places (Home, Work, Hometown, Friends) or saved routes
        // from our triple-mirror SavedDataVault so NOTHING is ever lost across app updates!
        viewModelScope.launch {
            runCatching {
                SavedDataVault.reconcileAndRestore(getApplication(), database)
            }
        }
        viewModelScope.launch {
            database.savedPlaceDao().observeAll().collect { saved ->
                _uiState.update { it.copy(savedPlaces = saved) }
            }
        }
        viewModelScope.launch {
            database.savedRouteDao().observeAll().collect { routes ->
                _uiState.update { it.copy(savedRoutes = routes) }
            }
        }
        viewModelScope.launch {
            database.recentSearchDao().observeRecent().collect { recent ->
                _uiState.update { it.copy(recentSearches = recent.map { r -> r.query }) }
            }
        }
        viewModelScope.launch {
            database.communityReportDao().pruneExpired(System.currentTimeMillis())
            database.communityReportDao().observeActive(System.currentTimeMillis()).collect { entities ->
                _uiState.update { it.copy(communityReports = entities.map { e -> e.toDomain() }) }
            }
        }
        viewModelScope.launch {
            database.offlineRegionDao().observeAll().collect { downloadedEntities ->
                val byId = downloadedEntities.associateBy { it.regionId }
                _uiState.update { state ->
                    val merged = state.offlineRegions.map { pack ->
                        val saved = byId[pack.id]
                        if (saved != null) {
                            pack.copy(
                                isDownloaded = true,
                                downloadedTiles = saved.downloadedTiles,
                                totalTiles = saved.totalTiles,
                                actualSizeBytes = saved.sizeBytes,
                                downloadedAtMillis = saved.downloadedAtMillis
                            )
                        } else {
                            pack.copy(isDownloaded = false, downloadedTiles = 0, actualSizeBytes = 0L)
                        }
                    }
                    state.copy(offlineRegions = merged)
                }
            }
        }
    }

    fun onLocationPermissionResult(granted: Boolean) {
        if (granted) {
            locationEngine.startTracking()
        } else {
            _uiState.update {
                it.copy(gpsTelemetry = it.gpsTelemetry.copy(signalState = GpsSignalState.PERMISSION_REQUIRED))
            }
        }
    }

    fun ensureLocationTrackingStarted() {
        if (locationEngine.hasLocationPermission()) {
            locationEngine.startTracking()
        }
    }

    fun navigateToSection(section: MainSection) {
        val state = _uiState.value
        updateCamera { cam ->
            when (section) {
                MainSection.REAL_LIFE -> {
                    when (state.realLifeMode) {
                        RealLifeMode.REALISTIC_3D -> cam.copy(
                            tiltDegrees = max(cam.tiltDegrees, 42f).coerceIn(25f, 55f),
                            zoom = max(cam.zoom, 15.2)
                        )
                        RealLifeMode.SATELLITE_REALITY -> cam.copy(
                            tiltDegrees = max(cam.tiltDegrees, 42f).coerceIn(25f, 55f),
                            zoom = max(cam.zoom, 15.2)
                        )
                        RealLifeMode.AR_WALKING -> cam
                    }
                }
                MainSection.MAP -> cam.copy(
                    tiltDegrees = if (state.activeSession != null) 42f else if (state.show3DBuildings) 42f else 0f
                )
                else -> cam
            }
        }
        _uiState.update { s ->
            val updatedLayer = if (section == MainSection.REAL_LIFE && s.realLifeMode == RealLifeMode.SATELLITE_REALITY) {
                MapLayer.SATELLITE
            } else if (section == MainSection.MAP && s.activeLayer == MapLayer.SATELLITE && s.activeSession != null &&
                !s.settings.realisticModeEnabled && s.settings.defaultMapLayer != MapLayer.SATELLITE
            ) {
                MapLayer.NAVIGATION
            } else {
                s.activeLayer
            }
            val updated3D = if (section == MainSection.REAL_LIFE && s.realLifeMode != RealLifeMode.AR_WALKING) {
                true
            } else {
                s.show3DBuildings
            }
            s.copy(currentSection = section, activeLayer = updatedLayer, show3DBuildings = updated3D)
        }
        val latest = _uiState.value
        locationEngine.setPitchTrackingEnabled(
            latest.currentSection == MainSection.REAL_LIFE && latest.realLifeMode == RealLifeMode.AR_WALKING
        )
    }

    fun onCameraGesture(panLatDelta: Double, panLonDelta: Double, zoomDelta: Double, rotationDelta: Float) {
        val next = updateCamera { cam ->
            val newLat = (cam.center.latitude + panLatDelta).coerceIn(14.5, 34.0)
            val newLon = (cam.center.longitude + panLonDelta).coerceIn(32.5, 57.5)
            val newZoom = (cam.zoom + zoomDelta).coerceIn(5.0, 19.0)
            val newBearing = (cam.bearing - rotationDelta + 360f) % 360f
            cam.copy(
                center = GeoPoint(newLat, newLon),
                zoom = newZoom,
                bearing = newBearing,
                followGps = false
            )
        }
        val state = _uiState.value
        if (next.zoom >= 13.6 && state.activeSession == null) {
            livePoiEngine.requestPoisAround(next.center, state.settings.language, state.isEffectivelyOnline)
        }
    }

    fun zoomBy(delta: Double) {
        val isNav = _uiState.value.activeSession != null
        updateCamera {
            it.copy(
                zoom = (it.zoom + delta).coerceIn(5.0, 19.0),
                followGps = if (isNav) false else it.followGps
            )
        }
    }

    fun resetCompassNorth() {
        updateCamera { it.copy(bearing = 0f) }
    }

    fun setTilt(tiltDegrees: Float) {
        val clamped = tiltDegrees.coerceIn(0f, 58f)
        updateCamera { it.copy(tiltDegrees = clamped) }
        val inRealLife3D = _uiState.value.currentSection == MainSection.REAL_LIFE &&
            _uiState.value.realLifeMode != RealLifeMode.AR_WALKING
        _uiState.update { it.copy(show3DBuildings = inRealLife3D || clamped > 10f) }
    }

    fun toggle2D3DMode() {
        val go3D = _cameraState.value.tiltDegrees <= 15f
        updateCamera { cam ->
            cam.copy(
                tiltDegrees = if (go3D) 42f else 0f,
                zoom = if (go3D) max(cam.zoom, 15.4) else cam.zoom
            )
        }
        _uiState.update { it.copy(show3DBuildings = go3D) }
    }

    /**
     * Smoothly snaps camera back onto the moving 3D navigation arrow and re-enables follow mode
     * (used by the floating "إعادة التمركز / Re-centre" capsule in active navigation).
     */
    fun recenterNavigationCamera() {
        val state = _uiState.value
        val arrowPos = state.navigationArrowLocation ?: _cameraState.value.center
        val arrowHeading = state.navigationArrowHeadingDeg
        val targetZoom = if (state.activeSession?.activeRoute?.transportMode == TransportMode.WALKING) {
            17.8
        } else {
            max(_cameraState.value.zoom, 17.4)
        }
        updateCamera { cam ->
            cam.copy(
                center = arrowPos,
                zoom = targetZoom,
                bearing = arrowHeading,
                tiltDegrees = if (state.show3DBuildings || state.activeSession != null) 42f else cam.tiltDegrees,
                followGps = true
            )
        }
    }

    fun recenterOnGps() {
        val state = _uiState.value
        if (state.activeSession != null) {
            recenterNavigationCamera()
            return
        }
        val isAr = state.settings.language == AppLanguage.ARABIC
        val gpsLoc = state.gpsTelemetry.displayLocation

        if (state.customStartPoint != null) {
            updateCamera {
                it.copy(
                    center = state.customStartPoint.location,
                    zoom = max(it.zoom, 15.2),
                    followGps = false
                )
            }
            return
        }

        if (gpsLoc != null) {
            if (GeoMath.isInsideSaudiArabia(gpsLoc)) {
                updateCamera {
                    it.copy(
                        center = gpsLoc,
                        zoom = max(it.zoom, 15.5),
                        followGps = true
                    )
                }
            } else {
                showSnackbar(
                    if (isAr) "موقع الجهاز خارج السعودية — اختر نقطة بداية داخل المملكة"
                    else "Device GPS is outside Saudi Arabia — pick a Saudi start point above"
                )
            }
        } else {
            val msg = if (!locationEngine.hasLocationPermission()) {
                if (isAr) "يرجى منح إذن الموقع لتحديد موقعك الفعلي" else "Grant location permission to locate your live GPS position"
            } else {
                if (isAr) "جاري البحث عن إشارة الأقمار الصناعية..." else "Acquiring real satellite GPS fix..."
            }
            showSnackbar(msg)
        }
    }

    // === OFFLINE NEARBY SAUDI POIs (Malls, Hotels, Mosques, Hospitals, Fuel) ===

    fun togglePoiCategoryFilter(category: PlaceCategory?) {
        val state = _uiState.value
        val nextFilter = if (state.activePoiCategoryFilter == category) null else category
        _uiState.update { it.copy(activePoiCategoryFilter = nextFilter) }
        if (nextFilter != null) {
            livePoiEngine.requestPoisAround(state.effectiveOriginPoint, state.settings.language, state.isEffectivelyOnline)
        }
    }

    fun onPoiMarkerTapped(place: SaudiPlace) {
        if (_uiState.value.activeSession != null) return
        if (_uiState.value.isPickingOriginOnMap) {
            setCustomStartPoint(place)
            return
        }
        updateCamera {
            it.copy(
                center = place.location,
                zoom = max(it.zoom, 14.8),
                followGps = false
            )
        }
        _uiState.update { state ->
            state.copy(
                selectedPlace = place,
                destinationPlace = null,
                calculatedRoutes = emptyList(),
                routeError = null
            )
        }
        loadPhotosForPlace(place)
    }

    // === CUSTOM SAUDI START ORIGIN PICKER ===

    fun setCustomStartPoint(place: SaudiPlace?) {
        val isAr = _uiState.value.settings.language == AppLanguage.ARABIC
        if (place != null) {
            updateCamera { it.copy(center = place.location, zoom = 15.0, followGps = false) }
        }
        _uiState.update { state ->
            state.copy(
                customStartPoint = place,
                isPickingOriginOnMap = false
            )
        }
        if (place != null) {
            showSnackbar(
                if (isAr) "تم تحديد نقطة البداية: ${place.nameAr}"
                else "Start point set to ${place.nameEn}"
            )
        }
        if (_uiState.value.destinationPlace != null) {
            calculateCurrentRoutes()
        }
    }

    fun startPickingOriginOnMap() {
        val isAr = _uiState.value.settings.language == AppLanguage.ARABIC
        _uiState.update { it.copy(isPickingOriginOnMap = true) }
        showSnackbar(
            if (isAr) "اضغط على أي مكان في الخريطة لتحديد نقطة البداية"
            else "Tap anywhere on the map to set your starting point"
        )
    }

    fun cancelPickingOriginOnMap() {
        _uiState.update { it.copy(isPickingOriginOnMap = false) }
    }

    fun dropPinAt(point: GeoPoint) {
        if (_uiState.value.activeSession != null) return

        val nearbyKnown = SaudiAtlasData.allPlaces
            .minByOrNull { GeoMath.distanceMeters(point, it.location) }
            ?.takeIf { GeoMath.distanceMeters(point, it.location) <= 220.0 }

        val pinPlace = nearbyKnown ?: run {
            val nearestArea = SaudiAtlasData.allPlaces
                .minByOrNull { GeoMath.distanceMeters(point, it.location) }
            val coordLabel = String.format(java.util.Locale.US, "%.5f, %.5f", point.latitude, point.longitude)
            val areaEn = nearestArea?.regionEn ?: "Saudi Arabia"
            val areaAr = nearestArea?.regionAr ?: "السعودية"
            SaudiPlace(
                id = "pin_${(point.latitude * 10000).toInt()}_${(point.longitude * 10000).toInt()}",
                nameEn = if (_uiState.value.isPickingOriginOnMap) "Custom Start Point" else "Dropped Pin",
                nameAr = if (_uiState.value.isPickingOriginOnMap) "نقطة بداية على الخريطة" else "دبوس على الخريطة",
                subtitleEn = "$areaEn • $coordLabel",
                subtitleAr = "$areaAr • $coordLabel",
                regionEn = areaEn,
                regionAr = areaAr,
                category = PlaceCategory.DISTRICT,
                location = point,
                isOfflineBundled = false
            )
        }

        if (_uiState.value.isPickingOriginOnMap) {
            setCustomStartPoint(pinPlace)
            return
        }

        _uiState.update { state ->
            state.copy(
                selectedPlace = pinPlace,
                destinationPlace = null,
                calculatedRoutes = emptyList(),
                routeError = null
            )
        }
        loadPhotosForPlace(pinPlace)

        // Enrich dropped pin asynchronously with real street address, building/home name & district
        if (nearbyKnown == null && _uiState.value.isEffectivelyOnline) {
            val pinId = pinPlace.id
            val lang = _uiState.value.settings.language
            viewModelScope.launch {
                val resolved = searchEngine.reverseGeocodeAddress(point, lang, allowOnline = true) ?: return@launch
                if (_uiState.value.selectedPlace?.id == pinId) {
                    val enriched = resolved.copy(id = pinId)
                    _uiState.update { s ->
                        if (s.selectedPlace?.id == pinId) {
                            s.copy(selectedPlace = enriched)
                        } else s
                    }
                    loadPhotosForPlace(enriched)
                }
            }
        }
    }

    fun focusOnPlace(place: SaudiPlace, zoom: Double = 15.2, switchToMap: Boolean = false) {
        updateCamera {
            it.copy(
                center = place.location,
                zoom = zoom,
                followGps = false
            )
        }
        _uiState.update { state ->
            state.copy(
                selectedPlace = place,
                destinationPlace = null,
                calculatedRoutes = emptyList(),
                currentSection = if (switchToMap) MainSection.MAP else state.currentSection
            )
        }
        loadPhotosForPlace(place)
    }

    fun clearSelectedPinAndRoute() {
        photoFetchJob?.cancel()
        _uiState.update {
            it.copy(
                selectedPlace = null,
                selectedPlacePhotos = emptyList(),
                destinationPlace = null,
                calculatedRoutes = emptyList(),
                routeError = null
            )
        }
    }

    private fun loadPhotosForPlace(place: SaudiPlace) {
        val currentSelectedId = _uiState.value.selectedPlace?.id
        val currentDestId = _uiState.value.destinationPlace?.id
        val keepExisting = _uiState.value.selectedPlacePhotos.isNotEmpty() &&
            (currentSelectedId == place.id || currentDestId == place.id)
        if (!keepExisting) {
            _uiState.update { it.copy(selectedPlacePhotos = emptyList()) }
        }
        photoFetchJob?.cancel()
        photoFetchJob = viewModelScope.launch {
            val photos = runCatching {
                placePhotoEngine.fetchPhotosForPlace(place, _uiState.value.isEffectivelyOnline)
            }.getOrDefault(emptyList())
            val stateNow = _uiState.value
            if (stateNow.selectedPlace?.id == place.id || stateNow.destinationPlace?.id == place.id) {
                _uiState.update { it.copy(selectedPlacePhotos = photos) }
            }
        }
    }

    // === MAP LAYERS & REAL LIFE MODE ===

    fun selectMapLayer(layer: MapLayer) {
        when (layer) {
            MapLayer.BUILDINGS_3D -> updateCamera { it.copy(tiltDegrees = 42f, zoom = max(it.zoom, 15.0)) }
            MapLayer.SATELLITE -> updateCamera { it.copy(tiltDegrees = 0f) }
            MapLayer.TERRAIN, MapLayer.STANDARD, MapLayer.NAVIGATION -> updateCamera {
                it.copy(tiltDegrees = if (layer == MapLayer.NAVIGATION) 42f else 0f)
            }
            else -> Unit
        }
        _uiState.update { state ->
            when (layer) {
                MapLayer.BUILDINGS_3D -> state.copy(activeLayer = layer, show3DBuildings = true)
                MapLayer.TRAFFIC -> state.copy(activeLayer = layer, showTrafficOverlay = true)
                MapLayer.PUBLIC_TRANSIT -> state.copy(activeLayer = layer, showTransitOverlay = true)
                else -> state.copy(activeLayer = layer)
            }
        }
        if (layer == MapLayer.TRAFFIC) refreshTrafficIfNeeded()
    }

    fun toggle3DBuildings() {
        toggle2D3DMode()
    }

    fun toggleTrafficOverlay() {
        val next = !_uiState.value.showTrafficOverlay
        _uiState.update { it.copy(showTrafficOverlay = next) }
        if (next) refreshTrafficIfNeeded()
    }

    fun toggleTransitOverlay() {
        _uiState.update { it.copy(showTransitOverlay = !it.showTransitOverlay) }
    }

    fun toggleSatelliteLabels() {
        _uiState.update { it.copy(showSatelliteLabels = !it.showSatelliteLabels) }
    }

    fun selectRealLifeMode(mode: RealLifeMode) {
        when (mode) {
            RealLifeMode.REALISTIC_3D -> updateCamera { it.copy(tiltDegrees = 42f, zoom = max(it.zoom, 15.2)) }
            RealLifeMode.SATELLITE_REALITY -> updateCamera { it.copy(tiltDegrees = 42f, zoom = max(it.zoom, 15.2)) }
            RealLifeMode.AR_WALKING -> Unit
        }
        _uiState.update { state ->
            when (mode) {
                RealLifeMode.REALISTIC_3D -> state.copy(
                    realLifeMode = mode,
                    activeLayer = MapLayer.BUILDINGS_3D,
                    show3DBuildings = true
                )
                RealLifeMode.SATELLITE_REALITY -> state.copy(
                    realLifeMode = mode,
                    activeLayer = MapLayer.SATELLITE,
                    show3DBuildings = true
                )
                RealLifeMode.AR_WALKING -> state.copy(realLifeMode = mode)
            }
        }
        locationEngine.setPitchTrackingEnabled(
            _uiState.value.currentSection == MainSection.REAL_LIFE && mode == RealLifeMode.AR_WALKING
        )
    }

    fun fallbackFromArToStandardWalking() {
        updateCamera { it.copy(tiltDegrees = 0f) }
        _uiState.update {
            it.copy(
                currentSection = MainSection.MAP,
                routeOptions = it.routeOptions.copy(transportMode = TransportMode.WALKING),
                activeLayer = MapLayer.STANDARD
            )
        }
        val target = _uiState.value.destinationPlace ?: _uiState.value.selectedPlace
        if (target != null) planRouteTo(target, switchToMap = true)
    }

    // === SEARCH ===

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query, isSearching = true) }
        searchJob?.cancel()
        searchJob = viewModelScope.launch {
            val state = _uiState.value
            if (query.isBlank()) {
                _uiState.update { it.copy(searchResults = emptyList(), isSearching = false) }
                return@launch
            }
            val cachedPlaces = runCatching {
                database.cachedPlaceDao().getAllCached().map { it.toDomain() }
            }.getOrDefault(emptyList())

            val offline = searchEngine.searchOffline(query, null, cachedPlaces)
            _uiState.update { it.copy(searchResults = offline) }

            if (query.trim().length >= 2 && state.isEffectivelyOnline) {
                delay(220L)
                val combined = searchEngine.searchCombined(
                    query = query,
                    language = state.settings.language,
                    allowOnline = true,
                    categoryFilter = null,
                    cachedPlaces = cachedPlaces,
                    biasLocation = state.effectiveOriginPoint
                )
                _uiState.update { it.copy(searchResults = combined, isSearching = false) }
                // Auto-cache online Saudi search results in Room so they work 100% offline next time!
                val onlineToCache = combined.filter { !it.isOfflineBundled }.take(12)
                if (onlineToCache.isNotEmpty()) {
                    launch(Dispatchers.IO) {
                        runCatching {
                            database.cachedPlaceDao().upsertAll(
                                onlineToCache.map { CachedPlaceEntity.fromDomain(it) }
                            )
                        }
                    }
                }
            } else {
                _uiState.update { it.copy(isSearching = false) }
            }
        }
    }

    fun recordRecentSearch(query: String) {
        val trimmed = query.trim()
        if (trimmed.length < 2) return
        viewModelScope.launch {
            database.recentSearchDao().upsert(RecentSearchEntity(trimmed))
        }
    }

    // === INLINE ROUTING, LIVE & OFFLINE REROUTING & TURN-BY-TURN HUD ===

    fun planRouteTo(destination: SaudiPlace, switchToMap: Boolean = true) {
        _uiState.update {
            it.copy(
                destinationPlace = destination,
                selectedPlace = destination,
                activePoiCategoryFilter = null,
                currentSection = if (switchToMap) MainSection.MAP else it.currentSection
            )
        }
        loadPhotosForPlace(destination)
        calculateCurrentRoutes()
    }

    fun updateRouteOptions(transform: (RouteOptions) -> RouteOptions) {
        _uiState.update { state ->
            val updated = transform(state.routeOptions)
            locationEngine.setWalkingMode(updated.transportMode == TransportMode.WALKING)
            state.copy(
                routeOptions = updated,
                showTransitOverlay = if (updated.transportMode == TransportMode.TRANSIT) true else state.showTransitOverlay
            )
        }
        if (_uiState.value.destinationPlace != null) {
            calculateCurrentRoutes()
        }
    }

    fun selectRouteVariant(index: Int) {
        _uiState.update { state ->
            val route = state.calculatedRoutes.getOrNull(index) ?: return@update state
            val updatedSession = state.activeSession?.copy(
                activeRoute = route,
                currentStepIndex = 0,
                remainingDistanceMeters = route.totalDistanceMeters,
                remainingDurationSeconds = route.totalDurationSeconds,
                distanceToNextStepMeters = route.steps.firstOrNull()?.distanceMeters ?: 0.0
            )
            state.copy(selectedRouteIndex = index, activeSession = updatedSession)
        }
    }

    fun calculateCurrentRoutes() {
        val state = _uiState.value
        val destination = state.destinationPlace ?: return
        val liveGps = state.gpsTelemetry.displayLocation
        val isAr = state.settings.language == AppLanguage.ARABIC

        val originPoint: GeoPoint
        val originLabel: String
        when {
            state.customStartPoint != null -> {
                originPoint = state.customStartPoint.location
                originLabel = state.customStartPoint.displayName(state.settings.language)
            }
            liveGps != null && GeoMath.isInsideSaudiArabia(liveGps) -> {
                originPoint = liveGps
                originLabel = if (isAr) "موقعي الحالي" else "Current GPS"
            }
            else -> {
                val cam = _cameraState.value.center
                val distFromCam = GeoMath.distanceMeters(cam, destination.location)
                originPoint = if (distFromCam < 120.0) {
                    GeoPoint(destination.location.latitude - 0.008, destination.location.longitude - 0.008)
                } else {
                    cam
                }
                originLabel = if (isAr) "موقع الخريطة" else "Map View Center"
            }
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isCalculatingRoute = true, routeError = null) }
            try {
                val rawRoutes = routingEngine.calculateRoutes(
                    origin = originPoint,
                    originName = originLabel,
                    destination = destination,
                    options = state.routeOptions,
                    allowOnline = state.isEffectivelyOnline,
                    driverHeadingDeg = state.gpsTelemetry.gpsBearingDegrees
                )
                val initialReports = _uiState.value.communityReports + trafficEngine.liveRoadReports.value
                val routes = rawRoutes.map { enrichRouteWithLiveTraffic(it, initialReports) }
                val primary = routes.firstOrNull()
                val midPoint = primary?.geometry?.getOrNull(primary.geometry.size / 2) ?: destination.location
                val distKm = (primary?.totalDistanceMeters ?: 0.0) / 1000.0
                val fitZoom = when {
                    distKm > 500 -> 6.2
                    distKm > 150 -> 8.2
                    distKm > 40 -> 10.6
                    distKm > 12 -> 12.2
                    distKm > 3 -> 13.8
                    else -> 15.0
                }
                updateCamera { it.copy(center = midPoint, zoom = fitZoom, followGps = false) }
                _uiState.update {
                    it.copy(
                        calculatedRoutes = routes,
                        selectedRouteIndex = 0,
                        isCalculatingRoute = false
                    )
                }
                // Pre-warm route corridor tiles + scan full corridor for live OSM roadworks/closures!
                if (primary != null) {
                    val targetLayer = if (state.settings.realisticModeEnabled ||
                        state.activeLayer == MapLayer.SATELLITE ||
                        state.settings.defaultMapLayer == MapLayer.SATELLITE
                    ) {
                        MapLayer.SATELLITE
                    } else {
                        MapLayer.NAVIGATION
                    }
                    tileCacheManager.prefetchRouteCorridor(
                        points = primary.geometry,
                        layer = targetLayer,
                        allowNetwork = state.isEffectivelyOnline,
                        language = state.settings.language
                    )
                    refreshFullRouteCorridorTrafficAsync(primary.id, primary.geometry, state.isEffectivelyOnline)
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isCalculatingRoute = false,
                        routeError = e.localizedMessage ?: "Unable to calculate route"
                    )
                }
            }
        }
    }

    private fun enrichRouteWithLiveTraffic(
        route: NavigationRoute,
        reports: List<CommunityReport>
    ): NavigationRoute {
        if (route.transportMode != TransportMode.DRIVING && route.transportMode != TransportMode.BUS) {
            return route
        }
        val classified = SaudiRoadGraph.classifyTrafficSpans(
            geometry = route.geometry,
            steps = route.steps,
            activeReports = reports
        )
        val merged = SaudiRoadGraph.mergeTrafficSpans(
            geometrySize = route.geometry.size,
            base = route.trafficSpans,
            overlay = classified
        )
        return if (merged != route.trafficSpans) route.copy(trafficSpans = merged) else route
    }

    private fun refreshFullRouteCorridorTrafficAsync(
        routeId: String,
        geometry: List<GeoPoint>,
        isOnline: Boolean
    ) {
        if (!isOnline || geometry.size < 2) return
        viewModelScope.launch(Dispatchers.IO) {
            val liveCorridorReports = trafficEngine.refreshFullRouteCorridor(geometry, isOnline = true)
            val segments = trafficEngine.liveSegments.value
            val allReports = _uiState.value.communityReports + liveCorridorReports
            val allCameras = trafficEngine.allKnownSpeedCameras()
            val curState = _uiState.value
            val curSess = curState.activeSession
            val refreshedAlerts = if (curSess != null && curSess.activeRoute.id == routeId) {
                val pos = curState.navigationArrowLocation ?: curState.effectiveOriginPoint
                computeOnRouteAlerts(
                    route = curSess.activeRoute,
                    currentLocation = pos,
                    reports = allReports,
                    maxForwardMeters = fullRouteScanMeters(curSess.activeRoute),
                    maxLateralMeters = 65.0,
                    speedCameras = allCameras
                )
            } else null
            val refreshedSpeedLimit = if (curSess != null && curSess.activeRoute.id == routeId) {
                val pos = curState.navigationArrowLocation ?: curState.effectiveOriginPoint
                SaudiSpeedLimitEngine.resolveCurrentSpeedLimit(
                    location = pos,
                    currentStep = curSess.activeRoute.steps.getOrNull(curSess.currentStepIndex),
                    nearbyCameras = allCameras,
                    activeAlert = refreshedAlerts?.firstOrNull {
                        it.forwardDistanceMeters <= alertTriggerRadiusMeters(it.type)
                    }?.toProximityAlert() ?: curSess.activeRoadAlert
                )
            } else null
            withContext(Dispatchers.Main) {
                _uiState.update { s ->
                    val updatedCalc = s.calculatedRoutes.map { r ->
                        enrichRouteWithLiveTraffic(r, allReports)
                    }
                    val updatedSession = s.activeSession?.let { sess ->
                        if (sess.activeRoute.id == routeId || updatedCalc.any { it.id == sess.activeRoute.id }) {
                            val reEnriched = enrichRouteWithLiveTraffic(sess.activeRoute, allReports)
                            val preservedRoute = preserveLiveClearedTraffic(
                                route = reEnriched,
                                previousSpans = sess.activeRoute.trafficSpans,
                                clearHorizonSegIdx = liveClearHorizonSegIdx,
                                reports = allReports
                            )
                            sess.copy(
                                activeRoute = preservedRoute,
                                alternatives = updatedCalc.ifEmpty { sess.alternatives },
                                onRouteAlerts = refreshedAlerts ?: sess.onRouteAlerts,
                                activeRoadAlert = refreshedAlerts?.firstOrNull {
                                    it.forwardDistanceMeters <= alertTriggerRadiusMeters(it.type)
                                }?.toProximityAlert() ?: sess.activeRoadAlert
                            )
                        } else {
                            sess
                        }
                    }
                    val nextTrafficStatus = if (segments.isNotEmpty()) {
                        TrafficStatus.Available(
                            providerName = "OpenStreetMap Live Roadworks & Corridor Traffic",
                            segments = segments,
                            lastUpdatedMillis = System.currentTimeMillis()
                        )
                    } else {
                        s.trafficStatus
                    }
                    s.copy(
                        calculatedRoutes = updatedCalc,
                        activeSession = updatedSession,
                        currentSpeedLimit = refreshedSpeedLimit ?: s.currentSpeedLimit,
                        trafficStatus = nextTrafficStatus
                    )
                }
            }
        }
    }

    fun startNavigation() {
        val state = _uiState.value
        val rawRoute = state.selectedRoute ?: return
        val reportsSnapshot = state.communityReports + trafficEngine.liveRoadReports.value
        val route = enrichRouteWithLiveTraffic(rawRoute, reportsSnapshot)
        val enrichedAlternatives = state.calculatedRoutes.map { r ->
            if (r.id == route.id) route else enrichRouteWithLiveTraffic(r, reportsSnapshot)
        }

        val validGps = state.gpsTelemetry.displayLocation?.takeIf {
            GeoMath.isInsideSaudiArabia(it) && state.customStartPoint == null
        }
        val focusPoint = validGps ?: route.geometry.first()
        if (state.isEffectivelyOnline) {
            LocalStreetGraph.warmAlongRoute(route.geometry, isOnline = true)
        }

        // O(1) instant initial heading (microseconds on UI thread -> ZERO start-nav freeze!)
        val fastHeading = if (route.geometry.size >= 2) {
            GeoMath.bearingDegrees(route.geometry[0], route.geometry[1])
        } else {
            state.gpsTelemetry.effectiveHeading
        }

        // Instant on-frame scan across the ENTIRE route (all real Saher cameras + cached construction/alerts)
        // with ZERO sounds played on start so users immediately see pins when zooming out to inspect the route!
        val instantAlerts = computeOnRouteAlerts(
            route = route,
            currentLocation = focusPoint,
            reports = reportsSnapshot,
            maxForwardMeters = fullRouteScanMeters(route),
            maxLateralMeters = 65.0,
            speedCameras = trafficEngine.allKnownSpeedCameras()
        )
        val instantSpeedLimit = SaudiSpeedLimitEngine.resolveCurrentSpeedLimit(
            location = focusPoint,
            currentStep = route.steps.firstOrNull(),
            nearbyCameras = trafficEngine.allKnownSpeedCameras(),
            activeAlert = instantAlerts.firstOrNull {
                it.forwardDistanceMeters <= alertTriggerRadiusMeters(it.type)
            }?.toProximityAlert()
        )
        val session = ActiveNavigationSession(
            activeRoute = route,
            alternatives = enrichedAlternatives,
            currentStepIndex = 0,
            remainingDistanceMeters = route.totalDistanceMeters,
            remainingDurationSeconds = route.totalDurationSeconds,
            distanceToNextStepMeters = route.steps.firstOrNull()?.distanceMeters ?: 0.0,
            activeRoadAlert = instantAlerts.firstOrNull {
                it.forwardDistanceMeters <= alertTriggerRadiusMeters(it.type)
            }?.toProximityAlert(),
            onRouteAlerts = instantAlerts,
            voiceMuted = !state.settings.voiceGuidanceEnabled,
            cachedHeadingDeg = fastHeading
        )
        _uiState.update { it.copy(currentSpeedLimit = instantSpeedLimit) }
        locationEngine.setActiveNavigationMode(true)
        locationEngine.setWalkingMode(route.transportMode == TransportMode.WALKING)
        locationEngine.updateMapMatchingContext(route.geometry, state.settings.mapMatchingEnabled)
        voiceEngine.resetDedupe()
        announcedRadarIds.clear()
        consecutiveWrongWayTicks = 0
        consecutiveTrafficSlowTicks = 0
        recentPeakHighwaySpeedKmh = 0f
        liveClearHorizonSegIdx = -1

        val navLayer = if (state.settings.realisticModeEnabled ||
            state.activeLayer == MapLayer.SATELLITE ||
            state.settings.defaultMapLayer == MapLayer.SATELLITE
        ) {
            MapLayer.SATELLITE
        } else {
            MapLayer.NAVIGATION
        }
        val startZoom = if (route.transportMode == TransportMode.WALKING) 17.8 else 17.4

        arrivalCloseJob?.cancel()
        // Pre-warm start & forward corridor tiles asynchronously on IO
        tileCacheManager.prefetchRouteCorridor(
            points = route.geometry,
            layer = navLayer,
            allowNetwork = state.isEffectivelyOnline,
            language = state.settings.language
        )

        // Balanced 42° 3D driving camera updated in dedicated cameraState flow
        updateCamera {
            it.copy(
                center = focusPoint,
                zoom = startZoom,
                bearing = fastHeading,
                tiltDegrees = 42f,
                followGps = true
            )
        }

        _uiState.update {
            it.copy(
                activeSession = session,
                calculatedRoutes = enrichedAlternatives,
                currentSection = MainSection.MAP,
                activeLayer = navLayer,
                show3DBuildings = true
            )
        }
        val latestNavState = _uiState.value
        com.example.widget.SaudiGpsMiniWidgetProvider.updateAllWidgets(getApplication(), latestNavState)
        com.example.service.SaudiNavigationForegroundService.startOrUpdate(getApplication(), latestNavState)

        // Offload full-corridor OSM traffic/roadwork refresh + polyline snap & radar scan off Main!
        val telemetrySnapshot = state.gpsTelemetry
        refreshFullRouteCorridorTrafficAsync(route.id, route.geometry, state.isEffectivelyOnline)
        viewModelScope.launch(Dispatchers.Default) {
            val initialSnap = GeoMath.snapToPolyline(focusPoint, route.geometry)
            val refinedHeading = computeRouteForwardHeading(
                route = route,
                currentPos = focusPoint,
                currentStepIndex = 0,
                telemetry = telemetrySnapshot,
                precomputedSnap = initialSnap
            )
            val initialOnRouteAlerts = computeOnRouteAlerts(
                route = route,
                currentLocation = focusPoint,
                currentSnap = initialSnap,
                reports = reportsSnapshot,
                maxForwardMeters = fullRouteScanMeters(route),
                maxLateralMeters = 65.0,
                speedCameras = trafficEngine.allKnownSpeedCameras()
            )
            val initialSpeedLimit = SaudiSpeedLimitEngine.resolveCurrentSpeedLimit(
                location = focusPoint,
                currentStep = route.steps.firstOrNull(),
                nearbyCameras = trafficEngine.allKnownSpeedCameras(),
                activeAlert = initialOnRouteAlerts.firstOrNull {
                    it.forwardDistanceMeters <= alertTriggerRadiusMeters(it.type)
                }?.toProximityAlert()
            )
            withContext(Dispatchers.Main) {
                val curSession = _uiState.value.activeSession ?: return@withContext
                if (curSession.activeRoute.id != route.id) return@withContext
                if (_cameraState.value.followGps) {
                    updateCamera { it.copy(bearing = refinedHeading) }
                }
                _uiState.update { s ->
                    val live = s.activeSession ?: return@update s
                    s.copy(
                        currentSpeedLimit = initialSpeedLimit,
                        activeSession = live.copy(
                            activeRoadAlert = initialOnRouteAlerts.firstOrNull {
                                it.forwardDistanceMeters <= alertTriggerRadiusMeters(it.type)
                            }?.toProximityAlert(),
                            onRouteAlerts = initialOnRouteAlerts,
                            cachedHeadingDeg = refinedHeading
                        )
                    )
                }
            }
        }

        // If live GPS moved > 55m away from previewed route start, silently re-anchor route to real GPS right away!
        if (validGps != null && GeoMath.distanceMeters(validGps, route.geometry.first()) > 55.0) {
            triggerReroute(validGps, route.destination, preferAlternateIfAvailable = false, isManual = false)
        }

        if (state.settings.voiceGuidanceEnabled) {
            val firstInstruction = route.steps.firstOrNull()?.instruction(state.settings.language)
            if (firstInstruction != null) {
                val arrival = GeoMath.formatArrivalLabel(route.totalDurationSeconds, state.settings.language)
                val fullPrompt = if (state.settings.language == AppLanguage.ARABIC) {
                    "$firstInstruction. الوقت المتوقع $arrival"
                } else {
                    "$firstInstruction. $arrival"
                }
                voiceEngine.speak(
                    message = fullPrompt,
                    language = state.settings.language,
                    isOnline = state.isEffectivelyOnline,
                    dedupeKey = "start_${route.id}"
                )
            }
        }
    }

    fun stopNavigation() {
        // Immediately silence any active or queued narrator speech & alert chimes mid-sentence!
        voiceEngine.stopSpeaking()
        rerouteJob?.cancel()
        navProgressJob?.cancel()
        arrivalCloseJob?.cancel()
        announcedRadarIds.clear()
        consecutiveWrongWayTicks = 0
        consecutiveTrafficSlowTicks = 0
        recentPeakHighwaySpeedKmh = 0f
        liveClearHorizonSegIdx = -1
        locationEngine.setActiveNavigationMode(false)
        locationEngine.updateMapMatchingContext(emptyList(), _uiState.value.settings.mapMatchingEnabled)
        val realistic = _uiState.value.settings.realisticModeEnabled
        updateCamera {
            it.copy(
                tiltDegrees = if (realistic) 42f else 0f,
                bearing = 0f,
                zoom = 15.2,
                followGps = false
            )
        }
        _uiState.update {
            it.copy(
                activeSession = null,
                selectedPlacePhotos = emptyList(),
                activeLayer = if (it.settings.realisticModeEnabled) MapLayer.SATELLITE else it.settings.defaultMapLayer,
                show3DBuildings = it.settings.realisticModeEnabled
            )
        }
        com.example.service.SaudiNavigationForegroundService.stop(getApplication())
        com.example.widget.SaudiGpsMiniWidgetProvider.updateAllWidgets(getApplication(), _uiState.value)
    }

    fun toggleNavigationVoiceMute() {
        var nowMuted = false
        _uiState.update { state ->
            val session = state.activeSession ?: return@update state
            nowMuted = !session.voiceMuted
            state.copy(activeSession = session.copy(voiceMuted = nowMuted))
        }
        if (nowMuted) {
            voiceEngine.stopSpeaking()
        }
    }

    /**
     * Manual 1-tap Reroute inside Active Navigation — works BOTH online (OSRM) and 100% offline
     * (SaudiRoadGraph), recalculating from live GPS or current route position to find a better path!
     */
    fun rerouteNow() {
        val state = _uiState.value
        val session = state.activeSession ?: return
        val origin = state.navigationArrowLocation ?: state.effectiveOriginPoint
        lastAutoRerouteMillis = System.currentTimeMillis()
        triggerReroute(
            from = origin,
            destination = session.activeRoute.destination,
            preferAlternateIfAvailable = true,
            isManual = true
        )
    }

    fun testArabicVoice() {
        val state = _uiState.value
        val isAr = state.settings.language == AppLanguage.ARABIC
        showSnackbar(
            if (isAr) "جاري تشغيل الصوت العربي المحلي دون إنترنت…"
            else "Playing pure offline GPS voice…"
        )
        voiceEngine.speakTestSample(
            language = state.settings.language,
            isOnline = false
        )
    }

    fun testCameraChime() {
        val state = _uiState.value
        val isAr = state.settings.language == AppLanguage.ARABIC
        showSnackbar(
            if (isAr) "نغمة رادار السرعة (مرة واحدة دون صوت المعلق)"
            else "Speed Radar alert beep (once, no narrator)"
        )
        voiceEngine.playHazardAlert(
            type = HazardType.SPEED_CAMERA,
            distanceMeters = 300.0,
            language = state.settings.language,
            speakVoice = false,
            dedupeKey = "test_cam_${System.currentTimeMillis()}"
        )
    }

    fun testHazardChime() {
        val state = _uiState.value
        val isAr = state.settings.language == AppLanguage.ARABIC
        showSnackbar(
            if (isAr) "نغمة تنبيه حادث مروري (نغمة مستقلة لكل تنبيه)"
            else "Distinct Crash Alert chime (unique sound per alert)"
        )
        voiceEngine.playHazardAlert(
            type = HazardType.CRASH,
            distanceMeters = 350.0,
            language = state.settings.language,
            speakVoice = state.settings.voiceGuidanceEnabled,
            dedupeKey = "test_haz_${System.currentTimeMillis()}"
        )
    }

    fun testConstructionChime() {
        val state = _uiState.value
        val isAr = state.settings.language == AppLanguage.ARABIC
        showSnackbar(
            if (isAr) "نغمة تنبيه أعمال طرق (تجريبية)"
            else "Construction roadwork alert chime (demo)"
        )
        voiceEngine.playHazardAlert(
            type = HazardType.CONSTRUCTION,
            distanceMeters = 350.0,
            language = state.settings.language,
            speakVoice = state.settings.voiceGuidanceEnabled,
            dedupeKey = "test_const_${System.currentTimeMillis()}"
        )
    }

    /**
     * Handles external OS voice assistant launches ("Hey Google / Gemini, open Saudi GPS",
     * "Navigate to Jeddah in Saudi GPS", geo:lat,lon?q=..., google.navigation:q=...).
     * Strictly zero in-app AI SDK calls — standard Android Intent & App Actions routing.
     */
    fun handleExternalVoiceIntent(intent: Intent?) {
        if (intent == null) return

        // 1. Handle Home Screen Mini Widget Quick Actions (Home / Work / Search / Resume)
        val widgetAction = intent.getStringExtra(com.example.widget.SaudiGpsMiniWidgetProvider.EXTRA_WIDGET_ACTION)
        if (!widgetAction.isNullOrBlank()) {
            val state = _uiState.value
            val isAr = state.settings.language == AppLanguage.ARABIC
            when (widgetAction) {
                com.example.widget.SaudiGpsMiniWidgetProvider.ACTION_NAV_HOME -> {
                    val home = state.savedPlaces.firstOrNull { it.tag.equals("HOME", ignoreCase = true) }
                    if (home != null) {
                        startRouteToSavedPlace(home)
                    } else {
                        navigateToSection(MainSection.SAVED)
                        showSnackbar(if (isAr) "ثبّت موقع المنزل بدبوس من زر (+)" else "Pin your Home location using (+)")
                    }
                    return
                }
                com.example.widget.SaudiGpsMiniWidgetProvider.ACTION_NAV_WORK -> {
                    val work = state.savedPlaces.firstOrNull { it.tag.equals("WORK", ignoreCase = true) }
                    if (work != null) {
                        startRouteToSavedPlace(work)
                    } else {
                        navigateToSection(MainSection.SAVED)
                        showSnackbar(if (isAr) "ثبّت موقع العمل بدبوس من زر (+)" else "Pin your Work location using (+)")
                    }
                    return
                }
                com.example.widget.SaudiGpsMiniWidgetProvider.ACTION_OPEN_SEARCH,
                com.example.widget.SaudiGpsMiniWidgetProvider.ACTION_RESUME_NAV -> {
                    navigateToSection(MainSection.MAP)
                    return
                }
            }
        }

        val signature = listOfNotNull(
            intent.action,
            intent.dataString,
            intent.getStringExtra(Intent.EXTRA_TEXT),
            intent.getStringExtra("voice_destination")
        ).joinToString("|").trim()
        if (signature.isBlank() || signature == lastConsumedExternalIntentSignature) return
        lastConsumedExternalIntentSignature = signature

        val stateSnapshot = _uiState.value
        val isAr = stateSnapshot.settings.language == AppLanguage.ARABIC
        val hasShareOrLinkPayload = intent.action == Intent.ACTION_SEND ||
            intent.action == Intent.ACTION_VIEW ||
            intent.action == "android.media.action.MEDIA_PLAY_FROM_SEARCH" ||
            !intent.getStringExtra("voice_destination").isNullOrBlank() ||
            !intent.getStringExtra(Intent.EXTRA_TEXT).isNullOrBlank() ||
            intent.data != null
        if (!hasShareOrLinkPayload) return

        navigateToSection(MainSection.MAP)
        showSnackbar(
            if (isAr) "جاري فتح العنوان المشارك وبدء الملاحة…"
            else "Opening shared address & starting route…"
        )
        viewModelScope.launch {
            val destination = SharedAddressResolver.resolveIntentToDestination(
                intent = intent,
                searchEngine = searchEngine,
                language = _uiState.value.settings.language,
                isOnline = _uiState.value.isEffectivelyOnline,
                biasLocation = _uiState.value.effectiveOriginPoint
            )
            if (destination != null) {
                navigateImmediatelyToDestination(destination)
            } else {
                val fallbackText = intent.getStringExtra(Intent.EXTRA_TEXT)
                    ?: intent.getStringExtra("voice_destination")
                    ?: intent.data?.getQueryParameter("q")
                    ?: ""
                if (fallbackText.isNotBlank()) {
                    updateSearchQuery(fallbackText.take(80))
                }
                showSnackbar(
                    if (isAr) "تعذر تحديد العنوان بدقة — ابحث عنه أو حدّده على الخريطة"
                    else "Could not pinpoint the shared address — search or tap on the map"
                )
            }
        }
    }

    /**
     * Plans a route to the exact shared address / deep-link destination and starts turn-by-turn
     * navigation automatically as soon as the route is ready.
     */
    fun navigateImmediatelyToDestination(destination: SaudiPlace) {
        val state = _uiState.value
        val liveGps = state.gpsTelemetry.displayLocation
        val isAr = state.settings.language == AppLanguage.ARABIC
        val originPoint: GeoPoint
        val originLabel: String
        when {
            state.customStartPoint != null -> {
                originPoint = state.customStartPoint.location
                originLabel = state.customStartPoint.displayName(state.settings.language)
            }
            liveGps != null && GeoMath.isInsideSaudiArabia(liveGps) -> {
                originPoint = liveGps
                originLabel = if (isAr) "موقعي الحالي" else "Current GPS"
            }
            else -> {
                val cam = _cameraState.value.center
                val distFromCam = GeoMath.distanceMeters(cam, destination.location)
                originPoint = if (distFromCam < 120.0) {
                    GeoPoint(destination.location.latitude - 0.008, destination.location.longitude - 0.008)
                } else {
                    cam
                }
                originLabel = if (isAr) "موقع الخريطة" else "Map View Center"
            }
        }
        _uiState.update {
            it.copy(
                destinationPlace = destination,
                selectedPlace = destination,
                activePoiCategoryFilter = null,
                currentSection = MainSection.MAP,
                isCalculatingRoute = true,
                routeError = null
            )
        }
        loadPhotosForPlace(destination)
        viewModelScope.launch {
            try {
                val rawRoutes = routingEngine.calculateRoutes(
                    origin = originPoint,
                    originName = originLabel,
                    destination = destination,
                    options = state.routeOptions,
                    allowOnline = state.isEffectivelyOnline,
                    driverHeadingDeg = state.gpsTelemetry.gpsBearingDegrees
                )
                val initialReports = _uiState.value.communityReports + trafficEngine.liveRoadReports.value
                val routes = rawRoutes.map { enrichRouteWithLiveTraffic(it, initialReports) }
                _uiState.update {
                    it.copy(
                        calculatedRoutes = routes,
                        selectedRouteIndex = 0,
                        isCalculatingRoute = false
                    )
                }
                if (routes.isNotEmpty()) {
                    startNavigation()
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isCalculatingRoute = false,
                        routeError = e.localizedMessage ?: "Unable to calculate route"
                    )
                }
            }
        }
    }

    fun previewNextManeuverStep(delta: Int) {
        val state = _uiState.value
        val session = state.activeSession ?: return
        val maxIdx = (session.activeRoute.steps.lastIndex).coerceAtLeast(0)
        val nextIdx = (session.currentStepIndex + delta).coerceIn(0, maxIdx)
        val step = session.activeRoute.steps.getOrNull(nextIdx)
        val newBearing = if (step != null) {
            computeRouteForwardHeading(
                route = session.activeRoute,
                currentPos = step.location,
                currentStepIndex = nextIdx,
                telemetry = state.gpsTelemetry.copy(isMoving = false)
            )
        } else {
            _cameraState.value.bearing
        }
        if (step != null && !session.voiceMuted && state.settings.voiceGuidanceEnabled) {
            voiceEngine.speak(
                message = step.instruction(state.settings.language),
                language = state.settings.language,
                isOnline = state.isEffectivelyOnline,
                dedupeKey = "step_$nextIdx"
            )
        }
        val remainingSteps = session.activeRoute.steps.drop(nextIdx)
        val remDist = remainingSteps.sumOf { it.distanceMeters }.coerceAtLeast(0.0)
        val remDur = remainingSteps.sumOf { it.durationSeconds }.coerceAtLeast(if (nextIdx == maxIdx) 0.0 else 60.0)
        if (step != null) {
            updateCamera { it.copy(center = step.location, bearing = newBearing, followGps = true) }
        }
        _uiState.update { s ->
            val live = s.activeSession ?: return@update s
            s.copy(
                activeSession = live.copy(
                    currentStepIndex = nextIdx,
                    distanceToNextStepMeters = step?.distanceMeters ?: 0.0,
                    remainingDistanceMeters = remDist,
                    remainingDurationSeconds = remDur,
                    hasArrived = nextIdx == maxIdx && step?.maneuver == ManeuverType.ARRIVE,
                    cachedHeadingDeg = newBearing
                )
            )
        }
    }

    private fun scheduleActiveNavigationProgress(currentLocation: GeoPoint, telemetry: GpsTelemetry) {
        navProgressJob?.cancel()
        navProgressJob = viewModelScope.launch {
            val state = _uiState.value
            val session = state.activeSession ?: return@launch
            if (session.hasArrived) return@launch

            val route = session.activeRoute
            val reportsSnapshot = state.communityReports + trafficEngine.liveRoadReports.value

            // Run ALL polyline snapping, distance accumulation, forward heading, and radar scan on Dispatchers.Default!
            val rawPos = telemetry.rawLocation ?: currentLocation
            val isWalking = route.transportMode == TransportMode.WALKING
            val computed = withContext(Dispatchers.Default) {
                val distToDest = GeoMath.distanceMeters(rawPos, route.destination.location)
                val moveHeading = if (telemetry.isMoving) telemetry.gpsBearingDegrees else null
                val rawSnap = GeoMath.snapToPolylineHeadingAware(
                    point = rawPos,
                    polyline = route.geometry,
                    headingDeg = moveHeading,
                    lastSegmentIndex = session.snappedSegmentIndex
                )

                var remDist = 0.0
                if (rawSnap != null && rawSnap.segmentIndex < route.geometry.lastIndex) {
                    remDist += GeoMath.distanceMeters(rawSnap.snappedPoint, route.geometry[rawSnap.segmentIndex + 1])
                    for (i in (rawSnap.segmentIndex + 1) until route.geometry.lastIndex) {
                        remDist += GeoMath.distanceMeters(route.geometry[i], route.geometry[i + 1])
                    }
                } else {
                    remDist = distToDest
                }

                // Pinpoint arrival right at destination marker (18m direct, or 23m when remaining path <= 25m)
                if (distToDest <= 18.0 || (distToDest <= 23.0 && remDist <= 25.0)) {
                    return@withContext null // Signals pinpoint arrival
                }

                val (stepIdx, distToStep) = computeActiveStepIndex(
                    route = route,
                    currentSnap = rawSnap,
                    currentStepIndex = session.currentStepIndex,
                    rawPos = rawPos
                )

                val rawSpeed = if (route.totalDurationSeconds > 1.0) route.totalDistanceMeters / route.totalDurationSeconds else 14.0
                val avgSpeedMps = if (rawSpeed.isFinite()) rawSpeed.coerceIn(1.2, 36.0) else 14.0
                val remDur = (remDist / avgSpeedMps).coerceIn(60.0, 72.0 * 3600.0)

                val forwardHeading = computeRouteForwardHeading(
                    route = route,
                    currentPos = rawPos,
                    currentStepIndex = stepIdx,
                    telemetry = telemetry,
                    precomputedSnap = rawSnap
                )
                // Compare GPS course strictly against the PURE road tangent (never blended with gpsCourse!)
                // so wrong-way driving (180°) and wrong-turn forks (60°–100°) trigger instant dynamic rerouting!
                val routeTangent = computeRouteTangentDegrees(
                    route = route,
                    currentPos = rawPos,
                    currentStepIndex = stepIdx,
                    precomputedSnap = rawSnap
                )
                val speedKmh = telemetry.speedKmh ?: 0f
                val headingDiff = if (telemetry.isMoving && telemetry.gpsBearingDegrees != null && routeTangent != null) {
                    kotlin.math.abs(GeoMath.normalizeAngleDiff(routeTangent, telemetry.gpsBearingDegrees))
                } else 0f
                val nextWrongWayTicks = when {
                    !isWalking && speedKmh >= 8f && headingDiff > 112f -> consecutiveWrongWayTicks + 1
                    headingDiff < 75f -> 0
                    else -> consecutiveWrongWayTicks
                }
                // Measure RAW GPS (never pre-snapped!) for instant off-route & wrong-way same-road rerouting
                val offRoute = rawSnap != null && isOffRouteOrWrongWay(
                    snapDistanceMeters = rawSnap.distanceMeters,
                    headingDiffDeg = headingDiff,
                    speedKmh = speedKmh,
                    isWalking = isWalking,
                    consecutiveWrongWayTicks = nextWrongWayTicks
                )

                val curStep = route.steps.getOrNull(stepIdx)
                val isMajorCorridor = curStep != null &&
                    !SaudiRoadGraph.isLocalResidentialRoad(curStep.roadNameEn, curStep.roadNameAr, curStep.distanceMeters)
                val nextSlowTrafficTicks = when {
                    !isWalking && route.transportMode == TransportMode.DRIVING && speedKmh in 0.5f..20f ->
                        consecutiveTrafficSlowTicks + 1
                    speedKmh >= 28f -> 0
                    else -> consecutiveTrafficSlowTicks
                }
                if (!isWalking && route.transportMode == TransportMode.DRIVING && rawSnap != null && speedKmh >= 28f) {
                    liveClearHorizonSegIdx = maxOf(liveClearHorizonSegIdx, rawSnap.segmentIndex + 24)
                }
                val liveTrafficSpans = if (!isWalking && route.transportMode == TransportMode.DRIVING && rawSnap != null) {
                    SaudiRoadGraph.applyLiveGpsTrafficProbe(
                        geometry = route.geometry,
                        currentSpans = route.trafficSpans,
                        currentStep = curStep,
                        snappedSegmentIndex = rawSnap.segmentIndex,
                        realGpsSpeedKmh = speedKmh,
                        consecutiveSlowTicks = nextSlowTrafficTicks,
                        distanceToNextStepMeters = distToStep
                    )
                } else {
                    route.trafficSpans
                }

                // Sudden highway-halt / possible crash-ahead anomaly detection
                if (!isWalking && route.transportMode == TransportMode.DRIVING && isMajorCorridor && speedKmh >= 55f) {
                    recentPeakHighwaySpeedKmh = maxOf(recentPeakHighwaySpeedKmh, speedKmh)
                }
                val suddenHaltAlert: ProximityRoadAlert? = if (
                    !isWalking &&
                    route.transportMode == TransportMode.DRIVING &&
                    isMajorCorridor &&
                    curStep != null &&
                    recentPeakHighwaySpeedKmh >= 55f &&
                    speedKmh in 0.1f..9.5f &&
                    nextSlowTrafficTicks >= 10 &&
                    distToStep > 300.0
                ) {
                    ProximityRoadAlert(
                        id = "halt_${(rawSnap?.segmentIndex ?: 0) / 8}",
                        type = HazardType.SLOWDOWN,
                        distanceMeters = 150.0,
                        titleAr = "توقف مفاجئ — احتمال حادث أمامك",
                        titleEn = "Sudden Halt — Possible Crash Ahead",
                        subtitleAr = curStep.roadNameAr,
                        subtitleEn = curStep.roadNameEn,
                        location = rawPos
                    )
                } else null

                val onRouteAlerts = computeOnRouteAlerts(
                    route = route,
                    currentLocation = rawPos,
                    currentSnap = rawSnap,
                    reports = reportsSnapshot,
                    maxForwardMeters = fullRouteScanMeters(route),
                    maxLateralMeters = 65.0,
                    speedCameras = trafficEngine.allKnownSpeedCameras()
                )
                val nearbyAlert = onRouteAlerts.firstOrNull {
                    it.forwardDistanceMeters <= alertTriggerRadiusMeters(it.type)
                }?.toProximityAlert() ?: suddenHaltAlert

                // Strict road-snapping for the navigation arrow: lock onto active route lane geometry when on-route,
                // or snap onto the nearest real OSM street centerline during off-route transitions (never buildings!)
                val maxArrowLockMeters = if (isWalking) 18.0 else 42.0
                val lockedArrowPoint = when {
                    !offRoute && rawSnap != null && rawSnap.distanceMeters <= maxArrowLockMeters -> rawSnap.snappedPoint
                    else -> LocalStreetGraph.snapToNearestRoadPoint(rawPos, moveHeading, maxMeters = 32.0)
                        ?: rawSnap?.takeIf { it.distanceMeters <= 24.0 }?.snappedPoint
                }

                val resolvedSpeedLimit = SaudiSpeedLimitEngine.resolveCurrentSpeedLimit(
                    location = lockedArrowPoint ?: rawPos,
                    currentStep = route.steps.getOrNull(stepIdx),
                    nearbyCameras = trafficEngine.allKnownSpeedCameras(),
                    activeAlert = nearbyAlert
                )

                NavProgressSnapshot(
                    stepIdx = stepIdx,
                    remDist = remDist,
                    remDur = remDur,
                    distToStep = distToStep,
                    offRoute = offRoute,
                    forwardHeading = forwardHeading,
                    nearbyAlert = nearbyAlert,
                    onRouteAlerts = onRouteAlerts,
                    snappedSegmentIndex = rawSnap?.segmentIndex ?: 0,
                    snappedArrowPoint = lockedArrowPoint,
                    wrongWayTicks = nextWrongWayTicks,
                    slowTrafficTicks = nextSlowTrafficTicks,
                    updatedTrafficSpans = liveTrafficSpans,
                    speedLimitInfo = resolvedSpeedLimit
                )
            }

            if (!isActive || _uiState.value.activeSession?.activeRoute?.id != route.id) return@launch

            if (computed == null) {
                updateCamera { it.copy(center = route.destination.location, followGps = true) }
                _uiState.update { s ->
                    val liveSession = s.activeSession ?: return@update s
                    s.copy(
                        activeSession = liveSession.copy(
                            hasArrived = true,
                            remainingDistanceMeters = 0.0,
                            remainingDurationSeconds = 0.0,
                            distanceToNextStepMeters = 0.0,
                            onRouteAlerts = emptyList(),
                            activeRoadAlert = null
                        )
                    )
                }
                if (!session.voiceMuted && state.settings.voiceGuidanceEnabled) {
                    val destDisplay = route.destination.displayName(state.settings.language)
                    val msg = if (state.settings.language == AppLanguage.ARABIC) {
                        "لقد وصلت بنجاح إلى $destDisplay"
                    } else {
                        "You have arrived successfully at $destDisplay"
                    }
                    voiceEngine.speak(
                        message = msg,
                        language = state.settings.language,
                        isOnline = state.isEffectivelyOnline,
                        dedupeKey = "arrived_${route.id}"
                    )
                }
                completeArrivalAndCloseAfterDelay()
                return@launch
            }

            consecutiveWrongWayTicks = computed.wrongWayTicks
            consecutiveTrafficSlowTicks = computed.slowTrafficTicks

            if (computed.offRoute && state.settings.autoRerouteEnabled) {
                val now = System.currentTimeMillis()
                if (now - lastAutoRerouteMillis > 2_000L && rerouteJob?.isActive != true) {
                    lastAutoRerouteMillis = now
                    // Always pass rawPos (not map-matched!) and fastest route from the road the driver actually entered!
                    triggerReroute(rawPos, route.destination, preferAlternateIfAvailable = false, isManual = false)
                }
            }

            if (computed.stepIdx != session.currentStepIndex && !session.voiceMuted && state.settings.voiceGuidanceEnabled) {
                val step = route.steps.getOrNull(computed.stepIdx)
                if (step != null) {
                    voiceEngine.speak(
                        message = step.instruction(state.settings.language),
                        language = state.settings.language,
                        isOnline = state.isEffectivelyOnline,
                        dedupeKey = "auto_step_${computed.stepIdx}"
                    )
                }
            }

            val nearbyAlert = computed.nearbyAlert
            if (nearbyAlert != null && nearbyAlert.id != session.activeRoadAlert?.id) {
                val shouldTriggerSound = if (nearbyAlert.type == HazardType.SPEED_CAMERA) {
                    announcedRadarIds.add(nearbyAlert.id)
                } else {
                    true
                }
                if (shouldTriggerSound) {
                    voiceEngine.playHazardAlert(
                        type = nearbyAlert.type,
                        distanceMeters = nearbyAlert.distanceMeters,
                        language = state.settings.language,
                        speakVoice = !session.voiceMuted && state.settings.voiceGuidanceEnabled &&
                            nearbyAlert.type != HazardType.SPEED_CAMERA,
                        dedupeKey = "prox_${nearbyAlert.id}"
                    )
                }
            }

            // Update isolated cameraState first (zero UI recomposition for camera follow!)
            if (_cameraState.value.followGps) {
                val targetZoom = computeAutoZoom(_uiState.value, telemetry)
                updateCamera {
                    it.copy(
                        center = currentLocation,
                        zoom = targetZoom,
                        bearing = computed.forwardHeading,
                        followGps = true
                    )
                }
            }
            _uiState.update { s ->
                val liveSession = s.activeSession ?: return@update s
                val updatedRoute = if (computed.updatedTrafficSpans != liveSession.activeRoute.trafficSpans) {
                    liveSession.activeRoute.copy(trafficSpans = computed.updatedTrafficSpans)
                } else {
                    liveSession.activeRoute
                }
                s.copy(
                    currentSpeedLimit = computed.speedLimitInfo,
                    activeSession = liveSession.copy(
                        activeRoute = updatedRoute,
                        currentStepIndex = computed.stepIdx,
                        remainingDistanceMeters = computed.remDist,
                        remainingDurationSeconds = computed.remDur,
                        distanceToNextStepMeters = computed.distToStep,
                        isOffRoute = computed.offRoute,
                        activeRoadAlert = nearbyAlert,
                        onRouteAlerts = computed.onRouteAlerts,
                        cachedHeadingDeg = computed.forwardHeading,
                        snappedSegmentIndex = computed.snappedSegmentIndex,
                        snappedArrowPoint = computed.snappedArrowPoint
                    )
                )
            }
        }
    }

    private data class NavProgressSnapshot(
        val stepIdx: Int,
        val remDist: Double,
        val remDur: Double,
        val distToStep: Double,
        val offRoute: Boolean,
        val forwardHeading: Float,
        val nearbyAlert: ProximityRoadAlert?,
        val onRouteAlerts: List<RouteBoundAlert>,
        val snappedSegmentIndex: Int,
        val snappedArrowPoint: GeoPoint?,
        val wrongWayTicks: Int,
        val slowTrafficTicks: Int,
        val updatedTrafficSpans: List<RouteTrafficSpan>,
        val speedLimitInfo: RoadSpeedLimitInfo? = null
    )

    private fun completeArrivalAndCloseAfterDelay() {
        arrivalCloseJob?.cancel()
        arrivalCloseJob = viewModelScope.launch {
            delay(2_300L)
            if (!isActive) return@launch
            if (_uiState.value.activeSession?.hasArrived != true) return@launch
            rerouteJob?.cancel()
            navProgressJob?.cancel()
            announcedRadarIds.clear()
            locationEngine.setActiveNavigationMode(false)
            locationEngine.updateMapMatchingContext(emptyList(), _uiState.value.settings.mapMatchingEnabled)
            val realistic = _uiState.value.settings.realisticModeEnabled
            updateCamera {
                it.copy(
                    tiltDegrees = if (realistic) 42f else 0f,
                    bearing = 0f,
                    zoom = 15.8,
                    followGps = false
                )
            }
            _uiState.update {
                it.copy(
                    activeSession = null,
                    calculatedRoutes = emptyList(),
                    destinationPlace = null,
                    selectedPlace = null,
                    activeLayer = if (it.settings.realisticModeEnabled) MapLayer.SATELLITE else it.settings.defaultMapLayer,
                    show3DBuildings = it.settings.realisticModeEnabled
                )
            }
            com.example.service.SaudiNavigationForegroundService.stop(getApplication())
            com.example.widget.SaudiGpsMiniWidgetProvider.updateAllWidgets(getApplication(), _uiState.value)
        }
    }

    private fun triggerReroute(
        from: GeoPoint,
        destination: SaudiPlace,
        preferAlternateIfAvailable: Boolean,
        isManual: Boolean = false
    ) {
        rerouteJob?.cancel()
        consecutiveWrongWayTicks = 0
        consecutiveTrafficSlowTicks = 0
        recentPeakHighwaySpeedKmh = 0f
        liveClearHorizonSegIdx = -1
        rerouteJob = viewModelScope.launch {
            val state = _uiState.value
            val session = state.activeSession ?: return@launch
            val isAr = state.settings.language == AppLanguage.ARABIC

            // Bottom-card GPS rerouting loader + wrong-route chime (never blocks center map!)
            _uiState.update { s ->
                s.copy(activeSession = s.activeSession?.copy(isRerouting = true))
            }
            if (!isManual) {
                voiceEngine.playChime(AlertSoundProfile.REROUTE_CHIME)
                if (!session.voiceMuted && state.settings.voiceGuidanceEnabled) {
                    val rerouteMsg = if (isAr) {
                        "تم تغيير المسار، جاري التوجيه عبر طريق بديل"
                    } else {
                        "Wrong route detected, rerouting via a new road"
                    }
                    voiceEngine.speak(
                        message = rerouteMsg,
                        language = state.settings.language,
                        isOnline = state.isEffectivelyOnline,
                        dedupeKey = "wrong_route_${System.currentTimeMillis() / 4_000L}"
                    )
                }
            }

            // When manually avoiding a blocked road / crash ahead, pinpoint the blocked stretch
            // ~120m ahead on the current route so the router computes a genuine forward detour!
            val avoidBlockedPoint: GeoPoint? = if (isManual || preferAlternateIfAvailable) {
                pickAheadAvoidPoint(session.activeRoute, from, lookAheadMeters = 120.0)
            } else {
                null
            }
            val liveDriverHeading = state.gpsTelemetry.gpsBearingDegrees?.takeIf { state.gpsTelemetry.isMoving }
                ?: state.gpsTelemetry.gpsBearingDegrees
                ?: state.navigationArrowHeadingDeg

            val newRoutes = try {
                routingEngine.calculateRoutes(
                    origin = from,
                    originName = if (isAr) "موقعي الحالي" else "Live GPS",
                    destination = destination,
                    options = state.routeOptions,
                    allowOnline = state.isEffectivelyOnline,
                    activeRouteHint = if (avoidBlockedPoint != null) null else session.activeRoute,
                    driverHeadingDeg = liveDriverHeading,
                    avoidPoint = avoidBlockedPoint
                )
            } catch (ce: CancellationException) {
                _uiState.update { s -> s.copy(activeSession = s.activeSession?.copy(isRerouting = false)) }
                throw ce
            } catch (_: Exception) {
                emptyList()
            }

            if (!isActive || _uiState.value.activeSession == null) return@launch

            if (newRoutes.isNotEmpty()) {
                val reportsSnapshot = _uiState.value.communityReports + trafficEngine.liveRoadReports.value
                val enrichedRoutes = newRoutes.map { enrichRouteWithLiveTraffic(it, reportsSnapshot) }
                val chosenIdx = if (preferAlternateIfAvailable && enrichedRoutes.size > 1 && state.selectedRouteIndex == 0 && avoidBlockedPoint == null) {
                    1
                } else {
                    0
                }
                val chosen = enrichedRoutes[chosenIdx]
                val initialSnap = GeoMath.snapToPolylineHeadingAware(from, chosen.geometry, liveDriverHeading)
                val newHeading = computeRouteForwardHeading(
                    route = chosen,
                    currentPos = from,
                    currentStepIndex = 0,
                    telemetry = state.gpsTelemetry,
                    precomputedSnap = initialSnap
                )
                locationEngine.updateMapMatchingContext(chosen.geometry, state.settings.mapMatchingEnabled)
                _uiState.update { s ->
                    val liveSession = s.activeSession ?: return@update s
                    s.copy(
                        calculatedRoutes = enrichedRoutes,
                        selectedRouteIndex = chosenIdx,
                        activeSession = liveSession.copy(
                            activeRoute = chosen,
                            alternatives = enrichedRoutes,
                            currentStepIndex = 0,
                            remainingDistanceMeters = chosen.totalDistanceMeters,
                            remainingDurationSeconds = chosen.totalDurationSeconds,
                            distanceToNextStepMeters = chosen.steps.firstOrNull()?.distanceMeters ?: 0.0,
                            isRerouting = false,
                            isOffRoute = false,
                            hasArrived = false,
                            cachedHeadingDeg = newHeading,
                            snappedSegmentIndex = initialSnap?.segmentIndex ?: 0,
                            snappedArrowPoint = initialSnap?.snappedPoint ?: chosen.geometry.firstOrNull()
                        )
                    )
                }
                refreshFullRouteCorridorTrafficAsync(chosen.id, chosen.geometry, state.isEffectivelyOnline)
                if (!session.voiceMuted && state.settings.voiceGuidanceEnabled) {
                    val nextTurn = chosen.steps.firstOrNull { it.maneuver != ManeuverType.ARRIVE }
                        ?: chosen.steps.firstOrNull()
                    if (nextTurn != null) {
                        voiceEngine.speak(
                            message = nextTurn.instruction(state.settings.language),
                            language = state.settings.language,
                            isOnline = state.isEffectivelyOnline,
                            dedupeKey = "reroute_turn_${chosen.id}"
                        )
                    }
                }
                if (isManual) {
                    showSnackbar(if (isAr) "تم تحديث المسار" else "Route updated")
                }
            } else {
                _uiState.update { s ->
                    s.copy(activeSession = s.activeSession?.copy(isRerouting = false))
                }
            }
        }
    }

    // === TRAFFIC & COMMUNITY HAZARD REPORTS ===

    fun refreshTrafficIfNeeded() {
        viewModelScope.launch {
            val state = _uiState.value
            val result = trafficEngine.fetchLiveTrafficAround(
                center = state.effectiveOriginPoint,
                isOnline = state.isEffectivelyOnline
            )
            _uiState.update { it.copy(trafficStatus = result) }
        }
    }

    fun submitCommunityReport(type: HazardType, note: String) {
        val state = _uiState.value
        val point = state.navigationArrowLocation ?: state.effectiveOriginPoint
        val now = System.currentTimeMillis()
        val expires = now + type.ttlMinutes * 60_000L
        val roadLabel = state.currentNavigationRoadName()
            ?: String.format(java.util.Locale.US, "%.4f, %.4f", point.latitude, point.longitude)

        // Immediately play the exact alert sound (unique radar beep for Speed Camera, unified chime for other 4)
        voiceEngine.playHazardAlert(
            type = type,
            distanceMeters = null,
            language = state.settings.language,
            speakVoice = state.settings.voiceGuidanceEnabled,
            dedupeKey = "report_${type.id}_$now"
        )

        val newDomainReport = CommunityReport(
            id = now,
            type = type,
            latitude = point.latitude,
            longitude = point.longitude,
            roadLabel = roadLabel,
            note = note.ifBlank {
                if (state.settings.language == AppLanguage.ARABIC) type.labelAr else type.labelEn
            },
            createdAtMillis = now,
            expiresAtMillis = expires
        )

        // Immediately refresh Blue/Yellow/Red traffic spans on any active route
        val updatedReports = state.communityReports + newDomainReport
        _uiState.update { s ->
            val updatedCalc = s.calculatedRoutes.map { r ->
                r.copy(trafficSpans = SaudiRoadGraph.classifyTrafficSpans(r.geometry, r.steps, updatedReports))
            }
            val updatedSession = s.activeSession?.let { sess ->
                val updatedActiveRoute = sess.activeRoute.copy(
                    trafficSpans = SaudiRoadGraph.classifyTrafficSpans(
                        sess.activeRoute.geometry,
                        sess.activeRoute.steps,
                        updatedReports
                    )
                )
                sess.copy(
                    activeRoute = updatedActiveRoute,
                    alternatives = updatedCalc.ifEmpty { sess.alternatives },
                    activeRoadAlert = ProximityRoadAlert(
                        id = "submitted_$now",
                        type = type,
                        distanceMeters = 50.0,
                        titleAr = type.labelAr,
                        titleEn = type.labelEn,
                        subtitleAr = roadLabel,
                        subtitleEn = roadLabel,
                        location = point
                    )
                )
            }
            s.copy(calculatedRoutes = updatedCalc, activeSession = updatedSession)
        }

        viewModelScope.launch {
            database.communityReportDao().insert(
                CommunityReportEntity(
                    hazardType = type.name,
                    latitude = point.latitude,
                    longitude = point.longitude,
                    roadLabel = roadLabel,
                    note = newDomainReport.note,
                    createdAtMillis = now,
                    expiresAtMillis = expires
                )
            )
            val msg = if (state.settings.language == AppLanguage.ARABIC) {
                "تم إرسال البلاغ: ${type.labelAr}"
            } else {
                "Report submitted: ${type.labelEn}"
            }
            showSnackbar(msg)
        }
    }

    // === SAVED PINS & OFFLINE REGIONS ===

    fun toggleSavePlace(place: SaudiPlace, tag: String = "FAVORITE") {
        viewModelScope.launch {
            val exists = _uiState.value.savedPlaces.any { it.id == place.id }
            if (exists) {
                database.savedPlaceDao().deleteById(place.id)
                SavedDataVault.recordPlaceDelete(getApplication(), place.id)
            } else {
                val entity = SavedPlaceEntity.fromDomain(place, tag)
                database.savedPlaceDao().upsert(entity)
                SavedDataVault.recordPlaceUpsert(getApplication(), entity)
            }
        }
    }

    /**
     * Saves a user-pinned location from the Saved (+) Pin-on-Map modal (Home, Work, or Custom Name).
     * Automatically replaces existing Home/Work pin if tagged HOME or WORK so quick slots stay clean.
     */
    fun saveCustomPinnedPlace(name: String, location: GeoPoint, tag: String) {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return
        val isAr = _uiState.value.settings.language == AppLanguage.ARABIC
        val nearestArea = SaudiAtlasData.allPlaces.minByOrNull {
            GeoMath.distanceMeters(location, it.location)
        }
        val regionAr = nearestArea?.regionAr ?: "السعودية"
        val regionEn = nearestArea?.regionEn ?: "Saudi Arabia"
        val coordLabel = String.format(java.util.Locale.US, "%.4f, %.4f", location.latitude, location.longitude)
        val stableId = when (tag.uppercase()) {
            "HOME" -> "saved_home_pin"
            "WORK" -> "saved_work_pin"
            else -> "saved_pin_${System.currentTimeMillis()}"
        }
        val entity = SavedPlaceEntity(
            id = stableId,
            nameEn = trimmed,
            nameAr = trimmed,
            subtitleEn = "$regionEn • $coordLabel",
            subtitleAr = "$regionAr • $coordLabel",
            regionEn = regionEn,
            regionAr = regionAr,
            categoryName = PlaceCategory.DISTRICT.name,
            latitude = location.latitude,
            longitude = location.longitude,
            tag = tag.uppercase(),
            savedAtMillis = System.currentTimeMillis()
        )
        viewModelScope.launch {
            database.savedPlaceDao().upsert(entity)
            SavedDataVault.recordPlaceUpsert(getApplication(), entity)
            LocalStreetGraph.warmAreaAround(location, _uiState.value.isEffectivelyOnline)
            showSnackbar(
                if (isAr) "تم حفظ الموقع وحمايته من الحذف عند التحديث: $trimmed"
                else "Saved & update-protected: $trimmed"
            )
        }
    }

    /**
     * Persists a planned/active route into durable Room + triple-mirror SavedDataVault so
     * saved routes NEVER vanish across updates.
     */
    fun saveRoute(route: NavigationRoute) {
        val isAr = _uiState.value.settings.language == AppLanguage.ARABIC
        val entity = SavedRouteEntity.fromNavigationRoute(route)
        viewModelScope.launch {
            database.savedRouteDao().upsert(entity)
            SavedDataVault.recordRouteUpsert(getApplication(), entity)
            OfflineRouteCache.recordOnlineRoutes(listOf(route))
            showSnackbar(
                if (isAr) "تم حفظ المسار وحمايته تلقائياً عند التحديث"
                else "Route saved & protected across updates"
            )
        }
    }

    fun deleteSavedRoute(id: String) {
        viewModelScope.launch {
            database.savedRouteDao().deleteById(id)
            SavedDataVault.recordRouteDelete(getApplication(), id)
        }
    }

    fun startSavedRoute(savedRoute: SavedRouteEntity) {
        val destination = savedRoute.toDestinationPlace()
        _uiState.update {
            it.copy(
                routeOptions = it.routeOptions.copy(
                    transportMode = savedRoute.transportMode(),
                    preference = savedRoute.routePreference()
                )
            )
        }
        startRouteToSavedPlace(
            SavedPlaceEntity.fromDomain(destination, tag = "FAVORITE")
        )
    }

    /**
     * Immediately flushes all saved locations & saved routes to all 3 vault mirrors (called right
     * before launching an APK update from the Update Available / News dialog).
     */
    fun backupSavedDataNow() {
        val state = _uiState.value
        viewModelScope.launch {
            runCatching {
                SavedDataVault.syncFullSnapshot(
                    context = getApplication(),
                    places = state.savedPlaces,
                    routes = state.savedRoutes
                )
            }
        }
    }

    /**
     * 1-tap "Start Route / ابدأ المسار" from Saved Places: calculates the best route from live GPS
     * and launches active turn-by-turn navigation immediately!
     */
    fun startRouteToSavedPlace(saved: SavedPlaceEntity) {
        val destination = saved.toDomain()
        _uiState.update {
            it.copy(
                destinationPlace = destination,
                selectedPlace = destination,
                activePoiCategoryFilter = null,
                currentSection = MainSection.MAP
            )
        }
        viewModelScope.launch {
            val state = _uiState.value
            val liveGps = state.gpsTelemetry.displayLocation
            val isAr = state.settings.language == AppLanguage.ARABIC
            val originPoint = when {
                state.customStartPoint != null -> state.customStartPoint.location
                liveGps != null && GeoMath.isInsideSaudiArabia(liveGps) -> liveGps
                else -> _cameraState.value.center
            }
            val originLabel = when {
                state.customStartPoint != null -> state.customStartPoint.displayName(state.settings.language)
                liveGps != null && GeoMath.isInsideSaudiArabia(liveGps) ->
                    if (isAr) "موقعي الحالي" else "Current GPS"
                else -> if (isAr) "موقع الخريطة" else "Map View Center"
            }

            _uiState.update { it.copy(isCalculatingRoute = true, routeError = null) }
            val routes = runCatching {
                routingEngine.calculateRoutes(
                    origin = originPoint,
                    originName = originLabel,
                    destination = destination,
                    options = state.routeOptions,
                    allowOnline = state.isEffectivelyOnline,
                    driverHeadingDeg = state.gpsTelemetry.gpsBearingDegrees
                )
            }.getOrDefault(emptyList())

            if (routes.isNotEmpty()) {
                _uiState.update {
                    it.copy(
                        calculatedRoutes = routes,
                        selectedRouteIndex = 0,
                        isCalculatingRoute = false
                    )
                }
                startNavigation()
            } else {
                _uiState.update { it.copy(isCalculatingRoute = false) }
            }
        }
    }

    fun deleteSavedPlace(id: String) {
        viewModelScope.launch {
            database.savedPlaceDao().deleteById(id)
            SavedDataVault.recordPlaceDelete(getApplication(), id)
        }
    }

    fun renameSavedPlace(id: String, newName: String) {
        val trimmed = newName.trim()
        if (trimmed.isEmpty()) return
        val isAr = _uiState.value.settings.language == AppLanguage.ARABIC
        viewModelScope.launch {
            database.savedPlaceDao().renameById(id, trimmed)
            SavedDataVault.recordPlaceRename(getApplication(), id, trimmed)
            _uiState.update { state ->
                val updatedSelected = state.selectedPlace?.let {
                    if (it.id == id) it.copy(nameEn = trimmed, nameAr = trimmed) else it
                }
                val updatedDest = state.destinationPlace?.let {
                    if (it.id == id) it.copy(nameEn = trimmed, nameAr = trimmed) else it
                }
                state.copy(selectedPlace = updatedSelected, destinationPlace = updatedDest)
            }
            showSnackbar(
                if (isAr) "تم تعديل الاسم إلى $trimmed" else "Renamed to $trimmed"
            )
        }
    }

    fun downloadOfflineRegion(pack: OfflineRegionPack) {
        if (!_uiState.value.isEffectivelyOnline) {
            val isAr = _uiState.value.settings.language == AppLanguage.ARABIC
            showSnackbar(
                if (isAr) "اتصل بالإنترنت لتنزيل خرائط المنطقة للاستخدام دون اتصال"
                else "Connect to the internet to download this region's map tiles"
            )
            return
        }
        if (downloadJobs[pack.id]?.isActive == true) return
        downloadJobs[pack.id] = viewModelScope.launch {
            updatePackState(pack.id) { it.copy(isDownloading = true, downloadProgress = 0.02f) }
            val result = tileCacheManager.downloadRegionTiles(pack) { done, total, bytes ->
                updatePackState(pack.id) {
                    it.copy(
                        isDownloading = true,
                        downloadedTiles = done,
                        totalTiles = total,
                        actualSizeBytes = bytes,
                        downloadProgress = done.toFloat() / total.toFloat()
                    )
                }
            }
            database.offlineRegionDao().upsert(
                OfflineRegionEntity(
                    regionId = pack.id,
                    downloadedTiles = result.downloadedTiles,
                    totalTiles = result.totalTiles,
                    sizeBytes = result.totalBytes,
                    downloadedAtMillis = System.currentTimeMillis()
                )
            )
            updatePackState(pack.id) {
                it.copy(
                    isDownloading = false,
                    isDownloaded = true,
                    downloadProgress = 1f,
                    downloadedTiles = result.downloadedTiles,
                    totalTiles = result.totalTiles,
                    actualSizeBytes = result.totalBytes
                )
            }
            refreshCacheSize()
        }
    }

    fun deleteOfflineRegion(pack: OfflineRegionPack) {
        downloadJobs[pack.id]?.cancel()
        viewModelScope.launch {
            tileCacheManager.deleteRegionTiles(pack)
            database.offlineRegionDao().delete(pack.id)
            updatePackState(pack.id) {
                it.copy(isDownloading = false, isDownloaded = false, downloadProgress = 0f, downloadedTiles = 0, actualSizeBytes = 0L)
            }
            refreshCacheSize()
        }
    }

    fun clearTileCache() {
        viewModelScope.launch {
            tileCacheManager.clearAllCachedTiles()
            _uiState.value.offlineRegions.forEach { database.offlineRegionDao().delete(it.id) }
            refreshCacheSize()
            val isAr = _uiState.value.settings.language == AppLanguage.ARABIC
            showSnackbar(if (isAr) "تم مسح ذاكرة الخرائط المؤقتة" else "Offline tile cache cleared")
        }
    }

    private fun refreshCacheSize() {
        viewModelScope.launch {
            val bytes = tileCacheManager.calculateCacheSizeBytes()
            _uiState.update { it.copy(cacheSizeBytes = bytes) }
        }
    }

    private fun updatePackState(id: String, transform: (OfflineRegionPack) -> OfflineRegionPack) {
        _uiState.update { state ->
            state.copy(offlineRegions = state.offlineRegions.map { if (it.id == id) transform(it) else it })
        }
    }

    // === SETTINGS ===

    fun setLanguage(language: AppLanguage) {
        viewModelScope.launch { settingsStore.updateLanguage(language) }
    }

    fun setDistanceUnit(unit: DistanceUnit) {
        viewModelScope.launch { settingsStore.updateDistanceUnit(unit) }
    }

    fun setVoiceGuidance(enabled: Boolean) {
        viewModelScope.launch { settingsStore.updateVoiceGuidance(enabled) }
    }

    fun setAutoReroute(enabled: Boolean) {
        viewModelScope.launch { settingsStore.updateAutoReroute(enabled) }
    }

    fun setMapMatching(enabled: Boolean) {
        viewModelScope.launch { settingsStore.updateMapMatching(enabled) }
    }

    fun setForceOffline(enabled: Boolean) {
        viewModelScope.launch { settingsStore.updateForceOffline(enabled) }
    }

    fun setRealisticMode(enabled: Boolean) {
        val isAr = _uiState.value.settings.language == AppLanguage.ARABIC
        val fallbackLayer = _uiState.value.settings.defaultMapLayer
        viewModelScope.launch {
            settingsStore.updateRealisticMode(enabled)
        }
        showSnackbar(
            if (enabled) {
                if (isAr) "تم تفعيل الوضع الواقعي ثلاثي الأبعاد فوق القمر الصناعي"
                else "Realistic 3D Mode enabled over Satellite imagery"
            } else {
                if (isAr) "تم العودة إلى طبقة ${fallbackLayer.labelAr}" else "Returned to ${fallbackLayer.labelEn} map view"
            }
        )
    }

    fun setDefaultMapLayer(layer: MapLayer) {
        val isAr = _uiState.value.settings.language == AppLanguage.ARABIC
        viewModelScope.launch {
            settingsStore.updateDefaultMapLayer(layer)
        }
        _uiState.update { state ->
            state.copy(
                activeLayer = if (state.settings.realisticModeEnabled) MapLayer.SATELLITE else layer
            )
        }
        showSnackbar(
            if (isAr) "تم تعيين طبقة ${layer.labelAr} كخريطة افتراضية"
            else "Default map layer set to ${layer.labelEn}"
        )
    }

    fun setSelectedVoiceId(voiceId: String, preview: Boolean = true) {
        val state = _uiState.value
        voiceEngine.configureVoice(voiceId = voiceId, stylePreset = state.settings.voiceStylePreset)
        viewModelScope.launch { settingsStore.updateSelectedVoiceId(voiceId) }
        if (preview) {
            voiceEngine.speakTestSample(language = state.settings.language, isOnline = false)
        }
    }

    fun setVoiceStylePreset(preset: VoiceStylePreset, preview: Boolean = true) {
        val state = _uiState.value
        voiceEngine.configureVoice(voiceId = state.settings.selectedVoiceId, stylePreset = preset)
        viewModelScope.launch { settingsStore.updateVoiceStylePreset(preset) }
        if (preview) {
            voiceEngine.speakTestSample(language = state.settings.language, isOnline = false)
        }
    }

    fun clearSnackbar() {
        _uiState.update { it.copy(statusSnackbar = null) }
    }

    private fun showSnackbar(message: String) {
        _uiState.update { it.copy(statusSnackbar = message) }
    }

    override fun onCleared() {
        super.onCleared()
        SaudiNavigationBridge.isPhoneSessionAttached = false
        SaudiNavigationBridge.onCarRecenter = null
        locationEngine.stopTracking()
        connectivityObserver.unregister()
        voiceEngine.shutdown()
        livePoiEngine.close()
        tileCacheManager.close()
    }

    companion object {
        /**
         * Monotone cumulative route-distance step tracker:
         * Never freezes on Step 0 at 60–120 km/h when the driver crosses an interchange step
         * between GPS fixes, and accurately reports remaining meters to the next turn.
         */
        internal fun computeActiveStepIndex(
            route: NavigationRoute,
            currentSnap: GeoMath.SnapResult?,
            currentStepIndex: Int,
            rawPos: GeoPoint
        ): Pair<Int, Double> {
            val steps = route.steps
            if (steps.isEmpty()) {
                return 0 to GeoMath.distanceMeters(rawPos, route.destination.location)
            }
            val geom = route.geometry
            val safeCur = currentStepIndex.coerceIn(0, steps.lastIndex)
            if (geom.size < 2) {
                val distNext = steps.getOrNull(safeCur + 1)?.let {
                    GeoMath.distanceMeters(rawPos, it.location)
                } ?: GeoMath.distanceMeters(rawPos, route.destination.location)
                return safeCur to distNext
            }

            val cumDist = DoubleArray(geom.size)
            for (i in 1 until geom.size) {
                cumDist[i] = cumDist[i - 1] + GeoMath.distanceMeters(geom[i - 1], geom[i])
            }
            val snap = currentSnap ?: GeoMath.snapToPolyline(rawPos, geom)
            val driverRouteDist = if (snap != null) {
                cumDist[snap.segmentIndex] + GeoMath.distanceMeters(geom[snap.segmentIndex], snap.snappedPoint)
            } else 0.0

            val stepRouteDist = DoubleArray(steps.size)
            var minSeg = 0
            for (s in steps.indices) {
                val sSnap = GeoMath.snapToPolyline(steps[s].location, geom)
                val rawDist = if (sSnap != null && sSnap.segmentIndex >= minSeg) {
                    minSeg = sSnap.segmentIndex
                    cumDist[sSnap.segmentIndex] + GeoMath.distanceMeters(geom[sSnap.segmentIndex], sSnap.snappedPoint)
                } else {
                    if (s == 0) 0.0 else stepRouteDist[s - 1]
                }
                stepRouteDist[s] = if (s > 0) max(stepRouteDist[s - 1], rawDist) else rawDist
            }

            var stepIdx = safeCur
            while (stepIdx < steps.lastIndex) {
                val nextDistAlong = stepRouteDist[stepIdx + 1]
                val directToNext = GeoMath.distanceMeters(rawPos, steps[stepIdx + 1].location)
                if (driverRouteDist >= nextDistAlong - 20.0 || directToNext < 42.0) {
                    stepIdx++
                } else {
                    break
                }
            }

            val distToNext = if (stepIdx < steps.lastIndex) {
                (stepRouteDist[stepIdx + 1] - driverRouteDist).coerceAtLeast(0.0)
            } else {
                (cumDist.last() - driverRouteDist).coerceAtLeast(0.0)
            }
            return stepIdx to distToNext
        }

        /**
         * Detects both lateral off-route turns AND wrong-way driving on the SAME road
         * (even when lateral snap error < 10 m, e.g., driving opposite direction on a divided avenue).
         */
        internal fun isOffRouteOrWrongWay(
            snapDistanceMeters: Double,
            headingDiffDeg: Float,
            speedKmh: Float,
            isWalking: Boolean,
            consecutiveWrongWayTicks: Int
        ): Boolean {
            val lateralLimit = if (isWalking) 14.0 else 18.0
            if (snapDistanceMeters > lateralLimit) return true
            if (isWalking) return false
            // Fast wrong-fork / wrong-turn detection when exiting onto a side street or ramp
            if (snapDistanceMeters > 10.0 && headingDiffDeg > 42f && speedKmh >= 10f) return true
            if (snapDistanceMeters > 13.0 && headingDiffDeg > 52f) return true
            if (speedKmh >= 18f && headingDiffDeg > 115f) return true
            if (speedKmh >= 8f && headingDiffDeg > 112f && consecutiveWrongWayTicks >= 2) return true
            return false
        }

        internal fun fullRouteScanMeters(route: NavigationRoute): Double =
            maxOf(route.totalDistanceMeters + 1_000.0, 200_000.0)

        internal fun alertTriggerRadiusMeters(type: HazardType): Double = when (type) {
            HazardType.CRASH, HazardType.LANE_CLOSURE -> 1_200.0
            HazardType.SLOWDOWN -> 850.0
            HazardType.CONSTRUCTION -> 500.0
            HazardType.SPEED_CAMERA -> 500.0
        }

        internal fun preserveLiveClearedTraffic(
            route: NavigationRoute,
            previousSpans: List<RouteTrafficSpan>,
            clearHorizonSegIdx: Int,
            reports: List<CommunityReport>
        ): NavigationRoute {
            if (clearHorizonSegIdx < 0 || route.geometry.size < 2 || previousSpans.isEmpty()) return route
            val lastSeg = route.geometry.size - 2
            val cap = clearHorizonSegIdx.coerceAtMost(lastSeg)
            val prevArr = Array(route.geometry.size - 1) { RouteLaneCondition.CLEAR_BLUE }
            for (span in previousSpans) {
                val s = span.startIndex.coerceIn(0, lastSeg)
                val e = (span.endIndex - 1).coerceIn(s, lastSeg)
                for (i in s..e) prevArr[i] = span.condition
            }
            val newArr = Array(route.geometry.size - 1) { RouteLaneCondition.CLEAR_BLUE }
            for (span in route.trafficSpans) {
                val s = span.startIndex.coerceIn(0, lastSeg)
                val e = (span.endIndex - 1).coerceIn(s, lastSeg)
                for (i in s..e) newArr[i] = span.condition
            }
            val now = System.currentTimeMillis()
            val severeIncidentSegs = HashSet<Int>()
            for (r in reports) {
                if (r.isExpired(now) || (r.type != HazardType.CRASH && r.type != HazardType.LANE_CLOSURE)) continue
                val snap = GeoMath.snapToPolyline(GeoPoint(r.latitude, r.longitude), route.geometry) ?: continue
                if (snap.distanceMeters <= 85.0) {
                    for (k in (snap.segmentIndex - 2)..(snap.segmentIndex + 2)) {
                        severeIncidentSegs.add(k.coerceIn(0, lastSeg))
                    }
                }
            }
            var changed = false
            for (i in 0..cap) {
                if (prevArr[i] == RouteLaneCondition.CLEAR_BLUE && newArr[i] != RouteLaneCondition.CLEAR_BLUE && i !in severeIncidentSegs) {
                    newArr[i] = RouteLaneCondition.CLEAR_BLUE
                    changed = true
                }
            }
            if (!changed) return route
            val rebuilt = mutableListOf<RouteTrafficSpan>()
            var spanStart = 0
            var curCond = newArr[0]
            for (i in 1 until newArr.size) {
                if (newArr[i] != curCond) {
                    rebuilt.add(RouteTrafficSpan(spanStart, i, curCond))
                    spanStart = i
                    curCond = newArr[i]
                }
            }
            rebuilt.add(RouteTrafficSpan(spanStart, route.geometry.size - 1, curCond))
            return route.copy(trafficSpans = rebuilt)
        }

        /**
         * Returns the pure forward tangent bearing (in degrees 0..360) of the active route polyline
         * at the driver's snapped position — NEVER blended with GPS course — so off-route / wrong-way
         * checks accurately measure true angular divergence from the planned road!
         */
        internal fun computeRouteTangentDegrees(
            route: NavigationRoute,
            currentPos: GeoPoint,
            currentStepIndex: Int,
            precomputedSnap: GeoMath.SnapResult? = null
        ): Float? {
            val geom = route.geometry
            val snap = precomputedSnap ?: if (geom.size >= 2) GeoMath.snapToPolyline(currentPos, geom) else null
            return if (snap != null) {
                val startPt = snap.snappedPoint
                var lookAheadPt: GeoPoint? = null
                var accum = 0.0
                var prev = startPt
                for (i in (snap.segmentIndex + 1) until geom.size) {
                    val pt = geom[i]
                    accum += GeoMath.distanceMeters(prev, pt)
                    prev = pt
                    if (accum >= 35.0) {
                        lookAheadPt = pt
                        break
                    }
                }
                val target = lookAheadPt ?: geom.lastOrNull()
                if (target != null && GeoMath.distanceMeters(startPt, target) > 3.0) {
                    GeoMath.bearingDegrees(startPt, target)
                } else {
                    null
                }
            } else {
                val nextTarget = route.steps.getOrNull(currentStepIndex + 1)?.location
                    ?: route.destination.location
                if (GeoMath.distanceMeters(currentPos, nextTarget) > 3.0) {
                    GeoMath.bearingDegrees(currentPos, nextTarget)
                } else {
                    null
                }
            }
        }

        /**
         * Finds a point [lookAheadMeters] ahead on [route] from [from] so manual/blocked-road
         * reroutes can pass it as an exclusion target and route around the obstacle forward!
         */
        internal fun pickAheadAvoidPoint(
            route: NavigationRoute,
            from: GeoPoint,
            lookAheadMeters: Double = 120.0
        ): GeoPoint? {
            val geom = route.geometry
            if (geom.size < 2) return null
            val snap = GeoMath.snapToPolyline(from, geom) ?: return null
            var accum = 0.0
            var prev = snap.snappedPoint
            for (i in (snap.segmentIndex + 1) until geom.size) {
                val pt = geom[i]
                accum += GeoMath.distanceMeters(prev, pt)
                prev = pt
                if (accum >= lookAheadMeters) {
                    return if (GeoMath.distanceMeters(pt, route.destination.location) > 150.0) pt else null
                }
            }
            return null
        }

        /**
         * Computes the true straight-ahead heading-up camera & arrow bearing (in degrees 0..360)
         * along the active route — matching Google Maps behavior:
         * - Looks 35..120 m ahead along the snapped route geometry so curves and turns align smoothly.
         * - When driving >= 5 km/h with valid GPS course-over-ground, blends gently toward road tangent
         *   when within 35° to remove GPS jitter while faithfully rotating around left/right turns.
         * - When stationary (< 5 km/h), ALWAYS locks straight-ahead along the upcoming road tangent
         *   (never lets noisy stationary phone magnetometer spin the map sideways).
         */
        internal fun computeRouteForwardHeading(
            route: NavigationRoute,
            currentPos: GeoPoint,
            currentStepIndex: Int,
            telemetry: GpsTelemetry,
            precomputedSnap: GeoMath.SnapResult? = null
        ): Float {
            val routeTangent = computeRouteTangentDegrees(route, currentPos, currentStepIndex, precomputedSnap)
            val gpsCourse = telemetry.gpsBearingDegrees
            val speedKmh = telemetry.speedKmh ?: 0f
            if (telemetry.isMoving && speedKmh >= 5f && gpsCourse != null) {
                if (routeTangent != null) {
                    val diff = GeoMath.normalizeAngleDiff(routeTangent, gpsCourse)
                    if (kotlin.math.abs(diff) <= 35f) {
                        return (gpsCourse + diff * 0.45f + 360f) % 360f
                    }
                }
                return (gpsCourse + 360f) % 360f
            }
            return routeTangent ?: gpsCourse?.let { (it + 360f) % 360f } ?: 0f
        }

        /**
         * Strictly projects speed radars & road incidents onto the active route polyline:
         * - Rejects any side-street camera or accident > [maxLateralMeters] (45 m) outside the route!
         * - Accepts ONLY alerts strictly AHEAD of the driver within `0 .. maxForwardMeters` (600 m)!
         * - Snaps each alert's coordinates directly onto `route.geometry` so the map bubble sits
         *   cleanly INSIDE the blue/yellow/red route lane, never floating outside on neighboring roads.
         */
        internal fun computeOnRouteAlerts(
            route: NavigationRoute,
            currentLocation: GeoPoint,
            currentSnap: GeoMath.SnapResult? = null,
            reports: List<CommunityReport> = emptyList(),
            maxForwardMeters: Double = 600.0,
            maxLateralMeters: Double = 45.0,
            speedCameras: List<SaudiSpeedCamera> = SaudiAtlasData.knownSpeedCameras
        ): List<RouteBoundAlert> {
            val geom = route.geometry
            if (geom.size < 2) return emptyList()

            val driverSnap = currentSnap ?: GeoMath.snapToPolyline(currentLocation, geom) ?: return emptyList()

            // Precompute cumulative distance along polyline vertices for O(1) route-distance subtraction
            val cumDist = DoubleArray(geom.size)
            for (i in 1 until geom.size) {
                cumDist[i] = cumDist[i - 1] + GeoMath.distanceMeters(geom[i - 1], geom[i])
            }
            val driverRouteDist = cumDist[driverSnap.segmentIndex] +
                GeoMath.distanceMeters(geom[driverSnap.segmentIndex], driverSnap.snappedPoint)

            // Mark which route geometry segments belong to residential neighborhood streets
            // so Saher highway radars NEVER bleed into neighborhoods or fire near home security cameras!
            val segCount = geom.size - 1
            val segmentIsResidential = BooleanArray(segCount)
            if (route.steps.isNotEmpty()) {
                val stepStartIndices = IntArray(route.steps.size)
                var cursor = 0
                for (sIdx in route.steps.indices) {
                    val loc = route.steps[sIdx].location
                    var bestIdx = cursor.coerceIn(0, geom.lastIndex)
                    var bestDist = Double.MAX_VALUE
                    for (g in cursor..geom.lastIndex) {
                        val d = GeoMath.distanceMeters(geom[g], loc)
                        if (d < bestDist) {
                            bestDist = d
                            bestIdx = g
                        }
                        if (d < 12.0 && g > cursor) break
                    }
                    stepStartIndices[sIdx] = bestIdx
                    cursor = bestIdx
                }
                for (sIdx in route.steps.indices) {
                    val step = route.steps[sIdx]
                    if (step.maneuver == ManeuverType.ARRIVE) continue
                    val from = stepStartIndices[sIdx].coerceIn(0, segCount - 1)
                    val to = if (sIdx + 1 < route.steps.size) {
                        (stepStartIndices[sIdx + 1] - 1).coerceIn(from, segCount - 1)
                    } else {
                        segCount - 1
                    }
                    if (SaudiRoadGraph.isNarrowNeighborhoodAlley(step.roadNameEn, step.roadNameAr, step.distanceMeters)) {
                        for (i in from..to) segmentIsResidential[i] = true
                    }
                }
            }

            val results = mutableListOf<RouteBoundAlert>()

            fun evaluateCandidate(
                id: String,
                type: HazardType,
                rawLocation: GeoPoint,
                titleAr: String,
                titleEn: String,
                subtitleAr: String,
                subtitleEn: String,
                speedLimitKmh: Int? = null,
                cameraDirectionDeg: Float? = null,
                cameraKind: SpeedCameraKind? = null
            ) {
                // Allow 50 km/h+ Saudi street & local service-road (`الفرعي`) speed cameras; reject < 50 km/h
                if (type == HazardType.SPEED_CAMERA && speedLimitKmh != null && speedLimitKmh < 50) return
                // Fast bounding pre-check before polyline projection
                if (GeoMath.distanceMeters(currentLocation, rawLocation) > maxForwardMeters + 220.0) return
                val alertSnap = GeoMath.snapToPolyline(rawLocation, geom) ?: return
                val effectiveMaxLateral = when (type) {
                    // Wide 8–10 lane Saudi divided highways + parallel service roads (`الفرعي`) need up to 65m lateral coverage
                    HazardType.SPEED_CAMERA -> minOf(maxLateralMeters, 65.0)
                    // Construction & lane closures must sit strictly on the driven carriageway (never 85m behind buildings)
                    HazardType.CONSTRUCTION, HazardType.LANE_CLOSURE -> minOf(maxLateralMeters, 22.0)
                    else -> if (maxLateralMeters >= 45.0) maxOf(maxLateralMeters, 85.0) else maxLateralMeters
                }
                if (alertSnap.distanceMeters > effectiveMaxLateral) return

                // Suppress bogus speed radars inside narrow numbered residential alleys (e.g. Street 492),
                // while allowing real radars & enforcement cameras on highways, urban streets, AND local service roads (`الفرعي`)!
                if (type == HazardType.SPEED_CAMERA) {
                    val segIdx = alertSnap.segmentIndex.coerceIn(0, segCount - 1)
                    if (segmentIsResidential[segIdx]) return
                    // Reject perpendicular cross-street cameras facing 58°..122° across the highway
                    if (cameraDirectionDeg != null) {
                        val segBearing = GeoMath.bearingDegrees(
                            geom[segIdx],
                            geom[(segIdx + 1).coerceAtMost(geom.lastIndex)]
                        )
                        val absDiff = kotlin.math.abs(GeoMath.normalizeAngleDiff(segBearing, cameraDirectionDeg))
                        if (absDiff in 58f..122f) return
                    }
                }

                val alertRouteDist = cumDist[alertSnap.segmentIndex] +
                    GeoMath.distanceMeters(geom[alertSnap.segmentIndex], alertSnap.snappedPoint)
                val forwardDist = alertRouteDist - driverRouteDist
                // Strictly ahead within 0..maxForwardMeters (tiny -15m grace while passing directly under camera)
                if (forwardDist < -15.0 || forwardDist > maxForwardMeters) return

                results.add(
                    RouteBoundAlert(
                        id = id,
                        type = type,
                        snappedLocation = alertSnap.snappedPoint,
                        forwardDistanceMeters = forwardDist.coerceAtLeast(0.0),
                        titleAr = titleAr,
                        titleEn = titleEn,
                        subtitleAr = subtitleAr,
                        subtitleEn = subtitleEn,
                        cameraKind = cameraKind
                    )
                )
            }

            for (cam in speedCameras) {
                val (titleAr, titleEn, limitCheck) = when (cam.kind) {
                    SpeedCameraKind.SPEED_RADAR -> Triple(
                        "رادار سرعة (ساهر) • ${cam.speedLimitKmh} كم/س",
                        "Speed Radar (Saher) • ${cam.speedLimitKmh} km/h",
                        cam.speedLimitKmh
                    )
                    SpeedCameraKind.SEATBELT_PHONE_CAMERA -> Triple(
                        "كاميرا حزام وجوال (المرور)",
                        "Seatbelt & Phone Camera",
                        null
                    )
                    SpeedCameraKind.RECKLESS_VIOLATION_CAMERA -> Triple(
                        "كاميرا مخالفات وتهور (ساهر)",
                        "Reckless / Violation Camera",
                        null
                    )
                    SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA -> Triple(
                        "كاميرا إشارة مرورية (ساهر)",
                        "Red-Light Camera (Saher)",
                        null
                    )
                }
                evaluateCandidate(
                    id = cam.id,
                    type = HazardType.SPEED_CAMERA,
                    rawLocation = cam.location,
                    titleAr = titleAr,
                    titleEn = titleEn,
                    subtitleAr = cam.roadAr,
                    subtitleEn = cam.roadEn,
                    speedLimitKmh = limitCheck,
                    cameraDirectionDeg = cam.directionDeg,
                    cameraKind = cam.kind
                )
            }

            val now = System.currentTimeMillis()
            for (report in reports) {
                if (report.isExpired(now)) continue
                evaluateCandidate(
                    id = "rep_${report.id}_${report.type.id}",
                    type = report.type,
                    rawLocation = GeoPoint(report.latitude, report.longitude),
                    titleAr = report.type.labelAr,
                    titleEn = report.type.labelEn,
                    subtitleAr = report.note.ifBlank { report.roadLabel },
                    subtitleEn = report.note.ifBlank { report.roadLabel }
                )
            }

            // Sort by distance ahead and deduplicate same-kind camera clusters within 85m on the same gantry
            // (different camera kinds, e.g., Speed Radar + Seatbelt/Phone Cam, remain distinctly visible!)
            val sorted = results.sortedBy { it.forwardDistanceMeters }
            val deduped = ArrayList<RouteBoundAlert>(sorted.size)
            val lastDistByKind = HashMap<SpeedCameraKind, Double>()
            for (alert in sorted) {
                if (alert.type == HazardType.SPEED_CAMERA) {
                    val kind = alert.cameraKind ?: SpeedCameraKind.SPEED_RADAR
                    val prevDist = lastDistByKind[kind] ?: -1000.0
                    if (alert.forwardDistanceMeters - prevDist < 85.0) continue
                    lastDistByKind[kind] = alert.forwardDistanceMeters
                }
                deduped.add(alert)
            }
            return deduped
        }
    }
}
