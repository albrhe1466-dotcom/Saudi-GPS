package com.example.engine

import com.example.data.saudi.RiyadhBusData
import com.example.data.saudi.RiyadhBusLine
import com.example.data.saudi.RiyadhMetroData
import com.example.data.saudi.RiyadhMetroLine
import com.example.data.saudi.RiyadhMetroStation
import com.example.data.saudi.SaudiRoadGraph
import com.example.model.*
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONObject
import java.util.Calendar
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs
import kotlin.math.roundToInt

interface RoutingProvider {
    suspend fun calculateRoutes(
        origin: GeoPoint,
        originName: String,
        destination: SaudiPlace,
        options: RouteOptions,
        allowOnline: Boolean,
        activeRouteHint: NavigationRoute? = null,
        driverHeadingDeg: Float? = null,
        avoidPoint: GeoPoint? = null
    ): List<NavigationRoute>
}

/**
 * 5-Mode Hybrid Saudi Routing Engine (100% API-Key-Free):
 * - Car (DRIVING): Dedicated FOSSGIS car router + Saudi time-of-day traffic speed factor.
 * - Walk (WALKING): Dedicated FOSSGIS pedestrian router + strict human walking speed guard (~4.7 km/h).
 * - Bike (CYCLING): Dedicated FOSSGIS bicycle router + strict cycling speed guard (~15.8 km/h).
 * - Metro / Train (TRANSIT): Real 6-line Riyadh Metro + Riyadh Bus feeder multimodal router
 *   (Blue, Red, Orange, Yellow to Airport, Green, Purple) + intercity Saudi rail timing.
 * - Bus (BUS): Full 34-route RCRC Riyadh Bus network router (7–17, 150–730, 925–984) + Saudi Bus fallback.
 *
 * Also cleans and collapses raw OSM/OSRM turn steps so "Turn right onto Road" and repeated
 * "492, 492, 492" segments NEVER appear.
 */
class HybridRoutingEngine : RoutingProvider {

    private val client = OkHttpClient.Builder()
        .connectTimeout(4_500, TimeUnit.MILLISECONDS)
        .readTimeout(5_500, TimeUnit.MILLISECONDS)
        .build()

    private val fastRerouteClient = OkHttpClient.Builder()
        .connectTimeout(3_600, TimeUnit.MILLISECONDS)
        .readTimeout(4_800, TimeUnit.MILLISECONDS)
        .build()

    override suspend fun calculateRoutes(
        origin: GeoPoint,
        originName: String,
        destination: SaudiPlace,
        options: RouteOptions,
        allowOnline: Boolean,
        activeRouteHint: NavigationRoute?,
        driverHeadingDeg: Float?,
        avoidPoint: GeoPoint?
    ): List<NavigationRoute> = withContext(Dispatchers.IO) {
        // 1. Dedicated 6-line Riyadh Metro & Multimodal Saudi Rail Transit Router (with real street-routed walk & bus legs!)
        if (options.transportMode == TransportMode.TRANSIT) {
            return@withContext buildMetroAndRailRoutes(origin, originName, destination, options, allowOnline)
        }

        // 2. Dedicated RCRC Riyadh Bus Network Router (34 memorized routes + real street walk & road geometry!)
        if (options.transportMode == TransportMode.BUS &&
            (RiyadhBusData.isInsideRiyadhBusArea(origin) || RiyadhBusData.isInsideRiyadhBusArea(destination.location))
        ) {
            val riyadhBusRoutes = buildRiyadhBusRoutes(origin, originName, destination, options, allowOnline)
            if (riyadhBusRoutes.isNotEmpty()) {
                return@withContext riyadhBusRoutes
            }
        }

        // 3. Online true profile-separated routing:
        //    Races heading-constrained OSRM + FOSSGIS + Valhalla concurrently (<= 5.2s on live reroutes!)
        //    so slow mobile links stay on REAL road geometry instead of bailing to synthetic lines,
        //    and NEVER races unconstrained U-turn URLs against forward-locked requests!
        if (allowOnline) {
            val isReroute = activeRouteHint != null
            val onlineRoutes = if (isReroute) {
                withTimeoutOrNull(5_200L) {
                    runCatching {
                        fetchProfileAwareOnlineRoutes(
                            origin = origin,
                            originName = originName,
                            destination = destination,
                            options = options,
                            driverHeadingDeg = driverHeadingDeg,
                            isReroute = true,
                            avoidPoint = avoidPoint
                        )
                    }.getOrNull()
                }
            } else {
                runCatching {
                    fetchProfileAwareOnlineRoutes(
                        origin = origin,
                        originName = originName,
                        destination = destination,
                        options = options,
                        driverHeadingDeg = driverHeadingDeg,
                        isReroute = false,
                        avoidPoint = avoidPoint
                    )
                }.getOrNull()
            }
            if (!onlineRoutes.isNullOrEmpty()) {
                OfflineRouteCache.recordOnlineRoutes(onlineRoutes)
                onlineRoutes.forEach { LocalStreetGraph.ingestOnlineRoute(it) }
                LocalStreetGraph.warmAlongRoute(onlineRoutes.first().geometry, isOnline = true)
                return@withContext sortRoutesForwardFirst(onlineRoutes, driverHeadingDeg, avoidPoint)
            }
        }

        // 4. Offline real OSM street-centerline A* graph (stays strictly on actual streets without Wi-Fi!)
        val realStreetOffline = LocalStreetGraph.computeOfflineStreetRoute(
            origin = origin,
            originName = originName,
            destination = destination,
            options = options,
            driverHeadingDeg = driverHeadingDeg,
            avoidPoint = avoidPoint
        )
        if (realStreetOffline != null) {
            return@withContext listOf(calibrateRouteDurationAndTraffic(realStreetOffline))
        }

        // 5. Offline cached real-street corridor reroute (keeps GPS navigation on REAL streets without Wi-Fi!)
        val cachedCorridor = OfflineRouteCache.rerouteOfflineFromCachedCorridor(
            origin = origin,
            originName = originName,
            destination = destination,
            options = options,
            activeRouteHint = activeRouteHint,
            driverHeadingDeg = driverHeadingDeg,
            avoidPoint = avoidPoint
        )
        if (!cachedCorridor.isNullOrEmpty()) {
            return@withContext cachedCorridor.map { calibrateRouteDurationAndTraffic(it) }
        }

        // 6. Offline Saudi Road Graph fallback (expanded arterial junctions + orthogonal grid alignment)
        SaudiRoadGraph.computeOfflineRoutes(origin, originName, destination, options, driverHeadingDeg = driverHeadingDeg)
            .map { calibrateRouteDurationAndTraffic(it) }
    }

    /**
     * Queries dedicated FOSSGIS profile servers (true car, foot, and bike graphs — never the
     * car-only OSRM demo bug that gave 12 min for walking & cycling!), with OSRM car fallback
     * + physics speed validation.
     */
    private suspend fun fetchProfileAwareOnlineRoutes(
        origin: GeoPoint,
        originName: String,
        destination: SaudiPlace,
        options: RouteOptions,
        driverHeadingDeg: Float? = null,
        isReroute: Boolean = false,
        avoidPoint: GeoPoint? = null
    ): List<NavigationRoute> {
        val excludeParams = buildList {
            if (options.avoidTolls && (options.transportMode == TransportMode.DRIVING || options.transportMode == TransportMode.BUS)) {
                add("toll")
            }
            if (options.avoidHighways && options.transportMode == TransportMode.DRIVING) {
                add("motorway")
            }
        }.joinToString(",")
        val excludeQuery = if (excludeParams.isNotEmpty()) "&exclude=$excludeParams" else ""
        val bearingsParam = buildOsrmBearingsParam(driverHeadingDeg, options.transportMode)
        val coords = "${origin.longitude},${origin.latitude};${destination.location.longitude},${destination.location.latitude}"
        val isVehicle = options.transportMode == TransportMode.DRIVING || options.transportMode == TransportMode.BUS
        val annotationsParam = if (isVehicle) {
            "&annotations=speed,duration,distance&continue_straight=true"
        } else {
            ""
        }
        val baseQuery = "?overview=full&geometries=geojson&steps=true&alternatives=3$annotationsParam$excludeQuery"

        val baseUrls = when (options.transportMode) {
            TransportMode.WALKING -> listOf(
                "https://routing.openstreetmap.de/routed-foot/route/v1/foot/$coords$baseQuery",
                "https://router.project-osrm.org/route/v1/foot/$coords$baseQuery",
                "https://router.project-osrm.org/route/v1/driving/$coords$baseQuery"
            )
            TransportMode.CYCLING -> listOf(
                "https://routing.openstreetmap.de/routed-bike/route/v1/bike/$coords$baseQuery",
                "https://router.project-osrm.org/route/v1/bike/$coords$baseQuery",
                "https://router.project-osrm.org/route/v1/driving/$coords$baseQuery"
            )
            TransportMode.BUS -> listOf(
                "https://router.project-osrm.org/route/v1/driving/$coords$baseQuery",
                "https://routing.openstreetmap.de/routed-car/route/v1/driving/$coords$baseQuery"
            )
            else -> listOf(
                "https://router.project-osrm.org/route/v1/driving/$coords$baseQuery",
                "https://routing.openstreetmap.de/routed-car/route/v1/driving/$coords$baseQuery"
            )
        }

        val httpClient = if (isReroute) fastRerouteClient else client

        // STAGE 1 (Forward-Locked Race — NEVER mixes unconstrained U-turn URLs into the same race!):
        // Races heading-constrained OSRM + FOSSGIS + Valhalla (with exclude_locations when avoiding a blocked road!)
        val headingUrls = if (bearingsParam.isNotEmpty()) {
            baseUrls.map { it + bearingsParam }
        } else {
            baseUrls
        }

        // If avoiding a specific blocked road point, give Valhalla priority in the concurrent race because
        // Valhalla natively supports `exclude_locations` + strict heading + high U-turn penalty!
        val stage1Routes = raceOnlineProviders(
            osrmUrls = headingUrls,
            includeValhalla = true,
            httpClient = httpClient,
            origin = origin,
            originName = originName,
            destination = destination,
            options = options,
            driverHeadingDeg = driverHeadingDeg,
            avoidPoint = avoidPoint,
            requireForward = isReroute && driverHeadingDeg != null
        )
        if (stage1Routes.isNotEmpty()) return stage1Routes

        // STAGE 2 (Graceful Unconstrained Fallback ONLY when all heading-locked endpoints fail — e.g. dead-end street):
        if (bearingsParam.isNotEmpty()) {
            val fallbackRoutes = raceOnlineProviders(
                osrmUrls = baseUrls,
                includeValhalla = true,
                httpClient = httpClient,
                origin = origin,
                originName = originName,
                destination = destination,
                options = options,
                driverHeadingDeg = null,
                avoidPoint = avoidPoint,
                requireForward = false
            )
            if (fallbackRoutes.isNotEmpty()) return fallbackRoutes
        }

        return emptyList()
    }

