package com.example.engine

import android.content.Context
import com.example.data.saudi.SaudiRoadGraph
import com.example.model.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import kotlin.math.*

/**
 * Thread-safe persistent + in-memory street-corridor cache for zero-Wi-Fi GPS navigation.
 *
 * - Records every real street-following route calculated online (OSRM/FOSSGIS).
 * - When the device goes offline (or Wi-Fi drops outdoors) and the user moves left or right,
 *   [rerouteOfflineFromCachedCorridor] snaps or rejoins the cached real-street corridor via
 *   strictly orthogonal 90° local street-grid legs aligned to the neighborhood's true road
 *   orientation — NEVER slicing diagonally through houses like a chess bishop!
 * - Also provides [inferLocalStreetBearingDeg] so [SaudiRoadGraph] local fallbacks align with
 *   the real street grid angle (e.g. ~336° / -24° in North Riyadh) rather than raw North/East.
 */
object OfflineRouteCache {

    private const val MAX_CACHED_ROUTES = 40
    private const val CACHE_FILE_NAME = "offline_route_cache_v45.json"

    private val lock = Any()
    private val cachedRoutes = ArrayDeque<NavigationRoute>()
    private var cacheFile: File? = null
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    fun init(context: Context) {
        val dir = context.applicationContext.filesDir
        val file = File(dir, CACHE_FILE_NAME)
        synchronized(lock) {
            cacheFile = file
        }
        ioScope.launch {
            loadFromDisk(file)
            // Migrate any legacy offline_route_cache*.json files from earlier app versions without losing saved routes!
            val legacyFiles = dir.listFiles { _, name ->
                name.startsWith("offline_route_cache") && name.endsWith(".json") && name != CACHE_FILE_NAME
            }.orEmpty()
            var migratedAny = false
            for (legacy in legacyFiles) {
                val beforeSize = synchronized(lock) { cachedRoutes.size }
                loadFromDisk(legacy, appendOnly = true)
                val afterSize = synchronized(lock) { cachedRoutes.size }
                if (afterSize > beforeSize) migratedAny = true
            }
            if (migratedAny) {
                val snap = synchronized(lock) { cachedRoutes.toList() }
                persistToDisk(file, snap)
            }
        }
    }

    /**
     * Clears in-memory cache (primarily used by unit tests).
     */
    internal fun clearMemoryForTests() {
        synchronized(lock) {
            cachedRoutes.clear()
        }
    }

    fun recordOnlineRoutes(routes: List<NavigationRoute>) {
        val valid = routes.filter {
            it.geometry.size >= 2 &&
                (it.source == RouteSource.ONLINE_OSRM ||
                    it.source == RouteSource.SAUDI_BUS_CORRIDOR ||
                    it.source == RouteSource.RIYADH_METRO_TRANSIT)
        }
        if (valid.isEmpty()) return

        val fileSnapshot: File?
        val routesSnapshot: List<NavigationRoute>
        synchronized(lock) {
            for (route in valid) {
                cachedRoutes.removeAll { existing ->
                    existing.transportMode == route.transportMode &&
                        GeoMath.distanceMeters(existing.destination.location, route.destination.location) < 60.0 &&
                        GeoMath.distanceMeters(existing.geometry.first(), route.geometry.first()) < 60.0
                }
                cachedRoutes.addFirst(route)
            }
            while (cachedRoutes.size > MAX_CACHED_ROUTES) {
                cachedRoutes.removeLast()
            }
            fileSnapshot = cacheFile
            routesSnapshot = cachedRoutes.toList()
        }
        if (fileSnapshot != null) {
            ioScope.launch { persistToDisk(fileSnapshot, routesSnapshot) }
        }
    }

    /**
     * Estimates the dominant local street-grid orientation (folded into [0°, 90°))
     * from cached real OSM street segments within 4.5 km of [around].
     */
    fun inferLocalStreetBearingDeg(around: GeoPoint): Float? {
        val snapshot = synchronized(lock) { cachedRoutes.toList() }
        if (snapshot.isEmpty()) return null

        var sumSin4 = 0.0
        var sumCos4 = 0.0
        var totalWeight = 0.0

        for (route in snapshot) {
            val geom = route.geometry
            for (i in 0 until geom.lastIndex) {
                val a = geom[i]
                val b = geom[i + 1]
                val midLat = (a.latitude + b.latitude) * 0.5
                val midLon = (a.longitude + b.longitude) * 0.5
                val distFromQuery = GeoMath.distanceMeters(around, GeoPoint(midLat, midLon))
                if (distFromQuery > 4_500.0) continue

                val segLen = GeoMath.distanceMeters(a, b)
                if (segLen < 12.0) continue

                val bearing = GeoMath.bearingDegrees(a, b).toDouble()
                val rad4 = Math.toRadians(bearing * 4.0)
                val proximityWeight = segLen.coerceAtMost(400.0) / (1.0 + distFromQuery / 600.0)
                sumSin4 += sin(rad4) * proximityWeight
                sumCos4 += cos(rad4) * proximityWeight
                totalWeight += proximityWeight
            }
        }

        if (totalWeight < 20.0) return null
        val angleDeg = Math.toDegrees(atan2(sumSin4, sumCos4)) / 4.0
        return ((angleDeg % 90.0) + 90.0).toFloat() % 90f
    }

