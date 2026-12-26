package com.example.auto

import com.example.model.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Process-local live navigation state bridge shared between the phone UI ([com.example.viewmodel.SaudiGpsViewModel])
 * and the Android Auto head-unit navigation screen ([SaudiCarAppService]).
 */
data class CarNavigationSnapshot(
    val language: AppLanguage = AppLanguage.ARABIC,
    val distanceUnit: DistanceUnit = DistanceUnit.KILOMETERS,
    val currentLocation: GeoPoint = GeoPoint(24.7136, 46.6753),
    val headingDegrees: Float = 0f,
    val speedKmh: Float = 0f,
    val isNavigating: Boolean = false,
    val isVoiceMuted: Boolean = false,
    val activeRoute: NavigationRoute? = null,
    val currentStepIndex: Int = 0,
    val remainingDistanceMeters: Double = 0.0,
    val remainingDurationSeconds: Double = 0.0,
    val distanceToNextStepMeters: Double = 0.0,
    val activeRoadAlert: ProximityRoadAlert? = null,
    val onRouteAlerts: List<RouteBoundAlert> = emptyList(),
    val savedPlaces: List<SaudiPlace> = emptyList(),
    val liveNeighborhoodPois: List<SaudiPlace> = emptyList(),
    val communityReports: List<CommunityReport> = emptyList(),
    val realisticModeEnabled: Boolean = false,
    val defaultMapLayer: MapLayer = MapLayer.SATELLITE,
    val currentSpeedLimitKmh: Int? = null
)

object SaudiNavigationBridge {
    private val _snapshot = MutableStateFlow(CarNavigationSnapshot())
    val snapshot: StateFlow<CarNavigationSnapshot> = _snapshot.asStateFlow()

    @Volatile
    var isPhoneSessionAttached: Boolean = false

    @Volatile
    var onCarStartNavigationToPlace: ((SaudiPlace) -> Unit)? = null

    @Volatile
    var onCarStopNavigation: (() -> Unit)? = null

    @Volatile
    var onCarReroute: (() -> Unit)? = null

    @Volatile
    var onCarToggleVoiceMute: (() -> Unit)? = null

    @Volatile
    var onCarRecenter: (() -> Unit)? = null

    fun publish(snapshot: CarNavigationSnapshot) {
        _snapshot.value = snapshot
    }

    fun requestStartNavigation(place: SaudiPlace) {
        onCarStartNavigationToPlace?.invoke(place)
    }

    fun requestStopNavigation() {
        onCarStopNavigation?.invoke()
    }

    fun requestReroute() {
        onCarReroute?.invoke()
    }

    fun requestToggleVoiceMute() {
        onCarToggleVoiceMute?.invoke()
    }

    fun requestRecenter() {
        onCarRecenter?.invoke()
    }
}
