package com.example.auto

import android.content.Intent
import android.graphics.*
import android.view.Surface
import androidx.car.app.*
import androidx.car.app.model.*
import androidx.car.app.navigation.NavigationManager
import androidx.car.app.navigation.NavigationManagerCallback
import androidx.car.app.navigation.model.*
import androidx.car.app.validation.HostValidator
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import com.example.data.saudi.SaudiAtlasData
import com.example.data.saudi.SaudiRoadGraph
import com.example.engine.SaudiPlaceSearchEngine
import com.example.model.*
import kotlinx.coroutines.*
import kotlin.math.*

/**
 * Official Android Auto Car App Service for Saudi GPS.
 *
 * Provides a dedicated, distinct Auto Day/Night Royal Saudi Emerald car-head-unit UI
 * backed by Jetpack Car App Library [NavigationTemplate], custom [SurfaceCallback] live
 * canvas map rendering (with Blue/Yellow/Red traffic lanes, glossy 3D navigation arrow,
 * and orange/red Speed Camera & Hazard markers), and safe turn-by-turn guidance.
 */
class SaudiCarAppService : CarAppService() {

    override fun createHostValidator(): HostValidator {
        return HostValidator.ALLOW_ALL_HOSTS_VALIDATOR
    }

    override fun onCreateSession(sessionInfo: SessionInfo): Session {
        return SaudiCarSession()
    }
}

class SaudiCarSession : Session() {
    override fun onCreateScreen(intent: Intent): Screen {
        handleNavigationIntent(intent)
        return SaudiCarNavigationScreen(carContext)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handleNavigationIntent(intent)
    }

    private fun handleNavigationIntent(intent: Intent) {
        val dataUri = intent.data
        val query = dataUri?.getQueryParameter("q")
            ?: intent.getStringExtra("voice_destination")
            ?: dataUri?.schemeSpecificPart?.substringAfter("q=", "")?.takeIf { it.isNotBlank() }
        if (!query.isNullOrBlank()) {
            val match = SaudiAtlasData.allPlaces.firstOrNull {
                it.nameEn.contains(query, ignoreCase = true) ||
                    it.nameAr.contains(query, ignoreCase = true)
            }
            if (match != null) {
                SaudiNavigationBridge.requestStartNavigation(match)
            }
        }
    }
}

/**
 * Primary Android Auto Navigation Screen:
 * - Renders live Auto Day/Night Royal Saudi Emerald map onto the car's hardware [Surface].
 * - Displays [NavigationTemplate] with RoutingInfo, TravelEstimate, ActionStrip (Destinations, Reroute, Stop).
 * - Supports [NavigationManagerCallback.onAutoDriveEnabled] for Android Auto Desktop Head Unit testing.
 */
class SaudiCarNavigationScreen(carContext: CarContext) : Screen(carContext), SurfaceCallback {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private var navigationManager: NavigationManager? = null
    private var currentSurface: Surface? = null
    private var surfaceWidth: Int = 0
    private var surfaceHeight: Int = 0
    private var visibleArea: Rect? = null
    private var lastSnapshot: CarNavigationSnapshot = SaudiNavigationBridge.snapshot.value
    private var localCarRoute: NavigationRoute? = null
    private var localStepIndex: Int = 0
    private var autoDriveJob: Job? = null

