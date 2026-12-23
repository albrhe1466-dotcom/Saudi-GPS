package com.example.engine

import android.content.Context
import com.example.model.*
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.net.URLEncoder
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.floor

/**
 * Keyless Real Neighborhood POI Engine powered by ArcGIS World Geocode `findAddressCandidates`
 * (0.37–0.68 s response time, ZERO API key, native Arabic/English Saudi place names!).
 *
 * - Discovers REAL local restaurants, coffee shops (Starbucks, Dunkin', local cafés), bookstores,
 *   parks, mosques, gas stations, schools, universities, hospitals/clinics, malls, bus/metro stations,
 *   airports, and even tiny neighborhood convenience/grocery stores (`بقالة / تموينات`)!
 * - Uses 0.015° (~1.6 km) spatial grid bucketing so each neighborhood is fetched at most ONCE.
 * - Persists up to 600 real discovered POIs to `filesDir/offline_pois_v5.json` so they remain
 *   visible and tappable even when Wi-Fi / mobile data is turned OFF!
 */
class LiveNeighborhoodPoiEngine(context: Context) {

    private val cacheFile = File(context.applicationContext.filesDir, "offline_pois_v5.json")
    private val fetchedCells = ConcurrentHashMap.newKeySet<String>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(2))

    private val client = OkHttpClient.Builder()
        .connectTimeout(5, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .build()

    private val poiMap = LinkedHashMap<String, SaudiPlace>()
    private val mapLock = Any()

    private val _pois = MutableStateFlow<List<SaudiPlace>>(emptyList())
    val pois: StateFlow<List<SaudiPlace>> = _pois.asStateFlow()

    @Volatile
    private var fetchJob: Job? = null

    init {
        scope.launch { loadFromDisk() }
    }

    fun requestPoisAround(center: GeoPoint, language: AppLanguage, isOnline: Boolean) {
        if (!isOnline || !GeoMath.isInsideSaudiArabia(center)) return
        val cellLat = floor(center.latitude / CELL_SIZE_DEG).toInt()
        val cellLon = floor(center.longitude / CELL_SIZE_DEG).toInt()
        val cellKey = "${cellLat}_${cellLon}_${language.code}"
        if (fetchedCells.contains(cellKey)) return

        fetchJob?.cancel()
        fetchJob = scope.launch {
            delay(550L) // Debounce during panning/zooming so Wi-Fi stays lag-free!
            if (!fetchedCells.add(cellKey)) return@launch

            val minLon = cellLon * CELL_SIZE_DEG - CELL_PAD_DEG
            val minLat = cellLat * CELL_SIZE_DEG - CELL_PAD_DEG
            val maxLon = (cellLon + 1) * CELL_SIZE_DEG + CELL_PAD_DEG
            val maxLat = (cellLat + 1) * CELL_SIZE_DEG + CELL_PAD_DEG
            val extent = "$minLon,$minLat,$maxLon,$maxLat"
            val langCode = if (language == AppLanguage.ARABIC) "AR" else "EN"

            val (batch1, batch2, batch3, batch4) = coroutineScope {
                // Dedicated Batch 1: Coffee Shops & Convenience/Grocery (never starved by restaurants!)
                val b1 = async {
                    runCatching {
                        queryArcGisCategories(
                            categories = "Coffee Shop,Cafe,Tea House,Convenience Store,Grocery,Supermarket,Market",
                            center = center,
                            searchExtent = extent,
                            langCode = langCode,
                            language = language
                        )
                    }.getOrDefault(emptyList())
                }
                val b2 = async {
                    runCatching {
                        queryArcGisCategories(
                            categories = "Food,Restaurant,Fast Food,Bakery,Grill,Shopping Center,Bookstore",
                            center = center,
                            searchExtent = extent,
                            langCode = langCode,
                            language = language
                        )
                    }.getOrDefault(emptyList())
                }
                val b3 = async {
                    runCatching {
                        queryArcGisCategories(
                            categories = "Park,Mosque,Cemetery,Gas Station,School,College,University,Hospital,Clinic,Medical Center,Pharmacy,Hotel,Resort,Motel,Serviced Apartment,Apartments,Guest House,Bus Station,Metro Station,Airport",
                            center = center,
                            searchExtent = extent,
                            langCode = langCode,
                            language = language
                        )
                    }.getOrDefault(emptyList())
                }
                // Batch 4: Real OpenStreetMap neighborhood POIs (catches small local coffee shops, baqalas, serviced apartments, hotels, restaurants, hospitals & pharmacies!)
                val b4 = async {
                    runCatching {
                        fetchOsmNeighborhoodPois(minLon, minLat, maxLon, maxLat)
                    }.getOrDefault(emptyList())
                }
                QuadResults(b1.await(), b2.await(), b3.await(), b4.await())
            }

            val incoming = batch1 + batch2 + batch3 + batch4
            if (incoming.isEmpty()) {
                // Allow retry later if network hiccupped
                fetchedCells.remove(cellKey)
                return@launch
            }

            val snapshot: List<SaudiPlace>
            synchronized(mapLock) {
                for (place in incoming) {
                    val isDup = poiMap.values.any { existing ->
                        GeoMath.distanceMeters(existing.location, place.location) < 30.0 &&
                            existing.category == place.category &&
                            (existing.nameAr == place.nameAr || existing.nameEn.equals(place.nameEn, ignoreCase = true))
                    }
                    if (!isDup) {
                        poiMap[place.id] = place
                    }
                }
                while (poiMap.size > MAX_CACHED_POIS) {
                    val firstKey = poiMap.keys.firstOrNull() ?: break
                    poiMap.remove(firstKey)
                }
                snapshot = poiMap.values.toList()
            }
            _pois.value = snapshot
            persistToDisk(snapshot)
        }
    }

    private fun queryArcGisCategories(
        categories: String,
        center: GeoPoint,
        searchExtent: String,
        langCode: String,
        language: AppLanguage
    ): List<SaudiPlace> {
        val encodedCats = URLEncoder.encode(categories, "UTF-8")
        val url = "https://geocode.arcgis.com/arcgis/rest/services/World/GeocodeServer/findAddressCandidates" +
            "?category=$encodedCats&langCode=$langCode" +
            "&location=${center.longitude},${center.latitude}" +
            "&searchExtent=$searchExtent" +
            "&outFields=PlaceName,Type,City,Place_addr&maxLocations=40&f=pjson"

        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "SaudiGPS/6.0.9 (Android; https://github.com/albrhe1466-dotcom/Saudi-GPS)")
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string() ?: return emptyList()
            val root = JSONObject(body)
            val cands = root.optJSONArray("candidates") ?: return emptyList()
            val out = mutableListOf<SaudiPlace>()
            for (i in 0 until cands.length()) {
                val c = cands.optJSONObject(i) ?: continue
                val loc = c.optJSONObject("location") ?: continue
                val lon = loc.optDouble("x", Double.NaN)
                val lat = loc.optDouble("y", Double.NaN)
                if (!lat.isFinite() || !lon.isFinite()) continue
                val pt = GeoPoint(lat, lon)
                if (!GeoMath.isInsideSaudiArabia(pt)) continue

                val attrs = c.optJSONObject("attributes") ?: continue
                val rawName = attrs.optString("PlaceName").trim()
                if (rawName.length < 2) continue
                val rawType = attrs.optString("Type").trim()
                val rawAddr = attrs.optString("Place_addr").trim().ifBlank { c.optString("address").trim() }
                val rawCity = attrs.optString("City").trim().ifBlank {
                    if (language == AppLanguage.ARABIC) "السعودية" else "Saudi Arabia"
                }

                val category = classifyArcGisCategory(rawType, rawName) ?: continue
                val pureEn = SaudiLanguagePurifier.toPureEnglish(rawName)
                val pureAr = SaudiLanguagePurifier.toPureArabic(rawName)
                val id = "live_${category.name}_${(lat * 100000).toInt()}_${(lon * 100000).toInt()}"

                out.add(
                    SaudiPlace(
                        id = id,
                        nameEn = pureEn.ifBlank { rawName },
                        nameAr = pureAr.ifBlank { rawName },
                        subtitleEn = SaudiLanguagePurifier.toPureEnglish(rawAddr.ifBlank { category.labelEn }).take(64),
                        subtitleAr = SaudiLanguagePurifier.toPureArabic(rawAddr.ifBlank { category.labelAr }).take(64),
                        regionEn = SaudiLanguagePurifier.toPureEnglish(rawCity),
                        regionAr = SaudiLanguagePurifier.toPureArabic(rawCity),
                        category = category,
                        location = pt,
                        isOfflineBundled = false
                    )
                )
            }
            return out
        }
    }

    private fun fetchOsmNeighborhoodPois(
        minLon: Double,
        minLat: Double,
        maxLon: Double,
        maxLat: Double
    ): List<SaudiPlace> {
        // Clamp bbox to <= 0.016 deg so OSM map.json responds in ~1.2 s
        val cLat = (minLat + maxLat) * 0.5
        val cLon = (minLon + maxLon) * 0.5
        val half = 0.008
        val url = String.format(
            java.util.Locale.US,
            "https://api.openstreetmap.org/api/0.6/map.json?bbox=%.5f,%.5f,%.5f,%.5f",
            cLon - half, cLat - half, cLon + half, cLat + half
        )
        val req = Request.Builder()
            .url(url)
            .header("User-Agent", "SaudiGPS/6.0.9 (Android; https://github.com/albrhe1466-dotcom/Saudi-GPS)")
            .header("Accept", "application/json")
            .build()

        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return emptyList()
            val body = resp.body?.string() ?: return emptyList()
            val elements = JSONObject(body).optJSONArray("elements") ?: return emptyList()
            val nodeMap = HashMap<Long, GeoPoint>(elements.length())
            val out = mutableListOf<SaudiPlace>()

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

            for (i in 0 until elements.length()) {
                val el = elements.optJSONObject(i) ?: continue
                val tags = el.optJSONObject("tags") ?: continue
                val nameArRaw = tags.optString("name:ar").ifBlank { tags.optString("name") }.trim()
                val nameEnRaw = tags.optString("name:en").ifBlank { tags.optString("name") }.trim()
                val bestName = nameArRaw.ifBlank { nameEnRaw }
                if (bestName.length < 2) continue

                val category = classifyOsmPoiTags(
                    amenity = tags.optString("amenity"),
                    shop = tags.optString("shop"),
                    leisure = tags.optString("leisure"),
                    highway = tags.optString("highway"),
                    name = bestName,
                    landuse = tags.optString("landuse"),
                    tourism = tags.optString("tourism"),
                    healthcare = tags.optString("healthcare")
                ) ?: continue

                val pt: GeoPoint = if (el.optString("type") == "node") {
                    val lat = el.optDouble("lat", Double.NaN)
                    val lon = el.optDouble("lon", Double.NaN)
                    if (!lat.isFinite() || !lon.isFinite()) continue
                    GeoPoint(lat, lon)
                } else {
                    val nds = el.optJSONArray("nodes") ?: continue
                    var sLat = 0.0
                    var sLon = 0.0
                    var cnt = 0
                    for (n in 0 until nds.length()) {
                        val np = nodeMap[nds.optLong(n, -1L)] ?: continue
                        sLat += np.latitude
                        sLon += np.longitude
                        cnt++
                    }
                    if (cnt == 0) continue
                    GeoPoint(sLat / cnt, sLon / cnt)
                }
                if (!GeoMath.isInsideSaudiArabia(pt)) continue

                val pureEn = SaudiLanguagePurifier.toPureEnglish(nameEnRaw.ifBlank { bestName })
                val pureAr = SaudiLanguagePurifier.toPureArabic(nameArRaw.ifBlank { bestName })
                val id = "osmpoi_${category.name}_${(pt.latitude * 100000).toInt()}_${(pt.longitude * 100000).toInt()}"
                out.add(
                    SaudiPlace(
                        id = id,
                        nameEn = pureEn.ifBlank { bestName },
                        nameAr = pureAr.ifBlank { bestName },
                        subtitleEn = category.labelEn,
                        subtitleAr = category.labelAr,
                        regionEn = "Saudi Arabia",
                        regionAr = "السعودية",
                        category = category,
                        location = pt,
                        isOfflineBundled = false
                    )
                )
            }
            return out
        }
    }

    private data class QuadResults(
        val b1: List<SaudiPlace>,
        val b2: List<SaudiPlace>,
        val b3: List<SaudiPlace>,
        val b4: List<SaudiPlace>
    )

    private fun persistToDisk(list: List<SaudiPlace>) {
        runCatching {
            val arr = JSONArray()
            for (p in list) {
                arr.put(
                    JSONObject()
                        .put("id", p.id)
                        .put("nameEn", p.nameEn)
                        .put("nameAr", p.nameAr)
                        .put("subEn", p.subtitleEn)
                        .put("subAr", p.subtitleAr)
                        .put("regEn", p.regionEn)
                        .put("regAr", p.regionAr)
                        .put("cat", p.category.name)
                        .put("lat", p.location.latitude)
                        .put("lon", p.location.longitude)
                )
            }
            cacheFile.writeText(arr.toString())
        }
    }

    private fun loadFromDisk() {
        if (!cacheFile.exists() || cacheFile.length() <= 2L) return
        runCatching {
            val arr = JSONArray(cacheFile.readText())
            val loaded = mutableListOf<SaudiPlace>()
            for (i in 0 until arr.length()) {
                val o = arr.optJSONObject(i) ?: continue
                val cat = runCatching { PlaceCategory.valueOf(o.optString("cat")) }.getOrNull() ?: continue
                val lat = o.optDouble("lat", Double.NaN)
                val lon = o.optDouble("lon", Double.NaN)
                if (!lat.isFinite() || !lon.isFinite()) continue
                loaded.add(
                    SaudiPlace(
                        id = o.optString("id"),
                        nameEn = o.optString("nameEn"),
                        nameAr = o.optString("nameAr"),
                        subtitleEn = o.optString("subEn"),
                        subtitleAr = o.optString("subAr"),
                        regionEn = o.optString("regEn"),
                        regionAr = o.optString("regAr"),
                        category = cat,
                        location = GeoPoint(lat, lon),
                        isOfflineBundled = false
                    )
                )
            }
            if (loaded.isNotEmpty()) {
                synchronized(mapLock) {
                    loaded.take(MAX_CACHED_POIS).forEach { poiMap[it.id] = it }
                }
                _pois.value = synchronized(mapLock) { poiMap.values.toList() }
            }
        }
    }

    fun close() {
        fetchJob?.cancel()
        scope.cancel()
    }

    companion object {
        private const val CELL_SIZE_DEG = 0.015 // ~1.6 km neighborhood bucket
        private const val CELL_PAD_DEG = 0.005
        private const val MAX_CACHED_POIS = 1500

        /**
         * Pure testable classifier mapping OpenStreetMap POI tags to exact Saudi GPS categories.
         */
        fun classifyOsmPoiTags(
            amenity: String,
            shop: String,
            leisure: String,
            highway: String,
            name: String,
            landuse: String = "",
            tourism: String = "",
            healthcare: String = ""
        ): PlaceCategory? {
            val am = amenity.lowercase()
            val sh = shop.lowercase()
            val le = leisure.lowercase()
            val hw = highway.lowercase()
            val lu = landuse.lowercase()
            val tu = tourism.lowercase()
            val hc = healthcare.lowercase()
            return when {
                lu == "cemetery" || am == "grave_yard" -> PlaceCategory.CEMETERY
                tu in setOf("apartment", "guest_house", "chalet") -> PlaceCategory.SERVICED_APARTMENT
                tu in setOf("hotel", "motel", "resort", "hostel") -> {
                    val lowerName = name.lowercase()
                    if (isServicedApartmentName(lowerName)) PlaceCategory.SERVICED_APARTMENT else PlaceCategory.HOTEL
                }
                am == "cafe" || sh == "coffee" || sh == "tea" -> PlaceCategory.CAFE
                sh in setOf("convenience", "supermarket", "grocery", "greengrocer", "mini_market", "general") ->
                    PlaceCategory.GROCERY
                am == "pharmacy" || hc == "pharmacy" -> PlaceCategory.PHARMACY
                am == "hospital" || am == "clinic" || am == "doctors" || am == "dentist" ||
                    hc in setOf("hospital", "clinic", "doctor", "dentist", "centre", "laboratory") ->
                    PlaceCategory.HOSPITAL
                am == "restaurant" || am == "fast_food" -> PlaceCategory.RESTAURANT
                am == "place_of_worship" -> PlaceCategory.MOSQUE
                am == "fuel" -> PlaceCategory.FUEL
                am == "school" -> PlaceCategory.SCHOOL
                am == "university" || am == "college" -> PlaceCategory.UNIVERSITY
                sh == "books" -> PlaceCategory.BOOKSTORE
                sh == "mall" || sh == "department_store" -> PlaceCategory.MALL
                le == "park" || le == "garden" -> PlaceCategory.PARK
                hw == "bus_stop" || am == "bus_station" -> PlaceCategory.BUS_STOP
                else -> classifyArcGisCategory("$am $sh $le $hw $lu $tu $hc", name)
            }
        }

        /**
         * Pure testable classifier mapping ArcGIS POI types & bilingual place names to exact
         * Saudi GPS [PlaceCategory] values (supporting all 14 custom vector pinpoint logos!).
         */
        fun classifyArcGisCategory(typeRaw: String, nameRaw: String): PlaceCategory? {
            val t = typeRaw.lowercase()
            val n = nameRaw.lowercase()
            return when {
                t.contains("airport") || t.contains("aerodrome") || n.contains("airport") || n.contains("مطار") ->
                    PlaceCategory.AIRPORT
                t.contains("metro") || t.contains("subway") || t.contains("train") || t.contains("rail") ||
                    n.contains("metro") || n.contains("مترو") || n.contains("قطار") ->
                    PlaceCategory.RAILWAY
                t.contains("bus station") || t.contains("bus stop") || t.contains("transit") ||
                    n.contains("حافلة") || n.contains("باص") || n.contains("bus stop") ->
                    PlaceCategory.BUS_STOP
                t.contains("university") || t.contains("college") ||
                    n.contains("university") || n.contains("college") || n.contains("جامعة") || n.contains("كلية") ->
                    PlaceCategory.UNIVERSITY
                t.contains("school") || t.contains("education") ||
                    n.contains("school") || n.contains("academy") || n.contains("مدرسة") || n.contains("أكاديمية") ->
                    PlaceCategory.SCHOOL
                t.contains("cemetery") || t.contains("grave") || t.contains("burial") ||
                    n.contains("cemetery") || n.contains("graveyard") || n.contains("مقبرة") || n.contains("مقابر") || n.contains("مقبره") ->
                    PlaceCategory.CEMETERY
                t.contains("mosque") || t.contains("worship") || n.contains("mosque") || n.contains("مسجد") ||
                    (n.contains("جامع") && !n.contains("جامعة") && !n.contains("الجامعي")) ->
                    PlaceCategory.MOSQUE
                t.contains("gas") || t.contains("fuel") || t.contains("petrol") ||
                    n.contains("محروقات") || n.contains("وقود") ||
                    ((n.contains("sasco") || n.contains("ساسكو")) && !n.contains("نخلة") && !n.contains("palm") && !t.contains("convenience") && !t.contains("grocery")) ||
                    n.contains("الدريس") || n.contains("aldrees") ->
                    PlaceCategory.FUEL
                t.contains("bookstore") || t.contains("book") ||
                    n.contains("مكتبة") || n.contains("jarir") || n.contains("جرير") || n.contains("bookstore") || n.contains("العبيكان") ->
                    PlaceCategory.BOOKSTORE
                t.contains("coffee") || t.contains("cafe") || t.contains("café") || t.contains("tea") || t.contains("espresso") ||
                    t.contains("roastery") || t.contains("roasters") || t.contains("latte") || t.contains("matcha") ||
                    n.contains("coffee") || n.contains("cafe") || n.contains("café") || n.contains("starbucks") || n.contains("ستاربكس") ||
                    n.contains("dunkin") || n.contains("دانكن") || n.contains("قهوة") || n.contains("مقهى") || n.contains("كافيه") ||
                    n.contains("شاي") || n.contains("بارنز") || n.contains("barn's") || n.contains("هاف مليون") || n.contains("half million") ||
                    n.contains("كوفي") || n.contains("كرك") || n.contains("karak") || n.contains("محمصة") || n.contains("روستري") ||
                    n.contains("gloria jean") || n.contains("غلوريا جينز") || n.contains("عنوان القهوة") || n.contains("coffee address") ||
                    n.contains("دوز") || n.contains("dose") || n.contains("أوفردوز") || n.contains("overdose") ||
                    n.contains("خطوة جمل") || n.contains("camel step") || n.contains("إكسير") || n.contains("elixir") ||
                    n.contains("تيم هورتنز") || n.contains("tim hortons") || n.contains("كوستا") || n.contains("costa") ||
                    n.contains("جافا") || n.contains("java") || n.contains("مزاج") || n.contains("كيف الراس") ||
                    n.contains("اوكاوا") || n.contains("بلاك سيب") || n.contains("black sip") || n.contains("دريب") || n.contains("drip") ->
                    PlaceCategory.CAFE
                t.contains("convenience") || t.contains("grocery") || t.contains("supermarket") || t.contains("market") ||
                    t.contains("mini market") || t.contains("minimarket") || t.contains("greengrocer") ||
                    n.contains("بقالة") || n.contains("بقاله") || n.contains("baqala") || n.contains("تموينات") || n.contains("تموين") ||
                    n.contains("أسواق") || n.contains("اسواق") || n.contains("سوبرماركت") || n.contains("سوبر ماركت") ||
                    n.contains("ميني ماركت") || n.contains("ماركت") || n.contains("market") || n.contains("grocery") ||
                    n.contains("tamimi") || n.contains("التميمي") || n.contains("panda") || n.contains("بنده") || n.contains("بندتي") ||
                    n.contains("pandati") || n.contains("عثيم") || n.contains("othaim") || n.contains("danube") || n.contains("الدانوب") ||
                    n.contains("باقالة") || n.contains("ميد") || n.contains("meed") || n.contains("لولو") || n.contains("lulu") ||
                    n.contains("كارفور") || n.contains("carrefour") || n.contains("نخلة ساسكو") || n.contains("sasco palm") ||
                    n.contains("خضار") || n.contains("فواكه") || n.contains("مواد غذائية") || n.contains("المواد الغذائية") ->
                    PlaceCategory.GROCERY
                t.contains("shopping") || t.contains("mall") || t.contains("department store") ||
                    n.contains("mall") || n.contains("مول") || n.contains("سكوير") || n.contains("square") || n.contains("بلازا") ->
                    PlaceCategory.MALL
                t.contains("park") || t.contains("garden") || t.contains("playground") ||
                    n.contains("park") || n.contains("حديقة") || n.contains("منتزه") || n.contains("ممشي") || n.contains("ممشى") ->
                    PlaceCategory.PARK
                t.contains("pharmacy") || t.contains("drugstore") || t.contains("chemist") ||
                    n.contains("pharmacy") || n.contains("صيدلية") || n.contains("صيدليه") || n.contains("صيدليات") ||
                    n.contains("النهدي") || n.contains("nahdi") || n.contains("الدواء") || n.contains("aldawaa") ||
                    n.contains("al dawaa") || n.contains("وايتس") || n.contains("whites") || n.contains("آدم") ||
                    n.contains("المجتمع") || n.contains("al mujtama") || n.contains("ليمون") || n.contains("lemon pharmacy") ||
                    n.contains("كنوز") || n.contains("kunooz") || n.contains("المتحدة") || n.contains("united pharmacy") ||
                    n.contains("أورانج") || n.contains("غيداء") ->
                    PlaceCategory.PHARMACY
                t.contains("hospital") || t.contains("clinic") || t.contains("medical") || t.contains("dentist") ||
                    t.contains("healthcare") || t.contains("polyclinic") ||
                    n.contains("hospital") || n.contains("clinic") || n.contains("مستشفى") || n.contains("مستوصف") ||
                    n.contains("عيادة") || n.contains("عيادات") || n.contains("طبي") || n.contains("physio") ||
                    n.contains("الحبيب") || n.contains("al habib") || n.contains("دله") || n.contains("dallah") ||
                    n.contains("المواساة") || n.contains("mouwasat") || n.contains("فقيه") || n.contains("fakeeh") ||
                    n.contains("السعودي الألماني") || n.contains("saudi german") || n.contains("الحمادي") ||
                    n.contains("al hammadi") || n.contains("مجمع طبي") || n.contains("مركز صحي") ||
                    n.contains("رعاية صحية") || n.contains("medical center") ->
                    PlaceCategory.HOSPITAL
                t.contains("serviced apartment") || t.contains("hotel apartment") || t.contains("aparthotel") ||
                    t.contains("apartment") || t.contains("guest house") || t.contains("guesthouse") ||
                    t.contains("chalet") || t.contains("furnished") || isServicedApartmentName(n) ->
                    PlaceCategory.SERVICED_APARTMENT
                t.contains("hotel") || t.contains("resort") || t.contains("motel") || t.contains("lodging") ||
                    n.contains("hotel") || n.contains("فندق") || n.contains("أجنحة") || n.contains("منتجع") ->
                    PlaceCategory.HOTEL
                t.contains("food") || t.contains("restaurant") || t.contains("pizza") || t.contains("burger") ||
                    t.contains("bakery") || t.contains("grill") || t.contains("chicken") || t.contains("steak") ||
                    t.contains("sushi") || t.contains("seafood") || t.contains("diner") || t.contains("fast food") ||
                    t.contains("cafeteria") ||
                    n.contains("مطعم") || n.contains("مطاعم") || n.contains("مطبخ") || n.contains("مطابخ") ||
                    n.contains("بوفية") || n.contains("بوفيه") || n.contains("بيتزا") || n.contains("برجر") ||
                    n.contains("شاورما") || n.contains("بروست") || n.contains("فول") || n.contains("بخاري") ||
                    n.contains("مندی") || n.contains("مندي") || n.contains("كبسة") || n.contains("مظبي") ||
                    n.contains("مضغوط") || n.contains("مشويات") || n.contains("كباب") || n.contains("مأكولات") ||
                    n.contains("albaik") || n.contains("البيك") || n.contains("herfy") || n.contains("هرفي") ||
                    n.contains("kudu") || n.contains("كودو") || n.contains("shawarmer") || n.contains("شاورمر") ||
                    n.contains("al tazaj") || n.contains("الطازج") || n.contains("al romansiah") || n.contains("الرومانسية") ||
                    n.contains("mcdonald") || n.contains("ماكدونالدز") || n.contains("kfc") || n.contains("كنتاكي") ||
                    n.contains("hardee") || n.contains("هارديز") || n.contains("burger king") || n.contains("برجر كنج") ||
                    n.contains("dominos") || n.contains("دومينوز") ->
                    PlaceCategory.RESTAURANT
                else -> null
            }
        }

        private fun isServicedApartmentName(n: String): Boolean {
            return n.contains("serviced apartment") || n.contains("hotel apartment") || n.contains("aparthotel") ||
                n.contains("furnished apartment") || n.contains("apartments") || n.contains("residence inn") ||
                (n.contains("شقق") && (n.contains("مخدوم") || n.contains("فندقي") || n.contains("مفروش"))) ||
                n.contains("للشقق") ||
                (n.contains("أجنحة") && n.contains("فندقي")) || (n.contains("اجنحة") && n.contains("فندقي")) ||
                (n.contains("وحدات") && (n.contains("سكني") || n.contains("مفروش"))) ||
                n.contains("شاليه") || n.contains("شاليهات") || n.contains("استراحة") ||
                n.contains("boudl") || n.contains("بودل") || n.contains("braira") || n.contains("برايرا") ||
                n.contains("ascott") || n.contains("أسكوت") || n.contains("اسكوت") ||
                n.contains("citadines") || n.contains("سيتادين") || n.contains("fraser suites") ||
                n.contains("فريزر سويتس") || n.contains("alayyeri") || n.contains("العييري") ||
                n.contains("al muhaidb") || n.contains("المهيدب") || n.contains("ريزيدنس إن")
        }
    }
}
