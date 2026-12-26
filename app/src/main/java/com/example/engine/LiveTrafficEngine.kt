package com.example.engine

import android.content.Context
import com.example.data.saudi.SaudiAtlasData
import com.example.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.floor

/**
 * Keyless Live Roadworks, Severe Crash, Closure, Speed Limit & Real Saudi Camera Engine (v7.5.1).
 *
 * - ZERO API keys required, ZERO fabricated traffic congestion, 100% offline-ready!
 * - Offline: 520+ bundled Saudi highway, street, and local service-road (`الفرعي`) cameras +
 *   disk-cached live OSM cameras & posted `maxspeed` road signs + Room community crash reports +
 *   live GPS traffic probe updates.
 * - Online: dynamically scans the ENTIRE route corridor (up to 350+ km e.g. Riyadh–Al Qassim Hwy 65)
 *   via OpenStreetMap Overpass (`lz4.overpass-api.de`, `overpass-api.de`, `overpass.kumi.systems`)
 *   for real speed radars, street/al-far'i traffic cameras, red-light signal cameras, real posted
 *   `maxspeed` signs (`5..140 km/h`), active roadworks, hazards & closures, OSM open incident notes,
 *   PLUS optional real-time TomTom Traffic Incidents v5 when `TOMTOM_API_KEY` is configured in `.env`.
 */
class LiveTrafficEngine {

    @Volatile
    private var appContext: Context? = null
    private val cacheLock = Any()

    private val cachedLiveCameras = CopyOnWriteArrayList<SaudiSpeedCamera>()
    private val cachedLiveReports = CopyOnWriteArrayList<CommunityReport>()
    private val cachedSegments = CopyOnWriteArrayList<TrafficSegment>()
    private val fetchedCells = ConcurrentHashMap<String, Long>()

    private val _liveSpeedCameras = MutableStateFlow<List<SaudiSpeedCamera>>(emptyList())
    val liveSpeedCameras: StateFlow<List<SaudiSpeedCamera>> = _liveSpeedCameras.asStateFlow()

    private val _liveRoadReports = MutableStateFlow<List<CommunityReport>>(emptyList())
    val liveRoadReports: StateFlow<List<CommunityReport>> = _liveRoadReports.asStateFlow()

    private val _liveSegments = MutableStateFlow<List<TrafficSegment>>(emptyList())
    val liveSegments: StateFlow<List<TrafficSegment>> = _liveSegments.asStateFlow()

    /**
     * Binds application context so live-discovered OSM cameras & posted road speed signs are
     * persisted to disk and stay available 100% offline on future trips without internet!
     */
    fun bindContext(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        SaudiSpeedLimitEngine.ensureLoadedFromDisk(ctx)
        loadCachedCamerasFromDisk(ctx)
    }

    private fun loadCachedCamerasFromDisk(ctx: Context) {
        synchronized(cacheLock) {
            runCatching {
                val file = File(ctx.filesDir, LIVE_CAMERAS_CACHE_FILE)
                if (!file.exists()) return@runCatching
                val arr = JSONArray(file.readText(Charsets.UTF_8))
                val existingIds = cachedLiveCameras.map { it.id }.toHashSet()
                var added = false
                for (i in 0 until arr.length()) {
                    val o = arr.optJSONObject(i) ?: continue
                    val id = o.optString("id")
                    val lat = o.optDouble("lat", Double.NaN)
                    val lon = o.optDouble("lon", Double.NaN)
                    if (id.isBlank() || id in existingIds || !lat.isFinite() || !lon.isFinite()) continue
                    val kind = runCatching { SpeedCameraKind.valueOf(o.optString("kind")) }
                        .getOrDefault(SpeedCameraKind.SPEED_RADAR)
                    val dir = if (o.has("dir")) o.optDouble("dir", Double.NaN).takeIf { it.isFinite() }?.toFloat() else null
                    cachedLiveCameras.add(
                        SaudiSpeedCamera(
                            id = id,
                            roadAr = o.optString("ar").ifBlank { "طريق رئيسي" },
                            roadEn = o.optString("en").ifBlank { "Main Road" },
                            speedLimitKmh = o.optInt("lim", 0),
                            location = GeoPoint(lat, lon),
                            directionDeg = dir,
                            kind = kind
                        )
                    )
                    existingIds.add(id)
                    added = true
                }
                if (added) _liveSpeedCameras.value = cachedLiveCameras.toList()
            }
        }
    }

    private fun saveCachedCamerasToDisk() {
        val ctx = appContext ?: return
        synchronized(cacheLock) {
            runCatching {
                val arr = JSONArray()
                for (cam in cachedLiveCameras.takeLast(800)) {
                    arr.put(
                        JSONObject().apply {
                            put("id", cam.id)
                            put("ar", cam.roadAr)
                            put("en", cam.roadEn)
                            put("lim", cam.speedLimitKmh)
                            put("lat", cam.location.latitude)
                            put("lon", cam.location.longitude)
                            if (cam.directionDeg != null) put("dir", cam.directionDeg.toDouble())
                            put("kind", cam.kind.name)
                        }
                    )
                }
                val tmp = File(ctx.filesDir, "$LIVE_CAMERAS_CACHE_FILE.tmp")
                val target = File(ctx.filesDir, LIVE_CAMERAS_CACHE_FILE)
                tmp.writeText(arr.toString(), Charsets.UTF_8)
                if (!tmp.renameTo(target)) {
                    target.writeText(arr.toString(), Charsets.UTF_8)
                    tmp.delete()
                }
            }
        }
    }