    /**
     * Reroutes seamlessly without Wi-Fi by slicing or orthogonally rejoining a cached real-street
     * route (or the currently active [activeRouteHint]) so drivers/walkers stay on real roads.
     */
    fun rerouteOfflineFromCachedCorridor(
        origin: GeoPoint,
        originName: String,
        destination: SaudiPlace,
        options: RouteOptions,
        activeRouteHint: NavigationRoute? = null,
        driverHeadingDeg: Float? = null,
        avoidPoint: GeoPoint? = null
    ): List<NavigationRoute>? {
        val candidates = mutableListOf<NavigationRoute>()
        if (activeRouteHint != null &&
            activeRouteHint.geometry.size >= 2 &&
            (activeRouteHint.source == RouteSource.ONLINE_OSRM || activeRouteHint.source == RouteSource.CACHED_ROUTE) &&
            GeoMath.distanceMeters(activeRouteHint.destination.location, destination.location) <= 120.0
        ) {
            // If avoiding a blocked road on the active route, do not force the driver straight back into it!
            val passesBlocked = avoidPoint != null && (GeoMath.snapToPolyline(avoidPoint, activeRouteHint.geometry)?.distanceMeters ?: Double.MAX_VALUE) < 35.0
            if (!passesBlocked) {
                candidates.add(activeRouteHint)
            }
        }

        synchronized(lock) {
            for (route in cachedRoutes) {
                if (route.id == activeRouteHint?.id) continue
                if (route.transportMode != options.transportMode &&
                    !(options.transportMode == TransportMode.DRIVING && route.transportMode == TransportMode.BUS)
                ) continue
                if (GeoMath.distanceMeters(route.destination.location, destination.location) <= 90.0) {
                    val passesBlocked = avoidPoint != null && (GeoMath.snapToPolyline(avoidPoint, route.geometry)?.distanceMeters ?: Double.MAX_VALUE) < 35.0
                    if (!passesBlocked) {
                        candidates.add(route)
                    }
                }
            }
        }
        if (candidates.isEmpty()) return null

        val bestResult = candidates.mapNotNull { candidate ->
            buildCorridorReroute(
                origin = origin,
                originName = originName,
                destination = destination,
                candidate = candidate,
                options = options,
                driverHeadingDeg = driverHeadingDeg
            )
        }.minByOrNull { it.first }

        return bestResult?.second?.let { listOf(it) }
    }

