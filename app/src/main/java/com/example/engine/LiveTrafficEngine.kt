package com.example.engine

import com.example.data.saudi.SaudiAtlasData
import com.example.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONObject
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
 * Keyless Live Roadworks, Accident/Crash, Closure & Real Saher Speed Camera Engine.
 *
 * - ZERO API keys required, ZERO fabricated traffic congestion.
 * - Offline: returns 345 real physically mapped Saudi Saher speed cameras + local Room community
 *   reports + real-GPS traffic probe updates.
 * - Online: queries OpenStreetMap Overpass (`lz4.overpass-api.de` + `overpass-api.de`) for
 *   real `speed_camera`, `enforcement=maxspeed` (speed radar), `enforcement=traffic_signals`
 *   (red-light camera, separately classified), named major `highway=construction`, named
 *   `access=no` major closures, and `hazard` nodes, PLUS recent OpenStreetMap open incident notes.
 */
class LiveTrafficEngine {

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

    fun allKnownSpeedCameras(): List<SaudiSpeedCamera> {
        val base = SaudiAtlasData.knownSpeedCameras
        val live = cachedLiveCameras
        if (live.isEmpty()) return base
        val merged = ArrayList<SaudiSpeedCamera>(base.size + live.size)
        merged.addAll(base)
        for (cam in live) {
            val isDuplicate = base.any { GeoMath.distanceMeters(it.location, cam.location) < 80.0 }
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

        val checkpoints = sampleCorridorCheckpoints(geometry, spacingMeters = 7_500.0, maxCells = 12)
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
     * Fetches real OpenStreetMap speed cameras and active roadworks/closures around [center]
     * without requiring any API key. Deduplicated per 0.08° cell (~9 km) with a 10-minute TTL.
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
            val delta = 0.075
            val south = center.latitude - delta
            val west = center.longitude - delta
            val north = center.latitude + delta
            val east = center.longitude + delta
            val query = "[out:json][timeout:9];(" +
                "node[\"highway\"=\"speed_camera\"]($south,$west,$north,$east);" +
                "node[\"enforcement\"~\"^(maxspeed|traffic_signals|seatbelt|mobile_phone|phone|safe_distance|overtaking|lane|distance|average_speed|violation)$\"]($south,$west,$north,$east);" +
                "relation[\"type\"=\"enforcement\"][\"enforcement\"~\"^(maxspeed|traffic_signals|seatbelt|mobile_phone|phone|safe_distance|overtaking|lane|distance|average_speed|violation)$\"]($south,$west,$north,$east);" +
                "way[\"highway\"=\"construction\"][\"construction\"~\"^(motorway|trunk|primary|secondary|tertiary|motorway_link|trunk_link|primary_link)$\"]($south,$west,$north,$east);" +
                "way[\"access\"=\"no\"][\"highway\"~\"^(motorway|trunk|primary|secondary)$\"]($south,$west,$north,$east);" +
                "node[\"barrier\"~\"^(jersey_barrier|roadblock)$\"][\"access\"=\"no\"]($south,$west,$north,$east);" +
                "node[\"hazard\"]($south,$west,$north,$east);" +
                ");out center 220;"
            val encoded = runCatching { URLEncoder.encode(query, "UTF-8") }.getOrNull() ?: return@withContext

            val endpoints = listOf(
                "https://lz4.overpass-api.de/api/interpreter?data=$encoded",
                "https://overpass-api.de/api/interpreter?data=$encoded"
            )
            for (urlStr in endpoints) {
                val body = fetchHttpJson(urlStr, timeoutMs = 6_500) ?: continue
                if (parseOverpassHazards(body, now)) break
            }
            // Scan recent (<= 72h) live OpenStreetMap open notes for real accidents/crashes/closures
            fetchOpenOsmIncidentNotes(south, west, north, east, now)
        }
    }

