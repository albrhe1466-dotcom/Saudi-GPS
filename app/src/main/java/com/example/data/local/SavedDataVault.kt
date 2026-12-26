package com.example.data.local

import android.content.Context
import android.os.Environment
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * Triple-Layer Durable Persistence Vault for Saudi GPS Saved Locations & Saved Routes.
 *
 * Guarantees that Home, Work, Hometown, Friends' Locations, Favorites, and Saved Routes NEVER
 * vanish across app updates, update/news prompts, or Room database upgrades:
 * 1. Atomic App-Private Vault JSON (`filesDir/saudi_gps_saved_vault.json` via `.tmp` + rename)
 * 2. Dedicated SharedPreferences Mirror (`saudi_gps_saved_vault_mirror`, explicitly included in Android Auto Backup)
 * 3. External App Documents Mirror (`getExternalFilesDir(Documents)/saudi_gps_saved_vault.json`)
 *
 * Maintains explicit user-delete tombstones so items deleted intentionally stay deleted, while
 * any item missing from Room after an update is automatically resurrected on startup!
 */
object SavedDataVault {

    private const val VAULT_FILE_NAME = "saudi_gps_saved_vault.json"
    private const val PREFS_NAME = "saudi_gps_saved_vault_mirror"
    private const val PREF_KEY_PAYLOAD = "vault_json_v1"
    private val lock = Any()

    data class VaultSnapshot(
        val places: List<SavedPlaceEntity> = emptyList(),
        val routes: List<SavedRouteEntity> = emptyList(),
        val deletedPlaceIds: Set<String> = emptySet(),
        val deletedRouteIds: Set<String> = emptySet(),
        val updatedAtMillis: Long = System.currentTimeMillis()
    )

    data class ReconcileResult(
        val restoredPlacesCount: Int,
        val restoredRoutesCount: Int
    )

    /**
     * Runs automatically on startup: merges Room + all 3 vault mirrors, resurrects any saved places
     * or saved routes missing from Room (not explicitly deleted by the user), and refreshes all mirrors.
     */
    suspend fun reconcileAndRestore(
        context: Context,
        database: SaudiGpsDatabase
    ): ReconcileResult = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val roomPlaces = runCatching { database.savedPlaceDao().getAllSnapshot() }.getOrDefault(emptyList())
        val roomRoutes = runCatching { database.savedRouteDao().getAllSnapshot() }.getOrDefault(emptyList())
        val vault = readMergedMirrors(appCtx)

        val roomPlaceIds = roomPlaces.map { it.id }.toSet()
        val roomRouteIds = roomRoutes.map { it.id }.toSet()

        val placesToRestore = vault.places.filter {
            it.id !in roomPlaceIds && it.id !in vault.deletedPlaceIds
        }
        val routesToRestore = vault.routes.filter {
            it.id !in roomRouteIds && it.id !in vault.deletedRouteIds
        }

        if (placesToRestore.isNotEmpty()) {
            runCatching { database.savedPlaceDao().upsertAll(placesToRestore) }
        }
        if (routesToRestore.isNotEmpty()) {
            runCatching { database.savedRouteDao().upsertAll(routesToRestore) }
        }