    init {
        lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onCreate(owner: LifecycleOwner) {
                runCatching {
                    carContext.getCarService(AppManager::class.java)
                        .setSurfaceCallback(this@SaudiCarNavigationScreen)
                    val navMgr = carContext.getCarService(NavigationManager::class.java)
                    navigationManager = navMgr
                    navMgr.setNavigationManagerCallback(object : NavigationManagerCallback {
                        override fun onStopNavigation() {
                            localCarRoute = null
                            autoDriveJob?.cancel()
                            SaudiNavigationBridge.requestStopNavigation()
                            invalidate()
                            renderSurface()
                        }

                        override fun onAutoDriveEnabled() {
                            startAutoDriveDemoForHeadUnit()
                        }
                    })
                }
                scope.launch {
                    SaudiNavigationBridge.snapshot.collect { snap ->
                        lastSnapshot = snap
                        if (snap.isNavigating) {
                            runCatching { navigationManager?.navigationStarted() }
                        }
                        invalidate()
                        renderSurface()
                    }
                }
            }

            override fun onDestroy(owner: LifecycleOwner) {
                autoDriveJob?.cancel()
                scope.cancel()
                currentSurface = null
            }
        })
    }

    override fun onGetTemplate(): Template {
        val snap = lastSnapshot
        val isAr = snap.language == AppLanguage.ARABIC
        val activeRoute = snap.activeRoute ?: localCarRoute
        val isGuiding = (snap.isNavigating && snap.activeRoute != null) || localCarRoute != null

        val actionStripBuilder = ActionStrip.Builder()
            .addAction(
                Action.Builder()
                    .setTitle(if (isAr) "بحث" else "Search")
                    .setOnClickListener {
                        screenManager.push(
                            SaudiCarSearchScreen(carContext) { destination ->
                                startRouteOnCar(destination)
                            }
                        )
                    }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle(if (isAr) "الوجهات" else "Places")
                    .setOnClickListener {
                        screenManager.push(
                            SaudiCarDestinationListScreen(carContext) { destination ->
                                startRouteOnCar(destination)
                            }
                        )
                    }
                    .build()
            )

        if (isGuiding) {
            actionStripBuilder
                .addAction(
                    Action.Builder()
                        .setTitle(if (isAr) "تغيير المسار" else "Reroute")
                        .setOnClickListener {
                            SaudiNavigationBridge.requestReroute()
                            invalidate()
                        }
                        .build()
                )
                .addAction(
                    Action.Builder()
                        .setTitle(if (isAr) "إنهاء" else "Stop")
                        .setOnClickListener {
                            localCarRoute = null
                            autoDriveJob?.cancel()
                            runCatching { navigationManager?.navigationEnded() }
                            SaudiNavigationBridge.requestStopNavigation()
                            invalidate()
                            renderSurface()
                        }
                        .build()
                )
        }

        val templateBuilder = NavigationTemplate.Builder()
            .setActionStrip(actionStripBuilder.build())
            .setBackgroundColor(
                CarColor.createCustom(
                    Color.parseColor("#005A3C"), // Royal Saudi Emerald Day
                    Color.parseColor("#003D29")  // Royal Saudi Emerald Night
                )
            )

        if (isGuiding && activeRoute != null) {
            val stepIdx = if (snap.isNavigating) snap.currentStepIndex else localStepIndex
            val currentStep = activeRoute.steps.getOrNull(stepIdx)
            val nextStep = activeRoute.steps.getOrNull(stepIdx + 1)
            val distToNextMeters = if (snap.isNavigating) {
                snap.distanceToNextStepMeters
            } else {
                currentStep?.distanceMeters ?: 400.0
            }
            val remDistMeters = if (snap.isNavigating) {
                snap.remainingDistanceMeters
            } else {
                activeRoute.steps.drop(stepIdx).sumOf { it.distanceMeters }
            }
            val remSec = if (snap.isNavigating) {
                snap.remainingDurationSeconds.toLong().coerceAtLeast(60L)
            } else {
                activeRoute.steps.drop(stepIdx).sumOf { it.durationSeconds }.toLong().coerceAtLeast(60L)
            }

            val maneuver = Maneuver.Builder(mapManeuverType(currentStep?.maneuver ?: ManeuverType.STRAIGHT))
                .build()

            val carStep = Step.Builder(
                currentStep?.instruction(snap.language)
                    ?: activeRoute.destination.displayName(snap.language)
            )
                .setManeuver(maneuver)
                .setRoad(currentStep?.roadName(snap.language) ?: activeRoute.destination.displayName(snap.language))
                .build()

            val routingInfoBuilder = RoutingInfo.Builder()
                .setCurrentStep(carStep, toCarDistance(distToNextMeters, snap.distanceUnit))

            if (nextStep != null) {
                val nextCarStep = Step.Builder(nextStep.instruction(snap.language))
                    .setManeuver(Maneuver.Builder(mapManeuverType(nextStep.maneuver)).build())
                    .build()
                routingInfoBuilder.setNextStep(nextCarStep)
            }

            templateBuilder.setNavigationInfo(routingInfoBuilder.build())

            val arrivalMillis = System.currentTimeMillis() + remSec * 1000L
            val arrivalDateTime = DateTimeWithZone.create(
                arrivalMillis,
                java.util.TimeZone.getDefault()
            )
            val travelEstimate = TravelEstimate.Builder(
                toCarDistance(remDistMeters, snap.distanceUnit),
                arrivalDateTime
            )
                .setRemainingTimeSeconds(remSec)
                .setRemainingTimeColor(CarColor.GREEN)
                .build()

            templateBuilder.setDestinationTravelEstimate(travelEstimate)

            // Publish live turn-by-turn Trip to car instrument cluster & Android Auto dashboard widget
            runCatching {
                val carDestination = Destination.Builder()
                    .setName(activeRoute.destination.displayName(snap.language))
                    .setAddress(activeRoute.destination.displaySubtitle(snap.language))
                    .build()
                val stepEstimate = TravelEstimate.Builder(
                    toCarDistance(distToNextMeters, snap.distanceUnit),
                    DateTimeWithZone.create(
                        System.currentTimeMillis() + (currentStep?.durationSeconds?.toLong() ?: 30L) * 1000L,
                        java.util.TimeZone.getDefault()
                    )
                )
                    .setRemainingTimeSeconds((currentStep?.durationSeconds?.toLong() ?: 30L).coerceAtLeast(10L))
                    .build()
                val trip = Trip.Builder()
                    .addDestination(carDestination, travelEstimate)
                    .addStep(carStep, stepEstimate)
                    .setCurrentRoad(currentStep?.roadName(snap.language) ?: activeRoute.destination.displayName(snap.language))
                    .build()
                navigationManager?.updateTrip(trip)
            }
        }

        return templateBuilder.build()
    }

    private fun startRouteOnCar(destination: SaudiPlace) {
        val origin = lastSnapshot.currentLocation
        val routes = SaudiRoadGraph.computeOfflineRoutes(
            origin = origin,
            originName = if (lastSnapshot.language == AppLanguage.ARABIC) "موقعي الحالي" else "Current Location",
            destination = destination,
            options = RouteOptions(transportMode = TransportMode.DRIVING)
        )
        localCarRoute = routes.firstOrNull()
        localStepIndex = 0
        SaudiNavigationBridge.requestStartNavigation(destination)
        runCatching { navigationManager?.navigationStarted() }
        invalidate()
        renderSurface()
    }

    private fun startAutoDriveDemoForHeadUnit() {
        autoDriveJob?.cancel()
        val dest = SaudiAtlasData.allPlaces.firstOrNull { it.id == "riyadh_kingdom_centre" }
            ?: SaudiAtlasData.allPlaces.first()
        startRouteOnCar(dest)
        autoDriveJob = scope.launch {
            while (isActive && localCarRoute != null) {
                delay(3500L)
                val route = localCarRoute ?: break
                if (localStepIndex < route.steps.lastIndex) {
                    localStepIndex++
                    invalidate()
                    renderSurface()
                } else {
                    break
                }
            }
        }
    }

    override fun onSurfaceAvailable(surfaceContainer: SurfaceContainer) {
        currentSurface = surfaceContainer.surface
        surfaceWidth = surfaceContainer.width
        surfaceHeight = surfaceContainer.height
        renderSurface()
    }

    override fun onVisibleAreaChanged(visibleArea: Rect) {
        this.visibleArea = visibleArea
        renderSurface()
    }

    override fun onStableAreaChanged(stableArea: Rect) {
        renderSurface()
    }

    override fun onSurfaceDestroyed(surfaceContainer: SurfaceContainer) {
        currentSurface = null
    }

    /**
     * Draws the dedicated Auto Day/Night Royal Saudi Emerald car display map onto the car Surface:
     * - Adapts automatically to carContext.isDarkMode (day warm parchment vs night emerald-slate).
     * - Renders Blue / Yellow / Red traffic-colored route corridor, Speed Camera (orange) & Hazard
     *   (red/orange) markers, and glossy blue 3D chevron arrow with live speed pill.
     */
    private fun renderSurface() {
        val surface = currentSurface ?: return
        if (!surface.isValid || surfaceWidth <= 0 || surfaceHeight <= 0) return

        val canvas = runCatching { surface.lockCanvas(null) }.getOrNull() ?: return
        try {
            val isDark = carContext.isDarkMode
            val snap = lastSnapshot
            val route = snap.activeRoute ?: localCarRoute
            val w = surfaceWidth.toFloat()
            val h = surfaceHeight.toFloat()

            // 1. Auto Day/Night Saudi Canvas Background
            val bgColor = if (isDark) Color.parseColor("#0B1F19") else Color.parseColor("#F5F1E6")
            val roadGridColor = if (isDark) Color.parseColor("#16382E") else Color.parseColor("#E3DEC8")
            val accentGold = Color.parseColor("#C69745")
            canvas.drawColor(bgColor)

            // Subtle perspective highway grid lines
            val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = roadGridColor
                strokeWidth = 2.5f
            }
            val horizonY = h * 0.22f
            for (i in 0..8) {
                val t = i / 8f
                val y = horizonY + (h - horizonY) * (t * t)
                canvas.drawLine(0f, y, w, y, gridPaint)
            }
            for (i in -4..4) {
                val topX = w * 0.5f + i * (w * 0.06f)
                val botX = w * 0.5f + i * (w * 0.28f)
                canvas.drawLine(topX, horizonY, botX, h, gridPaint)
            }

            // 2. Traffic-Colored Route Ribbon (Blue = clear, Yellow = mild, Red = heavy)
            val routePoints = route?.geometry.orEmpty()
            val centerPt = snap.currentLocation
            val scaleLat = h * 18.0
            val scaleLon = w * 14.0
            val anchorX = w * 0.54f
            val anchorY = h * 0.72f

            fun projectCarPoint(pt: GeoPoint): PointF {
                val dx = ((pt.longitude - centerPt.longitude) * scaleLon).toFloat()
                val dy = (-(pt.latitude - centerPt.latitude) * scaleLat).toFloat()
                val rad = Math.toRadians(-snap.headingDegrees.toDouble())
                val rx = (dx * cos(rad) - dy * sin(rad)).toFloat()
                val ry = (dx * sin(rad) + dy * cos(rad)).toFloat()
                return PointF(anchorX + rx, anchorY + ry)
            }

            if (routePoints.size >= 2) {
                val casingPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    style = Paint.Style.STROKE
                    strokeWidth = 24f
                    strokeCap = Paint.Cap.ROUND
                    strokeJoin = Paint.Join.ROUND
                    color = if (isDark) Color.parseColor("#04120E") else Color.WHITE
                }
                val fullPath = Path()
                routePoints.forEachIndexed { idx, pt ->
                    val p = projectCarPoint(pt)
                    if (idx == 0) fullPath.moveTo(p.x, p.y) else fullPath.lineTo(p.x, p.y)
                }
                canvas.drawPath(fullPath, casingPaint)

                val spans = route?.trafficSpans.orEmpty().ifEmpty {
                    listOf(RouteTrafficSpan(0, routePoints.lastIndex, RouteLaneCondition.CLEAR_BLUE))
                }
                for (span in spans) {
                    val s = span.startIndex.coerceIn(0, routePoints.lastIndex)
                    val e = span.endIndex.coerceIn(s, routePoints.lastIndex)
                    if (e <= s) continue
                    val spanPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        style = Paint.Style.STROKE
                        strokeWidth = 15f
                        strokeCap = Paint.Cap.ROUND
                        strokeJoin = Paint.Join.ROUND
                        color = when (span.condition) {
                            RouteLaneCondition.CLEAR_BLUE -> Color.parseColor("#1A73E8")
                            RouteLaneCondition.MILD_YELLOW -> Color.parseColor("#F9AB00")
                            RouteLaneCondition.HEAVY_RED -> Color.parseColor("#D93025")
                        }
                    }
                    val spanPath = Path()
                    for (i in s..e) {
                        val p = projectCarPoint(routePoints[i])
                        if (i == s) spanPath.moveTo(p.x, p.y) else spanPath.lineTo(p.x, p.y)
                    }
                    canvas.drawPath(spanPath, spanPaint)
                }
            }

            // 3. On-Route Speed Cameras & Hazards ONLY (<= 600 m ahead, strictly inside the active route lane!)
            val badgePaint = Paint(Paint.ANTI_ALIAS_FLAG)
            val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                color = Color.WHITE
                strokeWidth = 3.5f
            }
            if (snap.isNavigating || localCarRoute != null) {
                for (alert in snap.onRouteAlerts) {
                    val p = projectCarPoint(alert.snappedLocation)
                    if (p.x in -30f..(w + 30f) && p.y in horizonY..(h + 30f)) {
                        badgePaint.color = when (alert.type) {
                            HazardType.CRASH, HazardType.SLOWDOWN -> Color.parseColor("#D93025")
                            else -> Color.parseColor("#E66800")
                        }
                        canvas.drawCircle(p.x, p.y, 16f, badgePaint)
                        canvas.drawCircle(p.x, p.y, 16f, borderPaint)
                    }
                }
            } else {
                for (cam in SaudiAtlasData.knownSpeedCameras) {
                    val p = projectCarPoint(cam.location)
                    if (p.x in -30f..(w + 30f) && p.y in horizonY..(h + 30f)) {
                        badgePaint.color = Color.parseColor("#E66800")
                        canvas.drawCircle(p.x, p.y, 14f, badgePaint)
                        canvas.drawCircle(p.x, p.y, 14f, borderPaint)
                    }
                }
            }

            // 4. Glossy Blue 3D Navigation Chevron Arrow inside White Oval Disc
            val discPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE }
            val discStroke = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 3f
                color = accentGold
            }
            val discRect = RectF(anchorX - 38f, anchorY - 26f, anchorX + 38f, anchorY + 26f)
            canvas.drawOval(discRect, discPaint)
            canvas.drawOval(discRect, discStroke)

            val arrowPath = Path().apply {
                moveTo(anchorX, anchorY - 22f)
                lineTo(anchorX + 20f, anchorY + 14f)
                lineTo(anchorX, anchorY + 6f)
                lineTo(anchorX - 20f, anchorY + 14f)
                close()
            }
            val arrowPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#2979FF")
                style = Paint.Style.FILL
            }
            canvas.drawPath(arrowPath, arrowPaint)

            // 5. Dedicated Car Speedometer Badge (Bottom-Right safe area)
            val safeRight = (visibleArea?.right?.toFloat() ?: w) - 56f
            val safeBottom = (visibleArea?.bottom?.toFloat() ?: h) - 56f
            val speedBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isDark) Color.parseColor("#0D2B22") else Color.WHITE
            }
            val speedRing = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                style = Paint.Style.STROKE
                strokeWidth = 4f
                color = if (snap.speedKmh >= 120f) Color.parseColor("#D93025") else Color.parseColor("#005A3C")
            }
            canvas.drawCircle(safeRight, safeBottom, 40f, speedBg)
            canvas.drawCircle(safeRight, safeBottom, 40f, speedRing)

            val speedTextPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (isDark) Color.WHITE else Color.parseColor("#0F241D")
                textSize = 28f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            val unitPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = accentGold
                textSize = 13f
                typeface = Typeface.DEFAULT_BOLD
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText(snap.speedKmh.roundToInt().toString(), safeRight, safeBottom + 4f, speedTextPaint)
            canvas.drawText(
                if (snap.language == AppLanguage.ARABIC) "كم/س" else "km/h",
                safeRight,
                safeBottom + 22f,
                unitPaint
            )

            // 6. Active Proximity Speed Camera / Road Alert Banner on Car Map
            snap.activeRoadAlert?.let { alert ->
                val bannerLeft = (visibleArea?.left?.toFloat() ?: 24f) + 18f
                val bannerBottom = safeBottom + 24f
                val bannerRect = RectF(bannerLeft, bannerBottom - 62f, bannerLeft + 340f, bannerBottom)
                val alertBg = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = if (alert.type == HazardType.CRASH || alert.type == HazardType.SLOWDOWN) {
                        Color.parseColor("#D93025")
                    } else {
                        Color.parseColor("#E67E00")
                    }
                }
                canvas.drawRoundRect(bannerRect, 20f, 20f, alertBg)
                val alertText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.WHITE
                    textSize = 20f
                    typeface = Typeface.DEFAULT_BOLD
                }
                val title = if (snap.language == AppLanguage.ARABIC) alert.titleAr else alert.titleEn
                canvas.drawText(title, bannerRect.left + 18f, bannerRect.top + 38f, alertText)
            }
        } finally {
            runCatching { surface.unlockCanvasAndPost(canvas) }
        }
    }

    private fun toCarDistance(meters: Double, unit: DistanceUnit): Distance {
        return if (unit == DistanceUnit.KILOMETERS) {
            if (meters >= 1000.0) {
                Distance.create(meters / 1000.0, Distance.UNIT_KILOMETERS)
            } else {
                Distance.create(meters.coerceAtLeast(10.0), Distance.UNIT_METERS)
            }
        } else {
            val miles = meters / 1609.34
            Distance.create(miles.coerceAtLeast(0.1), Distance.UNIT_MILES)
        }
    }

    private fun mapManeuverType(maneuver: ManeuverType): Int = when (maneuver) {
        ManeuverType.DEPART -> Maneuver.TYPE_DEPART
        ManeuverType.STRAIGHT -> Maneuver.TYPE_STRAIGHT
        ManeuverType.TURN_LEFT -> Maneuver.TYPE_TURN_NORMAL_LEFT
        ManeuverType.TURN_RIGHT -> Maneuver.TYPE_TURN_NORMAL_RIGHT
        ManeuverType.SLIGHT_LEFT -> Maneuver.TYPE_TURN_SLIGHT_LEFT
        ManeuverType.SLIGHT_RIGHT -> Maneuver.TYPE_TURN_SLIGHT_RIGHT
        ManeuverType.SHARP_LEFT -> Maneuver.TYPE_TURN_SHARP_LEFT
        ManeuverType.SHARP_RIGHT -> Maneuver.TYPE_TURN_SHARP_RIGHT
        ManeuverType.UTURN -> Maneuver.TYPE_U_TURN_LEFT
        ManeuverType.ROUNDABOUT -> Maneuver.TYPE_ROUNDABOUT_ENTER_AND_EXIT_CCW
        ManeuverType.MERGE -> Maneuver.TYPE_MERGE_SIDE_UNSPECIFIED
        ManeuverType.EXIT_HIGHWAY -> Maneuver.TYPE_OFF_RAMP_NORMAL_RIGHT
        ManeuverType.ARRIVE -> Maneuver.TYPE_DESTINATION
    }
}

