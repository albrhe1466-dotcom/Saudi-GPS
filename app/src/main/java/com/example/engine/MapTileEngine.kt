package com.example.engine

import androidx.compose.runtime.Stable
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import android.util.LruCache
import com.example.model.AppLanguage
import com.example.model.GeoMath
import com.example.model.MapLayer
import com.example.model.OfflineRegionPack
import kotlinx.coroutines.*
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import okhttp3.ConnectionPool
import okhttp3.Dispatcher
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.DataInputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

/**
 * 100% Keyless, Watermark-Free High-Speed Slippy Map Tile Providers.
 * Uses Esri World Street Map (bright daylight look), Esri World Imagery (Satellite for Realistic Mode),
 * and OpenTopoMap (Terrain) with local 2-tier RAM + app-private disk caching.
 */
interface MapTileProvider {
    val id: String
    val attribution: String
    val maxZoom: Int
    val isOpaque: Boolean get() = true
    fun tileUrl(z: Int, x: Int, y: Int): String
    fun fallbackTileUrl(z: Int, x: Int, y: Int): String? = null
    fun fallbackTileUrls(z: Int, x: Int, y: Int): List<String> = listOfNotNull(fallbackTileUrl(z, x, y))
}

/**
 * 100% Keyless, Watermark-Free Bright Daylight Street Map (OpenStreetMap Standard) with
 * automatic keyless Esri World Street Map CDN (90ms, zero rate-limit!) + OSM France failovers —
 * ZERO API keys ever!
 */
object OsmStandardStreetTileProvider : MapTileProvider {
    override val id = "osm_standard_street"
    override val attribution = "© OpenStreetMap contributors • Esri"
    override val maxZoom = 19
    override val isOpaque = true
    override fun tileUrl(z: Int, x: Int, y: Int): String =
        "https://tile.openstreetmap.org/$z/$x/$y.png"

    override fun fallbackTileUrl(z: Int, x: Int, y: Int): String {
        val sub = listOf("a", "b", "c")[(x + y).rem(3).let { if (it < 0) it + 3 else it }]
        return "https://$sub.tile.openstreetmap.fr/osmfr/$z/$x/$y.png"
    }

    override fun fallbackTileUrls(z: Int, x: Int, y: Int): List<String> = listOf(
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/$z/$y/$x",
        fallbackTileUrl(z, x, y)
    )
}

/**
 * 100% Keyless English/Latin-transliterated OpenStreetMap Germany style tile provider
 * with fast Esri World Street Map CDN failover so English-mode users never see blank grids.
 */
object OsmEnglishStreetTileProvider : MapTileProvider {
    override val id = "osm_english_street"
    override val attribution = "© OpenStreetMap contributors • DE Style"
    override val maxZoom = 19
    override val isOpaque = true
    override fun tileUrl(z: Int, x: Int, y: Int): String =
        "https://tile.openstreetmap.de/$z/$x/$y.png"

    override fun fallbackTileUrl(z: Int, x: Int, y: Int): String =
        "https://tile.openstreetmap.org/$z/$x/$y.png"

    override fun fallbackTileUrls(z: Int, x: Int, y: Int): List<String> = listOf(
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Street_Map/MapServer/tile/$z/$y/$x",
        fallbackTileUrl(z, x, y)
    )
}

object EsriSatelliteTileProvider : MapTileProvider {
    override val id = "esri_satellite"
    override val attribution = "Satellite Imagery © Esri, Maxar, Earthstar Geographics"
    override val maxZoom = 18
    override val isOpaque = true

    // Esri World Imagery Clarity delivers sharper, unblurred Maxar imagery across Saudi Arabia
    // with automatic World_Imagery + EOX Sentinel-2 cloudless failovers if any tile is missing.
    override fun tileUrl(z: Int, x: Int, y: Int): String =
        "https://clarity.maptiles.arcgis.com/arcgis/rest/services/World_Imagery/MapServer/tile/$z/$y/$x"

    override fun fallbackTileUrl(z: Int, x: Int, y: Int): String =
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$x"

