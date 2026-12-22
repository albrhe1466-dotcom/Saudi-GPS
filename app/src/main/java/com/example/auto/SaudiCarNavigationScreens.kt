package com.example.auto

import android.content.Context
import androidx.car.app.CarContext
import androidx.car.app.Screen
import androidx.car.app.model.*
import androidx.car.app.navigation.model.Maneuver
import androidx.car.app.navigation.model.NavigationTemplate
import androidx.car.app.navigation.model.RoutingInfo
import androidx.car.app.navigation.model.Step
import androidx.car.app.navigation.model.TravelEstimate
import androidx.core.graphics.drawable.IconCompat
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.lifecycleScope
import com.example.R
import com.example.data.saudi.SaudiAtlasData
import com.example.model.*
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.util.TimeZone
import kotlin.math.roundToLong

/**
 * Main Android Auto Navigation Screen using `NavigationTemplate` over the live street map Surface.
 *
 * Strictly obeys `ActionsConstraints`:
 * - `ActionStrip`: up to 4 actions with crisp vector icons + optional short titles; background color
 *   is restricted strictly to `FLAG_PRIMARY` actions.
 * - `MapActionStrip`: strictly ICON-ONLY actions (zero `.setTitle(...)` -> satisfies
 *   `ACTIONS_CONSTRAINTS_MAP` `maxCustomTitles = 0`).
 */
class SaudiCarNavigationScreen(
    carContext: CarContext,
    private val controller: SaudiCarController
) : Screen(carContext), DefaultLifecycleObserver {

    private var stateJob: Job? = null
    private var lastTemplateKey: String? = null

    init {
        lifecycle.addObserver(this)
    }

    override fun onStart(owner: LifecycleOwner) {
        stateJob = lifecycleScope.launch {
            controller.state.collect { snap ->
                val key = buildTemplateInvalidationKey(snap)
                if (key != lastTemplateKey) {
                    lastTemplateKey = key
                    invalidate()
                }
            }
        }
    }

    private fun buildTemplateInvalidationKey(snap: CarNavigationSnapshot): String = buildString {
        append(snap.language.code).append('|')
        append(snap.distanceUnit.name).append('|')
        append(snap.isNavigating).append('|')
        append(snap.isVoiceMuted).append('|')
        append(snap.activeRoute?.id ?: "").append('|')
        append(snap.currentStepIndex).append('|')
        append((snap.distanceToNextStepMeters / 10.0).toInt()).append('|')
        append((snap.remainingDistanceMeters / 50.0).toInt()).append('|')
        append((snap.remainingDurationSeconds / 30.0).toInt()).append('|')
        append(snap.activeRoadAlert?.id ?: "")
    }

    override fun onStop(owner: LifecycleOwner) {
        stateJob?.cancel()
    }

    override fun onGetTemplate(): Template {
        return buildNavigationTemplate(
            context = carContext,
            carAppApiLevel = carContext.carAppApiLevel,
            snap = controller.state.value,
            onSearch = { screenManager.push(SaudiCarSearchScreen(carContext, controller)) },
            onSaved = { screenManager.push(SaudiCarQuickPlacesScreen(carContext, controller)) },
            onToggleMute = { controller.toggleVoiceMute() },
            onStop = { controller.stopNavigation() },
            onZoomIn = { controller.mapRenderer.zoomBy(0.8) },
            onZoomOut = { controller.mapRenderer.zoomBy(-0.8) },
            onRecenter = { controller.recenterMap() },
            onPanModeChanged = { inPan -> controller.mapRenderer.setPanMode(inPan) }
        )
    }
}

