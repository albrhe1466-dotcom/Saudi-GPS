package com.example.engine

import android.content.Intent
import com.example.model.AppLanguage
import com.example.model.GeoMath
import com.example.model.GeoPoint
import com.example.model.PlaceCategory
import com.example.model.SaudiPlace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.URLDecoder
import java.util.concurrent.TimeUnit

data class ParsedSharedDestination(
    val exactPoint: GeoPoint? = null,
    val label: String? = null,
    val addressQuery: String? = null,
    val shortUrlToExpand: String? = null
)

/**
 * Parses shared home/place addresses & location links from WhatsApp, SMS, Google Maps,
 * Apple Maps, Waze, OpenStreetMap, SPL Saudi National Address, `geo:`, `google.navigation:`,
 * and `saudigps://` intents so Saudi GPS opens the EXACT building pin and starts navigation automatically.
 */
object SharedAddressResolver {

    private val redirectClient = OkHttpClient.Builder()
        .followRedirects(false)
        .followSslRedirects(false)
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(5, TimeUnit.SECONDS)
        .build()

    private val URL_REGEX = Regex("""https?://[^\s<>"]+""", RegexOption.IGNORE_CASE)
    private val GOOGLE_EXACT_PIN_REGEX = Regex("""!3d(-?\d{1,2}\.\d{3,})!4d(-?\d{1,3}\.\d{3,})""")
    private val GOOGLE_AT_VIEWPORT_REGEX = Regex("""/@(-?\d{1,2}\.\d{3,}),(-?\d{1,3}\.\d{3,})""")
    private val GOOGLE_PLACE_NAME_REGEX = Regex("""/place/([^/@?#]+)""", RegexOption.IGNORE_CASE)
    private val GOOGLE_PATH_COORDS_REGEX = Regex(
        """/(?:search|dir/[^/]*)/(-?\d{1,2}\.\d{3,}),\+?(-?\d{1,3}\.\d{3,})""",
        RegexOption.IGNORE_CASE
    )
    private val GEO_URI_REGEX = Regex("""geo:(-?\d{1,2}\.\d+)\s*,\s*(-?\d{1,3}\.\d+)""", RegexOption.IGNORE_CASE)
    private val GEO_LABEL_REGEX = Regex("""\(([^()]{2,80})\)""")
    private val NAV_URI_COORDS_REGEX = Regex(
        """google\.navigation:q=(-?\d{1,2}\.\d+)\s*,\s*(-?\d{1,3}\.\d+)""",
        RegexOption.IGNORE_CASE
    )
    private val NAV_URI_QUERY_REGEX = Regex("""google\.navigation:q=([^&]+)""", RegexOption.IGNORE_CASE)
    private val QUERY_PARAM_COORDS_REGEX = Regex(
        """[?&](?:q|query|ll|daddr|destination|center|sll|loc)=(?:loc:)?(-?\d{1,2}\.\d{3,})(?:\s*,\s*|%2[Cc]\+?|\s*\+)\+?(-?\d{1,3}\.\d{3,})""",
        RegexOption.IGNORE_CASE
    )
    private val MLAT_MLON_REGEX = Regex(
        """mlat=(-?\d{1,2}\.\d+).*?mlon=(-?\d{1,3}\.\d+)""",
        RegexOption.IGNORE_CASE
    )
    private val LAT_LON_PARAMS_REGEX = Regex(
        """[?&#](?:lat|latitude)=(-?\d{1,2}\.\d+).*?[&](?:lon|lng|longitude)=(-?\d{1,3}\.\d+)""",
        RegexOption.IGNORE_CASE
    )
    private val DMS_REGEX = Regex(
        """(\d{1,2})°\s*(\d{1,2})['′]\s*(\d{1,2}(?:\.\d+)?)["″]?\s*([NSns])\s*[,/\s]+\s*(\d{1,3})°\s*(\d{1,2})['′]\s*(\d{1,2}(?:\.\d+)?)["″]?\s*([EWew])"""
    )
    private val PLAIN_DECIMAL_COORDS_REGEX = Regex(
        """(?<![\d.])(-?\d{1,2}\.\d{4,})\s*,\s*\+?(-?\d{1,3}\.\d{4,})(?![\d.])"""
    )
    private val QUERY_PARAM_TEXT_REGEX = Regex(
        """[?&](?:q|query|daddr|destination|address)=([^&#]+)""",
        RegexOption.IGNORE_CASE
    )

    private val BOILERPLATE_LABELS = setOf(
        "dropped pin", "shared location", "my location", "location", "pin",
        "current location", "home location", "موقع مشترك", "دبوس مثبت", "موقعي", "الموقع"
    )