/**
 * Android Auto quick destination picker prioritizing the user's Saved Places (Home, Work, Favorites)
 * followed by major Saudi cities, malls, mosques & landmarks (100% offline-capable).
 */
class SaudiCarDestinationListScreen(
    carContext: CarContext,
    private val onSelectDestination: (SaudiPlace) -> Unit
) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val snap = SaudiNavigationBridge.snapshot.value
        val isAr = snap.language == AppLanguage.ARABIC
        val listBuilder = ItemList.Builder()

        // Car App Library enforces max 6 items in standard driving list templates
        val combined = LinkedHashMap<String, SaudiPlace>()
        for (saved in snap.savedPlaces) {
            combined[saved.id] = saved
        }
        for (place in SaudiAtlasData.allPlaces) {
            if (combined.size >= 6) break
            combined.putIfAbsent(place.id, place)
        }

        for (place in combined.values.take(6)) {
            listBuilder.addItem(
                Row.Builder()
                    .setTitle(if (isAr) place.nameAr else place.nameEn)
                    .addText(if (isAr) place.regionAr else place.regionEn)
                    .setOnClickListener {
                        onSelectDestination(place)
                        screenManager.pop()
                    }
                    .build()
            )
        }

        return ListTemplate.Builder()
            .setSingleList(listBuilder.build())
            .setTitle(if (isAr) "المحفوظات والوجهات — Saudi GPS" else "Saved & Saudi Destinations")
            .setHeaderAction(Action.BACK)
            .build()
    }
}

