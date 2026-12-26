package com.example.model

data class GeoPoint(
    val latitude: Double,
    val longitude: Double
)

data class BoundingBox(
    val minLat: Double,
    val maxLat: Double,
    val minLon: Double,
    val maxLon: Double
) {
    val center: GeoPoint
        get() = GeoPoint((minLat + maxLat) / 2.0, (minLon + maxLon) / 2.0)

    fun contains(point: GeoPoint): Boolean =
        point.latitude in minLat..maxLat && point.longitude in minLon..maxLon
}

enum class AppLanguage(val code: String, val isRtl: Boolean) {
    ENGLISH("en", false),
    ARABIC("ar", true)
}

enum class DistanceUnit {
    KILOMETERS,
    MILES
}

enum class MapLayer(val id: String, val labelEn: String, val labelAr: String) {
    STANDARD("standard", "Standard", "قياسي"),
    SATELLITE("satellite", "Satellite", "قمر صناعي"),
    TERRAIN("terrain", "Terrain", "تضاريس"),
    BUILDINGS_3D("3d_buildings", "3D Buildings", "مبانٍ ثلاثية الأبعاد"),
    TRAFFIC("traffic", "Traffic", "حركة المرور"),
    NAVIGATION("navigation", "Navigation", "الملاحة"),
    PUBLIC_TRANSIT("transit", "Public Transit", "النقل العام")
}

enum class RealLifeMode(val id: String, val labelEn: String, val labelAr: String) {
    REALISTIC_3D("3d", "3D Navigation", "ملاحة ثلاثية الأبعاد"),
    SATELLITE_REALITY("satellite", "Satellite Reality", "واقع الأقمار الصناعية"),
    AR_WALKING("ar", "AR Walking", "الواقع المعزز للمشي")
}

enum class TransportMode(val id: String, val osrmProfile: String, val labelEn: String, val labelAr: String) {
    DRIVING("driving", "driving", "Car", "قيادة"),
    WALKING("walking", "foot", "Walk", "مشي"),
    CYCLING("cycling", "bike", "Bike", "دراجة"),
    TRANSIT("transit", "metro", "Metro", "المترو"),
    BUS("bus", "bus", "Bus", "الحافلة")
}

enum class RoutePreference(val labelEn: String, val labelAr: String) {
    FASTEST("Fastest", "الأسرع"),
    SHORTEST("Shortest", "الأقصر"),
    SIMPLER("Simpler", "أبسط مسار")
}

data class RouteOptions(
    val transportMode: TransportMode = TransportMode.DRIVING,
    val preference: RoutePreference = RoutePreference.FASTEST,
    val avoidTolls: Boolean = false,
    val avoidHighways: Boolean = false
)

enum class PlaceCategory(val labelEn: String, val labelAr: String) {
    CITY("Cities & Towns", "مدن وقرى"),
    DISTRICT("Districts", "أحياء"),
    AIRPORT("Airports", "مطارات"),
    RAILWAY("Metro & Rail", "المترو والقطار"),
    BUS_STOP("Bus Stops", "محطات الحافلات"),
    HOSPITAL("Hospitals & Clinics", "مستشفيات وعيادات"),
    PHARMACY("Pharmacies", "صيدليات"),
    SCHOOL("Schools", "مدارس"),
    UNIVERSITY("Universities", "جامعات"),
    MOSQUE("Mosques", "مساجد"),
    FUEL("Fuel Stations", "محطات وقود"),
    MALL("Shopping & Malls", "مولات وتسوق"),
    RESTAURANT("Restaurants", "المطاعم"),
    CAFE("Coffee Shops", "المقاهي"),
    BOOKSTORE("Bookstores", "المكتبات"),
    PARK("Parks", "الحدائق"),
    GROCERY("Convenience & Grocery", "تموينات وبقالة"),
    CEMETERY("Cemeteries", "المقابر"),
    TOURISM("Tourism", "معالم سياحية"),
    HOTEL("Hotels", "فنادق"),
    SERVICED_APARTMENT("Serviced Apartments", "الشقق المخدومة")
}

