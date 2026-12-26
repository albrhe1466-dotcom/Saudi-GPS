package com.example.model

import kotlin.math.*

object GeoMath {
    private const val EARTH_RADIUS_METERS = 6371008.8

    fun distanceMeters(a: GeoPoint, b: GeoPoint): Double {
        val dLat = Math.toRadians(b.latitude - a.latitude)
        val dLon = Math.toRadians(b.longitude - a.longitude)
        val lat1 = Math.toRadians(a.latitude)
        val lat2 = Math.toRadians(b.latitude)
        val sinDLat = sin(dLat / 2.0)
        val sinDLon = sin(dLon / 2.0)
        val h = sinDLat * sinDLat + cos(lat1) * cos(lat2) * sinDLon * sinDLon
        return 2.0 * EARTH_RADIUS_METERS * asin(min(1.0, sqrt(h)))
    }

    fun bearingDegrees(from: GeoPoint, to: GeoPoint): Float {
        val lat1 = Math.toRadians(from.latitude)
        val lat2 = Math.toRadians(to.latitude)
        val dLon = Math.toRadians(to.longitude - from.longitude)
        val y = sin(dLon) * cos(lat2)
        val x = cos(lat1) * sin(lat2) - sin(lat1) * cos(lat2) * cos(dLon)
        val bearing = Math.toDegrees(atan2(y, x))
        return ((bearing + 360.0) % 360.0).toFloat()
    }

    fun normalizeAngleDiff(targetDeg: Float, currentDeg: Float): Float {
        var diff = (targetDeg - currentDeg + 540f) % 360f - 180f
        if (diff < -180f) diff += 360f
        return diff
    }

    // Web Mercator slippy tile projection (EPSG:3857)
    fun lonToWorldX(lon: Double, zoom: Double): Double {
        val n = 2.0.pow(zoom)
        return ((lon + 180.0) / 360.0) * n
    }

    fun latToWorldY(lat: Double, zoom: Double): Double {
        val clampedLat = lat.coerceIn(-85.0511, 85.0511)
        val latRad = Math.toRadians(clampedLat)
        val n = 2.0.pow(zoom)
        return (1.0 - ln(tan(latRad) + 1.0 / cos(latRad)) / PI) / 2.0 * n
    }

    fun worldXToLon(worldX: Double, zoom: Double): Double {
        val n = 2.0.pow(zoom)
        return (worldX / n) * 360.0 - 180.0
    }

    fun worldYToLat(worldY: Double, zoom: Double): Double {
        val n = 2.0.pow(zoom)
        val latRad = atan(sinh(PI * (1.0 - 2.0 * worldY / n)))
        return Math.toDegrees(latRad).coerceIn(-85.0511, 85.0511)
    }

    fun tileBoundsForBox(box: BoundingBox, zoom: Int): List<Triple<Int, Int, Int>> {
        val maxIndex = (1 shl zoom) - 1
        val minX = floor(lonToWorldX(box.minLon, zoom.toDouble())).toInt().coerceIn(0, maxIndex)
        val maxX = floor(lonToWorldX(box.maxLon, zoom.toDouble())).toInt().coerceIn(0, maxIndex)
        val minY = floor(latToWorldY(box.maxLat, zoom.toDouble())).toInt().coerceIn(0, maxIndex)
        val maxY = floor(latToWorldY(box.minLat, zoom.toDouble())).toInt().coerceIn(0, maxIndex)
        val tiles = ArrayList<Triple<Int, Int, Int>>()
        for (x in minX..maxX) {
            for (y in minY..maxY) {
                tiles.add(Triple(zoom, x, y))
            }
        }
        return tiles
    }

    data class SnapResult(
        val snappedPoint: GeoPoint,
        val distanceMeters: Double,
        val segmentIndex: Int
    )

    /**
     * Projects a GPS point onto the nearest segment of a road/route polyline for map matching
     * and off-route detection.
     */
    fun snapToPolyline(point: GeoPoint, polyline: List<GeoPoint>): SnapResult? {
        if (polyline.size < 2) return null
        var bestDist = Double.MAX_VALUE
        var bestPoint = polyline.first()
        var bestIdx = 0

        val cosLat = cos(Math.toRadians(point.latitude))
        for (i in 0 until polyline.lastIndex) {
            val a = polyline[i]
            val b = polyline[i + 1]
            val ax = a.longitude * cosLat
            val ay = a.latitude
            val bx = b.longitude * cosLat
            val by = b.latitude
            val px = point.longitude * cosLat
            val py = point.latitude

            val dx = bx - ax
            val dy = by - ay
            val lenSq = dx * dx + dy * dy
            val t = if (lenSq < 1e-12) 0.0 else (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0.0, 1.0)
            val proj = GeoPoint(
                latitude = a.latitude + t * (b.latitude - a.latitude),
                longitude = a.longitude + t * (b.longitude - a.longitude)
            )
            val d = distanceMeters(point, proj)
            if (d < bestDist) {
                bestDist = d
                bestPoint = proj
                bestIdx = i
            }
        }
        return SnapResult(bestPoint, bestDist, bestIdx)
    }

