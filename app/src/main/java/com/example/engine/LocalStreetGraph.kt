package com.example.engine

import android.content.Context
import com.example.data.saudi.SaudiRoadGraph
import com.example.model.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.PriorityQueue
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.*

/**
 * Persistent Local Real-Street Graph for 100% offline, street-centerline A* routing.
 *
 * - Downloads genuine OpenStreetMap navigable road ways via keyless `api.openstreetmap.org/api/0.6/map.json`
 *   in compact `0.012° x 0.012°` (~1.3 km x 1.2 km) neighborhood cells (~33 KB compacted JSON per cell).
 * - Also ingests real street segments from every online OSRM / Valhalla route calculated by the user.
 * - When offline (no Wi-Fi / no cellular), snaps origin & destination to real street centerlines and
 *   runs A* routing along actual road intersections — NEVER cutting diagonally across house roofs!
 */
object LocalStreetGraph {

    data class StreetWay(
        val highway: String,
        val nameAr: String,
        val nameEn: String,
        val oneWay: Boolean,
        val points: List<GeoPoint>
    )

    private const val CACHE_FILE_NAME = "local_street_graph_v5.json"
    private const val CELL_SIZE_DEG = 0.012
    private const val MAX_CACHED_CELLS = 40
    private const val NODE_QUANT_LAT = 15_000.0 // ~6.6 m weld tolerance
    private const val NODE_QUANT_LON = 15_000.0
    private const val MAX_SNAP_METERS = 260.0

    private val navigableHighways = setOf(
        "motorway", "trunk", "primary", "secondary", "tertiary",
        "unclassified", "residential", "service", "living_street",
        "motorway_link", "trunk_link", "primary_link", "secondary_link", "tertiary_link", "road"
    )