    private val SHORT_HOST_TOKENS = listOf(
        "maps.app.goo.gl", "goo.gl/maps", "goo.gl", "g.co", "bit.ly", "waze.com/ul"
    )

    fun parseSharedTextOrUri(rawInput: String): ParsedSharedDestination? {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) return null

        val extractedUrl = URL_REGEX.find(trimmed)?.value?.trimEnd('.', ',', ';', ')', ']')
        val companionText = cleanCompanionText(
            if (extractedUrl != null) trimmed.replace(extractedUrl, " ") else trimmed
        )

        var exactPoint: GeoPoint? = null
        var hasHighPriorityPin = false

        // Priority 1: Exact Google Maps building pin (!3d!4d) — always use the LAST match (destination in /dir/)
        GOOGLE_EXACT_PIN_REGEX.findAll(trimmed).lastOrNull()?.let { m ->
            validPoint(m.groupValues[1], m.groupValues[2])?.let {
                exactPoint = it
                hasHighPriorityPin = true
            }
        }

        // Priority 2: Explicit URI/query coordinate parameters (geo:, google.navigation:, q=, ll=, daddr=, mlat/mlon, etc.)
        if (exactPoint == null) {
            GEO_URI_REGEX.find(trimmed)?.let { m ->
                validPoint(m.groupValues[1], m.groupValues[2])?.let { pt ->
                    if (pt.latitude != 0.0 || pt.longitude != 0.0) {
                        exactPoint = pt
                        hasHighPriorityPin = true
                    }
                }
            }
        }
        if (exactPoint == null) {
            NAV_URI_COORDS_REGEX.find(trimmed)?.let { m ->
                validPoint(m.groupValues[1], m.groupValues[2])?.let {
                    exactPoint = it
                    hasHighPriorityPin = true
                }
            }
        }
        if (exactPoint == null) {
            QUERY_PARAM_COORDS_REGEX.find(trimmed)?.let { m ->
                validPoint(m.groupValues[1], m.groupValues[2])?.let {
                    exactPoint = it
                    hasHighPriorityPin = true
                }
            }
        }
        if (exactPoint == null) {
            MLAT_MLON_REGEX.find(trimmed)?.let { m ->
                validPoint(m.groupValues[1], m.groupValues[2])?.let {
                    exactPoint = it
                    hasHighPriorityPin = true
                }
            }
        }
        if (exactPoint == null) {
            LAT_LON_PARAMS_REGEX.find(trimmed)?.let { m ->
                validPoint(m.groupValues[1], m.groupValues[2])?.let {
                    exactPoint = it
                    hasHighPriorityPin = true
                }
            }
        }
        if (exactPoint == null) {
            GOOGLE_PATH_COORDS_REGEX.findAll(trimmed).lastOrNull()?.let { m ->
                validPoint(m.groupValues[1], m.groupValues[2])?.let {
                    exactPoint = it
                    hasHighPriorityPin = true
                }
            }
        }

        // Priority 3: DMS coordinates shared from WhatsApp / Google Maps (e.g. 24°50'29.1"N 46°40'48.0"E)
        if (exactPoint == null) {
            DMS_REGEX.find(trimmed)?.let { m ->
                val latD = m.groupValues[1].toDoubleOrNull()
                val latM = m.groupValues[2].toDoubleOrNull()
                val latS = m.groupValues[3].toDoubleOrNull()
                val latH = m.groupValues[4].uppercase()
                val lonD = m.groupValues[5].toDoubleOrNull()
                val lonM = m.groupValues[6].toDoubleOrNull()
                val lonS = m.groupValues[7].toDoubleOrNull()
                val lonH = m.groupValues[8].uppercase()
                if (latD != null && latM != null && latS != null && lonD != null && lonM != null && lonS != null) {
                    val lat = (latD + latM / 60.0 + latS / 3600.0) * if (latH == "S") -1.0 else 1.0
                    val lon = (lonD + lonM / 60.0 + lonS / 3600.0) * if (lonH == "W") -1.0 else 1.0
                    if (lat in -90.0..90.0 && lon in -180.0..180.0) {
                        exactPoint = GeoPoint(lat, lon)
                        hasHighPriorityPin = true
                    }
                }
            }
        }

        // Priority 4: Plain decimal coordinates in shared text
        if (exactPoint == null) {
            PLAIN_DECIMAL_COORDS_REGEX.find(trimmed)?.let { m ->
                validPoint(m.groupValues[1], m.groupValues[2])?.let {
                    exactPoint = it
                    hasHighPriorityPin = true
                }
            }
        }