    /**
     * Heading-aware & monotone road-network polyline snapper:
     * - Strongly favors segments aligned with the vehicle's live travel bearing (`headingDeg`)
     *   so divided Saudi highways and overpasses NEVER cross-snap onto opposite lanes or side roads.
     * - Gently discourages backward jumps behind [lastSegmentIndex] around interchanges/loops.
     * - Returns exact true perpendicular distance to the selected lane segment.
     */
    fun snapToPolylineHeadingAware(
        point: GeoPoint,
        polyline: List<GeoPoint>,
        headingDeg: Float?,
        lastSegmentIndex: Int? = null
    ): SnapResult? {
        if (polyline.size < 2) return null
        val useHeading = headingDeg != null && headingDeg.isFinite()
        var bestScore = Double.MAX_VALUE
        var bestTrueDist = Double.MAX_VALUE
        var bestPoint = polyline.first()
        var bestIdx = 0

        val cosLat = cos(Math.toRadians(point.latitude))
        for (i in 0 until polyline.lastIndex) {
            val a = polyline[i]
            val b = polyline[i + 1]
            val ax = a.longitude * cosLat
            val ay = a.latitude
            val bx = b.longitude * cosLat
            val by = b.latitude
            val px = point.longitude * cosLat
            val py = point.latitude

            val dx = bx - ax
            val dy = by - ay
            val lenSq = dx * dx + dy * dy
            val t = if (lenSq < 1e-12) 0.0 else (((px - ax) * dx + (py - ay) * dy) / lenSq).coerceIn(0.0, 1.0)
            val proj = GeoPoint(
                latitude = a.latitude + t * (b.latitude - a.latitude),
                longitude = a.longitude + t * (b.longitude - a.longitude)
            )
            val d = distanceMeters(point, proj)

            var penalty = 0.0
            if (useHeading && lenSq >= 1e-12) {
                val segBearing = bearingDegrees(a, b)
                val angleDiff = abs(normalizeAngleDiff(segBearing, headingDeg))
                penalty += when {
                    angleDiff > 105f -> 42.0
                    angleDiff > 65f -> 18.0
                    angleDiff > 35f -> 5.0
                    else -> 0.0
                }
            }
            if (lastSegmentIndex != null && i < lastSegmentIndex - 3) {
                penalty += 14.0
            }

            val score = d + penalty
            if (score < bestScore) {
                bestScore = score
                bestTrueDist = d
                bestPoint = proj
                bestIdx = i
            }
        }
        return SnapResult(bestPoint, bestTrueDist, bestIdx)
    }

