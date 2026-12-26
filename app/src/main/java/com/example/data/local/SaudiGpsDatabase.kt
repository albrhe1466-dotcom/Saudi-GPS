package com.example.data.local

import androidx.room.*
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase
import com.example.model.*
import kotlinx.coroutines.flow.Flow

@Entity(tableName = "saved_places")
data class SavedPlaceEntity(
    @PrimaryKey val id: String,
    val nameEn: String,
    val nameAr: String,
    val subtitleEn: String,
    val subtitleAr: String,
    val regionEn: String,
    val regionAr: String,
    val categoryName: String,
    val latitude: Double,
    val longitude: Double,
    val nationalAddressCode: String? = null,
    val tag: String = "FAVORITE", // HOME, WORK, FAVORITE
    val savedAtMillis: Long = System.currentTimeMillis()
) {
    fun toDomain(): SaudiPlace = SaudiPlace(
        id = id,
        nameEn = nameEn,
        nameAr = nameAr,
        subtitleEn = subtitleEn,
        subtitleAr = subtitleAr,
        regionEn = regionEn,
        regionAr = regionAr,
        category = runCatching { PlaceCategory.valueOf(categoryName) }.getOrDefault(PlaceCategory.CITY),
        location = GeoPoint(latitude, longitude),
        nationalAddressCode = nationalAddressCode
    )

    companion object {
        fun fromDomain(place: SaudiPlace, tag: String = "FAVORITE"): SavedPlaceEntity =
            SavedPlaceEntity(
                id = place.id,
                nameEn = place.nameEn,
                nameAr = place.nameAr,
                subtitleEn = place.subtitleEn,
                subtitleAr = place.subtitleAr,
                regionEn = place.regionEn,
                regionAr = place.regionAr,
                categoryName = place.category.name,
                latitude = place.location.latitude,
                longitude = place.location.longitude,
                nationalAddressCode = place.nationalAddressCode,
                tag = tag
            )
    }
}

@Entity(tableName = "saved_routes")
data class SavedRouteEntity(
    @PrimaryKey val id: String,
    val titleEn: String,
    val titleAr: String,
    val originName: String,
    val originLat: Double,
    val originLon: Double,
    val destinationId: String,
    val destinationNameEn: String,
    val destinationNameAr: String,
    val destinationSubtitleEn: String,
    val destinationSubtitleAr: String,
    val destinationRegionEn: String,
    val destinationRegionAr: String,
    val destinationLat: Double,
    val destinationLon: Double,
    val transportModeName: String = TransportMode.DRIVING.name,
    val preferenceName: String = RoutePreference.FASTEST.name,
    val totalDistanceMeters: Double = 0.0,
    val totalDurationSeconds: Double = 0.0,
    val savedAtMillis: Long = System.currentTimeMillis()
) {
    fun toDestinationPlace(): SaudiPlace = SaudiPlace(
        id = destinationId,
        nameEn = destinationNameEn,
        nameAr = destinationNameAr,
        subtitleEn = destinationSubtitleEn,
        subtitleAr = destinationSubtitleAr,
        regionEn = destinationRegionEn,
        regionAr = destinationRegionAr,
        category = PlaceCategory.DISTRICT,
        location = GeoPoint(destinationLat, destinationLon)
    )

    fun transportMode(): TransportMode =
        runCatching { TransportMode.valueOf(transportModeName) }.getOrDefault(TransportMode.DRIVING)

    fun routePreference(): RoutePreference =
        runCatching { RoutePreference.valueOf(preferenceName) }.getOrDefault(RoutePreference.FASTEST)

    companion object {
        fun fromNavigationRoute(route: NavigationRoute): SavedRouteEntity {
            val origin = route.geometry.firstOrNull() ?: route.destination.location
            val stableId = "sroute_${route.destination.id}_${route.transportMode.id}"
            return SavedRouteEntity(
                id = stableId,
                titleEn = "${route.originName} -> ${route.destination.nameEn}",
                titleAr = "${route.originName} ← ${route.destination.nameAr}",
                originName = route.originName,
                originLat = origin.latitude,
                originLon = origin.longitude,
                destinationId = route.destination.id,
                destinationNameEn = route.destination.nameEn,
                destinationNameAr = route.destination.nameAr,
                destinationSubtitleEn = route.destination.subtitleEn,
                destinationSubtitleAr = route.destination.subtitleAr,
                destinationRegionEn = route.destination.regionEn,
                destinationRegionAr = route.destination.regionAr,
                destinationLat = route.destination.location.latitude,
                destinationLon = route.destination.location.longitude,
                transportModeName = route.transportMode.name,
                preferenceName = route.preference.name,
                totalDistanceMeters = route.totalDistanceMeters,
                totalDurationSeconds = route.totalDurationSeconds,
                savedAtMillis = System.currentTimeMillis()
            )
        }
    }
}

