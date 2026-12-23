package com.example.engine

import android.content.Context
import coil.Coil
import coil.request.ImageRequest
import com.example.model.GeoMath
import com.example.model.PlaceCategory
import com.example.model.PlacePhoto
import com.example.model.SaudiPlace
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

/**
 * Keyless Verified Saudi-Destination Multi-Photo Engine for Saudi GPS v6.2.0.
 *
 * Strictly fetches up to 4 genuine photographs of the ACTUAL destination inside Saudi Arabia:
 *  1. OpenStreetMap exact-coordinate `wikimedia_commons` / `wikidata` lookup right at `place.location`
 *  2. Wikipedia EN & AR (search + geosearch) with STRICT Saudi coordinate/context verification + lead photo (`page_image_free`) + Wikidata P17=Q851 / P18 / P373
 *  3. Wikimedia Commons geotagged photos physically captured AT `place.location` inside Saudi Arabia
 *  4. Wikimedia Commons search strictly gated by Saudi Arabia coordinates/categories/context
 *
 * ZERO random worldwide web search (Openverse removed). Strictly rejects non-Saudi articles,
 * castles/landmarks abroad, plants, flowers, animals, logos, SVG icons, maps, flags, and diagrams.
 */
class PlacePhotoEngine(context: Context) {

    private val appContext = context.applicationContext
    private val cacheFile = File(appContext.filesDir, "place_photos_v7.json")
    private val memoryCache = ConcurrentHashMap<String, List<PlacePhoto>>()
    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    @Volatile
    private var diskLoaded = false