    /**
     * Smoothly interpolates a position strictly ALONG a road polyline between two snapped points
     * so the 3D navigation arrow glides around curves and turns instead of cutting across buildings!
     */
    fun interpolateAlongPolyline(
        polyline: List<GeoPoint>,
        fromPt: GeoPoint,
        toPt: GeoPoint,
        fraction: Float
    ): GeoPoint {
        val f = fraction.coerceIn(0f, 1f).toDouble()
        if (f <= 0.0) return fromPt
        if (f >= 1.0) return toPt
        if (polyline.size < 2) {
            return GeoPoint(
                fromPt.latitude + (toPt.latitude - fromPt.latitude) * f,
                fromPt.longitude + (toPt.longitude - fromPt.longitude) * f
            )
        }
        val fromSnap = snapToPolyline(fromPt, polyline)
        val toSnap = snapToPolyline(toPt, polyline)
        if (fromSnap == null || toSnap == null ||
            fromSnap.distanceMeters > 45.0 || toSnap.distanceMeters > 45.0 ||
            toSnap.segmentIndex < fromSnap.segmentIndex
        ) {
            return GeoPoint(
                fromPt.latitude + (toPt.latitude - fromPt.latitude) * f,
                fromPt.longitude + (toPt.longitude - fromPt.longitude) * f
            )
        }
        if (fromSnap.segmentIndex == toSnap.segmentIndex) {
            return GeoPoint(
                fromSnap.snappedPoint.latitude + (toSnap.snappedPoint.latitude - fromSnap.snappedPoint.latitude) * f,
                fromSnap.snappedPoint.longitude + (toSnap.snappedPoint.longitude - fromSnap.snappedPoint.longitude) * f
            )
        }

        // Build exact sub-chain along the road vertices from fromSnap -> toSnap
        val chain = ArrayList<GeoPoint>((toSnap.segmentIndex - fromSnap.segmentIndex) + 3)
        chain.add(fromSnap.snappedPoint)
        for (i in (fromSnap.segmentIndex + 1)..toSnap.segmentIndex) {
            chain.add(polyline[i])
        }
        chain.add(toSnap.snappedPoint)

        val totalLen = polylineLengthMeters(chain)
        if (totalLen < 0.5) return toSnap.snappedPoint
        val targetDist = totalLen * f
        var accum = 0.0
        for (i in 0 until chain.lastIndex) {
            val segLen = distanceMeters(chain[i], chain[i + 1])
            if (accum + segLen >= targetDist && segLen > 1e-4) {
                val localT = ((targetDist - accum) / segLen).coerceIn(0.0, 1.0)
                return GeoPoint(
                    chain[i].latitude + (chain[i + 1].latitude - chain[i].latitude) * localT,
                    chain[i].longitude + (chain[i + 1].longitude - chain[i].longitude) * localT
                )
            }
            accum += segLen
        }
        return toSnap.snappedPoint
    }

    fun polylineLengthMeters(points: List<GeoPoint>): Double {
        if (points.size < 2) return 0.0
        var sum = 0.0
        for (i in 0 until points.lastIndex) {
            sum += distanceMeters(points[i], points[i + 1])
        }
        return sum
    }

    fun formatDistance(meters: Double, unit: DistanceUnit, language: AppLanguage): String {
        val safeMeters = if (!meters.isFinite() || meters < 0.0) 0.0 else meters.coerceAtMost(20_000_000.0)
        return when (unit) {
            DistanceUnit.KILOMETERS -> {
                if (safeMeters < 1000.0) {
                    val m = ((safeMeters / 10.0).roundToInt() * 10).coerceAtLeast(if (safeMeters > 1.0) 10 else 0)
                    if (language == AppLanguage.ARABIC) "$m م" else "$m m"
                } else {
                    val km = safeMeters / 1000.0
                    val formatted = if (km >= 100.0) "${km.roundToInt()}" else String.format("%.1f", km)
                    if (language == AppLanguage.ARABIC) "$formatted كم" else "$formatted km"
                }
            }
            DistanceUnit.MILES -> {
                val feet = safeMeters * 3.28084
                if (feet < 1000.0) {
                    val ft = ((feet / 50.0).roundToInt() * 50).coerceAtLeast(if (feet > 1.0) 50 else 0)
                    if (language == AppLanguage.ARABIC) "$ft قدم" else "$ft ft"
                } else {
                    val miles = safeMeters / 1609.344
                    val formatted = if (miles >= 100.0) "${miles.roundToInt()}" else String.format("%.1f", miles)
                    if (language == AppLanguage.ARABIC) "$formatted ميل" else "$formatted mi"
                }
            }
        }
    }

    fun formatDuration(seconds: Double, language: AppLanguage): String {
        // Strictly guard against NaN, Infinity, negative, or runaway durations
        if (!seconds.isFinite() || seconds <= 0.0) {
            return if (language == AppLanguage.ARABIC) "1 د" else "1 min"
        }
        val clampedSeconds = seconds.coerceIn(60.0, 72.0 * 3600.0) // realistic max 72h within Saudi Arabia
        val totalMinutes = max(1, (clampedSeconds / 60.0).roundToInt())
        val hours = totalMinutes / 60
        val mins = totalMinutes % 60
        return if (language == AppLanguage.ARABIC) {
            when {
                hours == 0 -> "$mins د"
                mins == 0 -> "$hours س"
                else -> "$hours س $mins د"
            }
        } else {
            when {
                hours == 0 -> "$mins min"
                mins == 0 -> "${hours}h"
                else -> "${hours}h ${mins}m"
            }
        }
    }