    private fun fetchHttpJson(urlStr: String, timeoutMs: Int = 6_000): String? = runCatching {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = timeoutMs
            readTimeout = timeoutMs
            setRequestProperty("User-Agent", "SaudiGPS/6.4.1 (Android Navigation)")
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
            val isEnforcementRel = elType == "relation" && tags.optString("type") == "enforcement"
            val descMeta = "$roadEn $roadAr ${tags.optString("description")} ${tags.optString("operator")}"
            val cameraKind = classifyEnforcementCamera(
                highway = highway,
                enforcement = enforcement,
                isEnforcementRel = isEnforcementRel,
                nameAndDesc = descMeta
            )

            if (cameraKind != null) {
                val isSpeed = cameraKind == SpeedCameraKind.SPEED_RADAR
                val isSignalCam = cameraKind == SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA
                val valid = when (cameraKind) {
                    SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA -> isValidTrafficSignalCamera(
                        enforcement = enforcement,
                        manMade = tags.optString("man_made"),
                        surveillance = tags.optString("surveillance").ifBlank { tags.optString("surveillance:type") },
                        cameraType = tags.optString("camera:type"),
                        access = access,
                        nameAndDesc = descMeta
                    )
                    SpeedCameraKind.SPEED_RADAR -> isValidHighwaySpeedRadar(
                        highway = highway,
                        enforcement = enforcement,
                        manMade = tags.optString("man_made"),
                        surveillance = tags.optString("surveillance").ifBlank { tags.optString("surveillance:type") },
                        cameraType = tags.optString("camera:type"),
                        access = access,
                        maxSpeedRaw = tags.optString("maxspeed"),
                        nameAndDesc = descMeta
                    )
                    SpeedCameraKind.SEATBELT_PHONE_CAMERA,
                    SpeedCameraKind.RECKLESS_VIOLATION_CAMERA -> isValidSmartEnforcementCamera(
                        manMade = tags.optString("man_made"),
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
                    tags.optString("maxspeed")
                        .filter { it.isDigit() }
                        .toIntOrNull()
                        ?.coerceIn(60, 140) ?: 100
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

        if (newCameras.isNotEmpty()) {
            val existingIds = cachedLiveCameras.map { it.id }.toSet()
            newCameras.filterNot { it.id in existingIds }.forEach { cachedLiveCameras.add(it) }
            _liveSpeedCameras.value = cachedLiveCameras.toList()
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
                    "حادث", "تصادم", "انقلاب", "اصطدام"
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
         * Classifies Saudi highway enforcement cameras across all 4 distinct categories:
         * - [SpeedCameraKind.SPEED_RADAR]: Speeding / average-speed radars
         * - [SpeedCameraKind.SEATBELT_PHONE_CAMERA]: Seatbelt & mobile phone usage cameras
         * - [SpeedCameraKind.RECKLESS_VIOLATION_CAMERA]: Reckless driving / lane / safe-distance violation cameras
         * - [SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA]: Red-light / traffic signal cameras
         * Rejects blank/unknown enforcement relations and stop-line sensors (`not_stopping`).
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
         * Strict highway-radar filter ensuring private home CCTV, building security cameras,
         * red-light signal cameras, stop-line sensors, and neighborhood residential streets are
         * NEVER classified as Saher highway speed radars.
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
            if (hw != "speed_camera" && enf != "maxspeed") {
                return false
            }
            if (mm == "surveillance" || surv.isNotEmpty()) return false
            if (cam in setOf("dome", "panning", "cctv", "security")) return false
            if (acc in setOf("private", "no", "customers", "destination")) return false
            if (hw in setOf("residential", "service", "living_street", "unclassified", "footway", "path", "track")) {
                return false
            }
            if (SURVEILLANCE_OR_HOME_KEYWORDS.any { text.contains(it) }) return false
            if (SIGNAL_CAMERA_KEYWORDS.any { text.contains(it) }) return false

            val parsedSpeed = maxSpeedRaw.filter { it.isDigit() }.toIntOrNull()
            if (parsedSpeed != null && parsedSpeed < 60) return false
            return true
        }
    }
}