    private suspend fun raceOnlineProviders(
        osrmUrls: List<String>,
        includeValhalla: Boolean,
        httpClient: OkHttpClient,
        origin: GeoPoint,
        originName: String,
        destination: SaudiPlace,
        options: RouteOptions,
        driverHeadingDeg: Float?,
        avoidPoint: GeoPoint?,
        requireForward: Boolean
    ): List<NavigationRoute> = coroutineScope {
        val totalRacers = osrmUrls.size + if (includeValhalla) 1 else 0
        if (totalRacers == 0) return@coroutineScope emptyList()

        val winner = CompletableDeferred<List<NavigationRoute>>()
        val remaining = AtomicInteger(totalRacers)
        val fallbackBag = java.util.Collections.synchronizedList(mutableListOf<NavigationRoute>())

        fun submitResult(raw: List<NavigationRoute>) {
            val sorted = sortRoutesForwardFirst(raw, driverHeadingDeg, avoidPoint)
            if (sorted.isNotEmpty()) {
                val topIsAcceptable = if (requireForward) {
                    isRouteForwardAndUnblocked(sorted.first(), driverHeadingDeg, avoidPoint)
                } else {
                    true
                }
                if (topIsAcceptable) {
                    winner.complete(sorted)
                } else {
                    fallbackBag.addAll(sorted)
                }
            }
            if (remaining.decrementAndGet() == 0 && !winner.isCompleted) {
                val bestFallback = sortRoutesForwardFirst(fallbackBag.toList(), driverHeadingDeg, avoidPoint)
                winner.complete(bestFallback)
            }
        }

        val jobs = mutableListOf<kotlinx.coroutines.Job>()
        for (url in osrmUrls) {
            jobs.add(
                async(Dispatchers.IO) {
                    val routes = runCatching {
                        val req = Request.Builder()
                            .url(url)
                            .header("User-Agent", "SaudiGPS/7.5.1 (Android)")
                            .build()
                        httpClient.newCall(req).execute().use { resp ->
                            if (!resp.isSuccessful) return@use emptyList()
                            val body = resp.body?.string() ?: return@use emptyList()
                            parseOsrmJson(body, origin, originName, destination, options)
                        }
                    }.getOrDefault(emptyList())
                    submitResult(routes)
                }
            )
        }
        if (includeValhalla) {
            jobs.add(
                async(Dispatchers.IO) {
                    val routes = runCatching {
                        fetchValhallaOnlineRoute(
                            origin = origin,
                            originName = originName,
                            destination = destination,
                            options = options,
                            driverHeadingDeg = driverHeadingDeg,
                            avoidPoint = avoidPoint,
                            httpClient = httpClient
                        )
                    }.getOrDefault(emptyList())
                    submitResult(routes)
                }
            )
        }
        val best = winner.await()
        jobs.forEach { it.cancel() }
        best
    }

