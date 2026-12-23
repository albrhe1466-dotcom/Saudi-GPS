package com.example.engine

import com.example.data.saudi.SaudiAtlasData
import com.example.model.*
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.net.URLEncoder
import java.util.concurrent.TimeUnit

/**
 * Kingdom-Wide Bilingual Arabic/English Place & National Address Search Engine (100% API-Key-Free).
 *
 * - Offline: Instant multi-token fuzzy search across the expanded Kingdom gazetteer (13 provinces,
 *   cities, towns, districts, Riyadh Metro stations, all 34 Riyadh Bus hubs) PLUS locally auto-cached
 *   places from prior online searches.
 * - Online: Concurrent multi-engine free geocoding scoped strictly to Saudi Arabia:
 *   1. Photon (Komoot) bounded to KSA bbox (fast, typo-tolerant, rich Saudi POIs/shops/streets).
 *   2. OpenStreetMap Nominatim (countrycodes=sa) with automatic Arabic normalized retry when needed.
 */
class SaudiPlaceSearchEngine {

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    fun searchOffline(
        query: String,
        categoryFilter: PlaceCategory? = null,
        cachedPlaces: List<SaudiPlace> = emptyList()
    ): List<SaudiPlace> {
        val mergedPool = if (cachedPlaces.isEmpty()) {
            SaudiAtlasData.allPlaces
        } else {
            val map = LinkedHashMap<String, SaudiPlace>(SaudiAtlasData.allPlaces.size + cachedPlaces.size)
            SaudiAtlasData.allPlaces.forEach { map[it.id] = it }
            cachedPlaces.forEach { map.putIfAbsent(it.id, it) }
            map.values.toList()
        }

        val base = if (categoryFilter != null) {
            mergedPool.filter { it.category == categoryFilter }
        } else {
            mergedPool
        }
        if (query.isBlank()) return base

        // Direct coordinate lookup (e.g. "24.8416, 46.6800") works 100% offline!
        parseCoordinateQuery(query)?.let { pt ->
            if (GeoMath.isInsideSaudiArabia(pt)) {
                val coordLabel = String.format(java.util.Locale.US, "%.5f, %.5f", pt.latitude, pt.longitude)
                val nearest = SaudiAtlasData.allPlaces.minByOrNull { GeoMath.distanceMeters(pt, it.location) }
                val regEn = nearest?.regionEn ?: "Saudi Arabia"
                val regAr = nearest?.regionAr ?: "السعودية"
                return listOf(
                    SaudiPlace(
                        id = "coord_${(pt.latitude * 10000).toInt()}_${(pt.longitude * 10000).toInt()}",
                        nameEn = "Location $coordLabel",
                        nameAr = "موقع $coordLabel",
                        subtitleEn = regEn,
                        subtitleAr = regAr,
                        regionEn = regEn,
                        regionAr = regAr,
                        category = PlaceCategory.DISTRICT,
                        location = pt,
                        isOfflineBundled = false
                    )
                )
            }
        }

        val norm = normalizeSaudiPhonetics(GeoMath.normalizeSaudiQuery(query))
        val strippedNorm = stripArabicPrefixes(norm)
        val tokens = strippedNorm.split(' ').filter { it.length >= 2 }
        val rawUpper = query.trim().uppercase().replace(" ", "")

        // Check Saudi National Address Short Code match first
        val regionHint = if (GeoMath.isSaudiShortAddress(rawUpper)) {
            GeoMath.saudiRegionHintFromShortCode(rawUpper)?.lowercase()
        } else null

        return base.mapNotNull { place ->
            val score = scorePlaceMatch(place, norm, strippedNorm, tokens, rawUpper, regionHint)
            if (score > 0) place to score else null
        }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    suspend fun searchCombined(
        query: String,
        language: AppLanguage,
        allowOnline: Boolean,
        categoryFilter: PlaceCategory? = null,
        cachedPlaces: List<SaudiPlace> = emptyList(),
        biasLocation: GeoPoint? = null
    ): List<SaudiPlace> = withContext(Dispatchers.IO) {
        val offlineMatches = searchOffline(query, categoryFilter, cachedPlaces)
        val trimmed = query.trim()
        if (!allowOnline || trimmed.length < 2) {
            return@withContext offlineMatches
        }

        // Apply Saudi phonetic cleanup (e.g., "Roshin front" -> "roshn front") & explicit city bias!
        val phoneticQuery = applyOnlinePhoneticFixes(trimmed)
        val effectiveBias = detectExplicitCityCenter(phoneticQuery) ?: biasLocation

        val (arcgisMatches, photonMatches, nominatimMatches) = coroutineScope {
            val arcgisDeferred = async {
                runCatching {
                    val primary = queryArcGisSaudi(phoneticQuery, language, effectiveBias)
                    if (primary.isNotEmpty() || phoneticQuery.equals(trimmed, ignoreCase = true)) {
                        primary
                    } else {
                        queryArcGisSaudi(trimmed, language, effectiveBias)
                    }
                }.getOrDefault(emptyList())
            }
            val photonDeferred = async {
                runCatching {
                    val primary = queryPhotonSaudi(phoneticQuery, language, effectiveBias)
                    if (primary.isNotEmpty() || phoneticQuery.equals(trimmed, ignoreCase = true)) {
                        primary
                    } else {
                        queryPhotonSaudi(trimmed, language, effectiveBias)
                    }
                }.getOrDefault(emptyList())
            }
            val nomDeferred = async {
                runCatching {
                    val primary = queryNominatimSaudi(phoneticQuery, language)
                    if (primary.isNotEmpty()) {
                        primary
                    } else {
                        // Retry with cleaned/normalized query (removes "حي"/"شارع" prefixes) or original query
                        val stripped = stripArabicPrefixes(GeoMath.normalizeSaudiQuery(phoneticQuery))
                        val retry1 = if (stripped.isNotBlank() && stripped != phoneticQuery) {
                            queryNominatimSaudi(stripped, language)
                        } else emptyList()
                        if (retry1.isNotEmpty()) {
                            retry1
                        } else if (!phoneticQuery.contains("saudi", ignoreCase = true) && !phoneticQuery.contains("السعودية")) {
                            queryNominatimSaudi("$phoneticQuery, Saudi Arabia", language)
                        } else {
                            emptyList()
                        }
                    }
                }.getOrDefault(emptyList())
            }
            Triple(arcgisDeferred.await(), photonDeferred.await(), nomDeferred.await())
        }

        val norm = normalizeSaudiPhonetics(GeoMath.normalizeSaudiQuery(trimmed))
        val strippedNorm = stripArabicPrefixes(norm)
        val tokens = strippedNorm.split(' ').filter { it.length >= 2 }
        val rawUpper = trimmed.uppercase().replace(" ", "")
        val regionHint = if (GeoMath.isSaudiShortAddress(rawUpper)) {
            GeoMath.saudiRegionHintFromShortCode(rawUpper)?.lowercase()
        } else null
        val looksLikeAddress = looksLikeTypedAddress(trimmed)

        val scored = LinkedHashMap<String, Pair<SaudiPlace, Int>>()

        // Score offline candidates fairly alongside online hits so partial offline matches NEVER hide exact online destinations/addresses!
        for (place in offlineMatches.take(15)) {
            val baseScore = scorePlaceMatch(place, norm, strippedNorm, tokens, rawUpper, regionHint)
            // If user typed a full street address with building number, let online exact address hits outrank generic city matches
            val adjusted = if (looksLikeAddress && baseScore < 90) baseScore - 25 else baseScore
            scored[place.id] = place to adjusted
        }

        val onlinePool = arcgisMatches + photonMatches + nominatimMatches
        for ((index, item) in onlinePool.withIndex()) {
            if (!GeoMath.isInsideSaudiArabia(item.location)) continue
            if (categoryFilter != null && item.category != categoryFilter) continue
            val isDuplicate = scored.values.any { (existing, _) ->
                GeoMath.distanceMeters(existing.location, item.location) < 220.0 &&
                    (existing.nameEn.equals(item.nameEn, ignoreCase = true) ||
                        existing.nameAr.equals(item.nameAr, ignoreCase = true))
            }
            if (!isDuplicate) {
                val matchScore = scorePlaceMatch(item, norm, strippedNorm, tokens, rawUpper, regionHint)
                // Boost exact online geocoded addresses & top-ranked provider results
                val providerBoost = when {
                    looksLikeAddress && index < 5 -> 96
                    item.id.startsWith("arcgis_") && index < 3 -> maxOf(matchScore, 84)
                    item.id.startsWith("photon_") && index < 3 -> maxOf(matchScore, 82)
                    item.id.startsWith("osm_") && index < 3 -> maxOf(matchScore, 82)
                    else -> maxOf(matchScore, 55)
                }
                scored[item.id] = item to maxOf(matchScore, providerBoost)
            }
        }
        scored.values
            .sortedByDescending { it.second }
            .map { it.first }
    }

    /**
     * Free keyless ArcGIS World Geocoding Service scoped strictly to Saudi Arabia (sourceCountry=SAU).
     * Indexes Saudi shops, restaurants, cafés, mosques, schools, malls, compounds, and numbered streets
     * with live GPS proximity bias so searched places across KSA never come up empty!
     */
    private fun queryArcGisSaudi(
        query: String,
        language: AppLanguage,
        biasLocation: GeoPoint?
    ): List<SaudiPlace> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val langCode = if (language == AppLanguage.ARABIC) "AR" else "EN"
        val locParam = if (biasLocation != null && GeoMath.isInsideSaudiArabia(biasLocation)) {
            "&location=${biasLocation.longitude},${biasLocation.latitude}"
        } else {
            "&location=46.6753,24.7136"
        }
        val url = "https://geocode.arcgis.com/arcgis/rest/services/World/GeocodeServer/findAddressCandidates" +
            "?SingleLine=$encoded&sourceCountry=SAU&langCode=$langCode" +
            "&outFields=PlaceName,Place_addr,Match_addr,City,Region,Postal,Type,Addr_type&maxLocations=15&f=pjson$locParam"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "SaudiGPS/6.2.0 (Android; https://github.com/albrhe1466-dotcom/Saudi-GPS)")
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string() ?: return emptyList()
            val root = JSONObject(body)
            val candidates = root.optJSONArray("candidates") ?: return emptyList()
            val results = mutableListOf<SaudiPlace>()
            for (i in 0 until candidates.length()) {
                val cand = candidates.optJSONObject(i) ?: continue
                val candScore = cand.optDouble("score", 100.0)
                val loc = cand.optJSONObject("location") ?: continue
                val lon = loc.optDouble("x", Double.NaN)
                val lat = loc.optDouble("y", Double.NaN)
                if (!lat.isFinite() || !lon.isFinite()) continue
                val pt = GeoPoint(lat, lon)
                if (!GeoMath.isInsideSaudiArabia(pt)) continue

                val attrs = cand.optJSONObject("attributes")
                val addrType = attrs?.optString("Addr_type").orEmpty()
                val isAddressHit = addrType in setOf("PointAddress", "StreetAddress", "StreetInt", "StreetName", "Postal", "Subaddress")
                // Filter out noisy low-confidence random shop matches (like "Frost" for "Riyadh Front")
                if (candScore < 72.0 && !isAddressHit && i > 0) continue

                val address = attrs?.optString("Match_addr").orEmpty().trim()
                    .ifBlank { cand.optString("address").trim() }
                val placeName = attrs?.optString("PlaceName").orEmpty().trim()
                    .ifBlank { address.substringBefore(",").trim() }
                    .ifBlank { address }
                    .ifBlank { continue }
                val placeAddr = attrs?.optString("Place_addr").orEmpty().trim()
                    .ifBlank { address }
                val city = attrs?.optString("City").orEmpty().trim()
                    .ifBlank { attrs?.optString("Region").orEmpty().trim() }
                    .ifBlank { if (language == AppLanguage.ARABIC) "المملكة العربية السعودية" else "Saudi Arabia" }
                val postal = attrs?.optString("Postal").orEmpty().trim().takeIf { it.isNotBlank() }
                val typeStr = attrs?.optString("Type").orEmpty().lowercase()

                results.add(
                    SaudiPlace(
                        id = "arcgis_${placeName.hashCode()}_${(lat * 1000).toInt()}_${(lon * 1000).toInt()}",
                        nameEn = SaudiLanguagePurifier.toPureEnglish(placeName),
                        nameAr = SaudiLanguagePurifier.toPureArabic(placeName),
                        subtitleEn = SaudiLanguagePurifier.toPureEnglish(placeAddr).take(84),
                        subtitleAr = SaudiLanguagePurifier.toPureArabic(placeAddr).take(84),
                        regionEn = SaudiLanguagePurifier.toPureEnglish(city),
                        regionAr = SaudiLanguagePurifier.toPureArabic(city),
                        category = if (isAddressHit && typeStr.isBlank()) PlaceCategory.DISTRICT else inferCategory(typeStr, typeStr, placeName),
                        location = pt,
                        nationalAddressCode = postal,
                        isOfflineBundled = false
                    )
                )
            }
            return results
        }
    }

    /**
     * Free Photon (Komoot) geocoder bounded strictly to Kingdom of Saudi Arabia bbox (34.4,16.2,55.7,32.2).
     * Excels at partial Arabic/English queries, shops, cafés, restaurants, streets, and districts!
     */
    private fun queryPhotonSaudi(
        query: String,
        language: AppLanguage,
        biasLocation: GeoPoint?
    ): List<SaudiPlace> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val biasQuery = if (biasLocation != null && GeoMath.isInsideSaudiArabia(biasLocation)) {
            "&lat=${biasLocation.latitude}&lon=${biasLocation.longitude}"
        } else {
            "&lat=24.7136&lon=46.6753"
        }
        val url = "https://photon.komoot.io/api/?q=$encoded&bbox=34.4,16.2,55.7,32.2&limit=15$biasQuery"
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "SaudiGPS/6.0.1 (Android; https://github.com/albrhe1466-dotcom/Saudi-GPS)")
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string() ?: return emptyList()
            val root = JSONObject(body)
            val features = root.optJSONArray("features") ?: return emptyList()
            val results = mutableListOf<SaudiPlace>()
            for (i in 0 until features.length()) {
                val feat = features.optJSONObject(i) ?: continue
                val geom = feat.optJSONObject("geometry") ?: continue
                val coords = geom.optJSONArray("coordinates") ?: continue
                if (coords.length() < 2) continue
                val lon = coords.optDouble(0, Double.NaN)
                val lat = coords.optDouble(1, Double.NaN)
                if (!lat.isFinite() || !lon.isFinite()) continue
                val pt = GeoPoint(lat, lon)
                if (!GeoMath.isInsideSaudiArabia(pt)) continue

                val props = feat.optJSONObject("properties") ?: continue
                val countryCode = props.optString("countrycode").uppercase()
                if (countryCode.isNotEmpty() && countryCode != "SA") continue

                val housenumber = props.optString("housenumber")
                val street = props.optString("street")
                val district = props.optString("district").ifBlank { props.optString("locality") }
                val city = props.optString("city").ifBlank { props.optString("state") }
                    .ifBlank { if (language == AppLanguage.ARABIC) "المملكة العربية السعودية" else "Saudi Arabia" }
                val name = props.optString("name").ifBlank {
                    listOf(housenumber, street).filter { it.isNotBlank() }.joinToString(" ")
                        .ifBlank { district }
                        .ifBlank { props.optString("postcode") }
                        .ifBlank { city }
                }.ifBlank { continue }
                val subtitle = listOf(street, district, city, props.optString("postcode"))
                    .filter { it.isNotBlank() && !it.equals(name, ignoreCase = true) }
                    .distinct()
                    .joinToString(" • ")
                    .ifBlank { city }
                val osmKey = props.optString("osm_key")
                val osmVal = props.optString("osm_value")
                val osmId = props.optLong("osm_id", i.toLong())

                results.add(
                    SaudiPlace(
                        id = "photon_${osmId}_${i}",
                        nameEn = SaudiLanguagePurifier.toPureEnglish(name),
                        nameAr = SaudiLanguagePurifier.toPureArabic(name),
                        subtitleEn = SaudiLanguagePurifier.toPureEnglish(subtitle).take(72),
                        subtitleAr = SaudiLanguagePurifier.toPureArabic(subtitle).take(72),
                        regionEn = SaudiLanguagePurifier.toPureEnglish(city),
                        regionAr = SaudiLanguagePurifier.toPureArabic(city),
                        category = inferCategory(osmKey, osmVal, name),
                        location = pt,
                        nationalAddressCode = props.optString("postcode").takeIf { it.isNotBlank() },
                        isOfflineBundled = false
                    )
                )
            }
            return results
        }
    }

    private fun queryNominatimSaudi(query: String, language: AppLanguage): List<SaudiPlace> {
        val encoded = URLEncoder.encode(query, "UTF-8")
        val langHeader = if (language == AppLanguage.ARABIC) "ar,en" else "en,ar"
        val url = "https://nominatim.openstreetmap.org/search?q=$encoded&format=json&countrycodes=sa&limit=12&addressdetails=1"

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "SaudiGPS/6.0.1 (Android; https://github.com/albrhe1466-dotcom/Saudi-GPS)")
            .header("Accept-Language", langHeader)
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string() ?: return emptyList()
            val arr = JSONArray(body)
            val results = mutableListOf<SaudiPlace>()
            for (i in 0 until arr.length()) {
                val obj = arr.getJSONObject(i)
                val lat = obj.optString("lat").toDoubleOrNull() ?: continue
                val lon = obj.optString("lon").toDoubleOrNull() ?: continue
                val pt = GeoPoint(lat, lon)
                if (!GeoMath.isInsideSaudiArabia(pt)) continue
                val displayName = obj.optString("display_name")
                val name = obj.optString("name").ifBlank { displayName.substringBefore(",") }
                val address = obj.optJSONObject("address")
                val state = address?.optString("state").orEmpty().ifBlank { "Saudi Arabia" }
                val city = address?.optString("city").orEmpty()
                    .ifBlank { address?.optString("town").orEmpty() }
                    .ifBlank { address?.optString("suburb").orEmpty() }
                    .ifBlank { state }
                val type = obj.optString("type")
                val clazz = obj.optString("class")
                val postcode = address?.optString("postcode")?.takeIf { it.isNotBlank() }

                val category = inferCategory(clazz, type, name)
                results.add(
                    SaudiPlace(
                        id = "osm_${obj.optLong("place_id", i.toLong())}",
                        nameEn = SaudiLanguagePurifier.toPureEnglish(name),
                        nameAr = SaudiLanguagePurifier.toPureArabic(name),
                        subtitleEn = SaudiLanguagePurifier.toPureEnglish(displayName).take(72),
                        subtitleAr = SaudiLanguagePurifier.toPureArabic(displayName).take(72),
                        regionEn = SaudiLanguagePurifier.toPureEnglish(city),
                        regionAr = SaudiLanguagePurifier.toPureArabic(city),
                        category = category,
                        location = pt,
                        nationalAddressCode = postcode,
                        isOfflineBundled = false
                    )
                )
            }
            return results
        }
    }

    private fun stripArabicPrefixes(norm: String): String {
        return norm.split(' ')
            .filter { it.isNotBlank() }
            .mapNotNull { token ->
                when (token) {
                    "حي", "شارع", "طريق", "محطه", "مدينه", "al", "st", "rd", "road", "street", "district" -> null
                    else -> if (token.startsWith("ال") && token.length > 3) token.removePrefix("ال") else token
                }
            }
            .joinToString(" ")
            .ifBlank { norm }
    }

    /**
     * Reverse-geocodes a dropped map pin into its real Saudi street address, building/house name,
     * and district (ArcGIS keyless `reverseGeocode` + Nominatim `reverse` fallback).
     */
    suspend fun reverseGeocodeAddress(
        point: GeoPoint,
        language: AppLanguage,
        allowOnline: Boolean
    ): SaudiPlace? = withContext(Dispatchers.IO) {
        if (!allowOnline || !GeoMath.isInsideSaudiArabia(point)) return@withContext null
        val langCode = if (language == AppLanguage.ARABIC) "AR" else "EN"
        val arcgis = runCatching {
            val url = "https://geocode.arcgis.com/arcgis/rest/services/World/GeocodeServer/reverseGeocode" +
                "?location=${point.longitude},${point.latitude}&langCode=$langCode&f=pjson"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "SaudiGPS/6.0.1 (Android; https://github.com/albrhe1466-dotcom/Saudi-GPS)")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val addrObj = JSONObject(body).optJSONObject("address") ?: return@use null
                val street = addrObj.optString("Address").ifBlank { addrObj.optString("ShortLabel") }.trim()
                val longLabel = addrObj.optString("LongLabel").ifBlank { addrObj.optString("Match_addr") }.trim()
                val city = addrObj.optString("City").ifBlank { addrObj.optString("Region") }
                    .ifBlank { if (language == AppLanguage.ARABIC) "السعودية" else "Saudi Arabia" }
                if (street.length < 2 && longLabel.length < 2) return@use null
                val titleRaw = street.ifBlank { longLabel.substringBefore(",") }
                SaudiPlace(
                    id = "pin_${(point.latitude * 10000).toInt()}_${(point.longitude * 10000).toInt()}",
                    nameEn = SaudiLanguagePurifier.toPureEnglish(titleRaw),
                    nameAr = SaudiLanguagePurifier.toPureArabic(titleRaw),
                    subtitleEn = SaudiLanguagePurifier.toPureEnglish(longLabel.ifBlank { city }).take(84),
                    subtitleAr = SaudiLanguagePurifier.toPureArabic(longLabel.ifBlank { city }).take(84),
                    regionEn = SaudiLanguagePurifier.toPureEnglish(city),
                    regionAr = SaudiLanguagePurifier.toPureArabic(city),
                    category = inferCategory("", addrObj.optString("Addr_type"), titleRaw),
                    location = point,
                    nationalAddressCode = addrObj.optString("Postal").takeIf { it.isNotBlank() },
                    isOfflineBundled = false
                )
            }
        }.getOrNull()
        if (arcgis != null) return@withContext arcgis

        runCatching {
            val langHeader = if (language == AppLanguage.ARABIC) "ar,en" else "en,ar"
            val url = "https://nominatim.openstreetmap.org/reverse?lat=${point.latitude}&lon=${point.longitude}&format=json&addressdetails=1"
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "SaudiGPS/6.0.1 (Android; https://github.com/albrhe1466-dotcom/Saudi-GPS)")
                .header("Accept-Language", langHeader)
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                val obj = JSONObject(body)
                val display = obj.optString("display_name").trim()
                val titleRaw = obj.optString("name").ifBlank { display.substringBefore(",") }.trim()
                if (titleRaw.length < 2) return@use null
                val addr = obj.optJSONObject("address")
                val city = addr?.optString("city").orEmpty()
                    .ifBlank { addr?.optString("suburb").orEmpty() }
                    .ifBlank { addr?.optString("state").orEmpty() }
                    .ifBlank { "Saudi Arabia" }
                SaudiPlace(
                    id = "pin_${(point.latitude * 10000).toInt()}_${(point.longitude * 10000).toInt()}",
                    nameEn = SaudiLanguagePurifier.toPureEnglish(titleRaw),
                    nameAr = SaudiLanguagePurifier.toPureArabic(titleRaw),
                    subtitleEn = SaudiLanguagePurifier.toPureEnglish(display).take(84),
                    subtitleAr = SaudiLanguagePurifier.toPureArabic(display).take(84),
                    regionEn = SaudiLanguagePurifier.toPureEnglish(city),
                    regionAr = SaudiLanguagePurifier.toPureArabic(city),
                    category = inferCategory(obj.optString("class"), obj.optString("type"), titleRaw),
                    location = point,
                    nationalAddressCode = addr?.optString("postcode")?.takeIf { it.isNotBlank() },
                    isOfflineBundled = false
                )
            }
        }.getOrNull()
    }

    private fun parseCoordinateQuery(query: String): GeoPoint? {
        val m = Regex("^\\s*(-?\\d{1,2}\\.\\d{2,})\\s*[,\\s]+\\s*(-?\\d{1,3}\\.\\d{2,})\\s*$").matchEntire(query)
            ?: return null
        val lat = m.groupValues[1].toDoubleOrNull() ?: return null
        val lon = m.groupValues[2].toDoubleOrNull() ?: return null
        return GeoPoint(lat, lon)
    }

    private fun inferCategory(clazz: String, type: String, name: String): PlaceCategory {
        val lower = name.lowercase()
        val combinedType = "$clazz $type".lowercase()
        val liveMatch = LiveNeighborhoodPoiEngine.classifyArcGisCategory(combinedType, name)
        if (liveMatch != null) return liveMatch
        return when {
            type.contains("aerodrome") || lower.contains("airport") || name.contains("مطار") -> PlaceCategory.AIRPORT
            type.contains("station") || clazz == "railway" || name.contains("محطة") || name.contains("مترو") -> PlaceCategory.RAILWAY
            type.contains("bus") || name.contains("حافلة") || name.contains("باص") -> PlaceCategory.BUS_STOP
            type.contains("cemetery") || type.contains("grave") || name.contains("مقبرة") || name.contains("مقابر") -> PlaceCategory.CEMETERY
            type.contains("pharmacy") || lower.contains("pharmacy") || name.contains("صيدلية") -> PlaceCategory.PHARMACY
            type.contains("hospital") || lower.contains("hospital") || name.contains("مستشفى") -> PlaceCategory.HOSPITAL
            type.contains("university") || lower.contains("university") || name.contains("جامعة") -> PlaceCategory.UNIVERSITY
            type.contains("school") || name.contains("مدرسة") -> PlaceCategory.SCHOOL
            type.contains("mosque") || lower.contains("mosque") || name.contains("مسجد") || name.contains("جامع") -> PlaceCategory.MOSQUE
            type.contains("fuel") || lower.contains("sasco") || lower.contains("aldrees") -> PlaceCategory.FUEL
            type.contains("mall") || lower.contains("mall") || name.contains("مول") || clazz == "shop" -> PlaceCategory.MALL
            type.contains("apartment") || lower.contains("serviced apartment") || lower.contains("apartments") ||
                name.contains("للشقق") || (name.contains("شقق") && (name.contains("مخدوم") || name.contains("فندقي") || name.contains("مفروش"))) ||
                name.contains("أجنحة فندقية") || name.contains("وحدات سكنية") -> PlaceCategory.SERVICED_APARTMENT
            type.contains("hotel") || lower.contains("hotel") || name.contains("فندق") -> PlaceCategory.HOTEL
            clazz == "tourism" || clazz == "historic" -> PlaceCategory.TOURISM
            type == "suburb" || type == "neighbourhood" || type == "quarter" -> PlaceCategory.DISTRICT
            else -> PlaceCategory.CITY
        }
    }

    private fun scorePlaceMatch(
        place: SaudiPlace,
        norm: String,
        strippedNorm: String,
        tokens: List<String>,
        rawUpper: String,
        regionHint: String?
    ): Int {
        val enNorm = normalizeSaudiPhonetics(GeoMath.normalizeSaudiQuery(place.nameEn))
        val arNorm = normalizeSaudiPhonetics(GeoMath.normalizeSaudiQuery(place.nameAr))
        val arStripped = stripArabicPrefixes(arNorm)
        val subEnNorm = normalizeSaudiPhonetics(GeoMath.normalizeSaudiQuery(place.subtitleEn))
        val subArNorm = normalizeSaudiPhonetics(GeoMath.normalizeSaudiQuery(place.subtitleAr))
        val regEnNorm = normalizeSaudiPhonetics(GeoMath.normalizeSaudiQuery(place.regionEn))
        val regArNorm = normalizeSaudiPhonetics(GeoMath.normalizeSaudiQuery(place.regionAr))
        val aliasNorms = place.aliases.map { normalizeSaudiPhonetics(GeoMath.normalizeSaudiQuery(it)) }
        val natCode = place.nationalAddressCode?.uppercase().orEmpty()

        val nameAndAliasBag = "$enNorm $arNorm $arStripped ${aliasNorms.joinToString(" ")}"
        val fullBag = "$nameAndAliasBag $subEnNorm $subArNorm $regEnNorm $regArNorm"
        val allTokensInName = tokens.size >= 2 && tokens.all { tok -> nameAndAliasBag.contains(tok) }
        val allTokensMatch = tokens.size >= 2 && tokens.all { tok -> fullBag.contains(tok) }

        return when {
            natCode.isNotEmpty() && natCode == rawUpper -> 130
            enNorm == norm || arNorm == norm || arStripped == strippedNorm || aliasNorms.any { it == norm } -> 115
            enNorm.startsWith(norm) || arNorm.startsWith(norm) || arStripped.startsWith(strippedNorm) -> 98
            allTokensInName -> 94
            enNorm.contains(norm) || arNorm.contains(norm) || (strippedNorm.length >= 2 && arStripped.contains(strippedNorm)) -> 84
            aliasNorms.any { it.contains(norm) || (strippedNorm.length >= 2 && stripArabicPrefixes(it).contains(strippedNorm)) } -> 80
            allTokensMatch -> 74
            natCode.contains(rawUpper) && rawUpper.length >= 3 -> 64
            subEnNorm.contains(norm) || subArNorm.contains(norm) || (strippedNorm.length >= 2 && stripArabicPrefixes(subArNorm).contains(strippedNorm)) -> 52
            regEnNorm.contains(norm) || regArNorm.contains(norm) -> 38
            regionHint != null && (enNorm.contains(regionHint) || regEnNorm.contains(regionHint)) -> 35
            else -> 0
        }
    }

    companion object {
        internal fun normalizeSaudiPhonetics(text: String): String {
            return text
                .replace("roshin", "roshn")
                .replace("roushen", "roshn")
                .replace("roshon", "roshn")
                .replace("riadh", "riyadh")
                .replace("riyad ", "riyadh ")
                .replace("jedda ", "jeddah ")
                .replace("jiddah", "jeddah")
                .replace("mecca", "makkah")
                .replace("medina", "madinah")
                .replace("khubar", "khobar")
                .replace("diriya ", "diriyah ")
                .replace("blvd", "boulevard")
                .replace("واجهه", "واجهة")
        }

        internal fun applyOnlinePhoneticFixes(raw: String): String {
            return raw
                .replace(Regex("\\broshin\\b", RegexOption.IGNORE_CASE), "Roshn")
                .replace(Regex("\\broushen\\b", RegexOption.IGNORE_CASE), "Roshn")
                .replace(Regex("\\briadh\\b", RegexOption.IGNORE_CASE), "Riyadh")
                .replace(Regex("\\bblvd\\b", RegexOption.IGNORE_CASE), "Boulevard")
                .replace("واجهه", "واجهة")
        }

        internal fun looksLikeTypedAddress(query: String): Boolean {
            val trimmed = query.trim()
            val hasBuildingOrPostal = Regex("\\b\\d{3,5}\\b").containsMatchIn(trimmed)
            val hasCommaParts = trimmed.contains(',')
            val lower = trimmed.lowercase()
            val hasStreetWord = listOf(
                "street", "st.", "road", "rd.", "avenue", "ave", "district", "exit", "way",
                "شارع", "طريق", "حي", "مخرج", "الرمز البريدي", "رقم"
            ).any { lower.contains(it) }
            return (hasBuildingOrPostal && (hasStreetWord || hasCommaParts || trimmed.length >= 8)) ||
                (hasCommaParts && hasStreetWord) ||
                GeoMath.isSaudiShortAddress(trimmed.uppercase().replace(" ", ""))
        }

        internal fun detectExplicitCityCenter(query: String): GeoPoint? {
            val lower = query.lowercase()
            return when {
                lower.contains("riyadh") || lower.contains("الرياض") -> GeoPoint(24.7136, 46.6753)
                lower.contains("jeddah") || lower.contains("jidda") || lower.contains("جدة") || lower.contains("جده") -> GeoPoint(21.4858, 39.1925)
                lower.contains("makkah") || lower.contains("mecca") || lower.contains("مكة") || lower.contains("مكه") -> GeoPoint(21.4225, 39.8262)
                lower.contains("madinah") || lower.contains("medina") || lower.contains("المدينة") || lower.contains("المدينه") -> GeoPoint(24.4672, 39.6112)
                lower.contains("dammam") || lower.contains("الدمام") -> GeoPoint(26.4207, 50.0888)
                lower.contains("khobar") || lower.contains("الخبر") -> GeoPoint(26.2172, 50.1971)
                lower.contains("taif") || lower.contains("الطائف") -> GeoPoint(21.2703, 40.4158)
                lower.contains("abha") || lower.contains("أبها") || lower.contains("ابها") -> GeoPoint(18.2164, 42.5053)
                lower.contains("tabuk") || lower.contains("تبوك") -> GeoPoint(28.3838, 36.5550)
                lower.contains("buraydah") || lower.contains("بريدة") || lower.contains("القصيم") -> GeoPoint(26.3260, 43.9750)
                lower.contains("hail") || lower.contains("حائل") -> GeoPoint(27.5114, 41.7208)
                lower.contains("jazan") || lower.contains("جازان") -> GeoPoint(16.8892, 42.5511)
                lower.contains("najran") || lower.contains("نجران") -> GeoPoint(17.5656, 44.2289)
                lower.contains("baha") || lower.contains("الباحة") -> GeoPoint(20.0129, 41.4677)
                lower.contains("sakaka") || lower.contains("سكاكا") || lower.contains("الجوف") -> GeoPoint(29.9697, 40.2064)
                lower.contains("arar") || lower.contains("عرعر") -> GeoPoint(30.9753, 41.0381)
                else -> null
            }
        }
    }
}