/**
 * Android Auto in-car SearchTemplate allowing voice or keyboard search across all 13 Saudi provinces,
 * districts, Riyadh Metro stations, and Riyadh Bus hubs (100% offline-capable).
 */
class SaudiCarSearchScreen(
    carContext: CarContext,
    private val onSelectDestination: (SaudiPlace) -> Unit
) : Screen(carContext) {

    private val searchEngine = SaudiPlaceSearchEngine()
    private var query: String = ""
    private var matches: List<SaudiPlace> = SaudiAtlasData.allPlaces.take(6)

    override fun onGetTemplate(): Template {
        val snap = SaudiNavigationBridge.snapshot.value
        val isAr = snap.language == AppLanguage.ARABIC
        val listBuilder = ItemList.Builder()

        for (place in matches.take(6)) {
            listBuilder.addItem(
                Row.Builder()
                    .setTitle(if (isAr) place.nameAr else place.nameEn)
                    .addText(if (isAr) place.subtitleAr else place.subtitleEn)
                    .setOnClickListener {
                        onSelectDestination(place)
                        screenManager.pop()
                    }
                    .build()
            )
        }

        return SearchTemplate.Builder(
            object : SearchTemplate.SearchCallback {
                override fun onSearchTextChanged(searchText: String) {
                    query = searchText
                    matches = if (searchText.isBlank()) {
                        (snap.savedPlaces + SaudiAtlasData.allPlaces).distinctBy { it.id }.take(6)
                    } else {
                        searchEngine.searchOffline(searchText, null, snap.savedPlaces).take(6)
                    }
                    invalidate()
                }

                override fun onSearchSubmitted(searchText: String) {
                    onSearchTextChanged(searchText)
                }
            }
        )
            .setHeaderAction(Action.BACK)
            .setInitialSearchText(query)
            .setSearchHint(if (isAr) "ابحث عن أي مكان في السعودية…" else "Search anywhere in Saudi Arabia…")
            .setItemList(listBuilder.build())
            .build()
    }
}