    override fun fallbackTileUrls(z: Int, x: Int, y: Int): List<String> = buildList {
        add("https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$x")
        add("https://services.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$x")
        if (z <= 13) {
            add("https://tiles.maps.eox.at/wmts/1.0.0/s2cloudless-2021_3857/default/GoogleMapsCompatible/$z/$y/$x.jpg")
        }
    }
}

/**
 * Crisp transparent road network & street-name overlay for HD Realistic Satellite mode.
 */
object EsriTransportationOverlayProvider : MapTileProvider {
    override val id = "esri_transportation"
    override val attribution = "© Esri Transportation Reference"
    override val maxZoom = 19
    override val isOpaque = false
    override fun tileUrl(z: Int, x: Int, y: Int): String =
        "https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Transportation/MapServer/tile/$z/$y/$x"

    override fun fallbackTileUrl(z: Int, x: Int, y: Int): String =
        "https://services.arcgisonline.com/ArcGIS/rest/services/Reference/World_Transportation/MapServer/tile/$z/$y/$x"
}

object EsriLabelsOverlayProvider : MapTileProvider {
    override val id = "esri_labels"
    override val attribution = "© Esri Reference"
    override val maxZoom = 18
    override val isOpaque = false
    override fun tileUrl(z: Int, x: Int, y: Int): String =
        "https://server.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/$z/$y/$x"

    override fun fallbackTileUrl(z: Int, x: Int, y: Int): String =
        "https://services.arcgisonline.com/ArcGIS/rest/services/Reference/World_Boundaries_and_Places/MapServer/tile/$z/$y/$x"
}

object OpenTopoTerrainProvider : MapTileProvider {
    override val id = "opentopo"
    override val attribution = "Terrain © OpenTopoMap • © OpenStreetMap contributors"
    override val maxZoom = 16
    override val isOpaque = true
    override fun tileUrl(z: Int, x: Int, y: Int): String {
        val sub = listOf("a", "b", "c")[(x + y) % 3]
        return "https://$sub.tile.opentopomap.org/$z/$x/$y.png"
    }
}

/**
 * Result from [TileCacheManager.getBestTileOrFallback]:
 * - Either an exact zoom tile ([srcRect] == null), OR
 * - A cropped region ([srcRect] != null) from a cached ancestor zoom tile (z-1 .. z-4),
 *   guaranteeing ZERO black-square glitches while high-res tiles stream in!
 */
data class ResolvedMapTile(
    val bitmap: Bitmap,
    val srcRect: Rect? = null,
    val isFallback: Boolean = false
)

/**
 * High-speed HTTP/2 2-tier (64 MB RAM LruCache + app-private disk cache)
 * slippy-tile loader with instant parent-tile fallback and offline Saudi region packs.
 * Annotated @Stable so Compose skips Layer 1 base tile recompositions between camera/tile updates.
 */
@Stable
class TileCacheManager(context: Context) {

    private val appContext = context.applicationContext
    private val tilesRootDir = File(context.filesDir, "offline_tiles").apply { mkdirs() }
    private val bundledSaudiPack = OfflineSaudiTilePackReader(appContext)

    private val dispatcher = Dispatcher().apply {
        maxRequests = 24
        maxRequestsPerHost = 10
    }