data class PlacePhoto(
    val id: String,
    val thumbnailUrl: String,
    val fullUrl: String,
    val caption: String,
    val sourceLabel: String
)

data class SaudiPlace(
    val id: String,
    val nameEn: String,
    val nameAr: String,
    val subtitleEn: String,
    val subtitleAr: String,
    val regionEn: String,
    val regionAr: String,
    val category: PlaceCategory,
    val location: GeoPoint,
    val nationalAddressCode: String? = null,
    val aliases: List<String> = emptyList(),
    val isOfflineBundled: Boolean = true
) {
    fun displayName(language: AppLanguage): String =
        SaudiLanguagePurifier.purify(if (language == AppLanguage.ARABIC) nameAr else nameEn, language)

    fun displaySubtitle(language: AppLanguage): String =
        SaudiLanguagePurifier.purify(if (language == AppLanguage.ARABIC) subtitleAr else subtitleEn, language)

    fun displayRegion(language: AppLanguage): String =
        SaudiLanguagePurifier.purify(if (language == AppLanguage.ARABIC) regionAr else regionEn, language)
}

enum class ManeuverType {
    DEPART,
    STRAIGHT,
    TURN_LEFT,
    TURN_RIGHT,
    SLIGHT_LEFT,
    SLIGHT_RIGHT,
    SHARP_LEFT,
    SHARP_RIGHT,
    UTURN,
    ROUNDABOUT,
    MERGE,
    EXIT_HIGHWAY,
    ARRIVE
}

data class RouteStep(
    val instructionEn: String,
    val instructionAr: String,
    val roadNameEn: String,
    val roadNameAr: String,
    val maneuver: ManeuverType,
    val distanceMeters: Double,
    val durationSeconds: Double,
    val location: GeoPoint,
    val isBridge: Boolean = false,
    val isTunnel: Boolean = false
) {
    fun instruction(language: AppLanguage): String =
        SaudiLanguagePurifier.purify(if (language == AppLanguage.ARABIC) instructionAr else instructionEn, language)

    fun roadName(language: AppLanguage): String =
        SaudiLanguagePurifier.purify(if (language == AppLanguage.ARABIC) roadNameAr else roadNameEn, language)
}

enum class RouteSource(val labelEn: String, val labelAr: String) {
    ONLINE_OSRM("Live Road Network", "شبكة الطرق المباشرة"),
    RIYADH_METRO_TRANSIT("Riyadh Metro & Rail", "مترو الرياض والقطار"),
    SAUDI_BUS_CORRIDOR("Saudi Bus Network", "شبكة الحافلات السعودية"),
    OFFLINE_SAUDI_GRAPH("Offline Saudi Road Graph", "شبكة الطرق السعودية (دون إنترنت)"),
    CACHED_ROUTE("Saved Offline Route", "مسار محفوظ دون إنترنت")
}

enum class RouteLaneCondition(val labelEn: String, val labelAr: String) {
    CLEAR_BLUE("Clear road", "الطريق سالك"),
    MILD_YELLOW("Mild traffic", "زحام خفيف"),
    HEAVY_RED("Heavy traffic", "ازدحام مروري")
}

data class RouteTrafficSpan(
    val startIndex: Int,
    val endIndex: Int,
    val condition: RouteLaneCondition
)

enum class TransitLegType {
    WALK,
    BUS,
    METRO
}

data class TransitLeg(
    val type: TransitLegType,
    val badgeCode: String,          // e.g., "231", "Metro 1", "925", ""
    val badgeColorHex: Long,        // Official Riyadh Metro line color or Riyadh Bus green
    val titleEn: String,            // Boarding stop / Walk instruction
    val titleAr: String,
    val subtitleEn: String,         // Direction / Headsign / Walk distance
    val subtitleAr: String,
    val alightingEn: String? = null,
    val alightingAr: String? = null,
    val stopCount: Int = 0,
    val distanceMeters: Double = 0.0,
    val durationSeconds: Double = 0.0,
    val departureOffsetMinutes: Int = 0,
    val headwayMinutes: Int = 10,
    val metroLineNumber: Int? = null,
    val points: List<GeoPoint> = emptyList()
)