internal fun buildNavigationTemplate(
    context: Context,
    carAppApiLevel: Int,
    snap: CarNavigationSnapshot,
    onSearch: () -> Unit,
    onSaved: () -> Unit,
    onToggleMute: () -> Unit,
    onStop: () -> Unit,
    onZoomIn: () -> Unit,
    onZoomOut: () -> Unit,
    onRecenter: () -> Unit,
    onPanModeChanged: (Boolean) -> Unit = {}
): NavigationTemplate {
    val isAr = snap.language == AppLanguage.ARABIC
    val actionStripBuilder = ActionStrip.Builder()
    if (snap.isNavigating) {
        actionStripBuilder
            .addAction(
                Action.Builder()
                    .setIcon(carIcon(context, R.drawable.ic_car_stop))
                    .setTitle(if (isAr) "إيقاف" else "Stop")
                    .setFlags(Action.FLAG_PRIMARY)
                    .setBackgroundColor(CarColor.RED)
                    .setOnClickListener { onStop() }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setIcon(carIcon(context, R.drawable.ic_car_recenter))
                    .setTitle(if (isAr) "إعادة التمركز" else "Recenter")
                    .setOnClickListener { onRecenter() }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setIcon(carIcon(context, R.drawable.ic_car_search))
                    .setTitle(if (isAr) "بحث" else "Search")
                    .setOnClickListener { onSearch() }
                    .build()
            )
    } else {
        // Single Recenter button in Slot 1 so Android Auto Coolwalk split-screen NEVER drops it
        // (duplicate icon-only Recenter removed from MapActionStrip!).
        actionStripBuilder
            .addAction(
                Action.Builder()
                    .setIcon(carIcon(context, R.drawable.ic_car_recenter))
                    .setTitle(if (isAr) "إعادة التمركز" else "Recenter")
                    .setOnClickListener { onRecenter() }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setIcon(carIcon(context, R.drawable.ic_car_search))
                    .setTitle(if (isAr) "بحث" else "Search")
                    .setOnClickListener { onSearch() }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setIcon(carIcon(context, R.drawable.ic_car_saved))
                    .setTitle(if (isAr) "المحفوظة" else "Saved")
                    .setOnClickListener { onSaved() }
                    .build()
            )
    }
    actionStripBuilder.addAction(
        Action.Builder()
            .setIcon(
                carIcon(
                    context,
                    if (snap.isVoiceMuted) R.drawable.ic_car_volume_off else R.drawable.ic_car_volume_on
                )
            )
            .setOnClickListener { onToggleMute() }
            .build()
    )

    val builder = NavigationTemplate.Builder()
        .setActionStrip(actionStripBuilder.build())

    // ACTIONS_CONSTRAINTS_MAP allows ZERO custom titles -> strictly ICON-ONLY buttons!
    // Keeps ONLY Pan, Zoom In, and Zoom Out (no duplicate Recenter button!).
    if (carAppApiLevel >= 2) {
        val mapStrip = ActionStrip.Builder()
            .addAction(Action.PAN)
            .addAction(
                Action.Builder()
                    .setIcon(carIcon(context, R.drawable.ic_car_zoom_in))
                    .setOnClickListener { onZoomIn() }
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setIcon(carIcon(context, R.drawable.ic_car_zoom_out))
                    .setOnClickListener { onZoomOut() }
                    .build()
            )
            .build()
        builder.setMapActionStrip(mapStrip)
        builder.setPanModeListener { isInPanMode -> onPanModeChanged(isInPanMode) }
    }

    if (snap.isNavigating && snap.activeRoute != null) {
        val route = snap.activeRoute
        val currentStepData = route.steps.getOrNull(snap.currentStepIndex)
        val nextStepData = route.steps.getOrNull(snap.currentStepIndex + 1)

        val carCurrentStep = Step.Builder(
            currentStepData?.instruction(snap.language)
                ?: route.destination.displayName(snap.language)
        )
            .setManeuver(mapManeuver(currentStepData?.maneuver ?: ManeuverType.STRAIGHT))
            .apply {
                currentStepData?.roadName(snap.language)?.takeIf { it.isNotBlank() }?.let {
                    setRoad(it)
                }
            }
            .build()

        val routingInfo = RoutingInfo.Builder()
            .setCurrentStep(carCurrentStep, toCarDistance(snap.distanceToNextStepMeters, snap.distanceUnit))
            .apply {
                if (nextStepData != null) {
                    setNextStep(
                        Step.Builder(nextStepData.instruction(snap.language))
                            .setManeuver(mapManeuver(nextStepData.maneuver))
                            .build()
                    )
                }
            }
            .build()

        val nowMs = System.currentTimeMillis()
        val etaSeconds = snap.remainingDurationSeconds.coerceAtLeast(30.0).roundToLong()
        val arrivalMs = nowMs + etaSeconds * 1000L
        val tz = TimeZone.getDefault()
        val estimate = TravelEstimate.Builder(
            toCarDistance(snap.remainingDistanceMeters, snap.distanceUnit),
            DateTimeWithZone.create(arrivalMs, tz)
        )
            .setRemainingTimeSeconds(etaSeconds)
            .setRemainingTimeColor(CarColor.GREEN)
            .build()

        builder.setNavigationInfo(routingInfo)
            .setDestinationTravelEstimate(estimate)
    }

    return builder.build()
}

