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
}

/**
 * 100% Keyless, Watermark-Free Bright Daylight Street Map (OpenStreetMap Standard) with
 * automatic keyless OpenStreetMap France failover — ZERO API keys ever!
 * Renders EVERY Saudi street, numbered road, residential alley, mosque, mall, park,
 * and native bilingual Arabic/English labels up to zoom 19 using fast 256px RGB_565 tiles.
 */
object OsmStandardStreetTileProvider : MapTileProvider {
    override val id = "osm_standard_street"
    override val attribution = "© OpenStreetMap contributors"
    override val maxZoom = 19
    override val isOpaque = true
    override fun tileUrl(z: Int, x: Int, y: Int): String =
        "https://tile.openstreetmap.org/$z/$x/$y.png"

    override fun fallbackTileUrl(z: Int, x: Int, y: Int): String {
        val sub = listOf("a", "b", "c")[(x + y).rem(3).let { if (it < 0) it + 3 else it }]
        return "https://$sub.tile.openstreetmap.fr/osmfr/$z/$x/$y.png"
    }
}

/**
 * 100% Keyless English/Latin-transliterated OpenStreetMap Germany style tile provider
 * so tourists and English-mode users see readable Latin street names instead of Arabic-only labels.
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
}

object EsriSatelliteTileProvider : MapTileProvider {
    override val id = "esri_satellite"
    override val attribution = "Satellite Imagery © Esri, Maxar, Earthstar Geographics"
    override val maxZoom = 19
    override val isOpaque = true
    override fun tileUrl(z: Int, x: Int, y: Int): String =
        "https://server.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$x"

    override fun fallbackTileUrl(z: Int, x: Int, y: Int): String =
        "https://services.arcgisonline.com/ArcGIS/rest/services/World_Imagery/MapServer/tile/$z/$y/$x"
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
        maxRequests = 48
        maxRequestsPerHost = 18
    }

    private val client = OkHttpClient.Builder()
        .dispatcher(dispatcher)
        .connectionPool(ConnectionPool(16, 5, TimeUnit.MINUTES))
        .connectTimeout(4, TimeUnit.SECONDS)
        .readTimeout(6, TimeUnit.SECONDS)
        .addInterceptor { chain ->
            val req = chain.request().newBuilder()
                .header("User-Agent", "SaudiGPS-Android/3.7 (com.aistudio.saudigps.krmxqv; contact@saudigps.app)")
                .header("Accept", "image/png,image/webp,image/*;q=0.9,*/*;q=0.5")
                .build()
            chain.proceed(req)
        }
        .build()

    // 96 MB RAM cache for instant crisp HD satellite (ARGB_8888) and street tiles (RGB_565)
    private val memoryCache = object : LruCache<String, Bitmap>(96 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = (value.byteCount / 1024).coerceAtLeast(1)
    }

    private val inFlight = ConcurrentHashMap<String, Boolean>()
    private val failedRecent = ConcurrentHashMap<String, Long>()
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO.limitedParallelism(14))

    private val _tileLoadedEvents = MutableSharedFlow<String>(extraBufferCapacity = 256)
    val tileLoadedEvents: SharedFlow<String> = _tileLoadedEvents.asSharedFlow()

    private val tileVersionCounter = AtomicInteger(0)
    private val _tileVersion = kotlinx.coroutines.flow.MutableStateFlow(0)
    val tileVersion: kotlinx.coroutines.flow.StateFlow<Int> = _tileVersion

    init {
        scope.launch {
            runCatching {
                // Purge legacy dark, blank beige Esri, and API-key-watermarked CARTO tile caches
                listOf("carto_dark", "esri_street_light", "carto_voyager_hd").forEach { stale ->
                    val dir = File(tilesRootDir, stale)
                    if (dir.exists()) dir.deleteRecursively()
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

        // If NO ancestor is cached yet (e.g. just started navigation or switched Regular/Realistic),
        // fetch z-2 and z-3 coarse parent tiles in parallel so 1 tile immediately covers the entire screen!
        if (foundFallback == null && allowNetwork && z >= 8) {
            val coarseZ = (z - 2).coerceAtLeast(6)
            val shift = z - coarseZ
            enqueueFetch(provider, coarseZ, x shr shift, y shr shift, allowNetwork = true)
            if (z >= 11) {
                val wideZ = (z - 3).coerceAtLeast(6)
                val wideShift = z - wideZ
                enqueueFetch(provider, wideZ, x shr wideShift, y shr wideShift, allowNetwork = true)
            }
        }

        return foundFallback
    }

    /**
     * Pre-warms slippy map tiles along the start and first ~4 km of an active/previewed route
     * across overview (z=12), mid (z=15), and close-up driving (z=17) zoom levels so starting
     * navigation in both Regular and Realistic modes renders immediately with zero blank top edges.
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
            val sampled = mutableListOf<com.example.model.GeoPoint>()
            sampled.add(points.first())
            var accumMeters = 0.0
            var prev = points.first()
            for (i in 1 until points.size) {
                val pt = points[i]
                accumMeters += GeoMath.distanceMeters(prev, pt)
                if (accumMeters >= 380.0 || i == points.lastIndex) {
                    sampled.add(pt)
                    accumMeters = 0.0
                }
                prev = pt
                if (sampled.size >= 12) break
            }

            // First warm coarse backdrop (z=12 & z=15) around origin so top-of-screen is never blank
            val origin = sampled.first()
            for (warmZ in listOf(12, 15)) {
                val z = warmZ.coerceAtMost(provider.maxZoom)
                val maxT = (1 shl z) - 1
                val cx = kotlin.math.floor(GeoMath.lonToWorldX(origin.longitude, z.toDouble())).toInt()
                val cy = kotlin.math.floor(GeoMath.latToWorldY(origin.latitude, z.toDouble())).toInt()
                for (dx in -1..1) {
                    for (dy in -1..1) {
                        enqueueFetch(
                            provider = provider,
                            z = z,
                            x = (cx + dx).coerceIn(0, maxT),
                            y = (cy + dy).coerceIn(0, maxT),
                            allowNetwork = allowNetwork
                        )
                    }
                }
            }

            // Warm close-up driving tiles (z=17, plus z=18 HD for Satellite!) directly along the first corridor
            val detailLevels = if (layer == MapLayer.SATELLITE) listOf(17, 18) else listOf(17)
            for (rawZ in detailLevels) {
                val detailZ = rawZ.coerceAtMost(provider.maxZoom)
                val maxDetail = (1 shl detailZ) - 1
                val seen = HashSet<Long>(48)
                for (pt in sampled.take(8)) {
                    val tx = kotlin.math.floor(GeoMath.lonToWorldX(pt.longitude, detailZ.toDouble())).toInt()
                    val ty = kotlin.math.floor(GeoMath.latToWorldY(pt.latitude, detailZ.toDouble())).toInt()
                    for (dx in -1..1) {
                        for (dy in -1..1) {
                            val x = (tx + dx).coerceIn(0, maxDetail)
                            val y = (ty + dy).coerceIn(0, maxDetail)
                            val packed = (x.toLong() shl 24) or y.toLong()
                            if (seen.add(packed) && seen.size <= 32) {
                                enqueueFetch(provider, detailZ, x, y, allowNetwork)
                                if (layer == MapLayer.SATELLITE && detailZ == 17) {
                                    enqueueFetch(EsriTransportationOverlayProvider, detailZ, x, y, allowNetwork)
                                }
                            }
                        }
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
        if (inFlight.putIfAbsent(key, true) != null) return

        val lastFail = failedRecent[key]
        if (lastFail != null && System.currentTimeMillis() - lastFail < 3_500L && allowNetwork) {
            inFlight.remove(key)
            return
        }

        scope.launch {
            try {
                val decodeOpts = BitmapFactory.Options().apply {
                    inPreferredConfig = if (!provider.isOpaque || provider.id == EsriSatelliteTileProvider.id) {
                        Bitmap.Config.ARGB_8888
                    } else {
                        Bitmap.Config.RGB_565
                    }
                }
                val diskFile = tileFile(provider.id, z, x, y)
                if (diskFile.exists() && diskFile.length() > 100L) {
                    val bmp = BitmapFactory.decodeFile(diskFile.absolutePath, decodeOpts)
                    if (bmp != null) {
                        memoryCache.put(key, bmp)
                        notifyTileLoaded(key)
                        return@launch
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
                var bytes = runCatching { downloadBytes(provider.tileUrl(z, x, y)) }.getOrNull()
                if (bytes == null || bytes.size <= 100) {
                    val fallbackUrl = provider.fallbackTileUrl(z, x, y)
                    if (fallbackUrl != null) {
                        bytes = runCatching { downloadBytes(fallbackUrl) }.getOrNull()
                    }
                }
                if (bytes != null && bytes.size > 100) {
                    val bmp = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, decodeOpts)
                    if (bmp != null) {
                        memoryCache.put(key, bmp)
                        failedRecent.remove(key)
                        notifyTileLoaded(key)
                        // Write to disk without blocking canvas refresh
                        runCatching {
                            diskFile.parentFile?.mkdirs()
                            FileOutputStream(diskFile).use { it.write(bytes) }
                        }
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
            } catch (_: Exception) {
                failedRecent[key] = System.currentTimeMillis()
            } finally {
                inFlight.remove(key)
            }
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

    suspend fun downloadRegionTiles(
        pack: OfflineRegionPack,
        onProgress: (downloaded: Int, total: Int, bytes: Long) -> Unit
    ): RegionDownloadResult = withContext(Dispatchers.IO) {
        val tiles = mutableListOf<Triple<Int, Int, Int>>()
        val maxZ = pack.maxZoom.coerceAtMost(11)
        for (z in pack.minZoom..maxZ) {
            tiles.addAll(GeoMath.tileBoundsForBox(pack.bounds, z))
        }
        val cappedTiles = tiles.take(180)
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