    fun allKnownSpeedCameras(): List<SaudiSpeedCamera> {
        val base = SaudiAtlasData.knownSpeedCameras
        val live = cachedLiveCameras
        if (live.isEmpty()) return base
        val merged = ArrayList<SaudiSpeedCamera>(base.size + live.size)
        merged.addAll(base)
        for (cam in live) {
            val isDuplicate = base.any {
                it.kind == cam.kind && GeoMath.distanceMeters(it.location, cam.location) < 70.0
            }
            if (!isDuplicate) merged.add(cam)
        }
        return merged
    }

    suspend fun fetchLiveTrafficAround(
        center: GeoPoint,
        isOnline: Boolean
    ): TrafficStatus {
        if (isOnline) {
            refreshRouteCorridorHazards(center, isOnline = true)
        }
        val activeSegments = cachedSegments.toList()
        if (activeSegments.isNotEmpty() && isOnline) {
            return TrafficStatus.Available(
                providerName = "OpenStreetMap Live Roadworks & Corridor Traffic",
                segments = activeSegments,
                lastUpdatedMillis = System.currentTimeMillis()
            )
        }
        return TrafficStatus.Unavailable(
            reasonEn = if (isOnline) {
                "Showing full-route Blue/Yellow/Red traffic, live Saher cameras & community road reports."
            } else {
                "Offline mode — showing full-route Saudi traffic profile, bundled Saher cameras & saved alerts."
            },
            reasonAr = if (isOnline) {
                "يتم عرض حركة المرور على كامل المسار (أزرق/أصفر/أحمر) وكاميرات ساهر والبلاغات الحية."
            } else {
                "وضع عدم الاتصال — يتم عرض حركة المرور على كامل المسار وكاميرات ساهر المحفوظة والبلاغات."
            }
        )
    }

    /**
     * Scans the ENTIRE route corridor from start to destination (sampling checkpoints every ~10 km,
     * up to 4 unique Overpass cells) so roadworks, lane closures, and speed cameras miles ahead
     * show immediately when navigation starts or when the user zooms out to inspect the road.
     */
    suspend fun refreshFullRouteCorridor(
        geometry: List<GeoPoint>,
        isOnline: Boolean
    ): List<CommunityReport> {
        if (geometry.isEmpty()) return cachedLiveReports.toList()
        if (!isOnline) return cachedLiveReports.toList()

        // Dynamically space checkpoints across the FULL route length (covers 330+ km Riyadh–Qassim Hwy 65!)
        var totalLengthMeters = 0.0
        for (i in 1 until geometry.size) {
            totalLengthMeters += GeoMath.distanceMeters(geometry[i - 1], geometry[i])
        }
        val dynamicSpacing = maxOf(7_500.0, totalLengthMeters / 15.0)
        val checkpoints = sampleCorridorCheckpoints(geometry, spacingMeters = dynamicSpacing, maxCells = 16)
        for (pt in checkpoints) {
            refreshRouteCorridorHazards(pt, isOnline = true)
        }
        val now = System.currentTimeMillis()
        cachedLiveReports.removeAll { it.isExpired(now) }
        val active = cachedLiveReports.toList()
        _liveRoadReports.value = active
        return active
    }

    internal fun sampleCorridorCheckpoints(
        geometry: List<GeoPoint>,
        spacingMeters: Double = 10_500.0,
        maxCells: Int = 4
    ): List<GeoPoint> {
        if (geometry.isEmpty()) return emptyList()
        val chosen = mutableListOf<GeoPoint>()
        val seenCells = HashSet<String>()

        fun tryAdd(pt: GeoPoint) {
            if (chosen.size >= maxCells) return
            val key = "${floor(pt.latitude / 0.08).toInt()}_${floor(pt.longitude / 0.08).toInt()}"
            if (seenCells.add(key)) {
                chosen.add(pt)
            }
        }

        tryAdd(geometry.first())
        var accum = 0.0
        for (i in 1 until geometry.size) {
            accum += GeoMath.distanceMeters(geometry[i - 1], geometry[i])
            if (accum >= spacingMeters) {
                tryAdd(geometry[i])
                accum = 0.0
                if (chosen.size >= maxCells - 1) break
            }
        }
        if (geometry.size > 1) {
            tryAdd(geometry.last())
        }
        return chosen
    }