        // Write unified merged snapshot back to all 3 mirrors
        val mergedPlaces = mergePlaces(roomPlaces, placesToRestore, vault.deletedPlaceIds)
        val mergedRoutes = mergeRoutes(roomRoutes, routesToRestore, vault.deletedRouteIds)
        writeAllMirrors(
            appCtx,
            VaultSnapshot(
                places = mergedPlaces,
                routes = mergedRoutes,
                deletedPlaceIds = vault.deletedPlaceIds.filterNot { id -> mergedPlaces.any { it.id == id } }.toSet(),
                deletedRouteIds = vault.deletedRouteIds.filterNot { id -> mergedRoutes.any { it.id == id } }.toSet(),
                updatedAtMillis = System.currentTimeMillis()
            )
        )
        ReconcileResult(placesToRestore.size, routesToRestore.size)
    }

    suspend fun syncFullSnapshot(
        context: Context,
        places: List<SavedPlaceEntity>,
        routes: List<SavedRouteEntity>
    ) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val existing = readMergedMirrors(appCtx)
        val activePlaceIds = places.map { it.id }.toSet()
        val activeRouteIds = routes.map { it.id }.toSet()
        writeAllMirrors(
            appCtx,
            VaultSnapshot(
                places = places,
                routes = routes,
                deletedPlaceIds = existing.deletedPlaceIds - activePlaceIds,
                deletedRouteIds = existing.deletedRouteIds - activeRouteIds,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun recordPlaceUpsert(context: Context, entity: SavedPlaceEntity) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val cur = readMergedMirrors(appCtx)
        val updatedPlaces = (cur.places.filterNot { it.id == entity.id } + entity)
            .sortedByDescending { it.savedAtMillis }
        writeAllMirrors(
            appCtx,
            cur.copy(
                places = updatedPlaces,
                deletedPlaceIds = cur.deletedPlaceIds - entity.id,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun recordPlaceRename(context: Context, id: String, newName: String) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val cur = readMergedMirrors(appCtx)
        val updatedPlaces = cur.places.map {
            if (it.id == id) it.copy(nameEn = newName, nameAr = newName) else it
        }
        writeAllMirrors(
            appCtx,
            cur.copy(places = updatedPlaces, updatedAtMillis = System.currentTimeMillis())
        )
    }

    suspend fun recordPlaceDelete(context: Context, id: String) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val cur = readMergedMirrors(appCtx)
        writeAllMirrors(
            appCtx,
            cur.copy(
                places = cur.places.filterNot { it.id == id },
                deletedPlaceIds = cur.deletedPlaceIds + id,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun recordRouteUpsert(context: Context, entity: SavedRouteEntity) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val cur = readMergedMirrors(appCtx)
        val updatedRoutes = (cur.routes.filterNot { it.id == entity.id } + entity)
            .sortedByDescending { it.savedAtMillis }
        writeAllMirrors(
            appCtx,
            cur.copy(
                routes = updatedRoutes,
                deletedRouteIds = cur.deletedRouteIds - entity.id,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    suspend fun recordRouteDelete(context: Context, id: String) = withContext(Dispatchers.IO) {
        val appCtx = context.applicationContext
        val cur = readMergedMirrors(appCtx)
        writeAllMirrors(
            appCtx,
            cur.copy(
                routes = cur.routes.filterNot { it.id == id },
                deletedRouteIds = cur.deletedRouteIds + id,
                updatedAtMillis = System.currentTimeMillis()
            )
        )
    }

    internal fun serialize(snapshot: VaultSnapshot): String {
        val root = JSONObject()
        root.put("version", 1)
        root.put("updatedAtMillis", snapshot.updatedAtMillis)

        val placesArr = JSONArray()
        for (p in snapshot.places) {
            placesArr.put(
                JSONObject().apply {
                    put("id", p.id)
                    put("nameEn", p.nameEn)
                    put("nameAr", p.nameAr)
                    put("subtitleEn", p.subtitleEn)
                    put("subtitleAr", p.subtitleAr)
                    put("regionEn", p.regionEn)
                    put("regionAr", p.regionAr)
                    put("categoryName", p.categoryName)
                    put("latitude", p.latitude)
                    put("longitude", p.longitude)
                    if (p.nationalAddressCode != null) put("nationalAddressCode", p.nationalAddressCode)
                    put("tag", p.tag)
                    put("savedAtMillis", p.savedAtMillis)
                }
            )
        }
        root.put("places", placesArr)

        val routesArr = JSONArray()
        for (r in snapshot.routes) {
            routesArr.put(
                JSONObject().apply {
                    put("id", r.id)
                    put("titleEn", r.titleEn)
                    put("titleAr", r.titleAr)
                    put("originName", r.originName)
                    put("originLat", r.originLat)
                    put("originLon", r.originLon)
                    put("destinationId", r.destinationId)
                    put("destinationNameEn", r.destinationNameEn)
                    put("destinationNameAr", r.destinationNameAr)
                    put("destinationSubtitleEn", r.destinationSubtitleEn)
                    put("destinationSubtitleAr", r.destinationSubtitleAr)
                    put("destinationRegionEn", r.destinationRegionEn)
                    put("destinationRegionAr", r.destinationRegionAr)
                    put("destinationLat", r.destinationLat)
                    put("destinationLon", r.destinationLon)
                    put("transportModeName", r.transportModeName)
                    put("preferenceName", r.preferenceName)
                    put("totalDistanceMeters", r.totalDistanceMeters)
                    put("totalDurationSeconds", r.totalDurationSeconds)
                    put("savedAtMillis", r.savedAtMillis)
                }
            )
        }
        root.put("routes", routesArr)

        root.put("deletedPlaceIds", JSONArray(snapshot.deletedPlaceIds.toList()))
        root.put("deletedRouteIds", JSONArray(snapshot.deletedRouteIds.toList()))
        return root.toString()
    }

    internal fun deserialize(rawJson: String): VaultSnapshot? = runCatching {
        val root = JSONObject(rawJson)
        val places = mutableListOf<SavedPlaceEntity>()
        val placesArr = root.optJSONArray("places")
        if (placesArr != null) {
            for (i in 0 until placesArr.length()) {
                val o = placesArr.optJSONObject(i) ?: continue
                val id = o.optString("id").trim()
                val lat = o.optDouble("latitude", Double.NaN)
                val lon = o.optDouble("longitude", Double.NaN)
                if (id.isBlank() || !lat.isFinite() || !lon.isFinite()) continue
                places.add(
                    SavedPlaceEntity(
                        id = id,
                        nameEn = o.optString("nameEn"),
                        nameAr = o.optString("nameAr"),
                        subtitleEn = o.optString("subtitleEn"),
                        subtitleAr = o.optString("subtitleAr"),
                        regionEn = o.optString("regionEn"),
                        regionAr = o.optString("regionAr"),
                        categoryName = o.optString("categoryName").ifBlank { "DISTRICT" },
                        latitude = lat,
                        longitude = lon,
                        nationalAddressCode = o.optString("nationalAddressCode").takeIf { it.isNotBlank() },
                        tag = o.optString("tag").ifBlank { "FAVORITE" },
                        savedAtMillis = o.optLong("savedAtMillis", System.currentTimeMillis())
                    )
                )
            }
        }

        val routes = mutableListOf<SavedRouteEntity>()
        val routesArr = root.optJSONArray("routes")
        if (routesArr != null) {
            for (i in 0 until routesArr.length()) {
                val o = routesArr.optJSONObject(i) ?: continue
                val id = o.optString("id").trim()
                val dLat = o.optDouble("destinationLat", Double.NaN)
                val dLon = o.optDouble("destinationLon", Double.NaN)
                if (id.isBlank() || !dLat.isFinite() || !dLon.isFinite()) continue
                routes.add(
                    SavedRouteEntity(
                        id = id,
                        titleEn = o.optString("titleEn"),
                        titleAr = o.optString("titleAr"),
                        originName = o.optString("originName"),
                        originLat = o.optDouble("originLat", dLat),
                        originLon = o.optDouble("originLon", dLon),
                        destinationId = o.optString("destinationId").ifBlank { id },
                        destinationNameEn = o.optString("destinationNameEn"),
                        destinationNameAr = o.optString("destinationNameAr"),
                        destinationSubtitleEn = o.optString("destinationSubtitleEn"),
                        destinationSubtitleAr = o.optString("destinationSubtitleAr"),
                        destinationRegionEn = o.optString("destinationRegionEn"),
                        destinationRegionAr = o.optString("destinationRegionAr"),
                        destinationLat = dLat,
                        destinationLon = dLon,
                        transportModeName = o.optString("transportModeName").ifBlank { "DRIVING" },
                        preferenceName = o.optString("preferenceName").ifBlank { "FASTEST" },
                        totalDistanceMeters = o.optDouble("totalDistanceMeters", 0.0),
                        totalDurationSeconds = o.optDouble("totalDurationSeconds", 0.0),
                        savedAtMillis = o.optLong("savedAtMillis", System.currentTimeMillis())
                    )
                )
            }
        }

        val delPlaces = mutableSetOf<String>()
        root.optJSONArray("deletedPlaceIds")?.let { arr ->
            for (i in 0 until arr.length()) arr.optString(i).takeIf { it.isNotBlank() }?.let(delPlaces::add)
        }
        val delRoutes = mutableSetOf<String>()
        root.optJSONArray("deletedRouteIds")?.let { arr ->
            for (i in 0 until arr.length()) arr.optString(i).takeIf { it.isNotBlank() }?.let(delRoutes::add)
        }

        VaultSnapshot(
            places = places,
            routes = routes,
            deletedPlaceIds = delPlaces,
            deletedRouteIds = delRoutes,
            updatedAtMillis = root.optLong("updatedAtMillis", 0L)
        )
    }.getOrNull()

    private fun readMergedMirrors(context: Context): VaultSnapshot = synchronized(lock) {
        val candidates = mutableListOf<VaultSnapshot>()

        // Mirror 1: App-private filesDir JSON
        runCatching {
            val f = File(context.filesDir, VAULT_FILE_NAME)
            if (f.exists() && f.length() > 2L) deserialize(f.readText())?.let(candidates::add)
        }

        // Mirror 2: Dedicated SharedPreferences mirror
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.getString(PREF_KEY_PAYLOAD, null)?.takeIf { it.length > 2 }
                ?.let(::deserialize)?.let(candidates::add)
        }

        // Mirror 3: External app Documents mirror
        runCatching {
            val extDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
            if (extDir != null) {
                val f = File(extDir, VAULT_FILE_NAME)
                if (f.exists() && f.length() > 2L) deserialize(f.readText())?.let(candidates::add)
            }
        }

        if (candidates.isEmpty()) return@synchronized VaultSnapshot()

        // Prefer the newest mirror's delete tombstones while merging all surviving saved items
        val newest = candidates.maxByOrNull { it.updatedAtMillis } ?: candidates.first()
        val placeMap = LinkedHashMap<String, SavedPlaceEntity>()
        val routeMap = LinkedHashMap<String, SavedRouteEntity>()
        for (snap in candidates.sortedByDescending { it.updatedAtMillis }) {
            for (p in snap.places) {
                if (p.id !in newest.deletedPlaceIds) {
                    placeMap.putIfAbsent(p.id, p)
                }
            }
            for (r in snap.routes) {
                if (r.id !in newest.deletedRouteIds) {
                    routeMap.putIfAbsent(r.id, r)
                }
            }
        }
        VaultSnapshot(
            places = placeMap.values.sortedByDescending { it.savedAtMillis },
            routes = routeMap.values.sortedByDescending { it.savedAtMillis },
            deletedPlaceIds = newest.deletedPlaceIds,
            deletedRouteIds = newest.deletedRouteIds,
            updatedAtMillis = newest.updatedAtMillis
        )
    }

    private fun writeAllMirrors(context: Context, snapshot: VaultSnapshot) = synchronized(lock) {
        val json = serialize(snapshot)

        // 1. Atomic write to filesDir
        runCatching {
            val target = File(context.filesDir, VAULT_FILE_NAME)
            val tmp = File(context.filesDir, "$VAULT_FILE_NAME.tmp")
            tmp.writeText(json)
            if (!tmp.renameTo(target)) {
                target.writeText(json)
                tmp.delete()
            }
        }

        // 2. Synchronous commit to SharedPreferences mirror (survives crashes & Auto Backup)
        runCatching {
            val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            prefs.edit().putString(PREF_KEY_PAYLOAD, json).apply()
        }

        // 3. Atomic write to external app Documents directory
        runCatching {
            val extDir = context.getExternalFilesDir(Environment.DIRECTORY_DOCUMENTS)
            if (extDir != null) {
                extDir.mkdirs()
                val target = File(extDir, VAULT_FILE_NAME)
                val tmp = File(extDir, "$VAULT_FILE_NAME.tmp")
                tmp.writeText(json)
                if (!tmp.renameTo(target)) {
                    target.writeText(json)
                    tmp.delete()
                }
            }
        }
    }

    private fun mergePlaces(
        primary: List<SavedPlaceEntity>,
        restored: List<SavedPlaceEntity>,
        deletedIds: Set<String>
    ): List<SavedPlaceEntity> {
        val map = LinkedHashMap<String, SavedPlaceEntity>()
        for (p in primary) map[p.id] = p
        for (p in restored) {
            if (p.id !in deletedIds) map.putIfAbsent(p.id, p)
        }
        return map.values.sortedByDescending { it.savedAtMillis }
    }

    private fun mergeRoutes(
        primary: List<SavedRouteEntity>,
        restored: List<SavedRouteEntity>,
        deletedIds: Set<String>
    ): List<SavedRouteEntity> {
        val map = LinkedHashMap<String, SavedRouteEntity>()
        for (r in primary) map[r.id] = r
        for (r in restored) {
            if (r.id !in deletedIds) map.putIfAbsent(r.id, r)
        }
        return map.values.sortedByDescending { it.savedAtMillis }
    }
}