    /**
     * Checks whether a WGS84 coordinate falls within the Kingdom of Saudi Arabia bounding region
     * (used to detect emulator or international GPS positions so routing never produces 12,000 km errors).
     */
    fun isInsideSaudiArabia(point: GeoPoint): Boolean =
        point.latitude in 15.5..32.5 && point.longitude in 34.0..56.0

    /**
     * Formats exact local clock Time of Arrival (e.g. "2:45 م" in Arabic, "2:45 PM" in English).
     */
    fun formatArrivalTime(
        durationSeconds: Double,
        language: AppLanguage,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val safeSecs = if (durationSeconds.isFinite() && durationSeconds > 0.0) {
            durationSeconds.coerceIn(60.0, 72.0 * 3600.0).roundToInt()
        } else {
            60
        }
        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = nowMillis + safeSecs * 1000L
        }
        val hour24 = cal.get(java.util.Calendar.HOUR_OF_DAY)
        val minute = cal.get(java.util.Calendar.MINUTE)
        val hour12 = when {
            hour24 == 0 -> 12
            hour24 > 12 -> hour24 - 12
            else -> hour24
        }
        val minStr = String.format(java.util.Locale.US, "%02d", minute)
        val isPm = hour24 >= 12
        return if (language == AppLanguage.ARABIC) {
            val period = if (isPm) "م" else "ص"
            "$hour12:$minStr $period"
        } else {
            val period = if (isPm) "PM" else "AM"
            "$hour12:$minStr $period"
        }
    }

    fun formatArrivalLabel(
        durationSeconds: Double,
        language: AppLanguage,
        nowMillis: Long = System.currentTimeMillis()
    ): String {
        val clock = formatArrivalTime(durationSeconds, language, nowMillis)
        return if (language == AppLanguage.ARABIC) "الوصول $clock" else "Arrive $clock"
    }

    /**
     * Normalizes Arabic & English text to match common Saudi spelling variations
     * (e.g., Makkah/Mecca, Madinah/Medina, Jiddah/Jeddah, Al-/ال, أ/إ/آ -> ا, ة -> ه, ى -> ي).
     */
    fun normalizeSaudiQuery(raw: String): String {
        var s = raw.trim().lowercase()
        // Strip Arabic diacritics (Tashkeel)
        s = s.replace(Regex("[\u064B-\u065F\u0670]"), "")
        // Unify Arabic Alef, Ta Marbuta, Ya
        s = s.replace('أ', 'ا')
            .replace('إ', 'ا')
            .replace('آ', 'ا')
            .replace('ة', 'ه')
            .replace('ى', 'ي')
        // Normalize English Saudi transliteration variants
        val replacements = listOf(
            "mecca" to "makkah",
            "medina" to "madinah",
            "jiddah" to "jeddah",
            "jidda" to "jeddah",
            "riyad " to "riyadh ",
            "ad dammam" to "dammam",
            "al-khobar" to "al khobar",
            "khobar" to "al khobar",
            "al-ahsa" to "al ahsa",
            "al-hasa" to "al ahsa",
            "hofuf" to "al ahsa",
            "al-ula" to "alula",
            "al ula" to "alula",
            "buraidah" to "buraydah",
            "jizan" to "jazan",
            "at taif" to "taif",
            "al taif" to "taif",
            "abha" to "abha",
            "ha'il" to "hail"
        )
        for ((from, to) in replacements) {
            if (s == from.trim() || s.contains(from)) {
                s = s.replace(from, to)
            }
        }
        return s.replace("-", " ").replace(Regex("\\s+"), " ").trim()
    }

    /**
     * Validates a Saudi National Address Short Code (4 uppercase English letters + 4 digits, e.g., RRRD2929)
     * or 5-digit Saudi Postal Code.
     */
    fun isSaudiShortAddress(query: String): Boolean =
        Regex("^[A-Za-z]{4}\\s?\\d{4}$").matches(query.trim())

    fun isSaudiPostalCode(query: String): Boolean =
        Regex("^\\d{5}$").matches(query.trim())

    fun saudiRegionHintFromShortCode(shortCode: String): String? {
        val code = shortCode.trim().uppercase()
        if (code.length < 4) return null
        return when (code.first()) {
            'R' -> "Riyadh"
            'J' -> "Jeddah"
            'M' -> "Makkah"
            'E' -> "Dammam"
            'D' -> "Madinah"
            'A' -> "Abha"
            'T' -> "Tabuk"
            'H' -> "Hail"
            'Q' -> "Buraydah"
            'N' -> "Najran"
            else -> null
        }
    }
}