@Entity(tableName = "offline_regions")
data class OfflineRegionEntity(
    @PrimaryKey val regionId: String,
    val downloadedTiles: Int,
    val totalTiles: Int,
    val sizeBytes: Long,
    val downloadedAtMillis: Long
)

@Entity(tableName = "community_reports")
data class CommunityReportEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val hazardType: String,
    val latitude: Double,
    val longitude: Double,
    val roadLabel: String,
    val note: String,
    val createdAtMillis: Long,
    val expiresAtMillis: Long,
    val confirmations: Int = 1
) {
    fun toDomain(): CommunityReport = CommunityReport(
        id = id,
        type = when (hazardType) {
            "ACCIDENT" -> HazardType.CRASH
            "CONGESTION" -> HazardType.SLOWDOWN
            "ROAD_CLOSURE" -> HazardType.LANE_CLOSURE
            else -> runCatching { HazardType.valueOf(hazardType) }.getOrDefault(HazardType.SLOWDOWN)
        },
        latitude = latitude,
        longitude = longitude,
        roadLabel = roadLabel,
        note = note,
        createdAtMillis = createdAtMillis,
        expiresAtMillis = expiresAtMillis,
        confirmations = confirmations
    )
}

@Entity(tableName = "recent_searches")
data class RecentSearchEntity(
    @PrimaryKey val query: String,
    val timestampMillis: Long = System.currentTimeMillis()
)

@Entity(tableName = "cached_places")
data class CachedPlaceEntity(
    @PrimaryKey val id: String,
    val nameEn: String,
    val nameAr: String,
    val subtitleEn: String,
    val subtitleAr: String,
    val regionEn: String,
    val regionAr: String,
    val categoryName: String,
    val latitude: Double,
    val longitude: Double,
    val nationalAddressCode: String? = null,
    val cachedAtMillis: Long = System.currentTimeMillis()
) {
    fun toDomain(): SaudiPlace = SaudiPlace(
        id = id,
        nameEn = nameEn,
        nameAr = nameAr,
        subtitleEn = subtitleEn,
        subtitleAr = subtitleAr,
        regionEn = regionEn,
        regionAr = regionAr,
        category = runCatching { PlaceCategory.valueOf(categoryName) }.getOrDefault(PlaceCategory.CITY),
        location = GeoPoint(latitude, longitude),
        nationalAddressCode = nationalAddressCode,
        isOfflineBundled = true
    )

    companion object {
        fun fromDomain(place: SaudiPlace): CachedPlaceEntity = CachedPlaceEntity(
            id = place.id,
            nameEn = place.nameEn,
            nameAr = place.nameAr,
            subtitleEn = place.subtitleEn,
            subtitleAr = place.subtitleAr,
            regionEn = place.regionEn,
            regionAr = place.regionAr,
            categoryName = place.category.name,
            latitude = place.location.latitude,
            longitude = place.location.longitude,
            nationalAddressCode = place.nationalAddressCode
        )
    }
}

@Dao
interface SavedPlaceDao {
    @Query("SELECT * FROM saved_places ORDER BY savedAtMillis DESC")
    fun observeAll(): Flow<List<SavedPlaceEntity>>