data class RouteBoundAlert(
    val id: String,
    val type: HazardType,
    val snappedLocation: GeoPoint,
    val forwardDistanceMeters: Double,
    val titleAr: String,
    val titleEn: String,
    val subtitleAr: String,
    val subtitleEn: String,
    val cameraKind: SpeedCameraKind? = null
) {
    fun toProximityAlert(): ProximityRoadAlert = ProximityRoadAlert(
        id = id,
        type = type,
        distanceMeters = forwardDistanceMeters,
        titleAr = titleAr,
        titleEn = titleEn,
        subtitleAr = subtitleAr,
        subtitleEn = subtitleEn,
        location = snappedLocation,
        cameraKind = cameraKind
    )
}

data class NavigationRoute(
    val id: String,
    val originName: String,
    val destination: SaudiPlace,
    val geometry: List<GeoPoint>,
    val steps: List<RouteStep>,
    val totalDistanceMeters: Double,
    val totalDurationSeconds: Double,
    val transportMode: TransportMode,
    val preference: RoutePreference,
    val source: RouteSource,
    val hasTolls: Boolean = false,
    val hasHighways: Boolean = true,
    val labelEn: String = "Primary Route",
    val labelAr: String = "المسار الرئيسي",
    val trafficSpans: List<RouteTrafficSpan> = emptyList(),
    val transitLegs: List<TransitLeg> = emptyList()
)

enum class TrafficLevel(val labelEn: String, val labelAr: String) {
    FLOWING("Flowing", "انسيابي"),
    MODERATE("Moderate", "متوسط"),
    HEAVY("Heavy", "مزدحم"),
    SEVERE("Severe", "ازدحام شديد")
}

data class TrafficSegment(
    val id: String,
    val points: List<GeoPoint>,
    val level: TrafficLevel,
    val currentSpeedKmh: Int,
    val freeFlowSpeedKmh: Int,
    val roadName: String
)

sealed class TrafficStatus {
    data object Idle : TrafficStatus()
    data object Loading : TrafficStatus()
    data class Available(
        val providerName: String,
        val segments: List<TrafficSegment>,
        val lastUpdatedMillis: Long
    ) : TrafficStatus()

    data class Unavailable(
        val reasonEn: String,
        val reasonAr: String
    ) : TrafficStatus()
}

/**
 * Exact 5 approved road alerts & camera types (NO stalled vehicle, NO object on road).
 * - SPEED_CAMERA uses a unique speed-camera radar chime.
 * - CRASH, SLOWDOWN, CONSTRUCTION, LANE_CLOSURE share one unified hazard alert chime.
 */
enum class HazardType(
    val id: String,
    val labelEn: String,
    val labelAr: String,
    val ttlMinutes: Long,
    val isSpeedCamera: Boolean = false
) {
    SPEED_CAMERA("speed_camera", "Speed Camera", "كاميرا سرعة", 1440, isSpeedCamera = true),
    CRASH("crash", "Crash", "حادث مروري", 120),
    SLOWDOWN("slowdown", "Slowdown", "تباطؤ وزحام", 60),
    CONSTRUCTION("construction", "Construction", "أعمال طرق", 1440),
    LANE_CLOSURE("lane_closure", "Lane closure", "إغلاق مسار", 360)
}

