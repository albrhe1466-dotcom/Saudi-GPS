package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.example.data.local.SavedPlaceEntity
import com.example.data.local.SavedRouteEntity
import com.example.engine.TileCacheManager
import com.example.model.*
import com.example.ui.components.iconForCategory
import com.example.ui.map.SaudiInteractiveMap
import com.example.ui.theme.*
import com.example.viewmodel.SaudiGpsUiState
import kotlin.math.roundToInt

@Composable
fun SavedScreen(
    uiState: SaudiGpsUiState,
    tileCacheManager: TileCacheManager,
    onNavigateToPlace: (SaudiPlace) -> Unit,
    onStartRouteToSaved: (SavedPlaceEntity) -> Unit,
    onSaveCustomPin: (name: String, location: GeoPoint, tag: String) -> Unit,
    onShowOnMap: (SaudiPlace) -> Unit,
    onRenameSavedPlace: (id: String, newName: String) -> Unit = { _, _ -> },
    onDeleteSavedPlace: (String) -> Unit,
    onStartSavedRoute: (SavedRouteEntity) -> Unit = {},
    onDeleteSavedRoute: (String) -> Unit = {},
    onDownloadRegion: (OfflineRegionPack) -> Unit,
    onDeleteRegion: (OfflineRegionPack) -> Unit,
    modifier: Modifier = Modifier
) {
    val isAr = uiState.settings.language == AppLanguage.ARABIC
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Saved Destinations, 1 = Offline Maps
    var showPinModal by remember { mutableStateOf(false) }
    var presetPinTag by remember { mutableStateOf("FAVORITE") }
    var renamingEntity by remember { mutableStateOf<SavedPlaceEntity?>(null) }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CharcoalVoid)
            .statusBarsPadding()
            .testTag("saved_screen")
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
                Text(
                    text = if (isAr) "المحفوظات والخرائط دون إنترنت" else "Saved & Offline Maps",
                    style = MaterialTheme.typography.headlineMedium,
                    color = RoyalEmeraldDeep,
                    fontWeight = FontWeight.ExtraBold
                )
                Spacer(Modifier.height(12.dp))

                // Segmented Tab Bar
                Surface(
                    color = CharcoalSurface,
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(1.dp, SaudiGoldBorder.copy(alpha = 0.7f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(modifier = Modifier.padding(4.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        val tabs = listOf(
                            if (isAr) "الأماكن المحفوظة (${uiState.savedPlaces.size})" else "Saved Places (${uiState.savedPlaces.size})",
                            if (isAr) "خرائط دون إنترنت" else "Offline Regions"
                        )
                        tabs.forEachIndexed { idx, label ->
                            val active = selectedTab == idx
                            Surface(
                                onClick = { selectedTab = idx },
                                color = if (active) RoyalEmerald else Color.Transparent,
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .height(48.dp)
                                    .testTag("saved_tab_$idx")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = label,
                                        style = MaterialTheme.typography.labelLarge,
                                        color = if (active) NavWhite else TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (selectedTab == 0) {
                LazyColumn(
                    contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 92.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (uiState.savedPlaces.isNotEmpty() || uiState.savedRoutes.isNotEmpty()) {
                        item(key = "vault_protection_banner") {
                            Surface(
                                color = RoyalEmeraldGlow,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, RoyalEmerald.copy(alpha = 0.30f)),
                                modifier = Modifier.fillMaxWidth().testTag("saved_vault_badge")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = RoyalEmerald, modifier = Modifier.size(18.dp))
                                    Text(
                                        text = if (isAr) {
                                            "محمية تلقائياً عند التحديث — جميع المواقع والمسارات محفوظة بأمان"
                                        } else {
                                            "Auto-backed up — saved places & routes stay intact across app updates"
                                        },
                                        style = MaterialTheme.typography.labelMedium,
                                        color = RoyalEmeraldDeep,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                }
                            }
                        }

                        if (uiState.savedRoutes.isNotEmpty()) {
                            item(key = "saved_routes_header") {
                                Text(
                                    text = if (isAr) "المسارات المحفوظة (${uiState.savedRoutes.size})" else "Saved Routes (${uiState.savedRoutes.size})",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = RoyalEmeraldDeep,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            items(uiState.savedRoutes, key = { it.id }) { savedRoute ->
                                val distLabel = GeoMath.formatDistance(
                                    savedRoute.totalDistanceMeters,
                                    uiState.settings.distanceUnit,
                                    uiState.settings.language
                                )
                                val durLabel = GeoMath.formatDuration(
                                    savedRoute.totalDurationSeconds,
                                    uiState.settings.language
                                )
                                Surface(
                                    color = CharcoalSurface,
                                    shape = RoundedCornerShape(18.dp),
                                    border = BorderStroke(1.dp, RoyalEmerald.copy(alpha = 0.38f)),
                                    shadowElevation = 2.dp,
                                    modifier = Modifier.fillMaxWidth().testTag("saved_route_${savedRoute.id}")
                                ) {
                                    Row(
                                        modifier = Modifier.padding(14.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(RoyalEmeraldGlow),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(Icons.Default.Route, contentDescription = null, tint = RoyalEmerald)
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (isAr) savedRoute.destinationNameAr else savedRoute.destinationNameEn,
                                                style = MaterialTheme.typography.titleMedium,
                                                color = TextPrimary,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = "$durLabel • $distLabel",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = RoyalEmerald,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        FilledTonalButton(
                                            onClick = { onStartSavedRoute(savedRoute) },
                                            colors = ButtonDefaults.filledTonalButtonColors(
                                                containerColor = RoyalEmerald,
                                                contentColor = NavWhite
                                            ),
                                            shape = RoundedCornerShape(12.dp),
                                            contentPadding = PaddingValues(horizontal = 12.dp),
                                            modifier = Modifier.height(42.dp).testTag("saved_route_go_${savedRoute.id}")
                                        ) {
                                            Icon(Icons.Default.Navigation, contentDescription = null, tint = SaudiGoldBright, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text(if (isAr) "انطلق" else "Go", fontWeight = FontWeight.Bold)
                                        }
                                        IconButton(
                                            onClick = { onDeleteSavedRoute(savedRoute.id) },
                                            modifier = Modifier.testTag("saved_route_delete_${savedRoute.id}")
                                        ) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete route", tint = AlertRed)
                                        }
                                    }
                                }
                            }
                        }

                        items(uiState.savedPlaces, key = { it.id }) { entity ->
                            val place = entity.toDomain()
                            val estMins = estimateLiveDrivingMinutes(uiState.effectiveOriginPoint, place.location)
                            val distStr = GeoMath.formatDistance(
                                GeoMath.distanceMeters(uiState.effectiveOriginPoint, place.location),
                                uiState.settings.distanceUnit,
                                uiState.settings.language
                            )
                            Surface(
                                color = CharcoalSurface,
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.dp, SaudiGoldBorder.copy(alpha = 0.5f)),
                                shadowElevation = 2.dp,
                                modifier = Modifier.fillMaxWidth().testTag("saved_place_${place.id}")
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                                    ) {
                                        Box(
                                            modifier = Modifier
                                                .size(44.dp)
                                                .clip(RoundedCornerShape(12.dp))
                                                .background(RoyalEmeraldGlow),
                                            contentAlignment = Alignment.Center
                                        ) {
                                            Icon(
                                                imageVector = when (entity.tag.uppercase()) {
                                                    "HOME" -> Icons.Default.Home
                                                    "WORK" -> Icons.Default.Work
                                                    else -> iconForCategory(place.category)
                                                },
                                                contentDescription = null,
                                                tint = RoyalEmerald
                                            )
                                        }
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = place.displayName(uiState.settings.language),
                                                style = MaterialTheme.typography.titleMedium,
                                                color = TextPrimary,
                                                fontWeight = FontWeight.Bold,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = if (isAr) "$estMins د بالسيارة • $distStr" else "$estMins min drive • $distStr",
                                                style = MaterialTheme.typography.labelMedium,
                                                color = RoyalEmerald,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                        IconButton(
                                            onClick = { renamingEntity = entity },
                                            modifier = Modifier.testTag("saved_rename_button_${place.id}")
                                        ) {
                                            Icon(
                                                imageVector = Icons.Default.Edit,
                                                contentDescription = if (isAr) "إعادة التسمية" else "Rename",
                                                tint = RoyalEmerald
                                            )
                                        }
                                        IconButton(onClick = { onShowOnMap(place) }) {
                                            Icon(Icons.Default.Map, contentDescription = "Show on map", tint = TextSecondary)
                                        }
                                        IconButton(onClick = { onDeleteSavedPlace(place.id) }) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Delete", tint = AlertRed)
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Button(
                                            onClick = { onStartRouteToSaved(entity) },
                                            colors = ButtonDefaults.buttonColors(
                                                containerColor = RoyalEmerald,
                                                contentColor = NavWhite
                                            ),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier
                                                .weight(1f)
                                                .height(48.dp)
                                                .testTag("saved_start_route_${place.id}")
                                        ) {
                                            Icon(Icons.Default.Navigation, contentDescription = null, tint = SaudiGoldBright, modifier = Modifier.size(18.dp))
                                            Spacer(Modifier.width(6.dp))
                                            Text(
                                                text = if (isAr) "ابدأ المسار" else "Start Route",
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                        OutlinedButton(
                                            onClick = { onNavigateToPlace(place) },
                                            border = BorderStroke(1.dp, SaudiGoldBorder),
                                            shape = RoundedCornerShape(14.dp),
                                            modifier = Modifier.height(48.dp)
                                        ) {
                                            Icon(Icons.Default.Directions, contentDescription = "Preview route", tint = RoyalEmerald, modifier = Modifier.size(18.dp))
                                        }
                                    }
                                }
                            }
                        }
                    } else {
                        item {
                            Spacer(Modifier.height(48.dp))
                            Surface(
                                color = CharcoalSurface,
                                shape = RoundedCornerShape(24.dp),
                                border = BorderStroke(1.2.dp, SaudiGoldBorder.copy(alpha = 0.6f)),
                                shadowElevation = 4.dp,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("saved_empty_state")
                            ) {
                                Column(
                                    modifier = Modifier.padding(horizontal = 24.dp, vertical = 34.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(68.dp)
                                            .clip(CircleShape)
                                            .background(RoyalEmeraldGlow),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(
                                            imageVector = Icons.Default.LocationOn,
                                            contentDescription = "Pin",
                                            tint = RoyalEmerald,
                                            modifier = Modifier.size(38.dp)
                                        )
                                    }
                                    Text(
                                        text = if (isAr) "لا توجد مواقع محفوظة بعد" else "Nothing saved yet",
                                        style = MaterialTheme.typography.titleLarge,
                                        color = RoyalEmeraldDeep,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = if (isAr) {
                                            "اضغط على زر (+) بالأسفل لتثبيت موقع بدبوس وحفظه وتسميته كما تريد."
                                        } else {
                                            "Tap the (+) button below to pin and save a location with any custom name."
                                        },
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }
                }
            } else {
                // === OFFLINE REGIONS MANAGER ===
                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                    modifier = Modifier.testTag("offline_regions_list")
                ) {
                    item {
                        Surface(
                            color = CharcoalCard,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, SaudiEmerald.copy(alpha = 0.45f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Icon(Icons.Default.OfflinePin, contentDescription = null, tint = SaudiEmerald, modifier = Modifier.size(28.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = if (isAr) "الخريطة الأساسية وشبكة الطرق السعودية جاهزة دون إنترنت"
                                        else "Saudi Road Graph & GPS Ready Offline",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary
                                    )
                                    Text(
                                        text = if (isAr) {
                                            "يعمل تحديد الموقع عبر الأقمار الصناعية وحساب الطرق السعودية دون اتصال بالإنترنت. نزّل مناطق إضافية لحفظ صور الخرائط التفصيلية."
                                        } else {
                                            "Satellite GPS positioning & Kingdom highway routing work without mobile internet. Download regions below to cache detailed street tiles."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary
                                    )
                                }
                            }
                        }
                    }

                    items(uiState.offlineRegions, key = { it.id }) { pack ->
                        Surface(
                            color = CharcoalCard,
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(1.dp, if (pack.isDownloaded) RoyalEmerald.copy(alpha = 0.55f) else CharcoalBorder),
                            modifier = Modifier.fillMaxWidth().testTag("offline_pack_${pack.id}")
                        ) {
                            Column(modifier = Modifier.padding(14.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = if (isAr) pack.nameAr else pack.nameEn,
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary
                                        )
                                        val sizeLabel = if (pack.isDownloaded && pack.actualSizeBytes > 0) {
                                            val mb = pack.actualSizeBytes / (1024.0 * 1024.0)
                                            if (isAr) {
                                                String.format(java.util.Locale.US, "%.1f ميجابايت • %d بلاطة", mb, pack.downloadedTiles)
                                            } else {
                                                String.format(java.util.Locale.US, "%.1f MB • %d tiles", mb, pack.downloadedTiles)
                                            }
                                        } else {
                                            if (isAr) "~${pack.estimatedSizeMb} ميجابايت" else "~${pack.estimatedSizeMb} MB"
                                        }
                                        Text(
                                            text = sizeLabel,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = if (pack.isDownloaded) SaudiEmerald else TextSecondary
                                        )
                                    }
                                    when {
                                        pack.isDownloading -> {
                                            CircularProgressIndicator(
                                                progress = { pack.downloadProgress },
                                                color = RoyalEmerald,
                                                modifier = Modifier.size(32.dp),
                                                strokeWidth = 3.dp
                                            )
                                        }
                                        pack.isDownloaded -> {
                                            IconButton(onClick = { onDeleteRegion(pack) }) {
                                                Icon(Icons.Default.DeleteOutline, contentDescription = "Delete offline pack", tint = AlertRed)
                                            }
                                        }
                                        else -> {
                                            FilledTonalButton(
                                                onClick = { onDownloadRegion(pack) },
                                                colors = ButtonDefaults.filledTonalButtonColors(
                                                    containerColor = RoyalEmeraldGlow,
                                                    contentColor = RoyalEmerald
                                                ),
                                                shape = RoundedCornerShape(12.dp),
                                                modifier = Modifier.height(48.dp).testTag("download_${pack.id}")
                                            ) {
                                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(Modifier.width(6.dp))
                                                Text(if (isAr) "تنزيل" else "Download")
                                            }
                                        }
                                    }
                                }
                                if (pack.isDownloading) {
                                    Spacer(Modifier.height(10.dp))
                                    LinearProgressIndicator(
                                        progress = { pack.downloadProgress },
                                        color = RoyalEmerald,
                                        trackColor = CharcoalElevated,
                                        modifier = Modifier.fillMaxWidth().clip(RoundedCornerShape(8.dp))
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom-Right Floating (+) Action Button to Pin Home, Work, or Any Custom Location
        AnimatedVisibility(
            visible = selectedTab == 0,
            enter = scaleIn(spring(dampingRatio = 0.78f, stiffness = Spring.StiffnessMedium)) + fadeIn(),
            exit = scaleOut() + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomEnd)
                .padding(18.dp)
        ) {
            FloatingActionButton(
                onClick = {
                    presetPinTag = "FAVORITE"
                    showPinModal = true
                },
                containerColor = RoyalEmerald,
                contentColor = SaudiGoldBright,
                shape = CircleShape,
                modifier = Modifier
                    .size(58.dp)
                    .testTag("saved_add_fab")
            ) {
                Icon(
                    imageVector = Icons.Default.Add,
                    contentDescription = if (isAr) "إضافة موقع محفوظ" else "Add saved place",
                    modifier = Modifier.size(28.dp)
                )
            }
        }
    }

    if (showPinModal) {
        SavedPinLocationDialog(
            initialCenter = uiState.effectiveOriginPoint,
            liveGpsLocation = uiState.gpsTelemetry.displayLocation?.takeIf { GeoMath.isInsideSaudiArabia(it) },
            initialTag = presetPinTag,
            isOnline = uiState.isEffectivelyOnline,
            language = uiState.settings.language,
            gpsTelemetry = uiState.gpsTelemetry,
            tileCacheManager = tileCacheManager,
            onSave = { name, loc, tag ->
                onSaveCustomPin(name, loc, tag)
                showPinModal = false
            },
            onDismiss = { showPinModal = false }
        )
    }

    val targetToRename = renamingEntity
    if (targetToRename != null) {
        RenameSavedPlaceDialog(
            currentName = if (isAr) targetToRename.nameAr else targetToRename.nameEn,
            isAr = isAr,
            onConfirm = { newName ->
                onRenameSavedPlace(targetToRename.id, newName)
                renamingEntity = null
            },
            onDismiss = { renamingEntity = null }
        )
    }
}

@Composable
private fun RenameSavedPlaceDialog(
    currentName: String,
    isAr: Boolean,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var text by remember(currentName) { mutableStateOf(currentName) }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = CharcoalSurface,
            shape = RoundedCornerShape(24.dp),
            border = BorderStroke(1.2.dp, SaudiGoldBorder),
            shadowElevation = 12.dp,
            modifier = Modifier
                .fillMaxWidth(0.90f)
                .testTag("rename_saved_dialog")
        ) {
            Column(
                modifier = Modifier.padding(20.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Text(
                    text = if (isAr) "تعديل اسم الموقع المحفوظ" else "Rename Saved Place",
                    style = MaterialTheme.typography.titleLarge,
                    color = RoyalEmeraldDeep,
                    fontWeight = FontWeight.Bold
                )
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text(if (isAr) "الاسم الجديد" else "New Name") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().testTag("rename_saved_input")
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.End
                ) {
                    TextButton(onClick = onDismiss) {
                        Text(if (isAr) "إلغاء" else "Cancel", color = TextSecondary)
                    }
                    Spacer(Modifier.width(8.dp))
                    Button(
                        onClick = {
                            if (text.isNotBlank()) onConfirm(text.trim())
                        },
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald, contentColor = NavWhite),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.testTag("rename_saved_confirm")
                    ) {
                        Text(if (isAr) "حفظ" else "Save", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

/**
 * Interactive Pin-on-Map Dialog opened by the Saved (+) FAB:
 * - Drag map or tap anywhere to place the center pin (or tap "Use My Current GPS Location")
 * - Pick Home / Work / Custom tag and enter any custom name
 * - Tap Done (تم) to persist in Room immediately
 */
@Composable
private fun SavedPinLocationDialog(
    initialCenter: GeoPoint,
    liveGpsLocation: GeoPoint?,
    initialTag: String,
    isOnline: Boolean,
    language: AppLanguage,
    gpsTelemetry: GpsTelemetry,
    tileCacheManager: TileCacheManager,
    onSave: (name: String, location: GeoPoint, tag: String) -> Unit,
    onDismiss: () -> Unit
) {
    val isAr = language == AppLanguage.ARABIC
    var selectedTag by remember { mutableStateOf(initialTag) }
    var customName by remember {
        mutableStateOf(
            when (initialTag) {
                "HOME" -> if (isAr) "المنزل" else "Home"
                "WORK" -> if (isAr) "العمل" else "Work"
                else -> ""
            }
        )
    }
    var pinCamera by remember {
        mutableStateOf(
            MapCameraState(
                center = initialCenter,
                zoom = 15.2,
                bearing = 0f,
                tiltDegrees = 0f,
                followGps = false
            )
        )
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            color = CharcoalSurface,
            shape = RoundedCornerShape(26.dp),
            border = BorderStroke(1.3.dp, SaudiGoldBorder),
            shadowElevation = 14.dp,
            modifier = Modifier
                .fillMaxWidth(0.94f)
                .testTag("saved_pin_modal")
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isAr) "تثبيت موقع جديد بدبوس" else "Pin & Save New Location",
                        style = MaterialTheme.typography.titleLarge,
                        color = RoyalEmeraldDeep,
                        fontWeight = FontWeight.ExtraBold
                    )
                    IconButton(
                        onClick = onDismiss,
                        modifier = Modifier.testTag("saved_pin_cancel_button")
                    ) {
                        Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondary)
                    }
                }

                // Interactive Mini Map with Center Crosshair Pin
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(220.dp)
                        .clip(RoundedCornerShape(18.dp))
                ) {
                    SaudiInteractiveMap(
                        camera = pinCamera,
                        activeLayer = MapLayer.STANDARD,
                        show3DBuildings = false,
                        showTransitLayer = false,
                        showSatelliteLabels = false,
                        isOnline = isOnline,
                        language = language,
                        gpsTelemetry = gpsTelemetry,
                        tileCacheManager = tileCacheManager,
                        activeRoute = null,
                        alternativeRoutes = emptyList(),
                        selectedPlace = null,
                        communityReports = emptyList(),
                        onCameraGesture = { latDelta, lonDelta, zoomDelta, _ ->
                            pinCamera = pinCamera.copy(
                                center = GeoPoint(
                                    (pinCamera.center.latitude + latDelta).coerceIn(14.5, 34.0),
                                    (pinCamera.center.longitude + lonDelta).coerceIn(32.5, 57.5)
                                ),
                                zoom = (pinCamera.zoom + zoomDelta).coerceIn(6.0, 18.0)
                            )
                        },
                        onMapTapped = { tapped ->
                            pinCamera = pinCamera.copy(center = tapped)
                        },
                        modifier = Modifier.fillMaxSize()
                    )

                    // Fixed Centered Royal Crimson Pin Target
                    Icon(
                        imageVector = Icons.Default.LocationOn,
                        contentDescription = "Pin Location",
                        tint = PinCrimson,
                        modifier = Modifier
                            .align(Alignment.Center)
                            .offset(y = (-16).dp)
                            .size(40.dp)
                    )

                    // Use Current GPS Location pill
                    if (liveGpsLocation != null) {
                        Surface(
                            onClick = { pinCamera = pinCamera.copy(center = liveGpsLocation, zoom = 16.0) },
                            color = CharcoalSurface.copy(alpha = 0.96f),
                            shape = RoundedCornerShape(16.dp),
                            border = BorderStroke(1.dp, SaudiGoldBorder),
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .align(Alignment.BottomEnd)
                                .padding(8.dp)
                                .heightIn(min = 48.dp)
                                .testTag("saved_pin_use_gps")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Icon(Icons.Default.MyLocation, contentDescription = null, tint = RoyalEmerald, modifier = Modifier.size(16.dp))
                                Text(
                                    text = if (isAr) "موقعي الحالي" else "My GPS",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RoyalEmeraldDeep,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Coordinates helper line
                Text(
                    text = if (isAr) {
                        "حرّك الخريطة أو اضغط لوضع الدبوس (${String.format("%.4f, %.4f", pinCamera.center.latitude, pinCamera.center.longitude)})"
                    } else {
                        "Drag or tap map to position pin (${String.format("%.4f, %.4f", pinCamera.center.latitude, pinCamera.center.longitude)})"
                    },
                    style = MaterialTheme.typography.labelSmall,
                    color = TextSecondary
                )

                // Category Chips: Home / Work / Custom
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val tags = listOf(
                        Triple("HOME", "المنزل", "Home"),
                        Triple("WORK", "العمل", "Work"),
                        Triple("FAVORITE", "مخصص", "Custom")
                    )
                    for ((tagKey, labelAr, labelEn) in tags) {
                        val isSel = selectedTag == tagKey
                        Surface(
                            onClick = {
                                selectedTag = tagKey
                                if (tagKey == "HOME") customName = if (isAr) "المنزل" else "Home"
                                else if (tagKey == "WORK") customName = if (isAr) "العمل" else "Work"
                                else if (customName == "المنزل" || customName == "Home" || customName == "العمل" || customName == "Work") {
                                    customName = ""
                                }
                            },
                            color = if (isSel) RoyalEmeraldGlow else CharcoalCard,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.3.dp, if (isSel) SaudiGold else CharcoalBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("saved_pin_tag_${tagKey.lowercase()}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = if (isAr) labelAr else labelEn,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (isSel) RoyalEmerald else TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                // Custom Name Input
                OutlinedTextField(
                    value = customName,
                    onValueChange = { customName = it },
                    label = { Text(if (isAr) "اسم الموقع" else "Location Name") },
                    placeholder = { Text(if (isAr) "مثال: المنزل، العمل، الاستراحة…" else "e.g. Home, Work, Family Villa…") },
                    singleLine = true,
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("saved_pin_name_input")
                )

                // Done Button
                Button(
                    onClick = {
                        val finalName = customName.trim().ifBlank {
                            when (selectedTag) {
                                "HOME" -> if (isAr) "المنزل" else "Home"
                                "WORK" -> if (isAr) "العمل" else "Work"
                                else -> if (isAr) "موقع محفوظ" else "Saved Place"
                            }
                        }
                        onSave(finalName, pinCamera.center, selectedTag)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald, contentColor = NavWhite),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("saved_pin_done_button")
                ) {
                    Icon(Icons.Default.Check, contentDescription = null, tint = SaudiGoldBright)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isAr) "تم — حفظ الموقع" else "Done — Save Location",
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

private fun estimateLiveDrivingMinutes(origin: GeoPoint, target: GeoPoint): Int {
    val straightMeters = GeoMath.distanceMeters(origin, target)
    // Realistic road factor (~1.24x straight line) & average urban/arterial Saudi driving speed
    val roadMeters = straightMeters * 1.24
    val avgKmh = when {
        roadMeters > 50_000.0 -> 105.0
        roadMeters > 12_000.0 -> 68.0
        else -> 42.0
    }
    return ((roadMeters / 1000.0) / avgKmh * 60.0).roundToInt().coerceAtLeast(1)
}