    @Query("SELECT * FROM saved_places ORDER BY savedAtMillis DESC")
    suspend fun getAllSnapshot(): List<SavedPlaceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(place: SavedPlaceEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(places: List<SavedPlaceEntity>)

    @Query("DELETE FROM saved_places WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("UPDATE saved_places SET nameEn = :newName, nameAr = :newName WHERE id = :id")
    suspend fun renameById(id: String, newName: String)
}

@Dao
interface SavedRouteDao {
    @Query("SELECT * FROM saved_routes ORDER BY savedAtMillis DESC")
    fun observeAll(): Flow<List<SavedRouteEntity>>

    @Query("SELECT * FROM saved_routes ORDER BY savedAtMillis DESC")
    suspend fun getAllSnapshot(): List<SavedRouteEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(route: SavedRouteEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(routes: List<SavedRouteEntity>)

    @Query("DELETE FROM saved_routes WHERE id = :id")
    suspend fun deleteById(id: String)
}

@Dao
interface OfflineRegionDao {
    @Query("SELECT * FROM offline_regions")
    fun observeAll(): Flow<List<OfflineRegionEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(region: OfflineRegionEntity)

    @Query("DELETE FROM offline_regions WHERE regionId = :regionId")
    suspend fun delete(regionId: String)
}

@Dao
interface CommunityReportDao {
    @Query("SELECT * FROM community_reports WHERE expiresAtMillis > :nowMillis ORDER BY createdAtMillis DESC")
    fun observeActive(nowMillis: Long = System.currentTimeMillis()): Flow<List<CommunityReportEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(report: CommunityReportEntity): Long

    @Query("UPDATE community_reports SET confirmations = confirmations + 1 WHERE id = :id")
    suspend fun confirmReport(id: Long)

    @Query("DELETE FROM community_reports WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM community_reports WHERE expiresAtMillis <= :nowMillis")
    suspend fun pruneExpired(nowMillis: Long)
}

@Dao
interface RecentSearchDao {
    @Query("SELECT * FROM recent_searches ORDER BY timestampMillis DESC LIMIT 12")
    fun observeRecent(): Flow<List<RecentSearchEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: RecentSearchEntity)

    @Query("DELETE FROM recent_searches")
    suspend fun clearAll()
}

@Dao
interface CachedPlaceDao {
    @Query("SELECT * FROM cached_places ORDER BY cachedAtMillis DESC LIMIT 400")
    suspend fun getAllCached(): List<CachedPlaceEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(places: List<CachedPlaceEntity>)
}

@Database(
    entities = [
        SavedPlaceEntity::class,
        SavedRouteEntity::class,
        OfflineRegionEntity::class,
        CommunityReportEntity::class,
        RecentSearchEntity::class,
        CachedPlaceEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class SaudiGpsDatabase : RoomDatabase() {
    abstract fun savedPlaceDao(): SavedPlaceDao
    abstract fun savedRouteDao(): SavedRouteDao
    abstract fun offlineRegionDao(): OfflineRegionDao
    abstract fun communityReportDao(): CommunityReportDao
    abstract fun recentSearchDao(): RecentSearchDao
    abstract fun cachedPlaceDao(): CachedPlaceDao

    companion object {
        @Volatile
        private var INSTANCE: SaudiGpsDatabase? = null

        @Volatile
        private var INSTANCE_DB_PATH: String? = null

        /**
         * Lossless v1 -> v2 migration: adds `cached_places` without ever touching `saved_places`!
         */
        val MIGRATION_1_2: Migration = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `cached_places` (
                        `id` TEXT NOT NULL,
                        `nameEn` TEXT NOT NULL,
                        `nameAr` TEXT NOT NULL,
                        `subtitleEn` TEXT NOT NULL,
                        `subtitleAr` TEXT NOT NULL,
                        `regionEn` TEXT NOT NULL,
                        `regionAr` TEXT NOT NULL,
                        `categoryName` TEXT NOT NULL,
                        `latitude` REAL NOT NULL,
                        `longitude` REAL NOT NULL,
                        `nationalAddressCode` TEXT,
                        `cachedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        /**
         * Lossless v2 -> v3 migration: adds durable `saved_routes` table while preserving 100% of
         * user's saved places (Home, Work, Hometown, Friends' locations, Favorites) across updates!
         */
        val MIGRATION_2_3: Migration = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `saved_routes` (
                        `id` TEXT NOT NULL,
                        `titleEn` TEXT NOT NULL,
                        `titleAr` TEXT NOT NULL,
                        `originName` TEXT NOT NULL,
                        `originLat` REAL NOT NULL,
                        `originLon` REAL NOT NULL,
                        `destinationId` TEXT NOT NULL,
                        `destinationNameEn` TEXT NOT NULL,
                        `destinationNameAr` TEXT NOT NULL,
                        `destinationSubtitleEn` TEXT NOT NULL,
                        `destinationSubtitleAr` TEXT NOT NULL,
                        `destinationRegionEn` TEXT NOT NULL,
                        `destinationRegionAr` TEXT NOT NULL,
                        `destinationLat` REAL NOT NULL,
                        `destinationLon` REAL NOT NULL,
                        `transportModeName` TEXT NOT NULL,
                        `preferenceName` TEXT NOT NULL,
                        `totalDistanceMeters` REAL NOT NULL,
                        `totalDurationSeconds` REAL NOT NULL,
                        `savedAtMillis` INTEGER NOT NULL,
                        PRIMARY KEY(`id`)
                    )
                    """.trimIndent()
                )
            }
        }

        fun getInstance(context: android.content.Context): SaudiGpsDatabase {
            val appCtx = context.applicationContext
            val targetPath = appCtx.getDatabasePath("saudi_gps_offline.db").absolutePath
            val existing = INSTANCE
            if (existing != null && INSTANCE_DB_PATH == targetPath) {
                return existing
            }
            return synchronized(this) {
                val again = INSTANCE
                if (again != null && INSTANCE_DB_PATH == targetPath) {
                    again
                } else {
                    val builder = if (android.os.Build.FINGERPRINT.equals("robolectric", ignoreCase = true)) {
                        Room.inMemoryDatabaseBuilder(appCtx, SaudiGpsDatabase::class.java)
                            .allowMainThreadQueries()
                    } else {
                        Room.databaseBuilder(
                            appCtx,
                            SaudiGpsDatabase::class.java,
                            "saudi_gps_offline.db"
                        )
                    }
                    // NEVER call fallbackToDestructiveMigration(dropAllTables = true)!
                    // Explicit lossless migrations guarantee saved locations & routes survive every update.
                    builder
                        .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                        .build()
                        .also {
                            INSTANCE = it
                            INSTANCE_DB_PATH = targetPath
                        }
                }
            }
        }
    }
}