enum class SpeedCameraKind(
    val labelEn: String,
    val labelAr: String,
    val shortBadgeEn: String,
    val shortBadgeAr: String
) {
    SPEED_RADAR(
        labelEn = "Speed Radar",
        labelAr = "رادار سرعة",
        shortBadgeEn = "SPEED",
        shortBadgeAr = "سرعة"
    ),
    SEATBELT_PHONE_CAMERA(
        labelEn = "Seatbelt & Phone Cam",
        labelAr = "كاميرا حزام وجوال",
        shortBadgeEn = "BELT/PHONE",
        shortBadgeAr = "حزام/جوال"
    ),
    RECKLESS_VIOLATION_CAMERA(
        labelEn = "Traffic Violation Cam",
        labelAr = "كاميرا مخالفات وتهور",
        shortBadgeEn = "VIOLATION",
        shortBadgeAr = "مخالفات"
    ),
    TRAFFIC_SIGNAL_CAMERA(
        labelEn = "Red-Light Camera",
        labelAr = "كاميرا إشارة مرورية",
        shortBadgeEn = "SIGNAL",
        shortBadgeAr = "إشارة"
    )
}

data class SaudiSpeedCamera(
    val id: String,
    val roadAr: String,
    val roadEn: String,
    val speedLimitKmh: Int,
    val location: GeoPoint,
    val directionDeg: Float? = null,
    val kind: SpeedCameraKind = SpeedCameraKind.SPEED_RADAR
)

enum class SpeedLimitSource {
    OSM_LIVE_SIGN,
    SAHER_VERIFIED,
    SAUDI_ROAD_DATABASE,
    ROAD_CLASS_DEFAULT
}

data class RoadSpeedLimitInfo(
    val limitKmh: Int,
    val roadNameAr: String = "",
    val roadNameEn: String = "",
    val source: SpeedLimitSource = SpeedLimitSource.SAUDI_ROAD_DATABASE,
    val isRealVerified: Boolean = true
)

data class ProximityRoadAlert(
    val id: String,
    val type: HazardType,
    val distanceMeters: Double,
    val titleAr: String,
    val titleEn: String,
    val subtitleAr: String,
    val subtitleEn: String,
    val location: GeoPoint,
    val cameraKind: SpeedCameraKind? = null
)

data class CommunityReport(
    val id: Long = 0,
    val type: HazardType,
    val latitude: Double,
    val longitude: Double,
    val roadLabel: String,
    val note: String,
    val createdAtMillis: Long,
    val expiresAtMillis: Long,
    val confirmations: Int = 1
) {
    fun isExpired(nowMillis: Long = System.currentTimeMillis()): Boolean =
        nowMillis >= expiresAtMillis
}

enum class GpsSignalState {
    PERMISSION_REQUIRED,
    SEARCHING,
    ACTIVE_FIX,
    SIGNAL_LOST_RECOVERING,
    PROVIDER_DISABLED
}

data class GnssConstellationStats(
    val gpsCount: Int = 0,
    val galileoCount: Int = 0,
    val glonassCount: Int = 0,
    val beidouCount: Int = 0,
    val usedInFixTotal: Int = 0,
    val visibleTotal: Int = 0
)

data class GpsTelemetry(
    val signalState: GpsSignalState = GpsSignalState.PERMISSION_REQUIRED,
    val rawLocation: GeoPoint? = null,
    val matchedLocation: GeoPoint? = null,
    val isMapMatched: Boolean = false,
    val accuracyMeters: Float? = null,
    val speedMetersPerSec: Float? = null,
    val isSpeedReliable: Boolean = false,
    val altitudeMeters: Double? = null,
    val isAltitudeAvailable: Boolean = false,
    val gpsBearingDegrees: Float? = null,
    val compassHeadingDegrees: Float = 0f,
    val isCompassReliable: Boolean = false,
    val isMoving: Boolean = false,
    val providerName: String? = null,
    val lastFixTimestampMillis: Long = 0L,
    val gnssStats: GnssConstellationStats = GnssConstellationStats()
) {
    val displayLocation: GeoPoint?
        get() = matchedLocation ?: rawLocation

    val speedKmh: Float?
        get() = if (isSpeedReliable && speedMetersPerSec != null) speedMetersPerSec * 3.6f else null

    val effectiveHeading: Float
        get() = if (isMoving && gpsBearingDegrees != null) gpsBearingDegrees else compassHeadingDegrees
}