    /**
     * Keyless Valhalla (`valhalla1.openstreetmap.de/route`) street-accurate router with exact
     * polyline6 decoding, heading constraints for divided roads, blocked-road `exclude_locations`,
     * and high U-turn avoidance penalties so reroutes go forward smoothly like Google Maps.
     */
    private fun fetchValhallaOnlineRoute(
        origin: GeoPoint,
        originName: String,
        destination: SaudiPlace,
        options: RouteOptions,
        driverHeadingDeg: Float? = null,
        avoidPoint: GeoPoint? = null,
        httpClient: OkHttpClient = client
    ): List<NavigationRoute> {
        val costing = when (options.transportMode) {
            TransportMode.WALKING -> "pedestrian"
            TransportMode.CYCLING -> "bicycle"
            else -> "auto"
        }
        val headingInt = if (costing == "auto" && driverHeadingDeg != null && driverHeadingDeg.isFinite()) {
            ((driverHeadingDeg.roundToInt() % 360) + 360) % 360
        } else null

        val payload = JSONObject().apply {
            put("locations", org.json.JSONArray().apply {
                val originObj = JSONObject().put("lat", origin.latitude).put("lon", origin.longitude)
                if (headingInt != null) {
                    originObj.put("heading", headingInt).put("heading_tolerance", 50)
                }
                put(originObj)
                put(JSONObject().put("lat", destination.location.latitude).put("lon", destination.location.longitude))
            })
            if (avoidPoint != null) {
                put("exclude_locations", org.json.JSONArray().apply {
                    put(JSONObject().put("lat", avoidPoint.latitude).put("lon", avoidPoint.longitude))
                })
            }
            put("costing", costing)
            put("alternates", 2)
            put("directions_options", JSONObject().put("units", "kilometers"))
            if (costing == "auto") {
                val autoOpts = JSONObject().apply {
                    put("maneuver_penalty", 18)
                    put("uturn_penalty", 500)
                    put("use_tracks", 0.0)
                    put("ignore_oneways", false)
                    put("ignore_restrictions", false)
                    if (options.avoidHighways) put("use_highways", 0.1)
                    if (options.avoidTolls) put("use_tolls", 0.0)
                }
                put("costing_options", JSONObject().put("auto", autoOpts))
            }
        }
        val req = Request.Builder()
            .url("https://valhalla1.openstreetmap.de/route")
            .header("User-Agent", "SaudiGPS/6.5.5 (Android)")
            .post(payload.toString().toRequestBody("application/json; charset=utf-8".toMediaType()))
            .build()
        return runCatching {
            httpClient.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use emptyList()
                val body = resp.body?.string() ?: return@use emptyList()
                parseValhallaJson(body, origin, originName, destination, options)
            }
        }.getOrDefault(emptyList())
    }

    internal fun parseValhallaJson(
        jsonString: String,
        originPoint: GeoPoint,
        originName: String,
        destination: SaudiPlace,
        options: RouteOptions
    ): List<NavigationRoute> {
        val root = JSONObject(jsonString)
        val trip = root.optJSONObject("trip") ?: return emptyList()
        val legs = trip.optJSONArray("legs") ?: return emptyList()
        if (legs.length() == 0) return emptyList()

        val geometry = mutableListOf<GeoPoint>()
        val rawSteps = mutableListOf<RouteStep>()
        var totalDistM = 0.0
        var totalDurS = 0.0

        for (l in 0 until legs.length()) {
            val leg = legs.getJSONObject(l)
            val summary = leg.optJSONObject("summary")
            totalDistM += (summary?.optDouble("length", 0.0) ?: 0.0) * 1000.0
            totalDurS += summary?.optDouble("time", 0.0) ?: 0.0

            val shape = leg.optString("shape")
            val legPts = decodePolyline6(shape)
            if (geometry.isEmpty()) geometry.addAll(legPts) else geometry.addAll(legPts.drop(1))

            val maneuvers = leg.optJSONArray("maneuvers") ?: continue
            for (m in 0 until maneuvers.length()) {
                val mv = maneuvers.getJSONObject(m)
                val vType = mv.optInt("type", 0)
                val streetNames = mv.optJSONArray("street_names")
                val rawRoad = if (streetNames != null && streetNames.length() > 0) streetNames.optString(0) else ""
                val (cleanEnRoad, cleanArRoad) = sanitizeRoadName(rawRoad, "")
                val beginIdx = mv.optInt("begin_shape_index", 0).coerceIn(0, (legPts.size - 1).coerceAtLeast(0))
                val stepLoc = legPts.getOrNull(beginIdx) ?: destination.location
                val distM = mv.optDouble("length", 0.0) * 1000.0
                val durS = mv.optDouble("time", 0.0)
                val manType = mapValhallaManeuver(vType)
                val (enText, arText) = buildInstruction(manType, cleanEnRoad, cleanArRoad, destination)
                rawSteps.add(
                    RouteStep(
                        instructionEn = enText,
                        instructionAr = arText,
                        roadNameEn = cleanEnRoad.ifBlank { destination.nameEn },
                        roadNameAr = cleanArRoad.ifBlank { destination.nameAr },
                        maneuver = manType,
                        distanceMeters = distM,
                        durationSeconds = durS,
                        location = stepLoc
                    )
                )
            }
        }
        if (geometry.size < 2) return emptyList()

        // Keep driving routes strictly on real OSM street centerlines (only attach origin/dest if already on-street <= 12m;
        // never inject artificial 90° L-bends across lanes or buildings!).
        val startGap = GeoMath.distanceMeters(originPoint, geometry.first())
        if (startGap in 3.0..12.0) {
            geometry.add(0, originPoint)
        }
        val endGap = GeoMath.distanceMeters(geometry.last(), destination.location)
        if (endGap in 3.0..12.0) {
            geometry.add(destination.location)
        }

        val cleanSteps = collapseRedundantSteps(rawSteps, destination)
        val hasRealHighway = cleanSteps.any {
            it.roadNameEn.contains("Highway", ignoreCase = true) ||
                it.roadNameEn.contains("Expressway", ignoreCase = true) ||
                it.roadNameEn.contains("Ring Road", ignoreCase = true)
        }
        val baseRoute = NavigationRoute(
            id = "valhalla_${options.transportMode.id}_${System.currentTimeMillis()}",
            originName = originName,
            destination = destination,
            geometry = geometry,
            steps = cleanSteps,
            totalDistanceMeters = if (totalDistM > 0.0) totalDistM else GeoMath.polylineLengthMeters(geometry),
            totalDurationSeconds = if (totalDurS > 0.0) totalDurS else totalDistM / 13.0,
            transportMode = options.transportMode,
            preference = options.preference,
            source = if (options.transportMode == TransportMode.BUS) RouteSource.SAUDI_BUS_CORRIDOR else RouteSource.ONLINE_OSRM,
            hasTolls = false,
            hasHighways = !options.avoidHighways && options.transportMode == TransportMode.DRIVING && hasRealHighway,
            labelEn = routeVariantLabel(options.transportMode, 0, isAr = false),
            labelAr = routeVariantLabel(options.transportMode, 0, isAr = true),
            trafficSpans = SaudiRoadGraph.classifyTrafficSpans(geometry, cleanSteps, emptyList())
        )
        return listOf(calibrateRouteDurationAndTraffic(baseRoute))
    }

    private fun mapValhallaManeuver(vType: Int): ManeuverType = when (vType) {
        1, 2, 3 -> ManeuverType.DEPART
        4, 5, 6 -> ManeuverType.ARRIVE
        7, 8, 9 -> ManeuverType.STRAIGHT
        10 -> ManeuverType.SLIGHT_RIGHT
        11 -> ManeuverType.TURN_RIGHT
        12 -> ManeuverType.SHARP_RIGHT
        13, 14 -> ManeuverType.UTURN
        15 -> ManeuverType.TURN_LEFT
        16 -> ManeuverType.SHARP_LEFT
        17 -> ManeuverType.SLIGHT_LEFT
        18, 19, 20, 21 -> ManeuverType.EXIT_HIGHWAY
        22, 23, 24, 25 -> ManeuverType.MERGE
        26, 27 -> ManeuverType.ROUNDABOUT
        else -> ManeuverType.STRAIGHT
    }

    companion object {
        /**
         * Builds the OSRM/FOSSGIS `&bearings=H,55;` query suffix for driving/bus requests so
         * divided Saudi avenues (e.g., Anas Ibn Malik / Othman Bin Affan) snap strictly to the
         * driver's carriageway and NEVER generate opposite-lane U-turn loops.
         */
        internal fun buildOsrmBearingsParam(
            driverHeadingDeg: Float?,
            transportMode: TransportMode
        ): String {
            if (transportMode != TransportMode.DRIVING && transportMode != TransportMode.BUS) return ""
            if (driverHeadingDeg == null || !driverHeadingDeg.isFinite()) return ""
            val normalized = ((driverHeadingDeg.roundToInt() % 360) + 360) % 360
            return "&bearings=$normalized,45;"
        }

        internal fun isRouteForwardAndUnblocked(
            route: NavigationRoute,
            driverHeadingDeg: Float?,
            avoidPoint: GeoPoint? = null
        ): Boolean {
            val geom = route.geometry
            if (geom.size < 2) return false
            if (avoidPoint != null) {
                val snap = GeoMath.snapToPolyline(avoidPoint, geom)
                if (snap != null && snap.distanceMeters < 35.0) return false
            }
            if (driverHeadingDeg != null && driverHeadingDeg.isFinite()) {
                var target = geom[1]
                for (i in 1 until geom.size) {
                    if (GeoMath.distanceMeters(geom[0], geom[i]) >= 65.0) {
                        target = geom[i]
                        break
                    }
                }
                val initDiff = abs(GeoMath.normalizeAngleDiff(GeoMath.bearingDegrees(geom[0], target), driverHeadingDeg))
                if (initDiff > 102f) return false
                val firstAction = route.steps.firstOrNull { it.maneuver != ManeuverType.DEPART && it.maneuver != ManeuverType.ARRIVE }
                if (firstAction?.maneuver == ManeuverType.UTURN &&
                    (route.steps.firstOrNull()?.distanceMeters ?: 999.0) < 180.0
                ) {
                    return false
                }
            }
            return true
        }

        internal fun sortRoutesForwardFirst(
            routes: List<NavigationRoute>,
            driverHeadingDeg: Float?,
            avoidPoint: GeoPoint? = null
        ): List<NavigationRoute> {
            if (routes.size <= 1) return routes
            if ((driverHeadingDeg == null || !driverHeadingDeg.isFinite()) && avoidPoint == null) return routes
            return routes.sortedBy { route ->
                val geom = route.geometry
                if (geom.size < 2) return@sortedBy 10_000.0
                var penalty = 0.0
                if (avoidPoint != null) {
                    val snap = GeoMath.snapToPolyline(avoidPoint, geom)
                    if (snap != null && snap.distanceMeters < 35.0) {
                        penalty += 5_000.0
                    }
                }
                if (driverHeadingDeg != null && driverHeadingDeg.isFinite()) {
                    var target = geom[1]
                    for (i in 1 until geom.size) {
                        if (GeoMath.distanceMeters(geom[0], geom[i]) >= 65.0) {
                            target = geom[i]
                            break
                        }
                    }
                    val diff = abs(GeoMath.normalizeAngleDiff(GeoMath.bearingDegrees(geom[0], target), driverHeadingDeg))
                    if (diff > 102f) penalty += 2_000.0 + diff
                    else if (diff > 70f) penalty += 400.0
                    val firstAction = route.steps.firstOrNull { it.maneuver != ManeuverType.DEPART && it.maneuver != ManeuverType.ARRIVE }
                    if (firstAction?.maneuver == ManeuverType.UTURN &&
                        (route.steps.firstOrNull()?.distanceMeters ?: 999.0) < 220.0
                    ) {
                        penalty += 1_500.0
                    }
                }
                penalty + route.totalDurationSeconds * 0.05
            }
        }

        /**
         * Decodes Valhalla encoded polyline6 (`precision = 1e6`) into exact WGS84 [GeoPoint]s.
         */
        internal fun decodePolyline6(encoded: String): List<GeoPoint> {
            val pts = mutableListOf<GeoPoint>()
            var idx = 0
            var lat = 0L
            var lon = 0L
            val len = encoded.length
            while (idx < len) {
                var b: Int
                var shift = 0
                var result = 0L
                do {
                    if (idx >= len) return pts
                    b = encoded[idx++].code - 63
                    result = result or ((b and 0x1F).toLong() shl shift)
                    shift += 5
                } while (b >= 0x20)
                val dLat = if ((result and 1L) != 0L) (result shr 1).inv() else (result shr 1)
                lat += dLat

                shift = 0
                result = 0L
                do {
                    if (idx >= len) return pts
                    b = encoded[idx++].code - 63
                    result = result or ((b and 0x1F).toLong() shl shift)
                    shift += 5
                } while (b >= 0x20)
                val dLon = if ((result and 1L) != 0L) (result shr 1).inv() else (result shr 1)
                lon += dLon

                pts.add(GeoPoint(lat / 1_000_000.0, lon / 1_000_000.0))
            }
            return pts
        }
    }

    internal fun parseOsrmJson(
        jsonString: String,
        originName: String,
        destination: SaudiPlace,
        options: RouteOptions
    ): List<NavigationRoute> = parseOsrmJson(jsonString, null, originName, destination, options)

    internal fun parseOsrmJson(
        jsonString: String,
        originPoint: GeoPoint?,
        originName: String,
        destination: SaudiPlace,
        options: RouteOptions
    ): List<NavigationRoute> {
        val root = JSONObject(jsonString)
        if (root.optString("code") != "Ok") return emptyList()
        val routesJson = root.optJSONArray("routes") ?: return emptyList()
        val parsed = mutableListOf<NavigationRoute>()

        for (i in 0 until routesJson.length()) {
            val r = routesJson.getJSONObject(i)
            val rawDist = r.optDouble("distance", 0.0)
            val rawDur = r.optDouble("duration", 0.0)
            val totalDist = if (rawDist.isFinite() && rawDist > 0.0) rawDist else 100.0

            val geomObj = r.optJSONObject("geometry")
            val coordsArr = geomObj?.optJSONArray("coordinates")
            val geometry = mutableListOf<GeoPoint>()
            if (coordsArr != null) {
                for (c in 0 until coordsArr.length()) {
                    val pair = coordsArr.getJSONArray(c)
                    geometry.add(GeoPoint(pair.getDouble(1), pair.getDouble(0)))
                }
            }

            val rawSteps = mutableListOf<RouteStep>()
            val rawSegSpeeds = mutableListOf<Double>()
            val legs = r.optJSONArray("legs")
            if (legs != null) {
                for (l in 0 until legs.length()) {
                    val legObj = legs.getJSONObject(l)
                    val annotation = legObj.optJSONObject("annotation")
                    val speedsArr = annotation?.optJSONArray("speed")
                    val durationsArr = annotation?.optJSONArray("duration")
                    val distancesArr = annotation?.optJSONArray("distance")
                    if (speedsArr != null && speedsArr.length() > 0) {
                        for (k in 0 until speedsArr.length()) {
                            rawSegSpeeds.add(speedsArr.optDouble(k, Double.NaN))
                        }
                    } else if (durationsArr != null && distancesArr != null) {
                        val n = minOf(durationsArr.length(), distancesArr.length())
                        for (k in 0 until n) {
                            val d = distancesArr.optDouble(k, 0.0)
                            val t = durationsArr.optDouble(k, 0.0)
                            rawSegSpeeds.add(if (t > 0.2 && d > 0.0) d / t else Double.NaN)
                        }
                    }

                    val legSteps = legObj.optJSONArray("steps") ?: continue
                    for (s in 0 until legSteps.length()) {
                        val stepObj = legSteps.getJSONObject(s)
                        val nameRaw = stepObj.optString("name").trim()
                        val refRaw = stepObj.optString("ref").trim()
                        val (cleanEnRoad, cleanArRoad) = sanitizeRoadName(nameRaw, refRaw)

                        val stepDist = stepObj.optDouble("distance", 0.0)
                        val stepDur = stepObj.optDouble("duration", 0.0)
                        val manObj = stepObj.optJSONObject("maneuver")
                        val manTypeStr = manObj?.optString("type").orEmpty()
                        val modifier = manObj?.optString("modifier").orEmpty()
                        val locArr = manObj?.optJSONArray("location")
                        val stepLoc = if (locArr != null && locArr.length() >= 2) {
                            GeoPoint(locArr.getDouble(1), locArr.getDouble(0))
                        } else {
                            destination.location
                        }

                        val maneuver = mapOsrmManeuver(manTypeStr, modifier)
                        val (enText, arText) = buildInstruction(maneuver, cleanEnRoad, cleanArRoad, destination)
                        rawSteps.add(
                            RouteStep(
                                instructionEn = enText,
                                instructionAr = arText,
                                roadNameEn = cleanEnRoad.ifBlank { destination.nameEn },
                                roadNameAr = cleanArRoad.ifBlank { destination.nameAr },
                                maneuver = maneuver,
                                distanceMeters = stepDist,
                                durationSeconds = stepDur,
                                location = stepLoc
                            )
                        )
                    }
                }
            }

            val cleanSteps = collapseRedundantSteps(rawSteps, destination)

            if (geometry.size >= 2) {
                var prependedVertices = 0
                // Keep online street routes strictly on real road centerlines (attach origin/dest only if <= 12m on-street;
                // never inject artificial 90° L-bends across the middle of a street!).
                if (originPoint != null) {
                    val startGap = GeoMath.distanceMeters(originPoint, geometry.first())
                    if (startGap in 3.0..12.0) {
                        geometry.add(0, originPoint)
                        prependedVertices = 1
                    }
                }
                val endGap = GeoMath.distanceMeters(geometry.last(), destination.location)
                if (endGap in 3.0..12.0) {
                    geometry.add(destination.location)
                }

                val alignedSegSpeeds: DoubleArray? = if (rawSegSpeeds.isNotEmpty() &&
                    (options.transportMode == TransportMode.DRIVING || options.transportMode == TransportMode.BUS)
                ) {
                    DoubleArray(geometry.size - 1) { idx ->
                        val srcIdx = idx - prependedVertices
                        if (srcIdx in rawSegSpeeds.indices) rawSegSpeeds[srcIdx] else Double.NaN
                    }
                } else {
                    null
                }

                val hasRealHighway = cleanSteps.any {
                    it.roadNameEn.contains("Highway", ignoreCase = true) ||
                        it.roadNameEn.contains("Expressway", ignoreCase = true) ||
                        it.roadNameEn.contains("Ring Road", ignoreCase = true) ||
                        it.roadNameEn.contains("Motorway", ignoreCase = true)
                }
                val initialSpans = if (options.transportMode == TransportMode.DRIVING || options.transportMode == TransportMode.BUS) {
                    SaudiRoadGraph.classifyTrafficSpans(
                        geometry = geometry,
                        steps = cleanSteps,
                        activeReports = emptyList(),
                        segmentSpeedsMps = alignedSegSpeeds
                    )
                } else {
                    listOf(RouteTrafficSpan(0, (geometry.size - 1).coerceAtLeast(1), RouteLaneCondition.CLEAR_BLUE))
                }
                val baseRoute = NavigationRoute(
                    id = "route_${options.transportMode.id}_${i}_${System.currentTimeMillis()}",
                    originName = originName,
                    destination = destination,
                    geometry = geometry,
                    steps = cleanSteps,
                    totalDistanceMeters = totalDist,
                    totalDurationSeconds = if (rawDur.isFinite() && rawDur > 0.0) rawDur else totalDist / 14.0,
                    transportMode = options.transportMode,
                    preference = options.preference,
                    source = if (options.transportMode == TransportMode.BUS) {
                        RouteSource.SAUDI_BUS_CORRIDOR
                    } else {
                        RouteSource.ONLINE_OSRM
                    },
                    hasTolls = false,
                    hasHighways = !options.avoidHighways && options.transportMode == TransportMode.DRIVING && hasRealHighway,
                    labelEn = routeVariantLabel(options.transportMode, i, isAr = false),
                    labelAr = routeVariantLabel(options.transportMode, i, isAr = true),
                    trafficSpans = initialSpans
                )
                parsed.add(calibrateRouteDurationAndTraffic(baseRoute))
            }
        }

        return rankRoutesSafely(parsed, options)
    }

    /**
     * Ranks candidate routes while strongly preferring safe, legal routes without dangerous sharp
     * turns or mid-street U-turn maneuvers when driving or taking the bus.
     */
    internal fun rankRoutesSafely(
        routes: List<NavigationRoute>,
        options: RouteOptions
    ): List<NavigationRoute> {
        if (routes.size <= 1) return routes
        val isVehicle = options.transportMode == TransportMode.DRIVING || options.transportMode == TransportMode.BUS
        fun safetyPenaltySeconds(route: NavigationRoute): Double {
            if (!isVehicle) return 0.0
            var penalty = 0.0
            for (step in route.steps) {
                when (step.maneuver) {
                    ManeuverType.SHARP_LEFT, ManeuverType.SHARP_RIGHT -> penalty += 95.0
                    ManeuverType.UTURN -> penalty += 130.0
                    else -> Unit
                }
            }
            return penalty
        }
        return when (options.preference) {
            RoutePreference.SHORTEST -> routes.sortedBy { it.totalDistanceMeters + safetyPenaltySeconds(it) * 8.0 }
            RoutePreference.SIMPLER -> routes.sortedBy { it.steps.size + (safetyPenaltySeconds(it) / 30.0).toInt() }
            RoutePreference.FASTEST -> routes.sortedBy { it.totalDurationSeconds + safetyPenaltySeconds(it) }
        }
    }

    /**
     * Real 6-Line Riyadh Metro & Intercity Saudi Rail Transit Router:
     * - Inside Riyadh Metro bounds: finds optimal entry & exit stations across Blue (1), Red (2),
     *   Orange (3), Yellow (4 — Airport), Green (5), and Purple (6) lines, computes true
     *   walk + train wait + metro travel + interchange transfer + final walk duration!
     * - Outside Riyadh: computes Saudi Rail (SAR / Haramain) + feeder transit route.
     */
    private data class StreetSubLeg(
        val points: List<GeoPoint>,
        val distanceMeters: Double,
        val steps: List<RouteStep>
    )

    /**
     * Routes a walking or bus sub-leg through real OpenStreetMap streets (routed-foot / routed-car)
     * so pedestrians NEVER cut diagonally through people's houses and buses follow real Riyadh avenues!
     */
    private fun fetchRealStreetSubLeg(
        waypoints: List<GeoPoint>,
        isWalking: Boolean,
        allowOnline: Boolean,
        destinationPlace: SaudiPlace
    ): StreetSubLeg {
        if (waypoints.size < 2) {
            return StreetSubLeg(waypoints, 0.0, emptyList())
        }
        if (allowOnline) {
            val coords = waypoints.joinToString(";") { "${it.longitude},${it.latitude}" }
            val stepsFlag = if (isWalking) "true" else "false"
            val query = "?overview=full&geometries=geojson&steps=$stepsFlag"
            val urls = if (isWalking) {
                listOf(
                    "https://routing.openstreetmap.de/routed-foot/route/v1/foot/$coords$query",
                    "https://router.project-osrm.org/route/v1/foot/$coords$query",
                    "https://router.project-osrm.org/route/v1/driving/$coords$query"
                )
            } else {
                listOf(
                    "https://routing.openstreetmap.de/routed-car/route/v1/driving/$coords$query",
                    "https://router.project-osrm.org/route/v1/driving/$coords$query"
                )
            }
            for (url in urls) {
                val parsed = runCatching {
                    val req = Request.Builder()
                        .url(url)
                        .header("User-Agent", "SaudiGPS/6.0.1 (Android)")
                        .build()
                    client.newCall(req).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        val body = resp.body?.string() ?: return@use null
                        val root = JSONObject(body)
                        if (root.optString("code") != "Ok") return@use null
                        val r = root.optJSONArray("routes")?.optJSONObject(0) ?: return@use null
                        val dist = r.optDouble("distance", 0.0)
                        val coordsArr = r.optJSONObject("geometry")?.optJSONArray("coordinates") ?: return@use null
                        val pts = ArrayList<GeoPoint>(coordsArr.length())
                        for (c in 0 until coordsArr.length()) {
                            val pair = coordsArr.getJSONArray(c)
                            pts.add(GeoPoint(pair.getDouble(1), pair.getDouble(0)))
                        }
                        if (pts.size < 2) return@use null

                        val walkSteps = mutableListOf<RouteStep>()
                        if (isWalking) {
                            val legsArr = r.optJSONArray("legs")
                            if (legsArr != null) {
                                for (l in 0 until legsArr.length()) {
                                    val legSteps = legsArr.getJSONObject(l).optJSONArray("steps") ?: continue
                                    for (s in 0 until legSteps.length()) {
                                        val stepObj = legSteps.getJSONObject(s)
                                        val manObj = stepObj.optJSONObject("maneuver")
                                        val manType = mapOsrmManeuver(
                                            manObj?.optString("type").orEmpty(),
                                            manObj?.optString("modifier").orEmpty()
                                        )
                                        if (manType == ManeuverType.ARRIVE) continue
                                        val (enRoad, arRoad) = sanitizeRoadName(
                                            stepObj.optString("name").trim(),
                                            stepObj.optString("ref").trim()
                                        )
                                        val sDist = stepObj.optDouble("distance", 0.0)
                                        val sDur = (sDist / 1.32).coerceAtLeast(5.0)
                                        val locArr = manObj?.optJSONArray("location")
                                        val loc = if (locArr != null && locArr.length() >= 2) {
                                            GeoPoint(locArr.getDouble(1), locArr.getDouble(0))
                                        } else pts.first()
                                        val (enInstr, arInstr) = buildInstruction(manType, enRoad, arRoad, destinationPlace)
                                        walkSteps.add(
                                            RouteStep(
                                                instructionEn = enInstr,
                                                instructionAr = arInstr,
                                                roadNameEn = enRoad.ifBlank { destinationPlace.nameEn },
                                                roadNameAr = arRoad.ifBlank { destinationPlace.nameAr },
                                                maneuver = manType,
                                                distanceMeters = sDist,
                                                durationSeconds = sDur,
                                                location = loc
                                            )
                                        )
                                    }
                                }
                            }
                        }
                        StreetSubLeg(
                            points = pts,
                            distanceMeters = if (dist > 0.0) dist else GeoMath.polylineLengthMeters(pts),
                            steps = walkSteps
                        )
                    }
                }.getOrNull()
                if (parsed != null) return parsed
            }
        }

        // Offline fallback: prefer cached real OSM street centerlines before orthogonal grid segments
        val fallbackPts = mutableListOf<GeoPoint>()
        val subSteps = mutableListOf<RouteStep>()
        val subMode = if (isWalking) TransportMode.WALKING else TransportMode.BUS
        for (i in 0 until waypoints.lastIndex) {
            val a = waypoints[i]
            val b = waypoints[i + 1]
            val localRoute = LocalStreetGraph.computeOfflineStreetRoute(
                origin = a,
                originName = "Start",
                destination = destinationPlace.copy(location = b),
                options = RouteOptions(transportMode = subMode)
            )
            val leg = if (localRoute != null && localRoute.geometry.size >= 2) {
                if (isWalking) subSteps.addAll(localRoute.steps.filter { it.maneuver != ManeuverType.ARRIVE })
                localRoute.geometry
            } else {
                SaudiRoadGraph.buildOrthogonalGridPoints(a, b)
            }
            if (fallbackPts.isEmpty()) {
                fallbackPts.addAll(leg)
            } else {
                fallbackPts.addAll(leg.drop(1))
            }
        }
        return StreetSubLeg(
            points = fallbackPts,
            distanceMeters = GeoMath.polylineLengthMeters(fallbackPts).coerceAtLeast(30.0),
            steps = subSteps
        )
    }

    private fun buildMetroAndRailRoutes(
        origin: GeoPoint,
        originName: String,
        destination: SaudiPlace,
        options: RouteOptions,
        allowOnline: Boolean
    ): List<NavigationRoute> {
        val inRiyadh = RiyadhMetroData.isInsideRiyadhMetroArea(origin) ||
            RiyadhMetroData.isInsideRiyadhMetroArea(destination.location)

        if (inRiyadh) {
            val plan = RiyadhTransitPlanner.planMetroJourney(origin, destination.location)
            if (plan != null && plan.metroSegments.isNotEmpty()) {
                val primary = assemblePlannedMetroRoute(
                    origin = origin,
                    originName = originName,
                    destination = destination,
                    plan = plan,
                    options = options,
                    allowOnline = allowOnline
                )
                return listOf(primary)
            }
        }

        // Intercity Saudi Rail (Haramain / SAR) fallback with realistic rail timing
        val offlineBase = SaudiRoadGraph.computeOfflineRoutes(origin, originName, destination, options)
        return offlineBase.mapIndexed { idx, route ->
            val railDist = route.totalDistanceMeters
            val railSpeedMps = if (railDist > 80_000.0) 44.0 else 15.5
            val boardingWaitSec = if (railDist > 80_000.0) 900.0 else 360.0
            val dur = (railDist / railSpeedMps + boardingWaitSec).coerceAtLeast(360.0)
            route.copy(
                totalDurationSeconds = dur,
                transportMode = TransportMode.TRANSIT,
                source = RouteSource.RIYADH_METRO_TRANSIT,
                labelEn = if (idx == 0) "Saudi Rail & Metro" else "Alternative Rail Route",
                labelAr = if (idx == 0) "مترو الرياض والقطار" else "مسار قطار بديل"
            )
        }
    }

    private fun assemblePlannedMetroRoute(
        origin: GeoPoint,
        originName: String,
        destination: SaudiPlace,
        plan: RiyadhTransitPlanner.MetroJourneyPlan,
        options: RouteOptions,
        allowOnline: Boolean
    ): NavigationRoute {
        val firstStation = plan.metroSegments.first().stations.first()
        val lastStation = plan.metroSegments.last().stations.last()

        val geometry = mutableListOf<GeoPoint>()
        val steps = mutableListOf<RouteStep>()
        val transitLegs = mutableListOf<TransitLeg>()
        val walkSpeedMps = 1.32
        val busSpeedMps = 7.4
        var elapsedOffsetMin = 0
        var accumulatedDistM = 0.0

        fun appendWalkLeg(
            from: GeoPoint,
            to: GeoPoint,
            titleEn: String,
            titleAr: String,
            stepEn: String,
            stepAr: String,
            roadEn: String,
            roadAr: String,
            isDepart: Boolean
        ) {
            if (GeoMath.distanceMeters(from, to) <= 45.0) {
                if (geometry.isEmpty()) geometry.add(from)
                return
            }
            val sub = fetchRealStreetSubLeg(
                waypoints = listOf(from, to),
                isWalking = true,
                allowOnline = allowOnline,
                destinationPlace = destination
            )
            geometry.addAll(sub.points)
            accumulatedDistM += sub.distanceMeters
            val dur = sub.distanceMeters / walkSpeedMps
            if (sub.steps.isNotEmpty()) {
                steps.addAll(sub.steps)
            } else {
                steps.add(
                    RouteStep(
                        instructionEn = stepEn,
                        instructionAr = stepAr,
                        roadNameEn = roadEn,
                        roadNameAr = roadAr,
                        maneuver = if (isDepart) ManeuverType.DEPART else ManeuverType.STRAIGHT,
                        distanceMeters = sub.distanceMeters,
                        durationSeconds = dur,
                        location = from
                    )
                )
            }
            transitLegs.add(
                TransitLeg(
                    type = TransitLegType.WALK,
                    badgeCode = "",
                    badgeColorHex = 0xFF78909C,
                    titleEn = titleEn,
                    titleAr = titleAr,
                    subtitleEn = "Walk ${GeoMath.formatDistance(sub.distanceMeters, DistanceUnit.KILOMETERS, AppLanguage.ENGLISH)}",
                    subtitleAr = "المشي (${GeoMath.formatDistance(sub.distanceMeters, DistanceUnit.KILOMETERS, AppLanguage.ARABIC)})",
                    distanceMeters = sub.distanceMeters,
                    durationSeconds = dur,
                    departureOffsetMinutes = elapsedOffsetMin,
                    points = sub.points
                )
            )
            elapsedOffsetMin += (dur / 60.0).roundToInt().coerceAtLeast(1)
        }

        fun appendBusSegment(seg: RiyadhTransitPlanner.BusRideSegment) {
            val boardStop = seg.stops.first()
            val alightStop = seg.stops.last()
            val busSub = fetchRealStreetSubLeg(
                waypoints = seg.stops.map { it.location },
                isWalking = false,
                allowOnline = allowOnline,
                destinationPlace = destination
            )
            val rideM = busSub.distanceMeters.coerceAtLeast(500.0)
            geometry.addAll(busSub.points)
            accumulatedDistM += rideM
            val rideDur = rideM / busSpeedMps + (seg.line.headwayMinutes * 30.0)
            steps.add(
                RouteStep(
                    instructionEn = "Board Riyadh Bus ${seg.line.routeNumber} at ${boardStop.nameEn} to ${alightStop.nameEn} (${seg.stops.size} stops)",
                    instructionAr = "اركب حافلة الرياض ${seg.line.routeNumber} من ${boardStop.nameAr} إلى ${alightStop.nameAr} (${seg.stops.size} محطات)",
                    roadNameEn = "Bus ${seg.line.routeNumber}",
                    roadNameAr = "حافلة ${seg.line.routeNumber}",
                    maneuver = ManeuverType.STRAIGHT,
                    distanceMeters = rideM,
                    durationSeconds = rideDur,
                    location = boardStop.location
                )
            )
            transitLegs.add(
                TransitLeg(
                    type = TransitLegType.BUS,
                    badgeCode = seg.line.routeNumber,
                    badgeColorHex = seg.line.colorHex,
                    titleEn = boardStop.nameEn,
                    titleAr = boardStop.nameAr,
                    subtitleEn = seg.line.corridorEn,
                    subtitleAr = seg.line.corridorAr,
                    alightingEn = alightStop.nameEn,
                    alightingAr = alightStop.nameAr,
                    stopCount = seg.stops.size.coerceAtLeast(2),
                    distanceMeters = rideM,
                    durationSeconds = rideDur,
                    departureOffsetMinutes = elapsedOffsetMin,
                    headwayMinutes = seg.line.headwayMinutes,
                    points = busSub.points
                )
            )
            elapsedOffsetMin += (rideDur / 60.0).roundToInt().coerceAtLeast(2)
        }

        // 1. Access leg: Feeder Bus -> Metro OR real-street Walk -> Nearest Optimal Metro Station
        val feeder = plan.feederBus
        if (feeder != null) {
            val boardStop = feeder.stops.first()
            val alightStop = feeder.stops.last()
            appendWalkLeg(
                from = origin,
                to = boardStop.location,
                titleEn = "Walk to ${boardStop.nameEn}",
                titleAr = "المشي إلى ${boardStop.nameAr}",
                stepEn = "Walk to ${boardStop.nameEn} Bus Stop",
                stepAr = "امشِ إلى محطة حافلة ${boardStop.nameAr}",
                roadEn = boardStop.nameEn,
                roadAr = boardStop.nameAr,
                isDepart = true
            )
            appendBusSegment(feeder)
            appendWalkLeg(
                from = alightStop.location,
                to = firstStation.location,
                titleEn = "Walk to ${firstStation.nameEn} Metro",
                titleAr = "المشي إلى محطة مترو ${firstStation.nameAr}",
                stepEn = "Transfer to ${firstStation.nameEn} Metro Station",
                stepAr = "انتقل إلى محطة مترو ${firstStation.nameAr}",
                roadEn = firstStation.nameEn,
                roadAr = firstStation.nameAr,
                isDepart = false
            )
        } else {
            appendWalkLeg(
                from = origin,
                to = firstStation.location,
                titleEn = "Walk to ${firstStation.nameEn}",
                titleAr = "المشي إلى ${firstStation.nameAr}",
                stepEn = "Walk to nearest station: ${firstStation.nameEn} (${plan.metroSegments.first().line.nameEn})",
                stepAr = "امشِ إلى أقرب محطة مترو: ${firstStation.nameAr} (${plan.metroSegments.first().line.nameAr})",
                roadEn = firstStation.nameEn,
                roadAr = firstStation.nameAr,
                isDepart = true
            )
        }

        // 2. Metro ride legs (supports 0, 1, or 2+ line switches across all 6 Riyadh Metro lines!)
        plan.metroSegments.forEachIndexed { segIdx, seg ->
            val boardSt = seg.stations.first()
            val alightSt = seg.stations.last()
            val isTransfer = segIdx > 0
            seg.stations.forEach { geometry.add(it.location) }
            accumulatedDistM += seg.distanceMeters

            val instrEn = if (isTransfer) {
                "Switch at ${boardSt.nameEn} to ${seg.line.nameEn} toward ${alightSt.nameEn} (${seg.stations.size} stops)"
            } else {
                "Board ${seg.line.nameEn} at ${boardSt.nameEn} toward ${alightSt.nameEn} (${seg.stations.size} stops)"
            }
            val instrAr = if (isTransfer) {
                "حوّل في محطة ${boardSt.nameAr} إلى ${seg.line.nameAr} باتجاه ${alightSt.nameAr} (${seg.stations.size} محطات)"
            } else {
                "اركب ${seg.line.nameAr} من محطة ${boardSt.nameAr} باتجاه ${alightSt.nameAr} (${seg.stations.size} محطات)"
            }

            steps.add(
                RouteStep(
                    instructionEn = instrEn,
                    instructionAr = instrAr,
                    roadNameEn = seg.line.nameEn,
                    roadNameAr = seg.line.nameAr,
                    maneuver = if (isTransfer) ManeuverType.MERGE else ManeuverType.STRAIGHT,
                    distanceMeters = seg.distanceMeters,
                    durationSeconds = seg.durationSeconds,
                    location = boardSt.location
                )
            )
            transitLegs.add(
                TransitLeg(
                    type = TransitLegType.METRO,
                    badgeCode = "Metro ${seg.line.number}",
                    badgeColorHex = seg.line.colorHex,
                    titleEn = boardSt.nameEn,
                    titleAr = boardSt.nameAr,
                    subtitleEn = if (isTransfer) "Switch here • Toward ${alightSt.nameEn}" else "Toward ${alightSt.nameEn}",
                    subtitleAr = if (isTransfer) "تحويل هنا • باتجاه ${alightSt.nameAr}" else "باتجاه ${alightSt.nameAr}",
                    alightingEn = alightSt.nameEn,
                    alightingAr = alightSt.nameAr,
                    stopCount = seg.stations.size.coerceAtLeast(2),
                    distanceMeters = seg.distanceMeters,
                    durationSeconds = seg.durationSeconds,
                    departureOffsetMinutes = elapsedOffsetMin,
                    headwayMinutes = 5,
                    metroLineNumber = seg.line.number,
                    points = seg.stations.map { it.location }
                )
            )
            elapsedOffsetMin += (seg.durationSeconds / 60.0).roundToInt().coerceAtLeast(2)
        }

        // 3. Egress leg: Optional Bus from exit Metro station OR real-street Walk -> Destination
        val egress = plan.egressBus
        if (egress != null) {
            val boardStop = egress.stops.first()
            val alightStop = egress.stops.last()
            appendWalkLeg(
                from = lastStation.location,
                to = boardStop.location,
                titleEn = "Walk to ${boardStop.nameEn}",
                titleAr = "المشي إلى ${boardStop.nameAr}",
                stepEn = "Exit at ${lastStation.nameEn} and walk to ${boardStop.nameEn} Bus Stop",
                stepAr = "انزل في محطة ${lastStation.nameAr} وامشِ إلى محطة حافلة ${boardStop.nameAr}",
                roadEn = boardStop.nameEn,
                roadAr = boardStop.nameAr,
                isDepart = false
            )
            appendBusSegment(egress)
            appendWalkLeg(
                from = alightStop.location,
                to = destination.location,
                titleEn = "Walk to ${destination.nameEn}",
                titleAr = "المشي إلى ${destination.nameAr}",
                stepEn = "Exit bus at ${alightStop.nameEn} and walk to ${destination.nameEn}",
                stepAr = "انزل في ${alightStop.nameAr} وامشِ إلى ${destination.nameAr}",
                roadEn = destination.nameEn,
                roadAr = destination.nameAr,
                isDepart = false
            )
        } else {
            appendWalkLeg(
                from = lastStation.location,
                to = destination.location,
                titleEn = "Walk to ${destination.nameEn}",
                titleAr = "المشي إلى ${destination.nameAr}",
                stepEn = "Exit at ${lastStation.nameEn} and walk to ${destination.nameEn}",
                stepAr = "انزل في محطة ${lastStation.nameAr} وامشِ إلى ${destination.nameAr}",
                roadEn = destination.nameEn,
                roadAr = destination.nameAr,
                isDepart = false
            )
        }

        if (geometry.lastOrNull() != destination.location) {
            geometry.add(destination.location)
        }
        steps.add(
            RouteStep(
                instructionEn = "Arrive at ${destination.nameEn}",
                instructionAr = "وصلت إلى ${destination.nameAr}",
                roadNameEn = destination.nameEn,
                roadNameAr = destination.nameAr,
                maneuver = ManeuverType.ARRIVE,
                distanceMeters = 0.0,
                durationSeconds = 0.0,
                location = destination.location
            )
        )

        val lineChainEn = plan.metroSegments.joinToString(" → ") { "Metro ${it.line.number}" }
        val lineChainAr = plan.metroSegments.joinToString(" ← ") { "مترو ${it.line.number}" }
        val totalDist = accumulatedDistM.coerceAtLeast(300.0)
        val totalDur = steps.sumOf { it.durationSeconds }.coerceAtLeast(360.0)

        return NavigationRoute(
            id = "riyadh_metro_${plan.metroSegments.joinToString("_") { it.line.number.toString() }}_${System.currentTimeMillis()}",
            originName = originName,
            destination = destination,
            geometry = geometry,
            steps = steps,
            totalDistanceMeters = totalDist,
            totalDurationSeconds = totalDur,
            transportMode = TransportMode.TRANSIT,
            preference = options.preference,
            source = RouteSource.RIYADH_METRO_TRANSIT,
            hasTolls = false,
            hasHighways = false,
            labelEn = lineChainEn,
            labelAr = lineChainAr,
            trafficSpans = listOf(RouteTrafficSpan(0, (geometry.size - 1).coerceAtLeast(1), RouteLaneCondition.CLEAR_BLUE)),
            transitLegs = transitLegs
        )
    }

    /**
     * Complete 34-Line RCRC Riyadh Bus Router (Direct + Smart Multi-Transfer Bus-to-Bus):
     * Uses Dijkstra shortest-time planning across all 34 bus lines to find the truly nearest
     * boarding stop, switch buses at shared Riyadh hubs when needed, and follow real streets.
     */
    private fun buildRiyadhBusRoutes(
        origin: GeoPoint,
        originName: String,
        destination: SaudiPlace,
        options: RouteOptions,
        allowOnline: Boolean
    ): List<NavigationRoute> {
        val plan = RiyadhTransitPlanner.planBusJourney(origin, destination.location) ?: return emptyList()
        if (plan.busSegments.isEmpty()) return emptyList()

        val walkSpeedMps = 1.32
        val busSpeedMps = 7.2 / (0.70 + 0.30 * currentSaudiTrafficMultiplier())
        val geometry = mutableListOf<GeoPoint>()
        val steps = mutableListOf<RouteStep>()
        val legs = mutableListOf<TransitLeg>()
        var elapsedMin = 0
        var accumulatedDistM = 0.0

        fun addBusWalk(
            from: GeoPoint,
            to: GeoPoint,
            titleEn: String,
            titleAr: String,
            stepEn: String,
            stepAr: String,
            roadEn: String,
            roadAr: String,
            isDepart: Boolean
        ) {
            if (GeoMath.distanceMeters(from, to) <= 35.0) {
                if (geometry.isEmpty()) geometry.add(from)
                return
            }
            val sub = fetchRealStreetSubLeg(
                waypoints = listOf(from, to),
                isWalking = true,
                allowOnline = allowOnline,
                destinationPlace = destination
            )
            geometry.addAll(sub.points)
            accumulatedDistM += sub.distanceMeters
            val dur = sub.distanceMeters / walkSpeedMps
            if (sub.steps.isNotEmpty()) {
                steps.addAll(sub.steps)
            } else {
                steps.add(
                    RouteStep(
                        instructionEn = stepEn,
                        instructionAr = stepAr,
                        roadNameEn = roadEn,
                        roadNameAr = roadAr,
                        maneuver = if (isDepart) ManeuverType.DEPART else ManeuverType.STRAIGHT,
                        distanceMeters = sub.distanceMeters,
                        durationSeconds = dur,
                        location = from
                    )
                )
            }
            legs.add(
                TransitLeg(
                    type = TransitLegType.WALK,
                    badgeCode = "",
                    badgeColorHex = 0xFF78909C,
                    titleEn = titleEn,
                    titleAr = titleAr,
                    subtitleEn = "Walk ${GeoMath.formatDistance(sub.distanceMeters, DistanceUnit.KILOMETERS, AppLanguage.ENGLISH)}",
                    subtitleAr = "المشي (${GeoMath.formatDistance(sub.distanceMeters, DistanceUnit.KILOMETERS, AppLanguage.ARABIC)})",
                    distanceMeters = sub.distanceMeters,
                    durationSeconds = dur,
                    departureOffsetMinutes = elapsedMin,
                    points = sub.points
                )
            )
            elapsedMin += (dur / 60.0).roundToInt().coerceAtLeast(1)
        }

        // 1. Walk from origin to truly nearest optimal boarding stop
        val firstSeg = plan.busSegments.first()
        val firstStop = firstSeg.stops.first()
        addBusWalk(
            from = origin,
            to = firstStop.location,
            titleEn = "Walk to ${firstStop.nameEn}",
            titleAr = "المشي إلى ${firstStop.nameAr}",
            stepEn = "Walk to nearest bus stop: ${firstStop.nameEn} (Bus ${firstSeg.line.routeNumber})",
            stepAr = "امشِ إلى أقرب محطة حافلة: ${firstStop.nameAr} (حافلة ${firstSeg.line.routeNumber})",
            roadEn = firstStop.nameEn,
            roadAr = firstStop.nameAr,
            isDepart = true
        )

        // 2. Ride each bus segment (with inter-bus transfer walk & clear switch instruction when transferring)
        plan.busSegments.forEachIndexed { idx, seg ->
            val boardStop = seg.stops.first()
            val alightStop = seg.stops.last()
            val isTransfer = idx > 0
            if (isTransfer) {
                val prevAlight = plan.busSegments[idx - 1].stops.last()
                addBusWalk(
                    from = prevAlight.location,
                    to = boardStop.location,
                    titleEn = "Transfer to Bus ${seg.line.routeNumber} at ${boardStop.nameEn}",
                    titleAr = "التحويل إلى حافلة ${seg.line.routeNumber} في ${boardStop.nameAr}",
                    stepEn = "Transfer at ${boardStop.nameEn} to Riyadh Bus ${seg.line.routeNumber}",
                    stepAr = "حوّل في ${boardStop.nameAr} إلى حافلة الرياض ${seg.line.routeNumber}",
                    roadEn = boardStop.nameEn,
                    roadAr = boardStop.nameAr,
                    isDepart = false
                )
            }

            val busRoadSub = fetchRealStreetSubLeg(
                waypoints = seg.stops.map { it.location },
                isWalking = false,
                allowOnline = allowOnline,
                destinationPlace = destination
            )
            val busRideM = busRoadSub.distanceMeters.coerceAtLeast(600.0)
            geometry.addAll(busRoadSub.points)
            accumulatedDistM += busRideM
            val rideDur = busRideM / busSpeedMps + (seg.line.headwayMinutes * 30.0)

            steps.add(
                RouteStep(
                    instructionEn = if (isTransfer) {
                        "Switch to Riyadh Bus ${seg.line.routeNumber} at ${boardStop.nameEn} toward ${alightStop.nameEn} (${seg.stops.size} stops)"
                    } else {
                        "Board Riyadh Bus ${seg.line.routeNumber} at ${boardStop.nameEn} toward ${alightStop.nameEn} (${seg.stops.size} stops)"
                    },
                    instructionAr = if (isTransfer) {
                        "حوّل إلى حافلة الرياض ${seg.line.routeNumber} من ${boardStop.nameAr} باتجاه ${alightStop.nameAr} (${seg.stops.size} محطات)"
                    } else {
                        "اركب حافلة الرياض ${seg.line.routeNumber} من ${boardStop.nameAr} باتجاه ${alightStop.nameAr} (${seg.stops.size} محطات)"
                    },
                    roadNameEn = "Bus ${seg.line.routeNumber} • ${seg.line.tier.labelEn}",
                    roadNameAr = "حافلة ${seg.line.routeNumber} • ${seg.line.tier.labelAr}",
                    maneuver = if (isTransfer) ManeuverType.MERGE else ManeuverType.STRAIGHT,
                    distanceMeters = busRideM,
                    durationSeconds = rideDur,
                    location = boardStop.location
                )
            )
            legs.add(
                TransitLeg(
                    type = TransitLegType.BUS,
                    badgeCode = seg.line.routeNumber,
                    badgeColorHex = seg.line.colorHex,
                    titleEn = boardStop.nameEn,
                    titleAr = boardStop.nameAr,
                    subtitleEn = if (isTransfer) "Switch here • ${seg.line.corridorEn}" else seg.line.corridorEn,
                    subtitleAr = if (isTransfer) "تحويل هنا • ${seg.line.corridorAr}" else seg.line.corridorAr,
                    alightingEn = alightStop.nameEn,
                    alightingAr = alightStop.nameAr,
                    stopCount = seg.stops.size.coerceAtLeast(2),
                    distanceMeters = busRideM,
                    durationSeconds = rideDur,
                    departureOffsetMinutes = elapsedMin,
                    headwayMinutes = seg.line.headwayMinutes,
                    points = busRoadSub.points
                )
            )
            elapsedMin += (rideDur / 60.0).roundToInt().coerceAtLeast(2)
        }

        // 3. Final walk from alighting bus stop to destination
        val finalStop = plan.busSegments.last().stops.last()
        addBusWalk(
            from = finalStop.location,
            to = destination.location,
            titleEn = "Walk to ${destination.nameEn}",
            titleAr = "المشي إلى ${destination.nameAr}",
            stepEn = "Exit at ${finalStop.nameEn} and walk to ${destination.nameEn}",
            stepAr = "انزل في ${finalStop.nameAr} وامشِ إلى ${destination.nameAr}",
            roadEn = destination.nameEn,
            roadAr = destination.nameAr,
            isDepart = false
        )

        if (geometry.lastOrNull() != destination.location) {
            geometry.add(destination.location)
        }
        steps.add(
            RouteStep(
                instructionEn = "Arrive at ${destination.nameEn}",
                instructionAr = "وصلت إلى ${destination.nameAr}",
                roadNameEn = destination.nameEn,
                roadNameAr = destination.nameAr,
                maneuver = ManeuverType.ARRIVE,
                distanceMeters = 0.0,
                durationSeconds = 0.0,
                location = destination.location
            )
        )

        val busChainEn = plan.busSegments.joinToString(" → ") { "Bus ${it.line.routeNumber}" }
        val busChainAr = plan.busSegments.joinToString(" ← ") { "حافلة ${it.line.routeNumber}" }
        val totalDist = accumulatedDistM.coerceAtLeast(300.0)
        val totalDur = steps.sumOf { it.durationSeconds }.coerceAtLeast(360.0)

        return listOf(
            NavigationRoute(
                id = "riyadh_bus_${plan.busSegments.joinToString("_") { it.line.routeNumber }}_${System.currentTimeMillis()}",
                originName = originName,
                destination = destination,
                geometry = geometry,
                steps = steps,
                totalDistanceMeters = totalDist,
                totalDurationSeconds = totalDur,
                transportMode = TransportMode.BUS,
                preference = options.preference,
                source = RouteSource.SAUDI_BUS_CORRIDOR,
                hasTolls = false,
                hasHighways = false,
                labelEn = busChainEn,
                labelAr = busChainAr,
                trafficSpans = listOf(RouteTrafficSpan(0, (geometry.size - 1).coerceAtLeast(1), RouteLaneCondition.CLEAR_BLUE)),
                transitLegs = legs
            )
        )
    }

    /**
     * Enforces realistic mode-specific physics speeds + Saudi time-of-day traffic multipliers so
     * Car, Walk, Bike, Metro, and Bus ALWAYS have genuinely accurate, distinct durations and
     * clock arrival times — even if an upstream router falls back to a driving graph!
     */
    internal fun calibrateRouteDurationAndTraffic(route: NavigationRoute): NavigationRoute {
        val dist = route.totalDistanceMeters.coerceAtLeast(50.0)
        val rawDur = route.totalDurationSeconds.coerceAtLeast(30.0)
        val rawSpeedKmh = (dist / rawDur) * 3.6
        val trafficFactor = currentSaudiTrafficMultiplier()

        val calibratedDur: Double = when (route.transportMode) {
            TransportMode.DRIVING -> {
                // Apply real Saudi traffic / time-of-day factor + realistic urban/highway speed envelope
                val clampedSpeedKmh = rawSpeedKmh.coerceIn(18.0, 108.0)
                (dist / (clampedSpeedKmh / 3.6)) * trafficFactor
            }
            TransportMode.WALKING -> {
                // Strictly enforce true human walking speed (4.5–5.2 km/h); never car speed!
                if (rawSpeedKmh in 3.2..5.8) rawDur else dist / (4.7 / 3.6)
            }
            TransportMode.CYCLING -> {
                // Strictly enforce true urban cycling speed (14–18 km/h); never car or walk speed!
                if (rawSpeedKmh in 10.5..21.0) rawDur else dist / (15.8 / 3.6)
            }
            TransportMode.BUS -> {
                // Saudi Bus: boarding wait (4 min) + frequent stop dwell + traffic multiplier
                val busSpeedKmh = if (dist > 45_000.0) 68.0 else 25.5
                (dist / (busSpeedKmh / 3.6)) * (0.65 + 0.35 * trafficFactor) + 240.0
            }
            TransportMode.TRANSIT -> rawDur
        }

        val scaleRatio = if (rawDur > 1.0) calibratedDur / rawDur else 1.0
        val scaledSteps = route.steps.map { step ->
            if (step.maneuver == ManeuverType.ARRIVE) step
            else step.copy(durationSeconds = (step.durationSeconds * scaleRatio).coerceAtLeast(5.0))
        }

        val updatedSpans = if (route.transportMode == TransportMode.DRIVING || route.transportMode == TransportMode.BUS) {
            val recalc = com.example.data.saudi.SaudiRoadGraph.classifyTrafficSpans(
                route.geometry,
                scaledSteps,
                emptyList()
            )
            if (route.trafficSpans.any { it.condition != RouteLaneCondition.CLEAR_BLUE }) route.trafficSpans else recalc
        } else {
            route.trafficSpans
        }

        return route.copy(
            totalDurationSeconds = calibratedDur.coerceAtLeast(60.0),
            steps = scaledSteps,
            trafficSpans = updatedSpans
        )
    }

    /**
     * Time-of-day Saudi traffic congestion multiplier based on real device clock:
     * - Morning peak (07:00–09:30) & Evening rush (16:00–20:30): 1.24x
     * - Daytime active traffic (09:30–16:00, 20:30–23:00): 1.10x
     * - Late night / early dawn: 1.00x (free-flow)
     */
    internal fun currentSaudiTrafficMultiplier(hourOfDay: Int = Calendar.getInstance().get(Calendar.HOUR_OF_DAY)): Double {
        return when (hourOfDay) {
            in 7..9, in 16..20 -> 1.24
            in 10..15, in 21..22 -> 1.10
            else -> 1.00
        }
    }

    /**
     * Cleans raw OSM/OSRM road names so we NEVER show literal "Road", "Unnamed Road",
     * or bare numeric highway codes like "492" directly as a street name.
     */
    internal fun sanitizeRoadName(rawName: String, rawRef: String): Pair<String, String> {
        val cleanedName = rawName.trim()
        val isGeneric = cleanedName.isBlank() ||
            cleanedName.equals("road", ignoreCase = true) ||
            cleanedName.equals("unnamed road", ignoreCase = true) ||
            cleanedName.equals("street", ignoreCase = true) ||
            cleanedName.equals("way", ignoreCase = true)

        if (!isGeneric && !isNumericOnlyRef(cleanedName)) {
            val pureEn = SaudiLanguagePurifier.toPureEnglish(cleanedName)
            val pureAr = SaudiLanguagePurifier.toPureArabic(cleanedName)
            return pureEn to pureAr
        }

        val cleanedRef = rawRef.trim().ifBlank { if (isNumericOnlyRef(cleanedName)) cleanedName else "" }
        if (cleanedRef.isNotBlank()) {
            val pureEn = SaudiLanguagePurifier.toPureEnglish("Route $cleanedRef")
            val pureAr = SaudiLanguagePurifier.toPureArabic("طريق $cleanedRef")
            return pureEn to pureAr
        }

        // Return empty so buildInstruction produces crisp "Turn right" / "انعطف يميناً" (NEVER "onto Road"!)
        return "" to ""
    }

    private fun isNumericOnlyRef(text: String): Boolean {
        if (text.isBlank()) return false
        return text.all { it.isDigit() || it == '-' || it == '/' || it == ' ' }
    }

    /**
     * Collapses consecutive duplicate steps on the same road (fixes "492, 492, 492" and
     * noisy micro-steps on ramps) so the driver gets crisp, Google-Maps-grade directions.
     */
    internal fun collapseRedundantSteps(
        rawSteps: List<RouteStep>,
        destination: SaudiPlace
    ): List<RouteStep> {
        if (rawSteps.size <= 2) return rawSteps
        val collapsed = mutableListOf<RouteStep>()

        for (step in rawSteps) {
            val prev = collapsed.lastOrNull()
            // Preserve ALL actual turns (including small residential left/right/slight turns & roundabouts!)
            // Only merge duplicate straight/merge continuations on the exact same road name.
            val isTurnManeuver = step.maneuver != ManeuverType.STRAIGHT &&
                step.maneuver != ManeuverType.MERGE &&
                step.maneuver != ManeuverType.DEPART &&
                step.maneuver != ManeuverType.ARRIVE
            val isSameRoadContinue = prev != null &&
                !isTurnManeuver &&
                step.maneuver != ManeuverType.ARRIVE &&
                prev.maneuver != ManeuverType.ARRIVE &&
                step.roadNameEn.equals(prev.roadNameEn, ignoreCase = true)

            if (isSameRoadContinue && prev != null) {
                collapsed[collapsed.lastIndex] = prev.copy(
                    distanceMeters = prev.distanceMeters + step.distanceMeters,
                    durationSeconds = prev.durationSeconds + step.durationSeconds
                )
            } else {
                collapsed.add(step)
            }
        }

        if (collapsed.lastOrNull()?.maneuver != ManeuverType.ARRIVE) {
            val destEn = SaudiLanguagePurifier.toPureEnglish(destination.nameEn)
            val destAr = SaudiLanguagePurifier.toPureArabic(destination.nameAr)
            collapsed.add(
                RouteStep(
                    instructionEn = "Arrive at $destEn",
                    instructionAr = "وصلت إلى $destAr",
                    roadNameEn = destEn,
                    roadNameAr = destAr,
                    maneuver = ManeuverType.ARRIVE,
                    distanceMeters = 0.0,
                    durationSeconds = 0.0,
                    location = destination.location
                )
            )
        }
        return collapsed
    }

    private fun routeVariantLabel(mode: TransportMode, idx: Int, isAr: Boolean): String = when (mode) {
        TransportMode.WALKING -> if (isAr) {
            if (idx == 0) "أفضل مسار للمشي" else "مسار مشي بديل"
        } else {
            if (idx == 0) "Best Walking Route" else "Alternative Walk"
        }
        TransportMode.CYCLING -> if (isAr) {
            if (idx == 0) "أفضل مسار للدراجة" else "مسار دراجة بديل"
        } else {
            if (idx == 0) "Best Cycling Route" else "Alternative Bike Route"
        }
        TransportMode.BUS -> if (isAr) {
            if (idx == 0) "مسار الحافلات الرئيسي" else "مسار حافلات بديل"
        } else {
            if (idx == 0) "Main Bus Corridor" else "Alternative Bus Route"
        }
        TransportMode.TRANSIT -> if (isAr) "مترو الرياض والقطار" else "Riyadh Metro & Rail"
        TransportMode.DRIVING -> if (isAr) {
            if (idx == 0) "أسرع مسار بالسيارة" else "مسار بديل ${idx + 1}"
        } else {
            if (idx == 0) "Fastest Driving Route" else "Alternative Route ${idx + 1}"
        }
    }

    private fun mapOsrmManeuver(type: String, modifier: String): ManeuverType {
        return when (type) {
            "depart" -> ManeuverType.DEPART
            "arrive" -> ManeuverType.ARRIVE
            "roundabout", "rotary", "roundabout turn" -> ManeuverType.ROUNDABOUT
            "merge" -> ManeuverType.MERGE
            "off ramp" -> ManeuverType.EXIT_HIGHWAY
            else -> when (modifier) {
                "left" -> ManeuverType.TURN_LEFT
                "right" -> ManeuverType.TURN_RIGHT
                "slight left" -> ManeuverType.SLIGHT_LEFT
                "slight right" -> ManeuverType.SLIGHT_RIGHT
                "sharp left" -> ManeuverType.SHARP_LEFT
                "sharp right" -> ManeuverType.SHARP_RIGHT
                "uturn" -> ManeuverType.UTURN
                else -> ManeuverType.STRAIGHT
            }
        }
    }

    internal fun buildInstruction(
        maneuver: ManeuverType,
        roadEn: String,
        roadAr: String,
        destination: SaudiPlace
    ): Pair<String, String> {
        val pureRoadEn = SaudiLanguagePurifier.toPureEnglish(roadEn)
        val pureRoadAr = SaudiLanguagePurifier.toPureArabic(roadAr)
        val destEn = SaudiLanguagePurifier.toPureEnglish(destination.nameEn)
        val destAr = SaudiLanguagePurifier.toPureArabic(destination.nameAr)
        val hasRoad = pureRoadEn.isNotBlank() && pureRoadAr.isNotBlank()
        return when (maneuver) {
            ManeuverType.DEPART -> if (hasRoad) {
                "Head out on $pureRoadEn" to "انطلق عبر $pureRoadAr"
            } else {
                "Head toward $destEn" to "انطلق باتجاه $destAr"
            }
            ManeuverType.ARRIVE -> "Arrive at $destEn" to "وصلت إلى $destAr"
            ManeuverType.TURN_LEFT -> if (hasRoad) {
                "Turn left onto $pureRoadEn" to "انعطف يساراً إلى $pureRoadAr"
            } else {
                "Turn left" to "انعطف يساراً"
            }
            ManeuverType.TURN_RIGHT -> if (hasRoad) {
                "Turn right onto $pureRoadEn" to "انعطف يميناً إلى $pureRoadAr"
            } else {
                "Turn right" to "انعطف يميناً"
            }
            ManeuverType.SLIGHT_LEFT -> if (hasRoad) {
                "Keep left onto $pureRoadEn" to "الزم اليسار نحو $pureRoadAr"
            } else {
                "Keep left" to "الزم اليسار"
            }
            ManeuverType.SLIGHT_RIGHT -> if (hasRoad) {
                "Keep right onto $pureRoadEn" to "الزم اليمين نحو $pureRoadAr"
            } else {
                "Keep right" to "الزم اليمين"
            }
            ManeuverType.SHARP_LEFT -> if (hasRoad) {
                "Sharp left onto $pureRoadEn" to "انعطاف حاد يساراً إلى $pureRoadAr"
            } else {
                "Make a sharp left" to "انعطف بحدة لليسار"
            }
            ManeuverType.SHARP_RIGHT -> if (hasRoad) {
                "Sharp right onto $pureRoadEn" to "انعطاف حاد يميناً إلى $pureRoadAr"
            } else {
                "Make a sharp right" to "انعطف بحدة لليمين"
            }
            ManeuverType.UTURN -> if (hasRoad) {
                "Make a U-turn onto $pureRoadEn" to "استدر للخلف نحو $pureRoadAr"
            } else {
                "Make a U-turn" to "استدر للخلف"
            }
            ManeuverType.ROUNDABOUT -> if (hasRoad) {
                "At the roundabout, continue toward $pureRoadEn" to "عند الدوار، واصل نحو $pureRoadAr"
            } else {
                "Enter the roundabout" to "ادخل الدوار"
            }
            ManeuverType.MERGE -> if (hasRoad) {
                "Merge onto $pureRoadEn" to "اندمج في $pureRoadAr"
            } else {
                "Merge ahead" to "اندمج في المسار"
            }
            ManeuverType.EXIT_HIGHWAY -> if (hasRoad) {
                "Take the exit toward $pureRoadEn" to "اسلك المخرج نحو $pureRoadAr"
            } else {
                "Take the next exit" to "اسلك المخرج القادم"
            }
            ManeuverType.STRAIGHT -> if (hasRoad) {
                "Continue on $pureRoadEn" to "استمر على $pureRoadAr"
            } else {
                "Continue straight" to "استمر للأمام"
            }
        }
    }
}