    private val lock = Any()
    private val cells = LinkedHashMap<String, List<StreetWay>>()
    private val routeIngestedWays = ArrayDeque<StreetWay>()
    private val attemptedCells = ConcurrentHashMap.newKeySet<String>()
    private var cacheFile: File? = null

    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(1))
    private val client = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(9, TimeUnit.SECONDS)
        .build()

    // Cached flattened graph index rebuilt lazily only when ways mutate
    @Volatile
    private var graphVersion = 0
    @Volatile
    private var builtVersion = -1
    private var cachedGraph: RoadGraphIndex? = null

    private data class GraphEdge(
        val toNodeId: Long,
        val lengthMeters: Double,
        val highway: String,
        val nameAr: String,
        val nameEn: String,
        val isReverseOneWay: Boolean
    )

    private data class SnapCandidate(
        val way: StreetWay,
        val segIndex: Int,
        val snappedPoint: GeoPoint,
        val distanceMeters: Double,
        val nodeA: Long,
        val nodeB: Long,
        val distToA: Double,
        val distToB: Double
    )

    private class RoadGraphIndex(
        val nodeCoords: HashMap<Long, GeoPoint>,
        val adj: HashMap<Long, MutableList<GraphEdge>>,
        val allWays: List<StreetWay>
    )

    fun init(context: Context) {
        val file = File(context.applicationContext.filesDir, CACHE_FILE_NAME)
        synchronized(lock) {
            cacheFile = file
        }
        ioScope.launch { loadFromDisk(file) }
    }

    internal fun clearForTests() {
        synchronized(lock) {
            cells.clear()
            routeIngestedWays.clear()
            attemptedCells.clear()
            graphVersion++
            builtVersion = -1
            cachedGraph = null
        }
    }

    internal fun ingestWaysForTests(cellKey: String, ways: List<StreetWay>) {
        synchronized(lock) {
            cells[cellKey] = ways
            graphVersion++
        }
    }

    /**
     * Asynchronously downloads real OSM navigable street ways around [center] once per 1.3km cell
     * while online, keeping Wi-Fi completely unobstructed (single-concurrency background IO).
     */
    fun warmAreaAround(center: GeoPoint, isOnline: Boolean) {
        if (!isOnline || !GeoMath.isInsideSaudiArabia(center)) return
        val cLat = floor(center.latitude / CELL_SIZE_DEG).toInt()
        val cLon = floor(center.longitude / CELL_SIZE_DEG).toInt()
        val centerKey = "${cLat}_${cLon}"
        synchronized(lock) {
            if (cells.containsKey(centerKey) && attemptedCells.contains(centerKey)) {
                // Center cell already cached — lazily warm one missing cardinal neighbor if budget allows
                val neighbors = listOf(
                    (cLat + 1) to cLon,
                    (cLat - 1) to cLon,
                    cLat to (cLon + 1),
                    cLat to (cLon - 1)
                )
                val nextMissing = neighbors.firstOrNull { (nl, ng) ->
                    val k = "${nl}_${ng}"
                    !cells.containsKey(k) && !attemptedCells.contains(k)
                } ?: return
                enqueueCellFetch(nextMissing.first, nextMissing.second)
                return
            }
        }
        enqueueCellFetch(cLat, cLon)
    }

    /**
     * Pre-warms real OSM street cells every ~1.2 km along an active route (up to 10 cells)
     * so when Wi-Fi/cellular drops mid-trip, offline rerouting stays strictly on real streets!
     */
    fun warmAlongRoute(geometry: List<GeoPoint>, isOnline: Boolean) {
        if (!isOnline || geometry.size < 2) return
        val seenCells = HashSet<String>()
        var distAccum = 1_200.0
        for (i in geometry.indices) {
            if (i > 0) {
                distAccum += GeoMath.distanceMeters(geometry[i - 1], geometry[i])
            }
            if (distAccum < 1_200.0 && i != geometry.lastIndex) continue
            distAccum = 0.0
            val pt = geometry[i]
            val key = "${floor(pt.latitude / CELL_SIZE_DEG).toInt()}_${floor(pt.longitude / CELL_SIZE_DEG).toInt()}"
            if (seenCells.add(key)) {
                warmAreaAround(pt, isOnline = true)
                if (seenCells.size >= 10) break
            }
        }
    }

    private fun enqueueCellFetch(cellLat: Int, cellLon: Int) {
        val key = "${cellLat}_${cellLon}"
        if (!attemptedCells.add(key)) return
        ioScope.launch {
            val minLat = cellLat * CELL_SIZE_DEG
            val maxLat = (cellLat + 1) * CELL_SIZE_DEG
            val minLon = cellLon * CELL_SIZE_DEG
            val maxLon = (cellLon + 1) * CELL_SIZE_DEG
            val ways = runCatching { fetchOsmCellWays(minLon, minLat, maxLon, maxLat) }.getOrNull()
            if (ways.isNullOrEmpty()) {
                attemptedCells.remove(key)
                return@launch
            }
            val fileSnap: File?
            val cellsSnap: Map<String, List<StreetWay>>
            val routeWaysSnap: List<StreetWay>
            synchronized(lock) {
                cells[key] = ways
                while (cells.size > MAX_CACHED_CELLS) {
                    val oldest = cells.keys.firstOrNull() ?: break
                    cells.remove(oldest)
                }
                graphVersion++
                fileSnap = cacheFile
                cellsSnap = LinkedHashMap(cells)
                routeWaysSnap = routeIngestedWays.toList()
            }
            if (fileSnap != null) {
                persistToDisk(fileSnap, cellsSnap, routeWaysSnap)
            }
        }
    }

    private fun fetchOsmCellWays(
        minLon: Double,
        minLat: Double,
        maxLon: Double,
        maxLat: Double
    ): List<StreetWay> {
        val url = String.format(
            java.util.Locale.US,
            "https://api.openstreetmap.org/api/0.6/map.json?bbox=%.5f,%.5f,%.5f,%.5f",
            minLon, minLat, maxLon, maxLat
        )
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "SaudiGPS/6.0.0 (Android; https://github.com/albrhe1466-dotcom/Saudi-GPS)")
            .header("Accept", "application/json")
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string() ?: return emptyList()
            val root = JSONObject(body)
            val elements = root.optJSONArray("elements") ?: return emptyList()
            val nodeMap = HashMap<Long, GeoPoint>(elements.length())
            for (i in 0 until elements.length()) {
                val el = elements.optJSONObject(i) ?: continue
                if (el.optString("type") == "node") {
                    val id = el.optLong("id", -1L)
                    val lat = el.optDouble("lat", Double.NaN)
                    val lon = el.optDouble("lon", Double.NaN)
                    if (id >= 0L && lat.isFinite() && lon.isFinite()) {
                        nodeMap[id] = GeoPoint(lat, lon)
                    }
                }
            }
            val result = mutableListOf<StreetWay>()
            for (i in 0 until elements.length()) {
                val el = elements.optJSONObject(i) ?: continue
                if (el.optString("type") != "way") continue
                val tags = el.optJSONObject("tags") ?: continue
                val hw = tags.optString("highway").lowercase()
                if (hw !in navigableHighways) continue
                val nds = el.optJSONArray("nodes") ?: continue
                val pts = ArrayList<GeoPoint>(nds.length())
                for (n in 0 until nds.length()) {
                    nodeMap[nds.optLong(n, -1L)]?.let { pts.add(it) }
                }
                if (pts.size < 2) continue
                val rawAr = tags.optString("name:ar").ifBlank { tags.optString("name") }
                val rawEn = tags.optString("name:en").ifBlank { tags.optString("name") }
                val oneWayTag = tags.optString("oneway").lowercase()
                result.add(
                    StreetWay(
                        highway = hw,
                        nameAr = rawAr,
                        nameEn = rawEn,
                        oneWay = oneWayTag == "yes" || oneWayTag == "1" || oneWayTag == "true",
                        points = pts
                    )
                )
            }
            return result
        }
    }

    /**
     * Ingests real street-following segments from any online OSRM/Valhalla route so offline
     * routing continuously grows smarter along every road the user travels.
     */
    fun ingestOnlineRoute(route: NavigationRoute) {
        if (route.geometry.size < 2) return
        if (route.source != RouteSource.ONLINE_OSRM && route.source != RouteSource.SAUDI_BUS_CORRIDOR) return

        val pts = route.geometry
        // Map step names onto nearest polyline indices
        val stepAnchors = route.steps
            .filter { it.maneuver != ManeuverType.ARRIVE }
            .mapNotNull { step ->
                val snap = GeoMath.snapToPolyline(step.location, pts) ?: return@mapNotNull null
                Triple(snap.segmentIndex, step.roadNameAr, step.roadNameEn)
            }
            .sortedBy { it.first }

        val chunked = mutableListOf<StreetWay>()
        if (stepAnchors.isEmpty()) {
            chunked.add(StreetWay("tertiary", "الشارع المحلي", "Local Street", false, pts))
        } else {
            for (i in stepAnchors.indices) {
                val startIdx = stepAnchors[i].first.coerceIn(0, pts.lastIndex - 1)
                val endIdx = if (i < stepAnchors.lastIndex) {
                    (stepAnchors[i + 1].first + 1).coerceIn(startIdx + 1, pts.lastIndex)
                } else {
                    pts.lastIndex
                }
                val slice = pts.subList(startIdx, endIdx + 1)
                if (slice.size >= 2) {
                    chunked.add(
                        StreetWay(
                            highway = if (route.hasHighways) "secondary" else "residential",
                            nameAr = stepAnchors[i].second,
                            nameEn = stepAnchors[i].third,
                            oneWay = false,
                            points = slice.toList()
                        )
                    )
                }
            }
        }
        if (chunked.isEmpty()) return

        val fileSnap: File?
        val cellsSnap: Map<String, List<StreetWay>>
        val routeWaysSnap: List<StreetWay>
        synchronized(lock) {
            for (w in chunked) {
                routeIngestedWays.addFirst(w)
            }
            while (routeIngestedWays.size > 160) {
                routeIngestedWays.removeLast()
            }
            graphVersion++
            fileSnap = cacheFile
            cellsSnap = LinkedHashMap(cells)
            routeWaysSnap = routeIngestedWays.toList()
        }
        if (fileSnap != null) {
            ioScope.launch { persistToDisk(fileSnap, cellsSnap, routeWaysSnap) }
        }
    }

    /**
     * Snaps a raw GPS position onto the nearest cached real OSM street centerline (respecting
     * vehicle travel heading when moving) so the navigation arrow stays locked onto actual roads
     * even during off-route transitions or offline driving — never drifting over buildings.
     */
    fun snapToNearestRoadPoint(
        point: GeoPoint,
        headingDeg: Float? = null,
        maxMeters: Double = 32.0
    ): GeoPoint? {
        val index = getOrBuildIndex() ?: return null
        if (index.allWays.isEmpty()) return null
        val useHeading = headingDeg != null && headingDeg.isFinite()
        var bestScore = Double.MAX_VALUE
        var bestPoint: GeoPoint? = null

        for (way in index.allWays) {
            val pts = way.points
            if (pts.size < 2) continue
            for (i in 0 until pts.lastIndex) {
                val a = pts[i]
                val b = pts[i + 1]
                val minLat = min(a.latitude, b.latitude) - 0.0005
                val maxLat = max(a.latitude, b.latitude) + 0.0005
                if (point.latitude !in minLat..maxLat) continue
                val minLon = min(a.longitude, b.longitude) - 0.0005
                val maxLon = max(a.longitude, b.longitude) + 0.0005
                if (point.longitude !in minLon..maxLon) continue

                val snapped = GeoMath.snapToPolyline(point, listOf(a, b)) ?: continue
                if (snapped.distanceMeters > maxMeters) continue

                var score = snapped.distanceMeters
                if (useHeading) {
                    val segBearing = GeoMath.bearingDegrees(a, b)
                    val fwdDiff = abs(GeoMath.normalizeAngleDiff(segBearing, headingDeg))
                    val revDiff = if (way.oneWay) fwdDiff else abs(GeoMath.normalizeAngleDiff((segBearing + 180f) % 360f, headingDeg))
                    val bestAngle = min(fwdDiff, revDiff)
                    if (bestAngle > 65f) score += 20.0
                }
                if (score < bestScore) {
                    bestScore = score
                    bestPoint = snapped.snappedPoint
                }
            }
        }
        return bestPoint
    }

    /**
     * Runs A* search over cached real OSM street centerlines & intersections.
     * Returns null when either endpoint is outside the cached real-street network (> 260m)
     * or no connected path exists.
     */
    fun computeOfflineStreetRoute(
        origin: GeoPoint,
        originName: String,
        destination: SaudiPlace,
        options: RouteOptions,
        driverHeadingDeg: Float? = null,
        avoidPoint: GeoPoint? = null
    ): NavigationRoute? {
        val index = getOrBuildIndex() ?: return null
        if (index.allWays.isEmpty()) return null

        val originSnap = snapToNearestWay(origin, index.allWays) ?: return null
        val destSnap = snapToNearestWay(destination.location, index.allWays) ?: return null

        val virtualStartId = -1L
        val virtualEndId = -2L

        // Same way segment fast path (straight down one real street, zero roof-cutting!)
        val rawPathEdges: List<PathHop> = if (
            avoidPoint == null &&
            originSnap.way === destSnap.way &&
            originSnap.segIndex == destSnap.segIndex
        ) {
            listOf(
                PathHop(
                    from = originSnap.snappedPoint,
                    to = destSnap.snappedPoint,
                    highway = originSnap.way.highway,
                    nameAr = originSnap.way.nameAr,
                    nameEn = originSnap.way.nameEn
                )
            )
        } else {
            runAStarOnIndex(
                index = index,
                originSnap = originSnap,
                destSnap = destSnap,
                virtualStartId = virtualStartId,
                virtualEndId = virtualEndId,
                options = options,
                driverHeadingDeg = driverHeadingDeg,
                avoidPoint = avoidPoint
            ) ?: return null
        }

        if (rawPathEdges.isEmpty()) return null

        val geometry = mutableListOf<GeoPoint>()
        // Include tiny curb connector ONLY when <= 16m from street centerline (never cut across houses!)
        if (originSnap.distanceMeters <= 16.0 && GeoMath.distanceMeters(origin, originSnap.snappedPoint) >= 2.0) {
            geometry.add(origin)
        }
        geometry.add(rawPathEdges.first().from)
        for (hop in rawPathEdges) {
            if (GeoMath.distanceMeters(geometry.last(), hop.to) >= 1.0) {
                geometry.add(hop.to)
            }
        }
        if (destSnap.distanceMeters <= 16.0 && GeoMath.distanceMeters(geometry.last(), destination.location) >= 2.0) {
            geometry.add(destination.location)
        }
        if (geometry.size < 2) return null

        val steps = buildStepsFromHops(rawPathEdges, destination, options.transportMode)
        val totalDist = GeoMath.polylineLengthMeters(geometry).coerceAtLeast(25.0)
        val totalDur = steps.sumOf { it.durationSeconds }.takeIf { it > 15.0 }
            ?: (totalDist / speedForHighway("residential", options.transportMode))
        val hasHighways = rawPathEdges.any { it.highway.startsWith("motorway") || it.highway.startsWith("trunk") }

        return NavigationRoute(
            id = "local_osm_${options.transportMode.id}_${System.currentTimeMillis()}",
            originName = originName,
            destination = destination,
            geometry = geometry,
            steps = steps,
            totalDistanceMeters = totalDist,
            totalDurationSeconds = totalDur,
            transportMode = options.transportMode,
            preference = options.preference,
            source = RouteSource.CACHED_ROUTE,
            hasTolls = false,
            hasHighways = hasHighways,
            labelEn = "Offline Real-Street Route",
            labelAr = "مسار شوارع حقيقية دون إنترنت",
            trafficSpans = SaudiRoadGraph.classifyTrafficSpans(geometry, steps, emptyList())
        )
    }

    private data class PathHop(
        val from: GeoPoint,
        val to: GeoPoint,
        val highway: String,
        val nameAr: String,
        val nameEn: String
    )

    private fun runAStarOnIndex(
        index: RoadGraphIndex,
        originSnap: SnapCandidate,
        destSnap: SnapCandidate,
        virtualStartId: Long,
        virtualEndId: Long,
        options: RouteOptions,
        driverHeadingDeg: Float?,
        avoidPoint: GeoPoint? = null
    ): List<PathHop>? {
        val goalPt = destSnap.snappedPoint
        val maxSpeedMps = when (options.transportMode) {
            TransportMode.DRIVING -> 33.0
            TransportMode.WALKING -> 1.4
            TransportMode.CYCLING -> 4.8
            TransportMode.BUS -> 14.0
            TransportMode.TRANSIT -> 16.0
        }

        // Virtual extra adjacency strictly for this query (zero mutation to shared index)
        val extraAdj = HashMap<Long, MutableList<GraphEdge>>()
        val extraCoords = HashMap<Long, GeoPoint>()
        extraCoords[virtualStartId] = originSnap.snappedPoint
        extraCoords[virtualEndId] = destSnap.snappedPoint

        fun addExtra(from: Long, to: Long, dist: Double, way: StreetWay, reverseOneWay: Boolean) {
            extraAdj.getOrPut(from) { mutableListOf() }.add(
                GraphEdge(to, dist.coerceAtLeast(1.0), way.highway, way.nameAr, way.nameEn, reverseOneWay)
            )
        }

        // Connect virtual start to both endpoints of origin street segment
        addExtra(virtualStartId, originSnap.nodeA, originSnap.distToA, originSnap.way, originSnap.way.oneWay)
        addExtra(virtualStartId, originSnap.nodeB, originSnap.distToB, originSnap.way, false)

        // Connect both endpoints of destination street segment to virtual end
        addExtra(destSnap.nodeA, virtualEndId, destSnap.distToA, destSnap.way, false)
        addExtra(destSnap.nodeB, virtualEndId, destSnap.distToB, destSnap.way, destSnap.way.oneWay)

        fun coordOf(id: Long): GeoPoint? = extraCoords[id] ?: index.nodeCoords[id]

        data class AStarEntry(val nodeId: Long, val gCost: Double, val fCost: Double)
        val gScore = HashMap<Long, Double>()
        val parent = HashMap<Long, Pair<Long, GraphEdge>>()
        val pq = PriorityQueue<AStarEntry>(compareBy { it.fCost })

        gScore[virtualStartId] = 0.0
        val initH = GeoMath.distanceMeters(originSnap.snappedPoint, goalPt) / maxSpeedMps
        pq.add(AStarEntry(virtualStartId, 0.0, initH))

        var expansions = 0
        val maxExpansions = 14_000
        var found = false

        while (pq.isNotEmpty() && expansions < maxExpansions) {
            val cur = pq.poll() ?: break
            expansions++
            if (cur.nodeId == virtualEndId) {
                found = true
                break
            }
            if (cur.gCost > (gScore[cur.nodeId] ?: Double.MAX_VALUE) + 1e-6) continue

            val baseNeighbors = index.adj[cur.nodeId].orEmpty()
            val extraNeighbors = extraAdj[cur.nodeId].orEmpty()
            val totalNeighbors = baseNeighbors.size + extraNeighbors.size
            val curPt = coordOf(cur.nodeId)
            val prevNodeId = parent[cur.nodeId]?.first
            val prevPt = if (prevNodeId != null) coordOf(prevNodeId) else null
            val incomingBearing = if (prevPt != null && curPt != null) {
                GeoMath.bearingDegrees(prevPt, curPt)
            } else null

            for (idx in 0 until totalNeighbors) {
                val edge = if (idx < baseNeighbors.size) baseNeighbors[idx] else extraNeighbors[idx - baseNeighbors.size]
                // Strictly forbid routing vehicles the wrong way down one-way streets!
                if (edge.isReverseOneWay && options.transportMode != TransportMode.WALKING) {
                    continue
                }
                val nextPt = coordOf(edge.toNodeId) ?: continue
                val speedMps = speedForHighway(edge.highway, options.transportMode)
                var cost = if (options.preference == RoutePreference.SHORTEST) {
                    edge.lengthMeters
                } else {
                    edge.lengthMeters / speedMps
                }
                if (options.avoidHighways && (edge.highway.startsWith("motorway") || edge.highway.startsWith("trunk"))) {
                    cost *= 3.0
                }
                if (avoidPoint != null && GeoMath.distanceMeters(nextPt, avoidPoint) < 65.0) {
                    cost += 2_500.0 // Strongly avoid blocked road / previous failed segment
                }
                // Strongly avoid dangerous mid-street sharp turns & U-turn reversals for vehicles!
                if (options.transportMode == TransportMode.DRIVING || options.transportMode == TransportMode.BUS) {
                    if (incomingBearing != null && curPt != null) {
                        val outBearing = GeoMath.bearingDegrees(curPt, nextPt)
                        val turnAbs = abs(GeoMath.normalizeAngleDiff(outBearing, incomingBearing))
                        when {
                            turnAbs > 152f -> cost += 600.0 // Avoid illegal mid-street U-turn reversals
                            turnAbs > 125f -> cost += 220.0 // Avoid dangerous hairpin sharp turns
                            turnAbs > 95f -> cost += 12.0   // Prefer smooth arterial flow over zig-zags
                        }
                    }
                    // Strong initial heading alignment so we never route into oncoming lanes
                    if (cur.nodeId == virtualStartId && driverHeadingDeg != null) {
                        val b = GeoMath.bearingDegrees(originSnap.snappedPoint, nextPt)
                        val diff = abs(GeoMath.normalizeAngleDiff(b, driverHeadingDeg))
                        if (diff > 110f) cost += 140.0
                    }
                }

                val tentative = cur.gCost + cost
                if (tentative < (gScore[edge.toNodeId] ?: Double.MAX_VALUE)) {
                    gScore[edge.toNodeId] = tentative
                    parent[edge.toNodeId] = cur.nodeId to edge
                    val hDist = GeoMath.distanceMeters(nextPt, goalPt)
                    val hCost = if (options.preference == RoutePreference.SHORTEST) hDist else hDist / maxSpeedMps
                    pq.add(AStarEntry(edge.toNodeId, tentative, tentative + hCost))
                }
            }
        }

        if (!found) return null
        val hops = mutableListOf<PathHop>()
        var node = virtualEndId
        while (node != virtualStartId) {
            val (prevNode, edge) = parent[node] ?: break
            val fromPt = coordOf(prevNode) ?: break
            val toPt = coordOf(node) ?: break
            hops.add(PathHop(fromPt, toPt, edge.highway, edge.nameAr, edge.nameEn))
            node = prevNode
        }
        return hops.reversed()
    }

    private fun buildStepsFromHops(
        hops: List<PathHop>,
        destination: SaudiPlace,
        mode: TransportMode
    ): List<RouteStep> {
        if (hops.isEmpty()) return emptyList()
        val steps = mutableListOf<RouteStep>()

        var runStart = hops.first().from
        var runAr = cleanStreetAr(hops.first().nameAr)
        var runEn = cleanStreetEn(hops.first().nameEn)
        var runHw = hops.first().highway
        var runDist = 0.0
        var runDur = 0.0
        var runPrevBearing: Float? = null
        var runStartBearing = GeoMath.bearingDegrees(hops.first().from, hops.first().to)

        fun flushRun(isFirst: Boolean) {
            val maneuver = if (isFirst) {
                ManeuverType.DEPART
            } else {
                val diff = GeoMath.normalizeAngleDiff(runStartBearing, runPrevBearing ?: runStartBearing)
                when {
                    abs(diff) < 24f -> ManeuverType.STRAIGHT
                    diff in 24f..55f -> ManeuverType.SLIGHT_RIGHT
                    diff in 55f..145f -> ManeuverType.TURN_RIGHT
                    diff > 145f -> ManeuverType.SHARP_RIGHT
                    diff in -55f..-24f -> ManeuverType.SLIGHT_LEFT
                    diff in -145f..-55f -> ManeuverType.TURN_LEFT
                    else -> ManeuverType.SHARP_LEFT
                }
            }
            val (enPrefix, arPrefix) = when (maneuver) {
                ManeuverType.DEPART -> "Head along" to "انطلق عبر"
                ManeuverType.STRAIGHT -> "Continue on" to "استمر على"
                ManeuverType.SLIGHT_RIGHT -> "Keep right onto" to "الزم اليمين نحو"
                ManeuverType.TURN_RIGHT -> "Turn right onto" to "انعطف يميناً إلى"
                ManeuverType.SHARP_RIGHT -> "Sharp right onto" to "انعطف يميناً بحدة إلى"
                ManeuverType.SLIGHT_LEFT -> "Keep left onto" to "الزم اليسار نحو"
                ManeuverType.TURN_LEFT -> "Turn left onto" to "انعطف يساراً إلى"
                ManeuverType.SHARP_LEFT -> "Sharp left onto" to "انعطف يساراً بحدة إلى"
                else -> "Continue on" to "استمر على"
            }
            steps.add(
                RouteStep(
                    instructionEn = "$enPrefix $runEn",
                    instructionAr = "$arPrefix $runAr",
                    roadNameEn = runEn,
                    roadNameAr = runAr,
                    maneuver = maneuver,
                    distanceMeters = runDist,
                    durationSeconds = runDur.coerceAtLeast(3.0),
                    location = runStart
                )
            )
        }

        for (i in hops.indices) {
            val h = hops[i]
            val hAr = cleanStreetAr(h.nameAr)
            val hEn = cleanStreetEn(h.nameEn)
            val segLen = GeoMath.distanceMeters(h.from, h.to)
            val segDur = segLen / speedForHighway(h.highway, mode)
            val b = GeoMath.bearingDegrees(h.from, h.to)
            val turnAbs = if (i == 0) 0f else abs(GeoMath.normalizeAngleDiff(b, GeoMath.bearingDegrees(hops[i - 1].from, hops[i - 1].to)))
            val sameStreet = (hAr == runAr && hEn == runEn) && turnAbs < 38f

            if (i > 0 && !sameStreet) {
                flushRun(isFirst = steps.isEmpty())
                runPrevBearing = GeoMath.bearingDegrees(hops[i - 1].from, hops[i - 1].to)
                runStart = h.from
                runAr = hAr
                runEn = hEn
                runHw = h.highway
                runDist = segLen
                runDur = segDur
                runStartBearing = b
            } else {
                runDist += segLen
                runDur += segDur
            }
        }
        flushRun(isFirst = steps.isEmpty())

        val destEn = SaudiLanguagePurifier.toPureEnglish(destination.nameEn)
        val destAr = SaudiLanguagePurifier.toPureArabic(destination.nameAr)
        steps.add(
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
        return steps
    }

    private fun cleanStreetAr(raw: String): String =
        SaudiLanguagePurifier.toPureArabic(raw).ifBlank { "الشارع المحلي" }

    private fun cleanStreetEn(raw: String): String =
        SaudiLanguagePurifier.toPureEnglish(raw).ifBlank { "Local Street" }

    private fun snapToNearestWay(point: GeoPoint, ways: List<StreetWay>): SnapCandidate? {
        var best: SnapCandidate? = null
        var bestDist = MAX_SNAP_METERS
        for (way in ways) {
            val pts = way.points
            if (pts.size < 2) continue
            for (i in 0 until pts.lastIndex) {
                val a = pts[i]
                val b = pts[i + 1]
                // Fast lat/lon bounding box cull (~0.003 deg ≈ 330 m)
                val minLat = min(a.latitude, b.latitude) - 0.003
                val maxLat = max(a.latitude, b.latitude) + 0.003
                if (point.latitude !in minLat..maxLat) continue
                val minLon = min(a.longitude, b.longitude) - 0.003
                val maxLon = max(a.longitude, b.longitude) + 0.003
                if (point.longitude !in minLon..maxLon) continue

                val snapped = GeoMath.snapToPolyline(point, listOf(a, b)) ?: continue
                if (snapped.distanceMeters < bestDist) {
                    bestDist = snapped.distanceMeters
                    best = SnapCandidate(
                        way = way,
                        segIndex = i,
                        snappedPoint = snapped.snappedPoint,
                        distanceMeters = snapped.distanceMeters,
                        nodeA = nodeKey(a),
                        nodeB = nodeKey(b),
                        distToA = GeoMath.distanceMeters(snapped.snappedPoint, a),
                        distToB = GeoMath.distanceMeters(snapped.snappedPoint, b)
                    )
                }
            }
        }
        return best
    }

    private fun getOrBuildIndex(): RoadGraphIndex? {
        val currentVersion = graphVersion
        if (builtVersion == currentVersion && cachedGraph != null) return cachedGraph
        val allWays: List<StreetWay>
        synchronized(lock) {
            val list = ArrayList<StreetWay>(cells.values.sumOf { it.size } + routeIngestedWays.size)
            for (wList in cells.values) list.addAll(wList)
            list.addAll(routeIngestedWays)
            allWays = list
        }
        if (allWays.isEmpty()) return null

        val nodeCoords = HashMap<Long, GeoPoint>(allWays.size * 4)
        val adj = HashMap<Long, MutableList<GraphEdge>>(allWays.size * 4)

        for (way in allWays) {
            val pts = way.points
            for (i in 0 until pts.lastIndex) {
                val a = pts[i]
                val b = pts[i + 1]
                val idA = nodeKey(a)
                val idB = nodeKey(b)
                if (idA == idB) continue
                nodeCoords.putIfAbsent(idA, a)
                nodeCoords.putIfAbsent(idB, b)
                val len = GeoMath.distanceMeters(a, b).coerceAtLeast(1.0)
                adj.getOrPut(idA) { mutableListOf() }.add(
                    GraphEdge(idB, len, way.highway, way.nameAr, way.nameEn, isReverseOneWay = false)
                )
                adj.getOrPut(idB) { mutableListOf() }.add(
                    GraphEdge(idA, len, way.highway, way.nameAr, way.nameEn, isReverseOneWay = way.oneWay)
                )
            }
        }
        val built = RoadGraphIndex(nodeCoords, adj, allWays)
        cachedGraph = built
        builtVersion = currentVersion
        return built
    }

    private fun nodeKey(pt: GeoPoint): Long {
        val qLat = (pt.latitude * NODE_QUANT_LAT).roundToLong()
        val qLon = (pt.longitude * NODE_QUANT_LON).roundToLong()
        return (qLat shl 32) xor (qLon and 0xFFFFFFFFL)
    }

    private fun speedForHighway(highway: String, mode: TransportMode): Double {
        if (mode == TransportMode.WALKING) return 4.7 / 3.6
        if (mode == TransportMode.CYCLING) return 15.8 / 3.6
        val baseKmh = when (highway) {
            "motorway" -> 110.0
            "trunk" -> 95.0
            "motorway_link", "trunk_link" -> 60.0
            "primary" -> 78.0
            "secondary" -> 62.0
            "tertiary", "primary_link", "secondary_link", "tertiary_link" -> 46.0
            "unclassified", "residential" -> 32.0
            "living_street", "service" -> 22.0
            else -> 36.0
        }
        val modeKmh = if (mode == TransportMode.BUS) baseKmh.coerceAtMost(50.0) * 0.78 else baseKmh
        return (modeKmh / 3.6).coerceAtLeast(1.2)
    }

    private fun persistToDisk(
        file: File,
        cellsSnap: Map<String, List<StreetWay>>,
        routeWaysSnap: List<StreetWay>
    ) {
        runCatching {
            val root = JSONObject()
            val cellsObj = JSONObject()
            for ((key, ways) in cellsSnap) {
                cellsObj.put(key, encodeWays(ways))
            }
            root.put("cells", cellsObj)
            root.put("routes", encodeWays(routeWaysSnap))
            file.writeText(root.toString())
        }
    }

    private fun encodeWays(ways: List<StreetWay>): JSONArray {
        val arr = JSONArray()
        for (w in ways) {
            val ptsArr = JSONArray()
            for (pt in w.points) {
                ptsArr.put(JSONArray().put(pt.latitude).put(pt.longitude))
            }
            arr.put(
                JSONObject()
                    .put("h", w.highway)
                    .put("a", w.nameAr)
                    .put("e", w.nameEn)
                    .put("o", if (w.oneWay) 1 else 0)
                    .put("p", ptsArr)
            )
        }
        return arr
    }

    private fun loadFromDisk(file: File) {
        if (!file.exists() || file.length() <= 2L) return
        runCatching {
            val root = JSONObject(file.readText())
            val cellsObj = root.optJSONObject("cells")
            val loadedCells = LinkedHashMap<String, List<StreetWay>>()
            if (cellsObj != null) {
                val keys = cellsObj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val ways = decodeWays(cellsObj.optJSONArray(k))
                    if (ways.isNotEmpty()) loadedCells[k] = ways
                }
            }
            val loadedRoutes = decodeWays(root.optJSONArray("routes"))
            synchronized(lock) {
                cells.clear()
                cells.putAll(loadedCells)
                attemptedCells.addAll(loadedCells.keys)
                routeIngestedWays.clear()
                loadedRoutes.forEach { routeIngestedWays.addLast(it) }
                graphVersion++
            }
        }
    }

    private fun decodeWays(arr: JSONArray?): List<StreetWay> {
        if (arr == null) return emptyList()
        val out = ArrayList<StreetWay>(arr.length())
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            val ptsArr = o.optJSONArray("p") ?: continue
            val pts = ArrayList<GeoPoint>(ptsArr.length())
            for (p in 0 until ptsArr.length()) {
                val pair = ptsArr.optJSONArray(p) ?: continue
                val lat = pair.optDouble(0, Double.NaN)
                val lon = pair.optDouble(1, Double.NaN)
                if (lat.isFinite() && lon.isFinite()) pts.add(GeoPoint(lat, lon))
            }
            if (pts.size < 2) continue
            out.add(
                StreetWay(
                    highway = o.optString("h", "residential"),
                    nameAr = o.optString("a"),
                    nameEn = o.optString("e"),
                    oneWay = o.optInt("o", 0) == 1,
                    points = pts
                )
            )
        }
        return out
    }
}