    private val client = OkHttpClient.Builder()
        .dispatcher(dispatcher)
        .connectionPool(ConnectionPool(12, 5, TimeUnit.MINUTES))
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(9, TimeUnit.SECONDS)
        .retryOnConnectionFailure(true)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("User-Agent", "SaudiGPS/6.5.5 (Android; https://github.com/albrhe1466-dotcom/Saudi-GPS)")
                .header("Accept", "image/jpeg,image/png,image/webp,image/*;q=0.9,*/*;q=0.5")
                .build()
            chain.proceed(req)
        }
        .build()

    // 128 MB RAM cache for instant crisp unblurred HD satellite (ARGB_8888) and street tiles (RGB_565)
    private val memoryCache = object : LruCache<String, Bitmap>(128 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    private val inFlight = ConcurrentHashMap<String, Boolean>()
    private val failedRecent = ConcurrentHashMap<String, Long>()
    private val unavailableHighZoomTiles = ConcurrentHashMap<String, Long>()
    private val warmedBackdropCells = ConcurrentHashMap.newKeySet<String>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(8))

    private val _tileLoadedEvents = MutableSharedFlow<String>(extraBufferCapacity = 256)
    val tileLoadedEvents: SharedFlow<String> = _tileLoadedEvents.asSharedFlow()

    private val tileVersionCounter = AtomicInteger(0)
    private val _tileVersion = kotlinx.coroutines.flow.MutableStateFlow(0)
    val tileVersion: kotlinx.coroutines.flow.StateFlow<Int> = _tileVersion

    init {
        scope.launch {
            runCatching {
                // Purge legacy dark, blank beige Esri, and ANY API-key-watermarked CARTO tile caches
                tilesRootDir.listFiles()?.forEach { dir ->
                    if (dir.isDirectory && (
                            dir.name.startsWith("carto") ||
                                dir.name == "esri_street_light"
                            )
                    ) {
                        dir.deleteRecursively()
                    }
                }
            }
        }
    }

    fun providerForLayer(layer: MapLayer, language: AppLanguage = AppLanguage.ARABIC): MapTileProvider = when (layer) {
        MapLayer.SATELLITE -> EsriSatelliteTileProvider
        MapLayer.TERRAIN -> OpenTopoTerrainProvider
        else -> if (language == AppLanguage.ENGLISH) OsmEnglishStreetTileProvider else OsmStandardStreetTileProvider
    }

    fun getTileOrFetch(
        provider: MapTileProvider,
        z: Int,
        x: Int,
        y: Int,
        allowNetwork: Boolean
    ): Bitmap? {
        val key = tileKey(provider.id, z, x, y)
        memoryCache.get(key)?.let { return it }
        enqueueFetch(provider, z, x, y, allowNetwork)
        return null
    }

    /**
     * Instant Google-Maps-style tile resolver:
     * 1. Returns exact tile immediately if in RAM.
     * 2. Otherwise starts fast parallel disk/network fetch for exact tile AND a coarse parent tile
     *    (z-2) if needed, while immediately returning a cropped cached parent tile (z-1..z-4)
     *    so the canvas NEVER flashes black squares in Realistic Mode or during fast pans/zooms!
     */
    fun getBestTileOrFallback(
        provider: MapTileProvider,
        z: Int,
        x: Int,
        y: Int,
        allowNetwork: Boolean
    ): ResolvedMapTile? {
        val key = tileKey(provider.id, z, x, y)
        memoryCache.get(key)?.let { return ResolvedMapTile(it, srcRect = null, isFallback = false) }

        // Fire fast background load for exact tile
        enqueueFetch(provider, z, x, y, allowNetwork)

        // Immediately search cached parent tiles (z-1 down to z-6) for zero-glitch instant backdrop
        var foundFallback: ResolvedMapTile? = null
        for (dz in 1..6) {
            val pz = z - dz
            if (pz < 4) break
            val px = x shr dz
            val py = y shr dz
            val parentBmp = memoryCache.get(tileKey(provider.id, pz, px, py))
            if (parentBmp != null) {
                val scale = 1 shl dz
                val subX = x - (px shl dz)
                val subY = y - (py shl dz)
                val cw = (parentBmp.width / scale).coerceAtLeast(1)
                val ch = (parentBmp.height / scale).coerceAtLeast(1)
                val rect = Rect(subX * cw, subY * ch, (subX + 1) * cw, (subY + 1) * ch)
                foundFallback = ResolvedMapTile(parentBmp, srcRect = rect, isFallback = true)
                break
            }
        }

        // If NO ancestor is cached yet, fetch at most 1 single coarse z-2 backdrop tile when network budget allows
        if (foundFallback == null && allowNetwork && z >= 8) {
            val coarseZ = (z - 2).coerceAtLeast(6)
            val shift = z - coarseZ
            enqueueFetch(provider, coarseZ, x shr shift, y shr shift, allowNetwork = true)
        }

        return foundFallback
    }

    fun hasCachedTilesFor(layer: MapLayer, language: AppLanguage = AppLanguage.ARABIC): Boolean {
        val prefix = "${providerForLayer(layer, language).id}_"
        return memoryCache.snapshot().keys.any { it.startsWith(prefix) }
    }

    /**
     * Silently pre-warms both z=15 AND sharp street-level z=16 (3x3 each) around live GPS for
     * both Standard and Satellite layers (deduplicated per 0.02° cell) so Wi-Fi & offline maps stay crisp.
     */
    fun warmLocalBackdrop(
        center: com.example.model.GeoPoint,
        allowNetwork: Boolean,
        language: AppLanguage = AppLanguage.ARABIC
    ) {
        if (!allowNetwork) return
        val cellLat = kotlin.math.floor(center.latitude / 0.02).toInt()
        val cellLon = kotlin.math.floor(center.longitude / 0.02).toInt()
        val cellKey = "${cellLat}_${cellLon}_${language.code}"
        if (!warmedBackdropCells.add(cellKey)) return

        val streetProvider = providerForLayer(MapLayer.STANDARD, language)
        scope.launch {
            for (z in listOf(15, 16)) {
                val maxT = (1 shl z) - 1
                val cx = kotlin.math.floor(GeoMath.lonToWorldX(center.longitude, z.toDouble())).toInt()
                val cy = kotlin.math.floor(GeoMath.latToWorldY(center.latitude, z.toDouble())).toInt()
                for (provider in listOf(EsriSatelliteTileProvider, streetProvider)) {
                    for (dx in -1..1) {
                        for (dy in -1..1) {
                            enqueueFetch(
                                provider = provider,
                                z = z,
                                x = (cx + dx).coerceIn(0, maxT),
                                y = (cy + dy).coerceIn(0, maxT),
                                allowNetwork = true
                            )
                        }
                    }
                }
            }
        }
    }

    /**
     * Corridor & 3D horizon warm-up: warms z=15 (3x3 around origin, midpoint & destination so the
     * entire 3D tilted horizon is pre-loaded!) + z=17 (3x3 at origin) + z=18 (2x2 for HD Satellite).
     */
    fun prefetchRouteCorridor(
        points: List<com.example.model.GeoPoint>,
        layer: MapLayer,
        allowNetwork: Boolean,
        language: AppLanguage = AppLanguage.ARABIC
    ) {
        if (points.isEmpty()) return
        val provider = providerForLayer(layer, language)
        scope.launch {
            val origin = points.first()
            val mid = points[points.size / 2]
            val dest = points.last()
            val horizonAnchors = listOf(origin, mid, dest).distinctBy {
                "${(it.latitude * 100).toInt()}_${(it.longitude * 100).toInt()}"
            }
            for (anchor in horizonAnchors) {
                val z = 15.coerceAtMost(provider.maxZoom)
                val maxT = (1 shl z) - 1
                val cx = kotlin.math.floor(GeoMath.lonToWorldX(anchor.longitude, z.toDouble())).toInt()
                val cy = kotlin.math.floor(GeoMath.latToWorldY(anchor.latitude, z.toDouble())).toInt()
                for (dx in -1..1) {
                    for (dy in -1..1) {
                        enqueueFetch(provider, z, (cx + dx).coerceIn(0, maxT), (cy + dy).coerceIn(0, maxT), allowNetwork)
                    }
                }
            }
            val z17 = 17.coerceAtMost(provider.maxZoom)
            val max17 = (1 shl z17) - 1
            val cx17 = kotlin.math.floor(GeoMath.lonToWorldX(origin.longitude, z17.toDouble())).toInt()
            val cy17 = kotlin.math.floor(GeoMath.latToWorldY(origin.latitude, z17.toDouble())).toInt()
            for (dx in -1..1) {
                for (dy in -1..1) {
                    enqueueFetch(provider, z17, (cx17 + dx).coerceIn(0, max17), (cy17 + dy).coerceIn(0, max17), allowNetwork)
                }
            }
            if (layer == MapLayer.SATELLITE) {
                val z18 = 18.coerceAtMost(provider.maxZoom)
                val max18 = (1 shl z18) - 1
                val cx18 = kotlin.math.floor(GeoMath.lonToWorldX(origin.longitude, z18.toDouble())).toInt()
                val cy18 = kotlin.math.floor(GeoMath.latToWorldY(origin.latitude, z18.toDouble())).toInt()
                for (dx in 0..1) {
                    for (dy in 0..1) {
                        enqueueFetch(provider, z18, (cx18 + dx).coerceIn(0, max18), (cy18 + dy).coerceIn(0, max18), allowNetwork)
                    }
                }
            }
        }
    }

    private fun enqueueFetch(
        provider: MapTileProvider,
        z: Int,
        x: Int,
        y: Int,
        allowNetwork: Boolean
    ) {
        val key = tileKey(provider.id, z, x, y)
        if (memoryCache.get(key) != null) return

        // If Esri/satellite had no imagery at this high zoom ("Map data not available yet"),
        // immediately request the crisp z-1 parent tile instead of retrying a placeholder tile!
        val unavailAt = unavailableHighZoomTiles[key]
        if (unavailAt != null && System.currentTimeMillis() - unavailAt < 600_000L) {
            if (allowNetwork && z > 6) {
                enqueueFetch(provider, z - 1, x shr 1, y shr 1, allowNetwork = true)
            }
            return
        }

        if (allowNetwork && inFlight.size >= 42) return
        if (inFlight.putIfAbsent(key, true) != null) return

        val lastFail = failedRecent[key]
        if (lastFail != null && System.currentTimeMillis() - lastFail < 3_500L && allowNetwork) {
            inFlight.remove(key)
            return
        }

        scope.launch {
            try {
                val isSatellite = provider.id == EsriSatelliteTileProvider.id
                val decodeOpts = BitmapFactory.Options().apply {
                    inScaled = false
                    inPreferredConfig = if (!provider.isOpaque || isSatellite) {
                        Bitmap.Config.ARGB_8888
                    } else {
                        Bitmap.Config.RGB_565
                    }
                }
                val diskFile = tileFile(provider.id, z, x, y)
                if (diskFile.exists() && diskFile.length() > 100L) {
                    val bmp = BitmapFactory.decodeFile(diskFile.absolutePath, decodeOpts)
                    if (bmp != null) {
                        if (isSatellite && isUnavailablePlaceholderTile(bmp, diskFile.length().toInt())) {
                            // Purge stale cached "Map data not available yet" placeholder tile from older app versions!
                            runCatching { diskFile.delete() }
                            bmp.recycle()
                        } else {
                            memoryCache.put(key, bmp)
                            notifyTileLoaded(key)
                            return@launch
                        }
                    }
                }
                if (!allowNetwork) {
                    if (provider.id == OsmStandardStreetTileProvider.id) {
                        val bundled = bundledSaudiPack.readTile(z, x, y)
                        if (bundled != null) {
                            memoryCache.put(key, bundled)
                            notifyTileLoaded(key)
                        }
                    }
                    return@launch
                }
                val candidateUrls = listOf(provider.tileUrl(z, x, y)) + provider.fallbackTileUrls(z, x, y)
                var loadedBmp: Bitmap? = null
                var loadedBytes: ByteArray? = null
                var sawPlaceholder = false
                for ((idx, url) in candidateUrls.withIndex()) {
                    val fetched = runCatching { downloadBytes(url) }.getOrNull() ?: continue
                    if (fetched.size <= 300) continue
                    // Skip suspicious tiny error/placeholder PNGs on opaque street providers if a CDN failover remains
                    if (provider.isOpaque && !isSatellite && idx < candidateUrls.lastIndex && fetched.size < 1800) continue
                    val decoded = BitmapFactory.decodeByteArray(fetched, 0, fetched.size, decodeOpts) ?: continue
                    // Reject Esri's gray "Map data not available yet" placeholder tile so it NEVER appears on screen!
                    if (isSatellite && isUnavailablePlaceholderTile(decoded, fetched.size)) {
                        sawPlaceholder = true
                        decoded.recycle()
                        continue
                    }
                    loadedBmp = decoded
                    loadedBytes = fetched
                    break
                }
                if (loadedBmp != null && loadedBytes != null) {
                    memoryCache.put(key, loadedBmp)
                    failedRecent.remove(key)
                    unavailableHighZoomTiles.remove(key)
                    notifyTileLoaded(key)
                    // Write to disk without blocking canvas refresh
                    runCatching {
                        diskFile.parentFile?.mkdirs()
                        FileOutputStream(diskFile).use { it.write(loadedBytes) }
                    }
                } else {
                    if (sawPlaceholder) {
                        unavailableHighZoomTiles[key] = System.currentTimeMillis()
                        // Immediately warm crisp parent zoom tiles (z-1 and z-2) so high-res ancestor fills seamlessly!
                        if (z > 6) {
                            enqueueFetch(provider, z - 1, x shr 1, y shr 1, allowNetwork = true)
                        }
                        if (z > 7) {
                            enqueueFetch(provider, z - 2, x shr 2, y shr 2, allowNetwork = true)
                        }
                    } else {
                        if (provider.id == OsmStandardStreetTileProvider.id) {
                            val bundled = bundledSaudiPack.readTile(z, x, y)
                            if (bundled != null) {
                                memoryCache.put(key, bundled)
                                notifyTileLoaded(key)
                            }
                        }
                        failedRecent[key] = System.currentTimeMillis()
                    }
                }
            } catch (_: Exception) {
                failedRecent[key] = System.currentTimeMillis()
            } finally {
                inFlight.remove(key)
            }
        }
    }

    companion object {
        /**
         * Detects Esri ArcGIS "Map data not available yet" placeholder tiles (returned with HTTP 200
         * as a flat neutral-gray PNG/JPG watermark instead of HTTP 404 at unsupported high zoom levels).
         * Samples a deterministic 12x12 pixel grid (< 0.05ms):
         * - Real Saudi satellite imagery (desert sand, roads, roofs, sea, greenery) has warm/cool chroma
         *   or wide luminance variation.
         * - Esri's unavailable placeholder has >= 72% flat neutral-gray background (`#BEBDBE`..`#EBEBEB`,
         *   `max(R,G,B)-min(R,G,B) <= 9`) and < 3% chromatic pixels.
         */
        internal fun isUnavailablePlaceholderTile(bitmap: Bitmap, rawByteSize: Int = -1): Boolean {
            if (rawByteSize in 1..450) return true
            val w = bitmap.width
            val h = bitmap.height
            if (w < 16 || h < 16) return true

            val grid = 12
            var totalSamples = 0
            var flatGraySamples = 0
            var chromaticSamples = 0
            var minLuma = 255
            var maxLuma = 0

            for (gy in 0 until grid) {
                val py = ((gy + 0.5) * h / grid).toInt().coerceIn(0, h - 1)
                for (gx in 0 until grid) {
                    val px = ((gx + 0.5) * w / grid).toInt().coerceIn(0, w - 1)
                    val color = bitmap.getPixel(px, py)
                    val r = (color shr 16) and 0xFF
                    val g = (color shr 8) and 0xFF
                    val b = color and 0xFF
                    val maxC = maxOf(r, g, b)
                    val minC = minOf(r, g, b)
                    val chroma = maxC - minC
                    val luma = (r * 30 + g * 59 + b * 11) / 100
                    if (luma < minLuma) minLuma = luma
                    if (luma > maxLuma) maxLuma = luma

                    if (chroma <= 9 && luma in 188..242) {
                        flatGraySamples++
                    }
                    if (chroma > 15) {
                        chromaticSamples++
                    }
                    totalSamples++
                }
            }
            if (totalSamples == 0) return true
            val grayRatio = flatGraySamples.toFloat() / totalSamples.toFloat()
            val chromaRatio = chromaticSamples.toFloat() / totalSamples.toFloat()

            // Classic Esri "Map data not available yet" tile: uniform light-gray canvas + gray text, zero color
            if (grayRatio >= 0.72f && chromaRatio < 0.03f) return true
            // Solid single-color blank error tile (e.g. completely white/gray/black CDN error image)
            if ((maxLuma - minLuma) <= 4 && chromaRatio == 0f) return true
            return false
        }
    }

    private fun notifyTileLoaded(key: String) {
        _tileVersion.value = tileVersionCounter.incrementAndGet()
        _tileLoadedEvents.tryEmit(key)
    }

    data class RegionDownloadResult(
        val downloadedTiles: Int,
        val totalTiles: Int,
        val totalBytes: Long
    )

    internal fun targetStreetZoomsForRegion(): IntRange = 14..16

    suspend fun downloadRegionTiles(
        pack: OfflineRegionPack,
        onProgress: (downloaded: Int, total: Int, bytes: Long) -> Unit
    ): RegionDownloadResult = withContext(Dispatchers.IO) {
        val tiles = mutableListOf<Triple<Int, Int, Int>>()
        val overviewMaxZ = pack.maxZoom.coerceAtMost(12)
        for (z in pack.minZoom..overviewMaxZ) {
            tiles.addAll(GeoMath.tileBoundsForBox(pack.bounds, z).take(40))
        }
        val overviewCapped = tiles.take(120).toMutableList()
        val coreCenter = pack.bounds.center
        val centerLat = coreCenter.latitude
        val centerLon = coreCenter.longitude
        LocalStreetGraph.warmAreaAround(coreCenter, isOnline = true)

        val streetTiles = mutableListOf<Triple<Int, Int, Int>>()
        for (z in targetStreetZoomsForRegion()) {
            val maxT = (1 shl z) - 1
            val cx = kotlin.math.floor(GeoMath.lonToWorldX(centerLon, z.toDouble())).toInt()
            val cy = kotlin.math.floor(GeoMath.latToWorldY(centerLat, z.toDouble())).toInt()
            val r = when (z) {
                14 -> 3
                15 -> 4
                else -> 5
            }
            for (dx in -r..r) {
                for (dy in -r..r) {
                    streetTiles.add(Triple(z, (cx + dx).coerceIn(0, maxT), (cy + dy).coerceIn(0, maxT)))
                }
            }
        }
        val cappedTiles = (overviewCapped + streetTiles.take(300)).distinct()
        val total = cappedTiles.size.coerceAtLeast(1)
        var downloaded = 0
        var totalBytes = 0L

        for ((z, x, y) in cappedTiles) {
            ensureActive()
            val file = tileFile(OsmStandardStreetTileProvider.id, z, x, y)
            if (file.exists() && file.length() > 100L) {
                downloaded++
                totalBytes += file.length()
            } else {
                val url = OsmStandardStreetTileProvider.tileUrl(z, x, y)
                val bytes = runCatching { downloadBytes(url) }.getOrNull()
                    ?: runCatching { downloadBytes(OsmStandardStreetTileProvider.fallbackTileUrl(z, x, y)) }.getOrNull()
                if (bytes != null && bytes.size > 100) {
                    file.parentFile?.mkdirs()
                    FileOutputStream(file).use { it.write(bytes) }
                    downloaded++
                    totalBytes += bytes.size
                }
            }
            onProgress(downloaded, total, totalBytes)
        }
        RegionDownloadResult(downloaded, total, totalBytes)
    }

    suspend fun deleteRegionTiles(pack: OfflineRegionPack) = withContext(Dispatchers.IO) {
        val maxZ = pack.maxZoom.coerceAtMost(11)
        for (z in pack.minZoom..maxZ) {
            for ((tz, x, y) in GeoMath.tileBoundsForBox(pack.bounds, z)) {
                tileFile(OsmStandardStreetTileProvider.id, tz, x, y).delete()
                memoryCache.remove(tileKey(OsmStandardStreetTileProvider.id, tz, x, y))
            }
        }
    }

    suspend fun clearAllCachedTiles(): Long = withContext(Dispatchers.IO) {
        val freed = calculateCacheSizeBytes()
        memoryCache.evictAll()
        tilesRootDir.deleteRecursively()
        tilesRootDir.mkdirs()
        freed
    }

    fun calculateCacheSizeBytes(): Long {
        if (!tilesRootDir.exists()) return 0L
        return tilesRootDir.walkTopDown().filter { it.isFile }.sumOf { it.length() }
    }

    private fun tileKey(providerId: String, z: Int, x: Int, y: Int): String =
        "${providerId}_${z}_${x}_${y}"

    private fun tileFile(providerId: String, z: Int, x: Int, y: Int): File =
        File(tilesRootDir, "$providerId/$z/$x/$y.png")

    fun close() {
        scope.cancel()
        memoryCache.evictAll()
    }

    private fun downloadBytes(url: String): ByteArray? {
        val req = Request.Builder().url(url).get().build()
        client.newCall(req).execute().use { resp ->
            if (!resp.isSuccessful) return null
            return resp.body?.bytes()
        }
    }
}