        // Extract place / address name from /place/<Name>, query params, geo:(Label), or companion text
        val placePathName = GOOGLE_PLACE_NAME_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
            ?.let { safeUrlDecode(it) }
            ?.replace('+', ' ')
            ?.trim()
            ?.takeIf { it.isNotBlank() && !isOnlyCoordsOrDms(it) }

        val queryLabelRaw = NAV_URI_QUERY_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
            ?: QUERY_PARAM_TEXT_REGEX.find(trimmed)?.groupValues?.getOrNull(1)
        val decodedQueryParam = queryLabelRaw
            ?.let { safeUrlDecode(it) }
            ?.replace('+', ' ')
            ?.let { rawQ ->
                val insideParens = GEO_LABEL_REGEX.find(rawQ)?.groupValues?.getOrNull(1)?.trim()
                if (!insideParens.isNullOrBlank()) insideParens else rawQ.trim()
            }
            ?.takeIf { it.isNotBlank() && !isOnlyCoordsOrDms(it) && !it.startsWith("http", ignoreCase = true) }

        val geoParenLabel = if (trimmed.startsWith("geo:", ignoreCase = true)) {
            GEO_LABEL_REGEX.find(trimmed)?.groupValues?.getOrNull(1)?.trim()
                ?.takeIf { it.isNotBlank() && !isOnlyCoordsOrDms(it) }
        } else null

        // Priority 5: Google Maps /@lat,lon fallback (used only when no higher-priority pin exists)
        if (exactPoint == null) {
            GOOGLE_AT_VIEWPORT_REGEX.find(trimmed)?.let { m ->
                validPoint(m.groupValues[1], m.groupValues[2])?.let {
                    exactPoint = it
                }
            }
        }

        val bestLabel = listOfNotNull(placePathName, geoParenLabel, decodedQueryParam, companionText)
            .firstOrNull { isMeaningfulLabel(it) }

        val bestAddressQuery = listOfNotNull(decodedQueryParam, placePathName, companionText)
            .firstOrNull { it.length >= 3 && !it.startsWith("http", ignoreCase = true) && !isOnlyCoordsOrDms(it) }

        val shortUrl = extractedUrl?.takeIf { url ->
            !hasHighPriorityPin && SHORT_HOST_TOKENS.any { token -> url.lowercase().contains(token) }
        }