    /**
     * Fetches real OpenStreetMap speed cameras, street & local service-road (`الفرعي`) traffic cameras,
     * posted `maxspeed` road signs (`5..140 km/h`), active roadworks, closures, hazards, open OSM
     * incident notes, and optional real-time TomTom highway crashes around [center].
     */
    suspend fun refreshRouteCorridorHazards(
        center: GeoPoint,
        isOnline: Boolean
    ) {
        if (!isOnline) return
        val cellLat = floor(center.latitude / 0.08).toInt()
        val cellLon = floor(center.longitude / 0.08).toInt()
        val cellKey = "${cellLat}_${cellLon}"
        val now = System.currentTimeMillis()
        val lastFetch = fetchedCells[cellKey]
        if (lastFetch != null && now - lastFetch < CELL_TTL_MS) return
        fetchedCells[cellKey] = now

        withContext(Dispatchers.IO) {
            val delta = 0.085
            val south = center.latitude - delta
            val west = center.longitude - delta
            val north = center.latitude + delta
            val east = center.longitude + delta
            val query = "[out:json][timeout:10];(" +
                "node[\"highway\"=\"speed_camera\"]($south,$west,$north,$east);" +
                "node[\"enforcement\"~\"^(maxspeed|traffic_signals|seatbelt|mobile_phone|phone|safe_distance|overtaking|lane|distance|average_speed|violation)$\"]($south,$west,$north,$east);" +
                "relation[\"type\"=\"enforcement\"][\"enforcement\"~\"^(maxspeed|traffic_signals|seatbelt|mobile_phone|phone|safe_distance|overtaking|lane|distance|average_speed|violation)$\"]($south,$west,$north,$east);" +
                "node[\"highway\"=\"traffic_signals\"][\"camera\"=\"yes\"]($south,$west,$north,$east);" +
                "node[\"highway\"=\"traffic_signals\"][\"red_light_camera\"=\"yes\"]($south,$west,$north,$east);" +
                "node[\"man_made\"=\"surveillance\"][\"surveillance:zone\"=\"traffic\"]($south,$west,$north,$east);" +
                "node[\"man_made\"=\"surveillance\"][\"operator\"~\"Saher|ساهر|المرور|Traffic|MOI\",i]($south,$west,$north,$east);" +
                "way[\"highway\"~\"^(motorway|trunk|primary|secondary|tertiary|service|residential|motorway_link|trunk_link|primary_link)$\"][\"maxspeed\"]($south,$west,$north,$east);" +
                "way[\"highway\"=\"construction\"][\"construction\"~\"^(motorway|trunk|primary|secondary|tertiary|motorway_link|trunk_link|primary_link)$\"]($south,$west,$north,$east);" +
                "way[\"access\"=\"no\"][\"highway\"~\"^(motorway|trunk|primary|secondary)$\"]($south,$west,$north,$east);" +
                "node[\"barrier\"~\"^(jersey_barrier|roadblock)$\"][\"access\"=\"no\"]($south,$west,$north,$east);" +
                "node[\"hazard\"]($south,$west,$north,$east);" +
                ");out center 320;"
            val encoded = runCatching { URLEncoder.encode(query, "UTF-8") }.getOrNull() ?: return@withContext

            val endpoints = listOf(
                "https://lz4.overpass-api.de/api/interpreter?data=$encoded",
                "https://overpass-api.de/api/interpreter?data=$encoded",
                "https://overpass.kumi.systems/api/interpreter?data=$encoded"
            )
            for (urlStr in endpoints) {
                val body = fetchHttpJson(urlStr, timeoutMs = 7_500) ?: continue
                if (parseOverpassHazards(body, now)) break
            }
            // Scan recent (<= 72h) live OpenStreetMap open notes for real accidents/crashes/closures
            fetchOpenOsmIncidentNotes(south, west, north, east, now)
            // Optional real-time TomTom Traffic Incidents v5 (fires automatically if TOMTOM_API_KEY is set in .env)
            fetchTomTomLiveIncidentsIfConfigured(south, west, north, east, now)
        }
    }