private fun carIcon(context: Context, resId: Int): CarIcon =
    CarIcon.Builder(IconCompat.createWithResource(context, resId)).build()

/**
 * Android Auto Voice-First Search Screen (`SearchTemplate`).
 */
class SaudiCarSearchScreen(
    carContext: CarContext,
    private val controller: SaudiCarController
) : Screen(carContext), SearchTemplate.SearchCallback {

    private var currentQuery: String = ""
    private var results: List<SaudiPlace> = initialSuggestions()
    private var searchJob: Job? = null

    private fun initialSuggestions(): List<SaudiPlace> {
        val snap = controller.state.value
        return (snap.savedPlaces + SaudiAtlasData.mapPoiPlaces.take(8) + SaudiAtlasData.allPlaces.take(6))
            .distinctBy { it.id }
            .take(8)
    }

    override fun onSearchTextChanged(searchText: String) {
        currentQuery = searchText
        val trimmed = searchText.trim()
        if (trimmed.isEmpty()) {
            results = initialSuggestions()
            invalidate()
            return
        }
        results = controller.searchEngine.searchOffline(trimmed, null).take(8)
        invalidate()

        searchJob?.cancel()
        searchJob = lifecycleScope.launch {
            delay(280L)
            val snap = controller.state.value
            val combined = controller.searchEngine.searchCombined(
                query = trimmed,
                language = snap.language,
                allowOnline = true,
                categoryFilter = null,
                cachedPlaces = snap.savedPlaces,
                biasLocation = snap.currentLocation
            )
            results = combined.take(8)
            invalidate()
        }
    }

    override fun onSearchSubmitted(searchText: String) {
        onSearchTextChanged(searchText)
        val first = results.firstOrNull()
        if (first != null) {
            screenManager.push(SaudiCarPlacePreviewScreen(carContext, controller, first))
        }
    }

    override fun onGetTemplate(): Template {
        val snap = controller.state.value
        val isAr = snap.language == AppLanguage.ARABIC
        val listBuilder = ItemList.Builder()
            .setNoItemsMessage(if (isAr) "لم يتم العثور على وجهات" else "No destinations found")

        results.take(6).forEach { place ->
            val dist = GeoMath.distanceMeters(snap.currentLocation, place.location)
            val distLabel = GeoMath.formatDistance(dist, snap.distanceUnit, snap.language)
            listBuilder.addItem(
                Row.Builder()
                    .setTitle(place.displayName(snap.language))
                    .addText("${place.displayRegion(snap.language)} • $distLabel")
                    .setOnClickListener {
                        screenManager.push(SaudiCarPlacePreviewScreen(carContext, controller, place))
                    }
                    .build()
            )
        }

        return SearchTemplate.Builder(this)
            .setHeaderAction(Action.BACK)
            .setShowKeyboardByDefault(true)
            .setInitialSearchText(currentQuery)
            .setSearchHint(
                if (isAr) "تحدث أو ابحث عن وجهة، مطعم، مسجد..."
                else "Speak or search place, address, mosque..."
            )
            .setItemList(listBuilder.build())
            .build()
    }
}

/**
 * 1-Tap Saved & Quick Offline Destinations List for safe eyes-on-road launching.
 */