        if (exactPoint == null && bestAddressQuery == null && shortUrl == null) return null
        return ParsedSharedDestination(
            exactPoint = exactPoint,
            label = bestLabel,
            addressQuery = bestAddressQuery,
            shortUrlToExpand = shortUrl
        )
    }

    suspend fun expandShortMapUrl(shortUrl: String): String? = withContext(Dispatchers.IO) {
        var currentUrl = shortUrl.trim()
        repeat(6) {
            val req = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", "Mozilla/5.0 (Linux; Android 14) AppleWebKit/537.36 SaudiGPS/6.4.1")
                .build()
            val hopResult = runCatching {
                redirectClient.newCall(req).execute().use { resp ->
                    val location = resp.header("Location")?.trim()
                    if (resp.code in 300..399 && !location.isNullOrBlank()) {
                        val resolved = if (location.startsWith("http", ignoreCase = true)) {
                            location
                        } else {
                            currentUrl.toHttpUrlOrNull()?.resolve(location)?.toString() ?: location
                        }
                        "REDIRECT:$resolved"
                    } else if (resp.isSuccessful) {
                        val htmlChunk = resp.body?.source()?.let { src ->
                            src.request(16_384L)
                            src.buffer.snapshot().utf8()
                        }.orEmpty()
                        val embedded = Regex("""https://(?:www\.)?google\.com/maps/[^\s"'<>]+""")
                            .find(htmlChunk)?.value
                        if (!embedded.isNullOrBlank()) "FINAL:$embedded" else "FINAL:$currentUrl"
                    } else {
                        "FINAL:$currentUrl"
                    }
                }
            }.getOrNull() ?: return@withContext null

            if (hopResult.startsWith("REDIRECT:")) {
                currentUrl = hopResult.removePrefix("REDIRECT:")
            } else {
                return@withContext hopResult.removePrefix("FINAL:")
            }
        }
        currentUrl
    }

    suspend fun resolveIntentToDestination(
        intent: Intent,
        searchEngine: SaudiPlaceSearchEngine,
        language: AppLanguage,
        isOnline: Boolean,
        biasLocation: GeoPoint?
    ): SaudiPlace? {
        val parts = listOfNotNull(
            intent.getStringExtra("voice_destination"),
            intent.getStringExtra(Intent.EXTRA_TEXT),
            intent.getStringExtra(Intent.EXTRA_SUBJECT),
            intent.dataString
        ).map { it.trim() }.filter { it.isNotBlank() }.distinct()
        if (parts.isEmpty()) return null

        val combinedRaw = parts.joinToString("\n")
        var parsed = parseSharedTextOrUri(combinedRaw) ?: return null

        val shortUrl = parsed.shortUrlToExpand
        if (shortUrl != null && isOnline) {
            val expandedUrl = expandShortMapUrl(shortUrl)
            if (!expandedUrl.isNullOrBlank()) {
                val expandedParsed = parseSharedTextOrUri(expandedUrl)
                if (expandedParsed != null) {
                    parsed = ParsedSharedDestination(
                        exactPoint = expandedParsed.exactPoint ?: parsed.exactPoint,
                        label = parsed.label ?: expandedParsed.label,
                        addressQuery = expandedParsed.addressQuery ?: parsed.addressQuery,
                        shortUrlToExpand = null
                    )
                }
            }
        }

        // Case A: Exact shared coordinates — ALWAYS preserve the exact house/building coordinate!
        val exactPt = parsed.exactPoint
        if (exactPt != null && GeoMath.isInsideSaudiArabia(exactPt)) {
            val rev = if (isOnline) {
                runCatching {
                    searchEngine.reverseGeocodeAddress(exactPt, language, allowOnline = true)
                }.getOrNull()
            } else null

            val explicitLabel = parsed.label?.takeIf { isMeaningfulLabel(it) }
            val fallbackTitleEn = "Shared Address"
            val fallbackTitleAr = "العنوان المشارك"
            val finalNameEn = explicitLabel ?: rev?.nameEn ?: fallbackTitleEn
            val finalNameAr = explicitLabel ?: rev?.nameAr ?: fallbackTitleAr
            val subEn = rev?.subtitleEn ?: String.format(java.util.Locale.US, "%.5f, %.5f", exactPt.latitude, exactPt.longitude)
            val subAr = rev?.subtitleAr ?: String.format(java.util.Locale.US, "%.5f, %.5f", exactPt.latitude, exactPt.longitude)
            return SaudiPlace(
                id = "shared_${(exactPt.latitude * 100_000).toInt()}_${(exactPt.longitude * 100_000).toInt()}",
                nameEn = finalNameEn,
                nameAr = finalNameAr,
                subtitleEn = subEn,
                subtitleAr = subAr,
                regionEn = rev?.regionEn ?: "Saudi Arabia",
                regionAr = rev?.regionAr ?: "السعودية",
                category = rev?.category ?: PlaceCategory.DISTRICT,
                location = exactPt,
                nationalAddressCode = rev?.nationalAddressCode,
                isOfflineBundled = false
            )
        }

        // Case B: Shared text address / place name / Saudi National Address short code
        val query = parsed.addressQuery?.takeIf { it.isNotBlank() } ?: return null
        val matches = searchEngine.searchCombined(
            query = query,
            language = language,
            allowOnline = isOnline,
            biasLocation = biasLocation
        )
        return matches.firstOrNull()
    }

    private fun validPoint(latRaw: String, lonRaw: String): GeoPoint? {
        val lat = latRaw.toDoubleOrNull() ?: return null
        val lon = lonRaw.toDoubleOrNull() ?: return null
        if (!lat.isFinite() || !lon.isFinite()) return null
        if (lat !in -90.0..90.0 || lon !in -180.0..180.0) return null
        return GeoPoint(lat, lon)
    }

    private fun safeUrlDecode(raw: String): String = runCatching {
        URLDecoder.decode(raw, "UTF-8")
    }.getOrDefault(raw)

    private fun isOnlyCoordsOrDms(s: String): Boolean {
        val t = s.trim()
        return PLAIN_DECIMAL_COORDS_REGEX.matches(t) ||
            DMS_REGEX.matches(t) ||
            Regex("""^-?\d{1,2}\.\d+\s*,\s*-?\d{1,3}\.\d+$""").matches(t)
    }

    private fun isMeaningfulLabel(s: String): Boolean {
        val low = s.trim().lowercase()
        return low.length >= 2 &&
            low !in BOILERPLATE_LABELS &&
            !low.startsWith("http") &&
            !isOnlyCoordsOrDms(s)
    }

    private fun cleanCompanionText(raw: String): String? {
        val cleaned = raw
            .lines()
            .map { it.trim() }
            .filter { line ->
                line.isNotBlank() &&
                    !line.startsWith("http", ignoreCase = true) &&
                    line.lowercase() !in BOILERPLATE_LABELS
            }
            .joinToString(", ")
            .replace(Regex("\\s+"), " ")
            .trim()
            .trim(',', '-', '•')
            .trim()
        return cleaned.takeIf { it.length >= 2 }
    }
}