    private fun buildCorridorReroute(
        origin: GeoPoint,
        originName: String,
        destination: SaudiPlace,
        candidate: NavigationRoute,
        options: RouteOptions,
        driverHeadingDeg: Float?
    ): Pair<Double, NavigationRoute>? {
        val geom = candidate.geometry
        if (geom.size < 2) return null

        val snap = GeoMath.snapToPolylineHeadingAware(origin, geom, driverHeadingDeg) ?: return null
        if (snap.distanceMeters > 2_500.0) return null

        // If the driver is moving opposite to the cached corridor on that same road, do NOT point them backwards!
        if (snap.distanceMeters <= 38.0 && driverHeadingDeg != null && driverHeadingDeg.isFinite() && snap.segmentIndex < geom.lastIndex) {
            val segBearing = GeoMath.bearingDegrees(geom[snap.segmentIndex], geom[snap.segmentIndex + 1])
            if (abs(GeoMath.normalizeAngleDiff(segBearing, driverHeadingDeg)) > 115f) {
                return null
            }
        }

        val tailGeometry: MutableList<GeoPoint>
        val newSteps = mutableListOf<RouteStep>()
        val newGeometry = mutableListOf<GeoPoint>()
        val speedMps = offlineModeSpeedMps(options.transportMode)

        if (snap.distanceMeters <= 38.0) {
            // Case A: Still on or directly beside the cached real-street route -> slice cleanly forward
            newGeometry.add(snap.snappedPoint)
            for (i in (snap.segmentIndex + 1) until geom.size) {
                val pt = geom[i]
                if (GeoMath.distanceMeters(newGeometry.last(), pt) >= 1.5 || i == geom.lastIndex) {
                    newGeometry.add(pt)
                }
            }
            if (GeoMath.distanceMeters(newGeometry.last(), destination.location) > 2.0) {
                newGeometry.add(destination.location)
            }

            // Retain remaining real street steps ahead of the user's snapped position
            val remainingSteps = collectRemainingSteps(candidate, snap.segmentIndex, origin, destination)
            newSteps.addAll(remainingSteps)
        } else {
            // Case B: User moved left/right onto a parallel or side street -> orthogonal 90° grid rejoin
            val rejoinIdx = pickForwardRejoinIndex(geom, snap.segmentIndex, origin, destination.location, driverHeadingDeg)
            val rejoinPt = geom[rejoinIdx]

            val localGridBearing = inferLocalStreetBearingDeg(origin)
                ?: localSegmentBearingAt(geom, rejoinIdx)
                ?: SaudiRoadGraph.defaultGridBearingFor(origin)

            val connector = SaudiRoadGraph.buildOrthogonalGridPoints(
                from = origin,
                to = rejoinPt,
                gridBearingDeg = localGridBearing,
                preferredStartHeadingDeg = driverHeadingDeg
            )
            newGeometry.addAll(connector)

            tailGeometry = mutableListOf()
            for (i in (rejoinIdx + 1) until geom.size) {
                val pt = geom[i]
                if (GeoMath.distanceMeters(newGeometry.last(), pt) >= 1.5 || i == geom.lastIndex) {
                    tailGeometry.add(pt)
                }
            }
            newGeometry.addAll(tailGeometry)
            if (GeoMath.distanceMeters(newGeometry.last(), destination.location) > 2.0) {
                newGeometry.add(destination.location)
            }

            // Build crisp left/right connector steps for the orthogonal street-grid rejoin
            val connectorSteps = SaudiRoadGraph.buildStepsForOrthogonalConnector(
                connector = connector,
                speedMps = speedMps,
                rejoinRoadEn = candidate.steps.firstOrNull {
                    GeoMath.distanceMeters(it.location, rejoinPt) < 180.0
                }?.roadNameEn?.takeIf { !it.contains(",") },
                rejoinRoadAr = candidate.steps.firstOrNull {
                    GeoMath.distanceMeters(it.location, rejoinPt) < 180.0
                }?.roadNameAr?.takeIf { !it.contains(",") }
            )
            newSteps.addAll(connectorSteps)

            val remainingSteps = collectRemainingSteps(candidate, rejoinIdx, rejoinPt, destination)
            newSteps.addAll(remainingSteps)
        }

        if (newGeometry.size < 2) return null
        if (newSteps.isEmpty() || newSteps.last().maneuver != ManeuverType.ARRIVE) {
            newSteps.add(
                RouteStep(
                    instructionEn = "Arrive at ${SaudiLanguagePurifier.toPureEnglish(destination.nameEn)}",
                    instructionAr = "وصلت إلى ${SaudiLanguagePurifier.toPureArabic(destination.nameAr)}",
                    roadNameEn = SaudiLanguagePurifier.toPureEnglish(destination.nameEn),
                    roadNameAr = SaudiLanguagePurifier.toPureArabic(destination.nameAr),
                    maneuver = ManeuverType.ARRIVE,
                    distanceMeters = 0.0,
                    durationSeconds = 0.0,
                    location = destination.location
                )
            )
        }

        val totalDist = GeoMath.polylineLengthMeters(newGeometry).coerceAtLeast(30.0)
        val totalDur = (totalDist / speedMps).coerceAtLeast(30.0)
        val route = NavigationRoute(
            id = "cached_reroute_${options.transportMode.id}_${System.currentTimeMillis()}",
            originName = originName,
            destination = destination,
            geometry = newGeometry,
            steps = newSteps,
            totalDistanceMeters = totalDist,
            totalDurationSeconds = totalDur,
            transportMode = options.transportMode,
            preference = options.preference,
            source = RouteSource.CACHED_ROUTE,
            hasTolls = candidate.hasTolls,
            hasHighways = candidate.hasHighways,
            labelEn = "Offline Street Route",
            labelAr = "مسار شوارع دون إنترنت",
            trafficSpans = SaudiRoadGraph.classifyTrafficSpans(newGeometry, newSteps, emptyList())
        )
        return totalDist to route
    }