class SaudiCarQuickPlacesScreen(
    carContext: CarContext,
    private val controller: SaudiCarController
) : Screen(carContext) {

    override fun onGetTemplate(): Template {
        val snap = controller.state.value
        val isAr = snap.language == AppLanguage.ARABIC
        val places = (snap.savedPlaces + SaudiAtlasData.allPlaces)
            .distinctBy { it.id }
            .take(6)

        val listBuilder = ItemList.Builder()
            .setNoItemsMessage(if (isAr) "لا توجد أماكن محفوظة" else "No saved places yet")
        places.forEach { place ->
            val dist = GeoMath.distanceMeters(snap.currentLocation, place.location)
            listBuilder.addItem(
                Row.Builder()
                    .setTitle(place.displayName(snap.language))
                    .addText(
                        "${place.displayRegion(snap.language)} • ${GeoMath.formatDistance(dist, snap.distanceUnit, snap.language)}"
                    )
                    .setOnClickListener {
                        screenManager.push(SaudiCarPlacePreviewScreen(carContext, controller, place))
                    }
                    .build()
            )
        }

        return ListTemplate.Builder()
            .setTitle(if (isAr) "الوجهات السريعة والمحفوظة" else "Saved & Quick Places")
            .setHeaderAction(Action.BACK)
            .setSingleList(listBuilder.build())
            .build()
    }
}

/**
 * Destination Preview Card on the car map surface with 1-tap Start Navigation.
 */
class SaudiCarPlacePreviewScreen(
    carContext: CarContext,
    private val controller: SaudiCarController,
    private val place: SaudiPlace
) : Screen(carContext), DefaultLifecycleObserver {

    init {
        lifecycle.addObserver(this)
    }

    override fun onStart(owner: LifecycleOwner) {
        controller.mapRenderer.setPreviewPin(place)
    }

    override fun onStop(owner: LifecycleOwner) {
        controller.mapRenderer.setPreviewPin(null)
    }

    override fun onGetTemplate(): Template {
        val snap = controller.state.value
        val isAr = snap.language == AppLanguage.ARABIC
        val distMeters = GeoMath.distanceMeters(snap.currentLocation, place.location)
        val distLabel = GeoMath.formatDistance(distMeters, snap.distanceUnit, snap.language)

        val pane = Pane.Builder()
            .addRow(
                Row.Builder()
                    .setTitle(place.displayName(snap.language))
                    .addText("${place.displaySubtitle(snap.language)} • $distLabel")
                    .build()
            )
            .addAction(
                Action.Builder()
                    .setTitle(if (isAr) "بدء الملاحة" else "Start Navigation")
                    .setFlags(Action.FLAG_PRIMARY)
                    .setBackgroundColor(CarColor.GREEN)
                    .setOnClickListener {
                        controller.startNavigationTo(place)
                        screenManager.popToRoot()
                    }
                    .build()
            )
            .build()

        return PaneTemplate.Builder(pane)
            .setHeaderAction(Action.BACK)
            .setTitle(if (isAr) "تفاصيل الوجهة" else "Destination")
            .build()
    }
}

internal fun toCarDistance(meters: Double, unit: DistanceUnit): Distance {
    val safe = meters.coerceAtLeast(0.0)
    return if (unit == DistanceUnit.MILES) {
        val miles = safe / 1609.344
        if (miles >= 1.0) Distance.create(miles, Distance.UNIT_MILES)
        else Distance.create(safe * 3.28084, Distance.UNIT_FEET)
    } else {
        if (safe >= 1000.0) Distance.create(safe / 1000.0, Distance.UNIT_KILOMETERS)
        else Distance.create(safe, Distance.UNIT_METERS)
    }
}

internal fun mapManeuver(type: ManeuverType): Maneuver {
    val code = when (type) {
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
        ManeuverType.EXIT_HIGHWAY -> Maneuver.TYPE_OFF_RAMP_SLIGHT_RIGHT
        ManeuverType.ARRIVE -> Maneuver.TYPE_DESTINATION
    }
    return Maneuver.Builder(code).build()
}