    private fun ensureDiskLoaded() {
        if (diskLoaded) return
        synchronized(this) {
            if (diskLoaded) return
            diskLoaded = true
            if (!cacheFile.exists() || cacheFile.length() <= 2L) return
            runCatching {
                val root = JSONObject(cacheFile.readText())
                val keys = root.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val arr = root.optJSONArray(key) ?: continue
                    val list = mutableListOf<PlacePhoto>()
                    for (i in 0 until arr.length()) {
                        val o = arr.optJSONObject(i) ?: continue
                        val thumb = o.optString("thumb")
                        val full = o.optString("full").ifBlank { thumb }
                        if (thumb.isBlank()) continue
                        list.add(
                            PlacePhoto(
                                id = o.optString("id", "$key-$i"),
                                thumbnailUrl = thumb,
                                fullUrl = full,
                                caption = o.optString("caption"),
                                sourceLabel = o.optString("source")
                            )
                        )
                    }
                    if (list.isNotEmpty()) {
                        memoryCache[key] = list.take(MAX_PHOTOS)
                    }
                }
            }
        }
    }

    private fun persistCache() {
        runCatching {
            val root = JSONObject()
            val entries = memoryCache.entries.toList().takeLast(MAX_CACHED_PLACES)
            for ((key, photos) in entries) {
                val arr = JSONArray()
                for (p in photos) {
                    arr.put(
                        JSONObject()
                            .put("id", p.id)
                            .put("thumb", p.thumbnailUrl)
                            .put("full", p.fullUrl)
                            .put("caption", p.caption)
                            .put("source", p.sourceLabel)
                    )
                }
                root.put(key, arr)
            }
            cacheFile.writeText(root.toString())
        }
    }

    suspend fun fetchPhotosForPlace(place: SaudiPlace, isOnline: Boolean): List<PlacePhoto> =
        withContext(Dispatchers.IO) {
            ensureDiskLoaded()

            if (isGenericDroppedPin(place.nameEn) && isGenericDroppedPin(place.nameAr)) {
                return@withContext emptyList()
            }

            val cacheKey = place.id.ifBlank { "${place.nameEn}_${place.location.latitude}_${place.location.longitude}" }
            memoryCache[cacheKey]?.let { return@withContext it }
            if (!isOnline) return@withContext emptyList()

            val cleanEn = cleanQueryName(place.nameEn)
            val cleanAr = cleanQueryName(place.nameAr)
            if (cleanEn.length < 3 && cleanAr.length < 3) return@withContext emptyList()

            val collected = mutableListOf<PlacePhoto>()
            val seenStems = HashSet<String>()

            fun addIfUnique(photo: PlacePhoto): Boolean {
                if (collected.size >= MAX_PHOTOS) return false
                val stem = normalizedFileStem(photo.caption.ifBlank { photo.thumbnailUrl })
                if (stem.isBlank() || !seenStems.add(stem)) return false
                if (!seenStems.add(photo.thumbnailUrl.lowercase())) return false
                collected.add(photo)
                return true
            }

            val (osmPhotos, wikiPhotos, geoPhotos, commonsPhotos) = coroutineScope {
                val o = async {
                    runCatching { fetchOsmVerifiedDestinationPhotos(place, cleanEn, cleanAr) }.getOrDefault(emptyList())
                }
                val a = async {
                    runCatching { fetchWikipediaAndWikidataPhotos(place, cleanEn, cleanAr) }.getOrDefault(emptyList())
                }
                val c = async {
                    runCatching { fetchCommonsGeoPhotos(place, cleanEn, cleanAr) }.getOrDefault(emptyList())
                }
                val b = async {
                    runCatching { fetchCommonsSearchPhotos(place, cleanEn, cleanAr) }.getOrDefault(emptyList())
                }
                QuadPhotos(o.await(), a.await(), c.await(), b.await())
            }

            // Prefer exact-coordinate OSM/Wikipedia/geotagged Saudi photos first, then Saudi-verified Commons search.
            // ZERO random worldwide Openverse web search!
            osmPhotos.forEach { addIfUnique(it) }
            wikiPhotos.forEach { addIfUnique(it) }
            geoPhotos.forEach { addIfUnique(it) }
            commonsPhotos.forEach { addIfUnique(it) }

            if (collected.isNotEmpty()) {
                memoryCache[cacheKey] = collected.toList()
                persistCache()
                warmThumbnailsToDisk(collected)
            }
            collected.toList()
        }

    private data class QuadPhotos(
        val osm: List<PlacePhoto>,
        val wiki: List<PlacePhoto>,
        val geo: List<PlacePhoto>,
        val commons: List<PlacePhoto>
    )

    /**
     * Checks OpenStreetMap elements directly at the destination's exact Saudi coordinates (±200m)
     * for verified `wikimedia_commons` or `wikidata` tags belonging to this exact building/landmark.
     */
    private fun fetchOsmVerifiedDestinationPhotos(
        place: SaudiPlace,
        cleanEn: String,
        cleanAr: String
    ): List<PlacePhoto> {
        if (!GeoMath.isInsideSaudiArabia(place.location)) return emptyList()
        val half = 0.0020
        val url = String.format(
            java.util.Locale.US,
            "https://api.openstreetmap.org/api/0.6/map.json?bbox=%.5f,%.5f,%.5f,%.5f",
            place.location.longitude - half,
            place.location.latitude - half,
            place.location.longitude + half,
            place.location.latitude + half
        )
        val elements = getJson(url)?.optJSONArray("elements") ?: return emptyList()
        val candidateFiles = LinkedHashSet<String>()
        val candidateQids = LinkedHashSet<String>()

        for (i in 0 until elements.length()) {
            val el = elements.optJSONObject(i) ?: continue
            val tags = el.optJSONObject("tags") ?: continue
            val wc = tags.optString("wikimedia_commons").trim()
            val wd = tags.optString("wikidata").trim()
            if (wc.isBlank() && wd.isBlank()) continue

            val osmName = listOf(tags.optString("name:en"), tags.optString("name:ar"), tags.optString("name"))
                .filter { it.isNotBlank() }
                .joinToString(" ")
            if (osmName.isNotBlank() && !isRelevantPhotoTitle(osmName, "", cleanEn, cleanAr, place.category)) {
                continue
            }
            if (wc.startsWith("File:", ignoreCase = true) || wc.startsWith("ملف:")) {
                if (isAcceptableImageFile(wc, place.category)) {
                    candidateFiles.add(normalizeCommonsFileTitle(wc))
                }
            } else if (wc.startsWith("Category:", ignoreCase = true)) {
                val catEnc = URLEncoder.encode(wc, "UTF-8")
                val cmUrl = "https://commons.wikimedia.org/w/api.php?action=query&list=categorymembers&cmtitle=$catEnc&cmtype=file&cmlimit=8&format=json"
                val members = getJson(cmUrl)?.optJSONObject("query")?.optJSONArray("categorymembers")
                if (members != null) {
                    for (m in 0 until members.length()) {
                        val fn = members.optJSONObject(m)?.optString("title").orEmpty()
                        if (isAcceptableImageFile(fn, place.category)) {
                            candidateFiles.add(normalizeCommonsFileTitle(fn))
                        }
                    }
                }
            }
            if (wd.startsWith("Q")) candidateQids.add(wd)
        }

        if (candidateFiles.size < MAX_PHOTOS && candidateQids.isNotEmpty()) {
            pullWikidataSaudiImages(candidateQids.take(2), place.category, candidateFiles)
        }
        if (candidateFiles.isEmpty()) return emptyList()
        return resolveCommonsImageInfos(candidateFiles.take(8), "OSM/Wikimedia")
    }

    private fun warmThumbnailsToDisk(photos: List<PlacePhoto>) {
        runCatching {
            val loader = Coil.imageLoader(appContext)
            for (photo in photos) {
                val req = ImageRequest.Builder(appContext)
                    .data(photo.thumbnailUrl)
                    .addHeader("User-Agent", USER_AGENT)
                    .build()
                loader.enqueue(req)
            }
        }
    }

    private fun fetchWikipediaAndWikidataPhotos(
        place: SaudiPlace,
        cleanEn: String,
        cleanAr: String
    ): List<PlacePhoto> {
        val candidateFiles = LinkedHashSet<String>()
        val verifiedQids = LinkedHashSet<String>()

        fun processWikiPages(pagesObj: JSONObject?) {
            if (pagesObj == null) return
            val keys = pagesObj.keys()
            while (keys.hasNext()) {
                val p = pagesObj.optJSONObject(keys.next()) ?: continue
                val pageTitle = p.optString("title").trim()
                if (pageTitle.isBlank()) continue
                val lowerTitle = pageTitle.lowercase()
                if (lowerTitle.startsWith("list of ") || pageTitle.startsWith("قائمة ")) continue

                // Enforce distinctive-token gate on the article title itself
                if (!isRelevantPhotoTitle(pageTitle, "", cleanEn, cleanAr, place.category)) continue

                val pageProps = p.optJSONObject("pageprops")
                val shortDesc = pageProps?.optString("wikibase-shortdesc").orEmpty()
                val extract = p.optString("extract").orEmpty()
                val coordsArr = p.optJSONArray("coordinates")
                var articleCoord: com.example.model.GeoPoint? = null
                if (coordsArr != null && coordsArr.length() > 0) {
                    val c0 = coordsArr.optJSONObject(0)
                    val cLat = c0?.optDouble("lat", Double.NaN) ?: Double.NaN
                    val cLon = c0?.optDouble("lon", Double.NaN) ?: Double.NaN
                    if (cLat.isFinite() && cLon.isFinite()) {
                        articleCoord = com.example.model.GeoPoint(cLat, cLon)
                    }
                }

                // STRICT SAUDI ARABIA VERIFICATION GATE:
                // - If article has coordinates: MUST be inside Saudi Arabia AND within 12 km (unless nationwide brand chain).
                // - If article has NO coordinates: shortdesc/extract MUST explicitly mention Saudi Arabia / Saudi city / province!
                //   (Blocks unrelated abroad articles like "روشن (حصن)" castles in Scotland/Damascus!)
                if (!isVerifiedSaudiArticle(articleCoord, "$pageTitle $shortDesc $extract", place)) {
                    continue
                }

                val qid = pageProps?.optString("wikibase_item").orEmpty()
                if (qid.startsWith("Q")) verifiedQids.add(qid)

                // Always prioritize the article's official lead photo (`page_image_free`) first!
                val leadImg = pageProps?.optString("page_image_free").orEmpty().trim()
                if (leadImg.isNotBlank() && isAcceptableImageFile(leadImg, place.category)) {
                    candidateFiles.add(normalizeCommonsFileTitle(leadImg.replace('_', ' ')))
                }

                val imgs = p.optJSONArray("images") ?: continue
                for (i in 0 until imgs.length()) {
                    val fn = imgs.optJSONObject(i)?.optString("title").orEmpty()
                    if (isAcceptableImageFile(fn, place.category)) {
                        candidateFiles.add(normalizeCommonsFileTitle(fn))
                    }
                }
            }
        }

        val wikiProps = "images|coordinates|pageprops|extracts&exintro=1&exchars=260&explaintext=1"
        val wikiGeoRadius = if (place.category == PlaceCategory.CITY || place.category == PlaceCategory.DISTRICT) 1500 else 500
        if (cleanEn.length >= 3) {
            val enc = URLEncoder.encode(cleanEn, "UTF-8")
            val searchUrl = "https://en.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=$enc&gsrlimit=3&prop=$wikiProps&imlimit=12&format=json"
            getJson(searchUrl)?.optJSONObject("query")?.optJSONObject("pages")?.let { processWikiPages(it) }

            if (candidateFiles.size < 4 && !cleanEn.lowercase().contains("saudi")) {
                val encSa = URLEncoder.encode("$cleanEn ${place.regionEn} Saudi Arabia", "UTF-8")
                val saSearchUrl = "https://en.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=$encSa&gsrlimit=2&prop=$wikiProps&imlimit=12&format=json"
                getJson(saSearchUrl)?.optJSONObject("query")?.optJSONObject("pages")?.let { processWikiPages(it) }
            }

            val geoUrl = "https://en.wikipedia.org/w/api.php?action=query&generator=geosearch&ggscoord=${place.location.latitude}|${place.location.longitude}&ggsradius=$wikiGeoRadius&ggslimit=3&prop=$wikiProps&imlimit=10&format=json"
            getJson(geoUrl)?.optJSONObject("query")?.optJSONObject("pages")?.let { processWikiPages(it) }
        }

        if (cleanAr.length >= 3 && candidateFiles.size < 6) {
            val enc = URLEncoder.encode(cleanAr, "UTF-8")
            val searchUrl = "https://ar.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=$enc&gsrlimit=3&prop=$wikiProps&imlimit=12&format=json"
            getJson(searchUrl)?.optJSONObject("query")?.optJSONObject("pages")?.let { processWikiPages(it) }

            if (place.category == PlaceCategory.CITY && candidateFiles.size < 4 && !cleanAr.startsWith("محافظة ")) {
                val govEnc = URLEncoder.encode("محافظة $cleanAr", "UTF-8")
                val govUrl = "https://ar.wikipedia.org/w/api.php?action=query&generator=search&gsrsearch=$govEnc&gsrlimit=2&prop=$wikiProps&imlimit=12&format=json"
                getJson(govUrl)?.optJSONObject("query")?.optJSONObject("pages")?.let { processWikiPages(it) }
            }

            val geoUrl = "https://ar.wikipedia.org/w/api.php?action=query&generator=geosearch&ggscoord=${place.location.latitude}|${place.location.longitude}&ggsradius=$wikiGeoRadius&ggslimit=3&prop=$wikiProps&imlimit=10&format=json"
            getJson(geoUrl)?.optJSONObject("query")?.optJSONObject("pages")?.let { processWikiPages(it) }
        }

        // If < 4 files and we have a verified Saudi Wikidata QID, pull P18 image & P373 Commons category
        if (candidateFiles.size < 4 && verifiedQids.isNotEmpty()) {
            pullWikidataSaudiImages(verifiedQids.take(2), place.category, candidateFiles)
        }

        if (candidateFiles.isEmpty()) return emptyList()
        return resolveCommonsImageInfos(candidateFiles.take(12), "Wikimedia")
    }

    private fun pullWikidataSaudiImages(
        qids: List<String>,
        category: PlaceCategory,
        candidateFiles: LinkedHashSet<String>
    ) {
        if (qids.isEmpty()) return
        val ids = qids.joinToString("|")
        val wdUrl = "https://www.wikidata.org/w/api.php?action=wbgetentities&ids=$ids&props=claims&format=json"
        val entities = getJson(wdUrl)?.optJSONObject("entities") ?: return
        for (qid in qids) {
            val claims = entities.optJSONObject(qid)?.optJSONObject("claims") ?: continue
            // If country (P17) is explicitly set on Wikidata, require Saudi Arabia (Q851)!
            val p17 = claims.optJSONArray("P17")
            if (p17 != null && p17.length() > 0) {
                var isSaudi = false
                for (cIdx in 0 until p17.length()) {
                    val countryId = p17.optJSONObject(cIdx)
                        ?.optJSONObject("mainsnak")
                        ?.optJSONObject("datavalue")
                        ?.optJSONObject("value")
                        ?.optString("id")
                        .orEmpty()
                    if (countryId == "Q851") {
                        isSaudi = true
                        break
                    }
                }
                if (!isSaudi) continue
            }

            // P18: official main image
            val p18 = claims.optJSONArray("P18")
            if (p18 != null) {
                for (i in 0 until minOf(p18.length(), 2)) {
                    val imgName = p18.optJSONObject(i)
                        ?.optJSONObject("mainsnak")
                        ?.optJSONObject("datavalue")
                        ?.optString("value")
                        .orEmpty()
                    if (imgName.isNotBlank() && isAcceptableImageFile(imgName, category)) {
                        candidateFiles.add(normalizeCommonsFileTitle(imgName))
                    }
                }
            }

            // P373: Wikimedia Commons category
            val p373 = claims.optJSONArray("P373") ?: continue
            val catName = p373.optJSONObject(0)
                ?.optJSONObject("mainsnak")
                ?.optJSONObject("datavalue")
                ?.optString("value")
                .orEmpty()
            if (catName.isBlank()) continue
            val catEnc = URLEncoder.encode("Category:$catName", "UTF-8")
            val cmUrl = "https://commons.wikimedia.org/w/api.php?action=query&list=categorymembers&cmtitle=$catEnc&cmtype=file&cmlimit=10&format=json"
            val members = getJson(cmUrl)?.optJSONObject("query")?.optJSONArray("categorymembers") ?: continue
            for (m in 0 until members.length()) {
                val fn = members.optJSONObject(m)?.optString("title").orEmpty()
                if (isAcceptableImageFile(fn, category)) {
                    candidateFiles.add(normalizeCommonsFileTitle(fn))
                }
            }
        }
    }

    private fun fetchCommonsSearchPhotos(
        place: SaudiPlace,
        cleanEn: String,
        cleanAr: String
    ): List<PlacePhoto> {
        val queries = buildList {
            if (cleanEn.length >= 3) {
                val hasCityOrSaudi = SAUDI_LOCATION_HINTS.any { cleanEn.lowercase().contains(it) }
                add(if (hasCityOrSaudi) cleanEn else "$cleanEn ${place.regionEn} Saudi Arabia".trim())
            }
            if (cleanAr.length >= 3) add("$cleanAr ${place.regionAr}".trim())
        }
        val out = mutableListOf<PlacePhoto>()
        for (q in queries) {
            val enc = URLEncoder.encode(q, "UTF-8")
            val url = "https://commons.wikimedia.org/w/api.php?action=query&generator=search&gsrsearch=$enc&gsrnamespace=6&gsrlimit=12&prop=imageinfo|coordinates|categories&cllimit=12&iiprop=url|mime|size&iiurlwidth=720&format=json"
            val pages = getJson(url)?.optJSONObject("query")?.optJSONObject("pages") ?: continue
            val keys = pages.keys()
            while (keys.hasNext()) {
                val p = pages.optJSONObject(keys.next()) ?: continue
                val title = p.optString("title")
                if (!isAcceptableImageFile(title, place.category)) continue

                val catsArr = p.optJSONArray("categories")
                val categoriesText = buildString {
                    if (catsArr != null) {
                        for (c in 0 until catsArr.length()) {
                            append(catsArr.optJSONObject(c)?.optString("title").orEmpty()).append(' ')
                        }
                    }
                }
                if (!isRelevantPhotoTitle(title, categoriesText, cleanEn, cleanAr, place.category)) continue

                // STRICT SAUDI DESTINATION GATE: must either be geotagged near this Saudi place OR explicitly categorized/titled in Saudi Arabia!
                val c0 = p.optJSONArray("coordinates")?.optJSONObject(0)
                val cLat = c0?.optDouble("lat", Double.NaN) ?: Double.NaN
                val cLon = c0?.optDouble("lon", Double.NaN) ?: Double.NaN
                val imgCoord = if (cLat.isFinite() && cLon.isFinite()) com.example.model.GeoPoint(cLat, cLon) else null
                if (!isVerifiedSaudiArticle(imgCoord, "$title $categoriesText", place)) continue

                val photo = parseImageInfoPage(p, "Commons") ?: continue
                out.add(photo)
            }
            if (out.size >= MAX_PHOTOS) break
        }
        return out
    }

    private fun fetchCommonsGeoPhotos(
        place: SaudiPlace,
        cleanEn: String,
        cleanAr: String
    ): List<PlacePhoto> {
        if (!GeoMath.isInsideSaudiArabia(place.location)) return emptyList()
        val geoRadius = when (place.category) {
            PlaceCategory.CITY, PlaceCategory.DISTRICT -> 1500
            else -> 350
        }
        val url = "https://commons.wikimedia.org/w/api.php?action=query&generator=geosearch&ggscoord=${place.location.latitude}|${place.location.longitude}&ggsradius=$geoRadius&ggsnamespace=6&ggslimit=12&prop=imageinfo|coordinates&iiprop=url|mime|size&iiurlwidth=720&format=json"
        val pages = getJson(url)?.optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
        val out = mutableListOf<PlacePhoto>()
        val keys = pages.keys()
        while (keys.hasNext()) {
            val p = pages.optJSONObject(keys.next()) ?: continue
            val title = p.optString("title")
            if (!isAcceptableImageFile(title, place.category)) continue
            val lower = title.lowercase()
            if (GEO_NOISE_WORDS.any { lower.contains(it) }) continue

            val matchesName = isRelevantPhotoTitle(title, "", cleanEn, cleanAr, place.category)
            var withinTightLandmarkRadius = false
            val maxGeoDistM = when {
                place.category == PlaceCategory.CITY -> 1200.0
                place.category in PHYSICAL_LANDMARK_CATEGORIES -> 200.0
                place.category in TIGHT_POI_GEO_CATEGORIES -> 75.0
                else -> 0.0
            }
            if (!matchesName && maxGeoDistM > 0.0) {
                val c0 = p.optJSONArray("coordinates")?.optJSONObject(0)
                val cLat = c0?.optDouble("lat", Double.NaN) ?: Double.NaN
                val cLon = c0?.optDouble("lon", Double.NaN) ?: Double.NaN
                if (cLat.isFinite() && cLon.isFinite()) {
                    val imgPt = com.example.model.GeoPoint(cLat, cLon)
                    val d = GeoMath.distanceMeters(place.location, imgPt)
                    withinTightLandmarkRadius = GeoMath.isInsideSaudiArabia(imgPt) && d <= maxGeoDistM
                }
            }
            if (!matchesName && !withinTightLandmarkRadius) continue
            parseImageInfoPage(p, "Commons")?.let { out.add(it) }
        }
        return out
    }

    private fun resolveCommonsImageInfos(fileTitles: List<String>, sourceLabel: String): List<PlacePhoto> {
        val joined = URLEncoder.encode(fileTitles.joinToString("|"), "UTF-8")
        val url = "https://commons.wikimedia.org/w/api.php?action=query&titles=$joined&prop=imageinfo&iiprop=url|mime|size&iiurlwidth=720&format=json"
        val pages = getJson(url)?.optJSONObject("query")?.optJSONObject("pages") ?: return emptyList()
        val out = mutableListOf<PlacePhoto>()
        val keys = pages.keys()
        while (keys.hasNext()) {
            val p = pages.optJSONObject(keys.next()) ?: continue
            parseImageInfoPage(p, sourceLabel)?.let { out.add(it) }
        }
        return out
    }

    private fun parseImageInfoPage(pageObj: JSONObject, sourceLabel: String): PlacePhoto? {
        val title = pageObj.optString("title")
        val iiArr = pageObj.optJSONArray("imageinfo") ?: return null
        val ii = iiArr.optJSONObject(0) ?: return null
        val mime = ii.optString("mime").lowercase()
        if (mime != "image/jpeg" && mime != "image/png" && mime != "image/webp") return null
        val width = ii.optInt("width", 0)
        val height = ii.optInt("height", 0)
        if (width < 320 || height < 200) return null
        val thumb = ii.optString("thumburl").ifBlank { ii.optString("url") }
        val full = ii.optString("url").ifBlank { thumb }
        if (thumb.isBlank()) return null
        val caption = title.removePrefix("File:").removePrefix("ملف:")
            .substringBeforeLast('.')
            .replace('_', ' ')
            .trim()
        return PlacePhoto(
            id = "wm_${pageObj.optLong("pageid", caption.hashCode().toLong())}",
            thumbnailUrl = thumb,
            fullUrl = full,
            caption = caption,
            sourceLabel = sourceLabel
        )
    }

    private fun getJson(url: String): JSONObject? {
        return runCatching {
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", USER_AGENT)
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                JSONObject(body)
            }
        }.getOrNull()
    }

    companion object {
        const val USER_AGENT = "SaudiGPS/6.2.0 (Android; https://github.com/albrhe1466-dotcom/Saudi-GPS)"
        private const val MAX_PHOTOS = 4
        private const val MAX_CACHED_PLACES = 240

        private val SAUDI_LOCATION_HINTS = listOf(
            "riyadh", "jeddah", "makkah", "mecca", "madinah", "medina", "dammam", "khobar", "dhahran",
            "saudi", "ksa", "alula", "diriyah", "abha", "taif", "buraydah", "qassim", "tabuk", "hail",
            "jazan", "najran", "baha", "sakaka", "jouf", "arar", "yanbu", "jubail", "qatif", "hofuf",
            "ahsa", "khamis", "neom", "asir", "najd", "hijaz", "hejaz",
            "السعودية", "المملكة العربية السعودية", "الرياض", "جدة", "مكة", "المدينة", "الدمام", "الخبر",
            "الظهران", "الطائف", "أبها", "تبوك", "حائل", "بريدة", "القصيم", "جازان", "نجران", "الباحة",
            "سكاكا", "الجوف", "عرعر", "ينبع", "الجبيل", "القطيف", "الأحساء", "العلا", "الدرعية", "عسير", "نيوم"
        )

        private val NATIONWIDE_CHAIN_CATEGORIES = setOf(
            PlaceCategory.RESTAURANT,
            PlaceCategory.CAFE,
            PlaceCategory.BOOKSTORE,
            PlaceCategory.PHARMACY,
            PlaceCategory.GROCERY,
            PlaceCategory.FUEL,
            PlaceCategory.SERVICED_APARTMENT
        )

        private val PHYSICAL_LANDMARK_CATEGORIES = setOf(
            PlaceCategory.MALL,
            PlaceCategory.HOTEL,
            PlaceCategory.SERVICED_APARTMENT,
            PlaceCategory.HOSPITAL,
            PlaceCategory.MOSQUE,
            PlaceCategory.AIRPORT,
            PlaceCategory.UNIVERSITY,
            PlaceCategory.TOURISM,
            PlaceCategory.RAILWAY
        )

        private val TIGHT_POI_GEO_CATEGORIES = setOf(
            PlaceCategory.RESTAURANT,
            PlaceCategory.CAFE,
            PlaceCategory.PHARMACY
        )

        private val GENERIC_PIN_NAMES = setOf(
            "dropped pin", "custom start point", "pin",
            "دبوس على الخريطة", "نقطة بداية على الخريطة", "موقع محدد"
        )

        private val BAD_EXTENSIONS = listOf(".svg", ".tif", ".tiff", ".pdf", ".ogg", ".ogv", ".webm")

        private val BAD_KEYWORDS = setOf(
            "logo", "wordmark", "flag", "icon", "map", "seal", "coat of arms", "coat_of_arms",
            "emblem", "symbol", "commons-logo", "wiki", "portrait", "location", "plan",
            "blank", "ambox", "stub", "question_book", "edit-clear", "arrow", "diagram",
            "chart", "signature", "coin", "stamp", "banner",
            "خريطة", "شعار", "علم", "أيقونة", "مخطط", "توقيع"
        )

        private val PLANT_ANIMAL_KEYWORDS = setOf(
            "plant", "flower", "flora", "botany", "leaf", "leaves", "fern", "herb", "weed",
            "cactus", "succulent", "blossom", "petal", "seed", "sprout", "fungus", "mushroom",
            "moss", "algae", "insect", "butterfly", "beetle", "spider", "bird", "lizard",
            "snake", "frog", "phoenix dactylifera", "phoenix_dactylifera", "date palm",
            "date_palm", "palm tree", "palm_tree", "foliage", "potted", "houseplant",
            "نبات", "زهرة", "وردة", "نخلة", "شجرة", "حشرة", "طائر"
        )

        private val GEO_NOISE_WORDS = listOf("atm ", "atm_", "bank card", "selfie", "lucid air", "rear view", "car interior", "license plate")

        private val MAJOR_CITY_STOP_WORDS = setOf(
            "riyadh", "jeddah", "makkah", "madinah", "dammam", "khobar",
            "الرياض", "جدة", "مكة", "المدينة", "الدمام", "الخبر"
        )

        private val STOP_WORDS = setOf(
            "al", "ar", "as", "at", "el", "the", "of", "in", "and", "saudi", "arabia",
            "mall", "center", "centre", "park", "hotel", "mosque", "hospital", "clinic",
            "pharmacy", "restaurant", "cafe", "coffee", "shop", "market", "markets", "store",
            "station", "airport", "university", "school", "tower", "district", "street", "road",
            "branch", "international", "grand", "city", "plaza", "square", "king", "prince",
            "bin", "ibn", "dr", "world", "heritage", "site", "historic", "unesco",
            "serviced", "apartment", "apartments", "aparthotel", "suites", "suite", "furnished",
            "governorate", "province", "town", "village", "resort", "medical",
            "front", "waterfront", "corniche", "boulevard", "terrace", "walk", "zone",
            "avenue", "view", "royal", "gate", "oasis", "crown", "star", "garden", "valley",
            "bridge", "palace", "house", "home", "expo", "new", "old", "north", "south",
            "east", "west", "central", "national",
            "مول", "مجمع", "سوق", "أسواق", "اسواق", "حديقة", "بارك", "فندق", "برج", "مركز",
            "مسجد", "جامع", "مستشفى", "عيادة", "عيادات", "صيدلية", "مطعم", "مقهى", "كافيه",
            "محطة", "مطار", "جامعة", "مدرسة", "حي", "شارع", "طريق", "السعودية",
            "شقق", "مخدومة", "فندقية", "مفروشة", "أجنحة", "وحدات", "سكنية",
            "محافظة", "منطقة", "قرية", "مدينة", "منتجع", "طبي",
            "واجهة", "واجهه", "كورنيش", "بوليفارد", "قصر", "بوابة", "واحة", "تراس", "معرض"
        )

        /**
         * Strict Saudi Arabia verification gate for Wikipedia articles & Wikimedia Commons search results:
         * - If coordinates exist: MUST be inside Saudi Arabia AND within 12 km of `place.location` (unless nationwide brand chain).
         * - If coordinates are absent: title/shortdesc/extract/categories MUST explicitly anchor to Saudi Arabia or the place's Saudi region.
         */
        internal fun isVerifiedSaudiArticle(
            articleCoord: com.example.model.GeoPoint?,
            contextText: String,
            place: SaudiPlace
        ): Boolean {
            if (articleCoord != null) {
                if (!GeoMath.isInsideSaudiArabia(articleCoord)) return false
                if (place.category !in NATIONWIDE_CHAIN_CATEGORIES) {
                    val distM = GeoMath.distanceMeters(place.location, articleCoord)
                    if (distM > 12_000.0) return false
                }
                return true
            }
            return isSaudiContextText(contextText, place.regionEn, place.regionAr)
        }

        internal fun isSaudiContextText(
            text: String,
            regionEn: String = "",
            regionAr: String = ""
        ): Boolean {
            val low = text.lowercase()
            if (SAUDI_LOCATION_HINTS.any { low.contains(it) }) return true
            val rEn = regionEn.trim().lowercase()
            if (rEn.length >= 3 && low.contains(rEn)) return true
            val rAr = regionAr.trim()
            if (rAr.length >= 3 && text.contains(rAr)) return true
            return false
        }

        internal fun isGenericDroppedPin(name: String): Boolean {
            val low = name.trim().lowercase()
            return low.isBlank() || low in GENERIC_PIN_NAMES
        }

        internal fun cleanQueryName(raw: String): String {
            return raw
                .replace(Regex("\\s*[—–•]\\s*.*$"), "")
                .replace(Regex("\\s+-\\s+.*$"), "")
                .replace(Regex("\\([^)]*\\)"), "")
                .replace("UNESCO World Heritage Site", "", ignoreCase = true)
                .replace(Regex("\\s+"), " ")
                .trim()
        }

        internal fun normalizeCommonsFileTitle(raw: String): String {
            val trimmed = raw.trim()
            return when {
                trimmed.startsWith("ملف:") -> "File:" + trimmed.removePrefix("ملف:")
                trimmed.startsWith("File:") -> trimmed
                else -> "File:$trimmed"
            }
        }

        internal fun normalizedFileStem(rawTitle: String): String {
            return rawTitle
                .trim()
                .removePrefix("File:")
                .removePrefix("file:")
                .removePrefix("ملف:")
                .substringBefore('?')
                .substringBeforeLast('.')
                .lowercase()
                .replace(Regex("[_\\s-]+"), " ")
                .trim()
        }

        internal fun isAcceptableImageFile(filename: String, category: PlaceCategory): Boolean {
            val low = filename.lowercase()
            if (BAD_EXTENSIONS.any { low.endsWith(it) }) return false
            if (!low.endsWith(".jpg") && !low.endsWith(".jpeg") && !low.endsWith(".png") && !low.endsWith(".webp")) {
                return false
            }
            if (BAD_KEYWORDS.any { low.contains(it) }) return false
            if (category != PlaceCategory.PARK && PLANT_ANIMAL_KEYWORDS.any { low.contains(it) }) return false
            return true
        }

        /**
         * Ironclad pure relevance gate ensuring returned photos genuinely belong to the exact
         * searched/selected Saudi place — ZERO random plants, logos, maps, or wrong malls/parks!
         */
        internal fun isRelevantPhotoTitle(
            title: String,
            tagsText: String,
            placeEn: String,
            placeAr: String,
            category: PlaceCategory
        ): Boolean {
            val combined = "$title $tagsText".lowercase().replace('_', ' ').replace('-', ' ')
            if (combined.isBlank()) return false
            if (combined.startsWith("list of ") || title.trim().startsWith("قائمة ")) return false
            if (BAD_EXTENSIONS.any { combined.contains(it) }) return false
            if (BAD_KEYWORDS.any { combined.contains(it) }) return false
            if (category != PlaceCategory.PARK && PLANT_ANIMAL_KEYWORDS.any { combined.contains(it) }) {
                return false
            }

            val enTokens = tokenize(cleanQueryName(placeEn))
            val arTokens = tokenize(cleanQueryName(placeAr))
            val activeStopWords = if (category == PlaceCategory.CITY) STOP_WORDS else STOP_WORDS + MAJOR_CITY_STOP_WORDS
            val distinctEn = enTokens.filter { it !in activeStopWords }
            val distinctAr = arTokens.filter { it !in activeStopWords }

            // If we have distinctive (non-generic) tokens, require at least one distinctive token match!
            if (distinctEn.isNotEmpty() || distinctAr.isNotEmpty()) {
                val hitDistinctEn = distinctEn.any { tokenMatches(combined, it) }
                val hitDistinctAr = distinctAr.any { tokenMatches(combined, it) }
                return hitDistinctEn || hitDistinctAr
            }

            // When all tokens are generic (e.g., "Riyadh Park" / "الرياض بارك"), require full 2+ word phrase!
            val cleanEnPhrase = enTokens.joinToString(" ")
            val cleanArPhrase = arTokens.joinToString(" ")
            val hitEnPhrase = enTokens.size >= 2 && combined.contains(cleanEnPhrase)
            val hitArPhrase = arTokens.size >= 2 && combined.contains(cleanArPhrase)
            return hitEnPhrase || hitArPhrase
        }

        private fun tokenize(text: String): List<String> {
            return text.lowercase()
                .replace(Regex("[^a-z0-9\\u0600-\\u06FF]+"), " ")
                .trim()
                .split(' ')
                .filter { it.length >= 3 }
        }

        private fun tokenMatches(haystack: String, token: String): Boolean {
            if (haystack.contains(token)) return true
            // Strip Arabic definite article "ال" for flexible stem matching (e.g., "النخيل" vs "نخيل")
            if (token.startsWith("ال") && token.length >= 5) {
                return haystack.contains(token.removePrefix("ال"))
            }
            return false
        }
    }
}