    private fun pickForwardRejoinIndex(
        geom: List<GeoPoint>,
        snapSegmentIndex: Int,
        origin: GeoPoint,
        destination: GeoPoint,
        driverHeadingDeg: Float? = null
    ): Int {
        val originToDest = GeoMath.distanceMeters(origin, destination)
        val baseIdx = (snapSegmentIndex + 1).coerceAtMost(geom.lastIndex)
        var bestIdx = baseIdx
        var accumForward = 0.0
        for (i in baseIdx until geom.lastIndex) {
            val pt = geom[i]
            val dFromOrigin = GeoMath.distanceMeters(origin, pt)
            val dToDest = GeoMath.distanceMeters(pt, destination)
            val headingOk = if (driverHeadingDeg != null && driverHeadingDeg.isFinite()) {
                val bearing = GeoMath.bearingDegrees(origin, pt)
                abs(GeoMath.normalizeAngleDiff(bearing, driverHeadingDeg)) <= 100f
            } else true
            if (headingOk && dToDest <= originToDest + 40.0 && dFromOrigin >= 45.0) {
                bestIdx = i
                break
            }
            accumForward += GeoMath.distanceMeters(pt, geom[i + 1])
            if (accumForward > 320.0) break
        }
        return bestIdx.coerceIn(0, geom.lastIndex)
    }

    private fun localSegmentBearingAt(geom: List<GeoPoint>, idx: Int): Float? {
        if (geom.size < 2) return null
        val aIdx = idx.coerceIn(0, geom.lastIndex - 1)
        val bIdx = (aIdx + 1).coerceAtMost(geom.lastIndex)
        val d = GeoMath.distanceMeters(geom[aIdx], geom[bIdx])
        if (d < 5.0) return null
        return ((GeoMath.bearingDegrees(geom[aIdx], geom[bIdx]) % 90f) + 90f) % 90f
    }

    private fun collectRemainingSteps(
        candidate: NavigationRoute,
        fromGeomIndex: Int,
        anchor: GeoPoint,
        destination: SaudiPlace
    ): List<RouteStep> {
        val geom = candidate.geometry
        val anchorDistToEnd = GeoMath.distanceMeters(anchor, destination.location)
        val kept = mutableListOf<RouteStep>()
        var passedAnchor = false

        for (step in candidate.steps) {
            if (step.maneuver == ManeuverType.ARRIVE) continue
            val stepSnap = GeoMath.snapToPolyline(step.location, geom)
            val aheadByIndex = stepSnap != null && stepSnap.segmentIndex >= fromGeomIndex
            val closerToDest = GeoMath.distanceMeters(step.location, destination.location) <= anchorDistToEnd + 25.0
            if (aheadByIndex || (passedAnchor && closerToDest)) {
                passedAnchor = true
                kept.add(step)
            }
        }
        return kept
    }

    private fun offlineModeSpeedMps(mode: TransportMode): Double = when (mode) {
        TransportMode.DRIVING -> 42.0 / 3.6
        TransportMode.WALKING -> 4.7 / 3.6
        TransportMode.CYCLING -> 15.8 / 3.6
        TransportMode.BUS -> 26.0 / 3.6
        TransportMode.TRANSIT -> 48.0 / 3.6
    }

    private fun persistToDisk(file: File, routes: List<NavigationRoute>) {
        runCatching {
            val arr = JSONArray()
            for (r in routes) {
                val obj = JSONObject()
                obj.put("id", r.id)
                obj.put("originName", r.originName)
                obj.put("mode", r.transportMode.name)
                obj.put("pref", r.preference.name)
                obj.put("totalDist", r.totalDistanceMeters)
                obj.put("totalDur", r.totalDurationSeconds)
                obj.put("hasTolls", r.hasTolls)
                obj.put("hasHighways", r.hasHighways)

                val d = r.destination
                val destObj = JSONObject()
                destObj.put("id", d.id)
                destObj.put("nameEn", d.nameEn)
                destObj.put("nameAr", d.nameAr)
                destObj.put("subtitleEn", d.subtitleEn)
                destObj.put("subtitleAr", d.subtitleAr)
                destObj.put("regionEn", d.regionEn)
                destObj.put("regionAr", d.regionAr)
                destObj.put("category", d.category.name)
                destObj.put("lat", d.location.latitude)
                destObj.put("lon", d.location.longitude)
                obj.put("dest", destObj)

                val geomArr = JSONArray()
                for (pt in r.geometry) {
                    val pair = JSONArray()
                    pair.put(pt.latitude)
                    pair.put(pt.longitude)
                    geomArr.put(pair)
                }
                obj.put("geometry", geomArr)

                val stepsArr = JSONArray()
                for (s in r.steps) {
                    val so = JSONObject()
                    so.put("en", s.instructionEn)
                    so.put("ar", s.instructionAr)
                    so.put("roadEn", s.roadNameEn)
                    so.put("roadAr", s.roadNameAr)
                    so.put("man", s.maneuver.name)
                    so.put("dist", s.distanceMeters)
                    so.put("dur", s.durationSeconds)
                    so.put("lat", s.location.latitude)
                    so.put("lon", s.location.longitude)
                    stepsArr.put(so)
                }
                obj.put("steps", stepsArr)
                arr.put(obj)
            }
            file.writeText(arr.toString())
        }
    }