    private fun fetchHttpJson(urlStr: String, timeoutMs: Int = 6_000): String? = runCatching {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", "SaudiGPS/7.5.1 (Android Navigation)")
        }
        try {
            if (conn.responseCode in 200..299) {
                conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            } else {
                null
            }
        } finally {
            conn.disconnect()
        }
    }.getOrNull()

    private fun resolveOptionalTomTomKey(): String? = runCatching {
        val cls = Class.forName("com.example.BuildConfig")
        val field = cls.getField("TOMTOM_API_KEY")
        (field.get(null) as? String)?.trim()?.takeIf { it.isNotBlank() && !it.startsWith("YOUR_") }
    }.getOrNull()

    /**
     * Optional real-time TomTom Traffic Incidents v5 integration (when `TOMTOM_API_KEY` is provided in `.env`).
     * Pulls live severe crashes, road closures, and jam alerts across Saudi highways (e.g. Riyadh–Qassim Hwy 65).
     */
    private fun fetchTomTomLiveIncidentsIfConfigured(
        south: Double,
        west: Double,
        north: Double,
        east: Double,
        nowMs: Long
    ) {
        val apiKey = resolveOptionalTomTomKey() ?: return
        val bbox = String.format(Locale.US, "%.5f,%.5f,%.5f,%.5f", west, south, east, north)
        val urlStr = "https://api.tomtom.com/traffic/services/5/incidentDetails" +
            "?bbox=$bbox&fields={incidents{type,geometry{type,coordinates},properties{id,iconCategory,magnitudeOfDelay,events{description},from,to}}}" +
            "&language=ar-SA&key=$apiKey"
        val body = fetchHttpJson(urlStr, timeoutMs = 6_000) ?: return
        runCatching {
            val incidents = JSONObject(body).optJSONArray("incidents") ?: return@runCatching
            val newReports = mutableListOf<CommunityReport>()
            val newSegments = mutableListOf<TrafficSegment>()
            for (i in 0 until incidents.length()) {
                val inc = incidents.optJSONObject(i) ?: continue
                val props = inc.optJSONObject("properties") ?: continue
                val geom = inc.optJSONObject("geometry") ?: continue
                val coords = geom.optJSONArray("coordinates") ?: continue
                val geomType = geom.optString("type")
                val firstPair = if (geomType == "LineString") coords.optJSONArray(0) else coords
                if (firstPair == null || firstPair.length() < 2) continue
                val lon = firstPair.optDouble(0, Double.NaN)
                val lat = firstPair.optDouble(1, Double.NaN)
                if (!lat.isFinite() || !lon.isFinite()) continue
                val iconCat = props.optInt("iconCategory", 0)
                val mappedType = when (iconCat) {
                    1 -> HazardType.CRASH          // TomTom Accident
                    6 -> HazardType.SLOWDOWN       // TomTom Jam
                    7, 8 -> HazardType.LANE_CLOSURE // TomTom Lane / Road Closed
                    9 -> HazardType.CONSTRUCTION   // TomTom Road Works
                    else -> continue
                }
                val fromRoad = props.optString("from").trim()
                val evDesc = props.optJSONArray("events")?.optJSONObject(0)?.optString("description").orEmpty().trim()
                val label = fromRoad.ifBlank { mappedType.labelAr }
                val stableId = 5_000_000L + (props.optString("id").hashCode().toLong() and 0x7FFFFFFFL) % 999_999L
                newReports.add(
                    CommunityReport(
                        id = stableId,
                        type = mappedType,
                        latitude = lat,
                        longitude = lon,
                        roadLabel = label,
                        note = evDesc.ifBlank { label },
                        createdAtMillis = nowMs,
                        expiresAtMillis = nowMs + 45L * 60_000L
                    )
                )
            }
            mergeNewReportsAndSegments(newReports, newSegments, nowMs)
        }
    }

    private fun fetchOpenOsmIncidentNotes(
        south: Double,
        west: Double,
        north: Double,
        east: Double,
        nowMs: Long
    ) {
        val urlStr = String.format(
            Locale.US,
            "https://api.openstreetmap.org/api/0.6/notes.json?bbox=%.5f,%.5f,%.5f,%.5f&closed=0&limit=25",
            west, south, east, north
        )
        val body = fetchHttpJson(urlStr, timeoutMs = 5_000) ?: return
        runCatching {
            val features = JSONObject(body).optJSONArray("features") ?: return@runCatching
            val newReports = mutableListOf<CommunityReport>()
            val newSegments = mutableListOf<TrafficSegment>()
            val cutoffMs = nowMs - NOTE_MAX_AGE_MS

            for (i in 0 until features.length()) {
                val feat = features.optJSONObject(i) ?: continue
                val coords = feat.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
                if (coords.length() < 2) continue
                val lon = coords.optDouble(0, Double.NaN)
                val lat = coords.optDouble(1, Double.NaN)
                if (!lat.isFinite() || !lon.isFinite()) continue
                val pt = GeoPoint(lat, lon)
                if (!GeoMath.isInsideSaudiArabia(pt)) continue

                val props = feat.optJSONObject("properties") ?: continue
                val noteId = props.optLong("id", i.toLong())
                val comments = props.optJSONArray("comments")
                var latestDateStr = props.optString("date_created")
                val textBuf = StringBuilder()
                if (comments != null) {
                    for (cIdx in 0 until comments.length()) {
                        val c = comments.optJSONObject(cIdx) ?: continue
                        val cText = c.optString("text").trim()
                        if (cText.isNotBlank()) textBuf.append(cText).append(' ')
                        val cDate = c.optString("date")
                        if (cDate.isNotBlank()) latestDateStr = cDate
                    }
                }
                val noteMs = parseOsmNoteTimestampMs(latestDateStr) ?: continue
                if (noteMs < cutoffMs) continue

                val noteText = textBuf.toString().trim()
                val hazardType = classifyLiveIncidentText(noteText) ?: continue
                val ttlMs = when (hazardType) {
                    HazardType.CRASH -> 90L * 60_000L
                    HazardType.LANE_CLOSURE -> 180L * 60_000L
                    HazardType.CONSTRUCTION -> 12L * 60L * 60_000L
                    else -> 60L * 60_000L
                }
                newReports.add(
                    CommunityReport(
                        id = 6_000_000L + (noteId % 999_999L),
                        type = hazardType,
                        latitude = lat,
                        longitude = lon,
                        roadLabel = if (hazardType == HazardType.CRASH) "حادث مروري حي" else hazardType.labelAr,
                        note = noteText.take(80),
                        createdAtMillis = noteMs,
                        expiresAtMillis = maxOf(nowMs + 20L * 60_000L, noteMs + ttlMs)
                    )
                )
            }
            mergeNewReportsAndSegments(newReports, newSegments, nowMs)
        }
    }

    private fun parseOsmNoteTimestampMs(raw: String): Long? {
        val cleaned = raw.trim().removeSuffix("UTC").trim()
        if (cleaned.isBlank()) return null
        return runCatching {
            val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
                timeZone = TimeZone.getTimeZone("UTC")
            }
            fmt.parse(cleaned)?.time
        }.getOrNull()
    }

    private fun parseOverpassHazards(jsonText: String, nowMs: Long): Boolean = runCatching {
        val root = JSONObject(jsonText)
        val elements = root.optJSONArray("elements") ?: return false
        val newCameras = mutableListOf<SaudiSpeedCamera>()
        val newSpeedSegments = mutableListOf<SaudiSpeedLimitEngine.OsmSpeedSegment>()
        val newReports = mutableListOf<CommunityReport>()
        val newSegments = mutableListOf<TrafficSegment>()

        for (i in 0 until elements.length()) {
            val el = elements.optJSONObject(i) ?: continue
            val osmId = el.optLong("id", i.toLong())
            val elType = el.optString("type")
            val tags = el.optJSONObject("tags") ?: continue
            val lat = if (el.has("lat")) el.optDouble("lat") else el.optJSONObject("center")?.optDouble("lat") ?: continue
            val lon = if (el.has("lon")) el.optDouble("lon") else el.optJSONObject("center")?.optDouble("lon") ?: continue
            if (!lat.isFinite() || !lon.isFinite()) continue

            val pt = GeoPoint(lat, lon)
            val rawNameAr = tags.optString("name:ar").ifBlank { tags.optString("name") }.trim()
            val rawNameEn = tags.optString("name:en").ifBlank { tags.optString("name") }.trim()
            val hasRealRoadName = rawNameAr.isNotBlank() || rawNameEn.isNotBlank()
            val roadAr = rawNameAr.ifBlank { rawNameEn }.ifBlank { "طريق رئيسي" }
            val roadEn = rawNameEn.ifBlank { rawNameAr }.ifBlank { "Main Road" }
            val highway = tags.optString("highway")
            val constructionTag = tags.optString("construction")
            val enforcement = tags.optString("enforcement")
            val barrier = tags.optString("barrier")
            val access = tags.optString("access")
            val manMade = tags.optString("man_made")
            val survZone = tags.optString("surveillance:zone")
            val operatorTag = tags.optString("operator")
            val hasSignalCamera = highway == "traffic_signals" &&
                (tags.optString("camera").equals("yes", true) || tags.optString("red_light_camera").equals("yes", true))
            val isOfficialTrafficCam = manMade == "surveillance" && (
                survZone.equals("traffic", true) ||
                    SAUDI_TRAFFIC_OPERATOR_KEYWORDS.any { operatorTag.lowercase(Locale.US).contains(it) }
                )

            // Record real posted Saudi OSM `maxspeed` road signs (5..140 km/h) for online + offline speedometer sign!
            if (elType == "way" && highway.isNotBlank() && tags.has("maxspeed")) {
                SaudiSpeedLimitEngine.parseOsmMaxSpeed(tags.optString("maxspeed"))?.let { parsedLim ->
                    newSpeedSegments.add(
                        SaudiSpeedLimitEngine.OsmSpeedSegment(
                            id = "way_$osmId",
                            location = pt,
                            limitKmh = parsedLim,
                            roadNameEn = rawNameEn,
                            roadNameAr = rawNameAr
                        )
                    )
                }
            }

            val isEnforcementRel = elType == "relation" && tags.optString("type") == "enforcement"
            val descMeta = "$roadEn $roadAr ${tags.optString("description")} $operatorTag"
            val cameraKind = when {
                hasSignalCamera -> SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA
                isOfficialTrafficCam -> classifyEnforcementCamera(
                    highway = "speed_camera",
                    enforcement = enforcement.ifBlank { "violation" },
                    isEnforcementRel = false,
                    nameAndDesc = descMeta
                ) ?: SpeedCameraKind.RECKLESS_VIOLATION_CAMERA
                else -> classifyEnforcementCamera(
                    highway = highway,
                    enforcement = enforcement,
                    isEnforcementRel = isEnforcementRel,
                    nameAndDesc = descMeta
                )
            }

            if (cameraKind != null) {
                val isSpeed = cameraKind == SpeedCameraKind.SPEED_RADAR
                val isSignalCam = cameraKind == SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA
                val valid = when {
                    hasSignalCamera || isOfficialTrafficCam -> true
                    cameraKind == SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA -> isValidTrafficSignalCamera(
                        enforcement = enforcement,
                        manMade = manMade,
                        surveillance = tags.optString("surveillance").ifBlank { tags.optString("surveillance:type") },
                        cameraType = tags.optString("camera:type"),
                        access = access,
                        nameAndDesc = descMeta
                    )
                    cameraKind == SpeedCameraKind.SPEED_RADAR -> isValidHighwaySpeedRadar(
                        highway = highway,
                        enforcement = enforcement,
                        manMade = manMade,
                        surveillance = tags.optString("surveillance").ifBlank { tags.optString("surveillance:type") },
                        cameraType = tags.optString("camera:type"),
                        access = access,
                        maxSpeedRaw = tags.optString("maxspeed"),
                        nameAndDesc = descMeta
                    )
                    else -> isValidSmartEnforcementCamera(
                        manMade = manMade,
                        surveillance = tags.optString("surveillance").ifBlank { tags.optString("surveillance:type") },
                        cameraType = tags.optString("camera:type"),
                        access = access,
                        nameAndDesc = descMeta
                    )
                }
                if (!valid) continue

                val maxSpeed = if (!isSpeed || isSignalCam) {
                    0
                } else {
                    SaudiSpeedLimitEngine.parseOsmMaxSpeed(tags.optString("maxspeed"))
                        ?.coerceIn(50, 140) ?: 100
                }
                val dirDeg = parseCameraDirectionDeg(tags.optString("direction"))
                newCameras.add(
                    SaudiSpeedCamera(
                        id = "osm_cam_$osmId",
                        roadAr = roadAr,
                        roadEn = roadEn,
                        speedLimitKmh = maxSpeed,
                        location = pt,
                        directionDeg = dirDeg,
                        kind = cameraKind
                    )
                )
            } else if (highway == "construction") {
                if (!isValidActiveRoadConstruction(constructionTag, rawNameAr, rawNameEn)) continue
                newReports.add(
                    CommunityReport(
                        id = 9_000_000L + (osmId % 999_999L),
                        type = HazardType.CONSTRUCTION,
                        latitude = lat,
                        longitude = lon,
                        note = roadEn,
                        roadLabel = roadAr,
                        createdAtMillis = nowMs,
                        expiresAtMillis = nowMs + 45L * 60_000L
                    )
                )
            } else if (hasRealRoadName && (
                (barrier in setOf("jersey_barrier", "roadblock") && access == "no") ||
                    (access == "no" && highway in setOf("motorway", "trunk", "primary", "secondary"))
                )
            ) {
                newReports.add(
                    CommunityReport(
                        id = 8_000_000L + (osmId % 999_999L),
                        type = HazardType.LANE_CLOSURE,
                        latitude = lat,
                        longitude = lon,
                        note = roadEn,
                        roadLabel = roadAr,
                        createdAtMillis = nowMs,
                        expiresAtMillis = nowMs + 45L * 60_000L
                    )
                )
            } else if (tags.has("hazard")) {
                val hazVal = tags.optString("hazard").lowercase()
                if (hazVal !in setOf("animal", "animal_crossing", "camel", "cattle", "wildlife")) {
                    val desc = "$hazVal ${tags.optString("description")} $roadEn $roadAr"
                    val mapped = classifyLiveIncidentText(desc) ?: HazardType.SLOWDOWN
                    newReports.add(
                        CommunityReport(
                            id = 7_000_000L + (osmId % 999_999L),
                            type = mapped,
                            latitude = lat,
                            longitude = lon,
                            note = roadEn,
                            roadLabel = roadAr,
                            createdAtMillis = nowMs,
                            expiresAtMillis = nowMs + 45L * 60_000L
                        )
                    )
                }
            }
        }

        if (newSpeedSegments.isNotEmpty()) {
            SaudiSpeedLimitEngine.recordOsmSpeedSegments(newSpeedSegments, appContext)
        }
        if (newCameras.isNotEmpty()) {
            val existingIds = cachedLiveCameras.map { it.id }.toHashSet()
            var added = false
            for (cam in newCameras) {
                if (cam.id !in existingIds) {
                    cachedLiveCameras.add(cam)
                    existingIds.add(cam.id)
                    added = true
                }
            }
            if (added) {
                _liveSpeedCameras.value = cachedLiveCameras.toList()
                saveCachedCamerasToDisk()
            }
        }
        mergeNewReportsAndSegments(newReports, newSegments, nowMs)
        true
    }.getOrDefault(false)

    private fun mergeNewReportsAndSegments(
        newReports: List<CommunityReport>,
        newSegments: List<TrafficSegment>,
        nowMs: Long
    ) {
        if (newReports.isNotEmpty()) {
            val existingIds = cachedLiveReports.map { it.id }.toSet()
            cachedLiveReports.removeAll { it.isExpired(nowMs) }
            newReports.filterNot { it.id in existingIds }.forEach { cachedLiveReports.add(it) }
            _liveRoadReports.value = cachedLiveReports.toList()
        }
        if (newSegments.isNotEmpty()) {
            val existingSegIds = cachedSegments.map { it.id }.toSet()
            newSegments.filterNot { it.id in existingSegIds }.forEach { cachedSegments.add(it) }
            _liveSegments.value = cachedSegments.toList()
        }
    }

    companion object {
        private const val CELL_TTL_MS = 10L * 60_000L
        private const val NOTE_MAX_AGE_MS = 72L * 60L * 60_000L
        private const val LIVE_CAMERAS_CACHE_FILE = "saudi_live_cameras_v751.json"

        private val SAUDI_TRAFFIC_OPERATOR_KEYWORDS = listOf(
            "saher", "ساهر", "المرور", "traffic", "moi", "gdt", "الداخلية"
        )

        private val SURVEILLANCE_OR_HOME_KEYWORDS = listOf(
            "cctv", "security", "surveillance", "private", "home", "house", "villa",
            "compound", "gate", "parking", "garage", "school", "shop", "store", "alley",
            "residential", "مراقبة", "أمنية", "أمن", "منزل", "بيت", "فيلا", "بوابة",
            "موقف", "حراسة", "كاميرا مراقبة", "خاص"
        )

        /**
         * Parses OSM `direction` tags (numeric degrees like "50" or cardinals like "NE")
         * while ignoring ambiguous values like "forward", "backward", or "both".
         */
        fun parseCameraDirectionDeg(raw: String): Float? {
            val cleaned = raw.trim().uppercase(Locale.US)
            if (cleaned.isEmpty()) return null
            cleaned.toFloatOrNull()?.let { deg ->
                if (!deg.isFinite()) return null
                return ((deg % 360f) + 360f) % 360f
            }
            return when (cleaned) {
                "N" -> 0f
                "NNE" -> 22.5f
                "NE" -> 45f
                "ENE" -> 67.5f
                "E" -> 90f
                "ESE" -> 112.5f
                "SE" -> 135f
                "SSE" -> 157.5f
                "S" -> 180f
                "SSW" -> 202.5f
                "SW" -> 225f
                "WSW" -> 247.5f
                "W" -> 270f
                "WNW" -> 292.5f
                "NW" -> 315f
                "NNW" -> 337.5f
                else -> null
            }
        }

        /**
         * Classifies live OpenStreetMap note/hazard text (English & Arabic) into actionable road alerts.
         */
        fun classifyLiveIncidentText(text: String): HazardType? {
            val low = text.lowercase(Locale.US)
            return when {
                listOf(
                    "crash", "accident", "collision", "overturned", "pileup", "wreck",
                    "ambulance", "injury", "fatal", "severe crash",
                    "حادث", "تصادم", "انقلاب", "اصطدام", "إسعاف", "اسعاف", "إصابات", "اصابات", "مروع"
                ).any { low.contains(it) } -> HazardType.CRASH
                listOf(
                    "road closed", "lane closed", "closure", "blocked", "roadblock", "detour",
                    "مغلق", "إغلاق", "اغلاق", "مسار مغلق", "طريق مغلق", "تحويلة"
                ).any { low.contains(it) } -> HazardType.LANE_CLOSURE
                listOf(
                    "construction", "roadworks", "road work", "excavation",
                    "حفريات", "أعمال طرق", "اعمال طرق", "صيانة طريق"
                ).any { low.contains(it) } -> HazardType.CONSTRUCTION
                listOf(
                    "heavy traffic", "traffic jam", "gridlock",
                    "ازدحام شديد", "زحام شديد", "توقف السير"
                ).any { low.contains(it) } -> HazardType.SLOWDOWN
                else -> null
            }
        }

        private val MAJOR_CONSTRUCTION_ROAD_CLASSES = setOf(
            "motorway", "trunk", "primary", "secondary", "tertiary",
            "motorway_link", "trunk_link", "primary_link"
        )

        private val SIGNAL_CAMERA_KEYWORDS = listOf(
            "red light", "red-light", "traffic signal", "traffic_signal", "stopline", "stop line",
            "إشارة", "اشارة", "قطع إشارة", "قطع اشارة"
        )

        private val SEATBELT_PHONE_KEYWORDS = listOf(
            "seatbelt", "seat belt", "seat_belt", "mobile", "phone", "handheld",
            "حزام", "جوال", "هاتف", "الحزام والجوال"
        )

        private val RECKLESS_VIOLATION_KEYWORDS = listOf(
            "reckless", "overtaking", "safe_distance", "tailgating", "shoulder", "lane violation",
            "مخالفات", "تهور", "مسار الطوارئ", "كتف الطريق", "عدم ترك مسافة", "تجاوز خاطئ"
        )

        /**
         * Rejects unnamed desert plots, side-building construction, and residential/service alleys.
         * Only named active major-road construction zones may produce a roadworks warning.
         */
        fun isValidActiveRoadConstruction(
            constructionTag: String,
            nameAr: String,
            nameEn: String
        ): Boolean {
            val cls = constructionTag.lowercase(Locale.US).trim()
            if (cls !in MAJOR_CONSTRUCTION_ROAD_CLASSES) return false
            return nameAr.isNotBlank() || nameEn.isNotBlank()
        }

        /**
         * Classifies Saudi highway, street, and local service-road (`الفرعي`) enforcement cameras
         * across all 4 distinct categories:
         * - [SpeedCameraKind.SPEED_RADAR]: Speeding / average-speed radars
         * - [SpeedCameraKind.SEATBELT_PHONE_CAMERA]: Seatbelt & mobile phone usage cameras
         * - [SpeedCameraKind.RECKLESS_VIOLATION_CAMERA]: Reckless driving / lane / safe-distance violation cameras
         * - [SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA]: Red-light / traffic signal cameras
         */
        fun classifyEnforcementCamera(
            highway: String,
            enforcement: String,
            isEnforcementRel: Boolean = false,
            nameAndDesc: String = ""
        ): SpeedCameraKind? {
            val hw = highway.lowercase(Locale.US).trim()
            val enf = enforcement.lowercase(Locale.US).trim()
            val text = nameAndDesc.lowercase(Locale.US)
            if (enf == "not_stopping") return null
            if (enf in setOf("seatbelt", "mobile_phone", "phone")) {
                return SpeedCameraKind.SEATBELT_PHONE_CAMERA
            }
            if (enf in setOf("safe_distance", "overtaking", "lane", "distance", "violation")) {
                return SpeedCameraKind.RECKLESS_VIOLATION_CAMERA
            }
            if (enf == "traffic_signals") return SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA
            if (isEnforcementRel && enf !in setOf("maxspeed", "average_speed")) return null
            if (hw == "speed_camera" || enf == "maxspeed" || enf == "average_speed") {
                return when {
                    SEATBELT_PHONE_KEYWORDS.any { text.contains(it) } -> SpeedCameraKind.SEATBELT_PHONE_CAMERA
                    RECKLESS_VIOLATION_KEYWORDS.any { text.contains(it) } -> SpeedCameraKind.RECKLESS_VIOLATION_CAMERA
                    SIGNAL_CAMERA_KEYWORDS.any { text.contains(it) } -> SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA
                    else -> SpeedCameraKind.SPEED_RADAR
                }
            }
            return null
        }

        fun isValidSmartEnforcementCamera(
            manMade: String = "",
            surveillance: String = "",
            cameraType: String = "",
            access: String = "",
            nameAndDesc: String = ""
        ): Boolean {
            val mm = manMade.lowercase(Locale.US).trim()
            val surv = surveillance.lowercase(Locale.US).trim()
            val cam = cameraType.lowercase(Locale.US).trim()
            val acc = access.lowercase(Locale.US).trim()
            val text = nameAndDesc.lowercase(Locale.US)
            if (mm == "surveillance" || surv.isNotEmpty()) return false
            if (cam in setOf("dome", "panning", "cctv", "security")) return false
            if (acc in setOf("private", "no", "customers", "destination")) return false
            if (SURVEILLANCE_OR_HOME_KEYWORDS.any { text.contains(it) }) return false
            return true
        }

        /**
         * Strict check for red-light / intersection signal cameras (rejects home CCTV & private gates).
         */
        fun isValidTrafficSignalCamera(
            enforcement: String,
            manMade: String = "",
            surveillance: String = "",
            cameraType: String = "",
            access: String = "",
            nameAndDesc: String = ""
        ): Boolean {
            val enf = enforcement.lowercase(Locale.US).trim()
            val mm = manMade.lowercase(Locale.US).trim()
            val surv = surveillance.lowercase(Locale.US).trim()
            val cam = cameraType.lowercase(Locale.US).trim()
            val acc = access.lowercase(Locale.US).trim()
            val text = nameAndDesc.lowercase(Locale.US)
            if (enf != "traffic_signals") return false
            if (mm == "surveillance" || surv.isNotEmpty()) return false
            if (cam in setOf("dome", "panning", "cctv", "security")) return false
            if (acc in setOf("private", "no", "customers", "destination")) return false
            if (SURVEILLANCE_OR_HOME_KEYWORDS.any { text.contains(it) }) return false
            return true
        }

        /**
         * Strict speed-radar filter accepting highways, urban arterials, AND 50 km/h+ Saudi
         * service roads (`الفرعي / طريق الخدمة`), while rejecting private home/villa CCTV,
         * building security cameras, red-light stop-line sensors, and < 50 km/h residential alleys.
         */
        fun isValidHighwaySpeedRadar(
            highway: String,
            enforcement: String,
            manMade: String = "",
            surveillance: String = "",
            cameraType: String = "",
            access: String = "",
            maxSpeedRaw: String = "",
            nameAndDesc: String = ""
        ): Boolean {
            val hw = highway.lowercase().trim()
            val enf = enforcement.lowercase().trim()
            val mm = manMade.lowercase().trim()
            val surv = surveillance.lowercase().trim()
            val cam = cameraType.lowercase().trim()
            val acc = access.lowercase().trim()
            val text = nameAndDesc.lowercase()

            if (enf in setOf("traffic_signals", "not_stopping")) return false
            if (hw != "speed_camera" && enf != "maxspeed" && enf != "average_speed") {
                return false
            }
            if (mm == "surveillance" || surv.isNotEmpty()) return false
            if (cam in setOf("dome", "panning", "cctv", "security")) return false
            if (acc in setOf("private", "no", "customers", "destination")) return false
            if (hw in setOf("residential", "living_street", "unclassified", "footway", "path", "track")) {
                return false
            }
            if (SURVEILLANCE_OR_HOME_KEYWORDS.any { text.contains(it) }) return false
            if (SIGNAL_CAMERA_KEYWORDS.any { text.contains(it) }) return false

            val parsedSpeed = maxSpeedRaw.filter { it.isDigit() }.toIntOrNull()
            // Allow 50 km/h Saudi street & service-road (`الفرعي`) radars; still reject <= 40 km/h residential home cams
            if (parsedSpeed != null && parsedSpeed < 50) return false
            return true
        }
    }
}