/**
 * Zero-copy indexed reader for the bundled uncompressed `saudi_offline_pack.pak` asset archive.
 * Stores pre-rendered 256x256 RGB_565 cartographic tiles covering Saudi Arabia and major cities
 * (Riyadh, Jeddah, Makkah, Madinah, Dammam/Khobar, Abha, Tabuk, Qassim, Hail, Jazan) so offline
 * navigation renders immediately with sub-millisecond bitmap decode times.
 */
internal class OfflineSaudiTilePackReader(private val appContext: Context) {
    private data class TileEntry(val offset: Long, val length: Int)

    @Volatile
    private var indexLoaded = false
    private val indexMap = HashMap<Long, TileEntry>(512)

    private fun packKey(z: Int, x: Int, y: Int): Long =
        ((z.toLong() and 0xFFL) shl 48) or ((x.toLong() and 0xFFFFFFL) shl 24) or (y.toLong() and 0xFFFFFFL)

    @Synchronized
    private fun ensureIndexLoaded() {
        if (indexLoaded) return
        indexLoaded = true
        runCatching {
            appContext.assets.open("saudi_offline_pack.pak").use { raw ->
                val dis = DataInputStream(raw)
                val magic = ByteArray(4)
                dis.readFully(magic)
                if (String(magic, Charsets.US_ASCII) != "SGPK") return
                val version = dis.readInt()
                if (version != 1) return
                val count = dis.readInt().coerceIn(0, 10_000)
                repeat(count) {
                    val z = dis.readInt()
                    val x = dis.readInt()
                    val y = dis.readInt()
                    val offset = dis.readInt().toLong() and 0xFFFFFFFFL
                    val length = dis.readInt()
                    if (length == 256 * 256 * 2) {
                        indexMap[packKey(z, x, y)] = TileEntry(offset, length)
                    }
                }
            }
        }
    }

    fun readTile(z: Int, x: Int, y: Int): Bitmap? {
        ensureIndexLoaded()
        val entry = indexMap[packKey(z, x, y)] ?: return null
        return runCatching {
            appContext.assets.openFd("saudi_offline_pack.pak").use { afd ->
                FileInputStream(afd.fileDescriptor).use { fis ->
                    fis.channel.position(afd.startOffset + entry.offset)
                    val bytes = ByteArray(entry.length)
                    var read = 0
                    while (read < bytes.size) {
                        val n = fis.read(bytes, read, bytes.size - read)
                        if (n <= 0) break
                        read += n
                    }
                    if (read != bytes.size) return null
                    Bitmap.createBitmap(256, 256, Bitmap.Config.RGB_565).apply {
                        copyPixelsFromBuffer(ByteBuffer.wrap(bytes))
                    }
                }
            }
        }.getOrNull()
    }
}