data class MapCameraState(
    val center: GeoPoint = GeoPoint(24.7136, 46.6753), // Street-level default viewport until real GPS locks
    val zoom: Double = 15.2,
    val bearing: Float = 0f,
    val tiltDegrees: Float = 0f,
    val followGps: Boolean = true
)

data class OfflineRegionPack(
    val id: String,
    val nameEn: String,
    val nameAr: String,
    val bounds: BoundingBox,
    val minZoom: Int = 7,
    val maxZoom: Int = 11,
    val estimatedSizeMb: Double,
    val isDownloaded: Boolean = false,
    val downloadedTiles: Int = 0,
    val totalTiles: Int = 0,
    val actualSizeBytes: Long = 0L,
    val downloadedAtMillis: Long = 0L,
    val isDownloading: Boolean = false,
    val downloadProgress: Float = 0f
)

data class BuildingFootprint3D(
    val id: String,
    val nameEn: String,
    val nameAr: String,
    val center: GeoPoint,
    val widthMeters: Double,
    val depthMeters: Double,
    val heightMeters: Double,
    val accentColorHex: Long = 0xFF00E5FF
)

enum class VoiceStylePreset(
    val id: String,
    val labelEn: String,
    val labelAr: String,
    val pitch: Float,
    val rate: Float
) {
    GOOGLE_ARABIC_MALE(id = "google_arabic_male", labelEn = "Google Male", labelAr = "خرائط جوجل (رجل)", pitch = 1.0f, rate = 1.0f),
    CLEAR(id = "clear", labelEn = "Clear", labelAr = "واضح", pitch = 1.0f, rate = 0.98f),
    DEEP_MALE(id = "deep_male", labelEn = "Deep", labelAr = "عميق", pitch = 0.93f, rate = 0.95f),
    CRISP_FAST(id = "crisp_fast", labelEn = "Fast", labelAr = "سريع", pitch = 1.02f, rate = 1.12f),
    CALM(id = "calm", labelEn = "Calm", labelAr = "هادئ", pitch = 0.98f, rate = 0.90f)
}

data class VoiceOption(
    val id: String,
    val displayName: String,
    val localeTag: String,
    val isArabic: Boolean
)

data class AppSettings(
    val language: AppLanguage = AppLanguage.ARABIC,
    val distanceUnit: DistanceUnit = DistanceUnit.KILOMETERS,
    val voiceGuidanceEnabled: Boolean = true,
    val autoRerouteEnabled: Boolean = true,
    val mapMatchingEnabled: Boolean = true,
    val forceOfflineMode: Boolean = false,
    val realisticModeEnabled: Boolean = false,
    val defaultMapLayer: MapLayer = MapLayer.SATELLITE,
    val defaultRoutePreference: RoutePreference = RoutePreference.FASTEST,
    val selectedVoiceId: String = "",
    val voiceStylePreset: VoiceStylePreset = VoiceStylePreset.GOOGLE_ARABIC_MALE
)

data class ActiveNavigationSession(
    val activeRoute: NavigationRoute,
    val alternatives: List<NavigationRoute> = emptyList(),
    val currentStepIndex: Int = 0,
    val remainingDistanceMeters: Double = activeRoute.totalDistanceMeters,
    val remainingDurationSeconds: Double = activeRoute.totalDurationSeconds,
    val distanceToNextStepMeters: Double = activeRoute.steps.firstOrNull()?.distanceMeters ?: 0.0,
    val isRerouting: Boolean = false,
    val hasArrived: Boolean = false,
    val isOffRoute: Boolean = false,
    val voiceMuted: Boolean = false,
    val activeRoadAlert: ProximityRoadAlert? = null,
    val onRouteAlerts: List<RouteBoundAlert> = emptyList(),
    val cachedHeadingDeg: Float = 0f,
    val snappedSegmentIndex: Int = 0,
    val snappedArrowPoint: GeoPoint? = null
)