    private fun loadFromDisk(file: File, appendOnly: Boolean = false) {
        if (!file.exists() || file.length() <= 2L) return
        runCatching {
            val arr = JSONArray(file.readText())
            val loaded = mutableListOf<NavigationRoute>()
            for (i in 0 until arr.length()) {
                val obj = arr.optJSONObject(i) ?: continue
                val d = obj.optJSONObject("dest") ?: continue
                val destPlace = SaudiPlace(
                    id = d.optString("id"),
                    nameEn = d.optString("nameEn"),
                    nameAr = d.optString("nameAr"),
                    subtitleEn = d.optString("subtitleEn"),
                    subtitleAr = d.optString("subtitleAr"),
                    regionEn = d.optString("regionEn"),
                    regionAr = d.optString("regionAr"),
                    category = runCatching { PlaceCategory.valueOf(d.optString("category")) }.getOrDefault(PlaceCategory.DISTRICT),
                    location = GeoPoint(d.optDouble("lat"), d.optDouble("lon"))
                )
                val geomArr = obj.optJSONArray("geometry") ?: continue
                val geom = ArrayList<GeoPoint>(geomArr.length())
                for (g in 0 until geomArr.length()) {
                    val pair = geomArr.optJSONArray(g) ?: continue
                    geom.add(GeoPoint(pair.getDouble(0), pair.getDouble(1)))
                }
                if (geom.size < 2) continue

                val stepsArr = obj.optJSONArray("steps") ?: JSONArray()
                val steps = ArrayList<RouteStep>(stepsArr.length())
                for (s in 0 until stepsArr.length()) {
                    val so = stepsArr.optJSONObject(s) ?: continue
                    steps.add(
                        RouteStep(
                            instructionEn = so.optString("en"),
                            instructionAr = so.optString("ar"),
                            roadNameEn = so.optString("roadEn"),
                            roadNameAr = so.optString("roadAr"),
                            maneuver = runCatching { ManeuverType.valueOf(so.optString("man")) }.getOrDefault(ManeuverType.STRAIGHT),
                            distanceMeters = so.optDouble("dist", 0.0),
                            durationSeconds = so.optDouble("dur", 0.0),
                            location = GeoPoint(so.optDouble("lat"), so.optDouble("lon"))
                        )
                    )
                }

                loaded.add(
                    NavigationRoute(
                        id = obj.optString("id"),
                        originName = obj.optString("originName"),
                        destination = destPlace,
                        geometry = geom,
                        steps = steps,
                        totalDistanceMeters = obj.optDouble("totalDist", GeoMath.polylineLengthMeters(geom)),
                        totalDurationSeconds = obj.optDouble("totalDur", 60.0),
                        transportMode = runCatching { TransportMode.valueOf(obj.optString("mode")) }.getOrDefault(TransportMode.DRIVING),
                        preference = runCatching { RoutePreference.valueOf(obj.optString("pref")) }.getOrDefault(RoutePreference.FASTEST),
                        source = RouteSource.CACHED_ROUTE,
                        hasTolls = obj.optBoolean("hasTolls", false),
                        hasHighways = obj.optBoolean("hasHighways", false),
                        labelEn = "Offline Street Route",
                        labelAr = "مسار شوارع دون إنترنت"
                    )
                )
            }
            if (loaded.isNotEmpty()) {
                synchronized(lock) {
                    if (!appendOnly) {
                        cachedRoutes.clear()
                    }
                    for (r in loaded) {
                        if (cachedRoutes.size >= MAX_CACHED_ROUTES) break
                        val alreadyHas = cachedRoutes.any { existing ->
                            existing.transportMode == r.transportMode &&
                                GeoMath.distanceMeters(existing.destination.location, r.destination.location) < 60.0 &&
                                GeoMath.distanceMeters(existing.geometry.first(), r.geometry.first()) < 60.0
                        }
                        if (!alreadyHas) cachedRoutes.addLast(r)
                    }
                }
            }
        }
    }
}
