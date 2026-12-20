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
    onDeleteSavedPlace: (String) -> Unit,
    onDownloadRegion: (OfflineRegionPack) -> Unit,
    onDeleteRegion: (OfflineRegionPack) -> Unit,
    modifier: Modifier = Modifier
) {
    val isAr = uiState.settings.language == AppLanguage.ARABIC
    var selectedTab by remember { mutableIntStateOf(0) } // 0 = Saved Destinations, 1 = Offline Maps
    var showPinModal by remember { mutableStateOf(false) }
    var presetPinTag by remember { mutableStateOf("HOME") }

    // 4 automatic quick saved slots (Home, Work, plus 2 pinned/favorite slots)
    val homeSaved = remember(uiState.savedPlaces) {
        uiState.savedPlaces.firstOrNull { it.tag.equals("HOME", ignoreCase = true) }
    }
    val workSaved = remember(uiState.savedPlaces) {
        uiState.savedPlaces.firstOrNull { it.tag.equals("WORK", ignoreCase = true) }
    }
    val extraFavorites = remember(uiState.savedPlaces) {
        uiState.savedPlaces.filter {
            !it.tag.equals("HOME", ignoreCase = true) && !it.tag.equals("WORK", ignoreCase = true)
        }
    }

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
                    // 4 Automatic Quick Saved Slots with Live Driving Minutes & 1-Tap Start Route
                    item {
                        Text(
                            text = if (isAr) "الوجهات السريعة (4 مواقع محفوظة)" else "Quick Saved Destinations (4 Slots)",
                            style = MaterialTheme.typography.titleMedium,
                            color = RoyalEmeraldDeep,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(Modifier.height(8.dp))
                        val slot3 = extraFavorites.getOrNull(0)
                        val slot4 = extraFavorites.getOrNull(1)
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                QuickSavedSlotCard(
                                    slotTag = "HOME",
                                    defaultTitleAr = "المنزل",
                                    defaultTitleEn = "Home",
                                    saved = homeSaved,
                                    origin = uiState.effectiveOriginPoint,
                                    isAr = isAr,
                                    onAddClick = {
                                        presetPinTag = "HOME"
                                        showPinModal = true
                                    },
                                    onStartRoute = { onStartRouteToSaved(it) },
                                    modifier = Modifier.weight(1f).testTag("saved_slot_home")
                                )
                                QuickSavedSlotCard(
                                    slotTag = "WORK",
                                    defaultTitleAr = "العمل",
                                    defaultTitleEn = "Work",
                                    saved = workSaved,
                                    origin = uiState.effectiveOriginPoint,
                                    isAr = isAr,
                                    onAddClick = {
                                        presetPinTag = "WORK"
                                        showPinModal = true
                                    },
                                    onStartRoute = { onStartRouteToSaved(it) },
                                    modifier = Modifier.weight(1f).testTag("saved_slot_work")
                                )
                            }
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                QuickSavedSlotCard(
                                    slotTag = "FAVORITE",
                                    defaultTitleAr = "موقع مفضل 3",
                                    defaultTitleEn = "Saved Place 3",
                                    saved = slot3,
                                    origin = uiState.effectiveOriginPoint,
                                    isAr = isAr,
                                    onAddClick = {
                                        presetPinTag = "FAVORITE"
                                        showPinModal = true
                                    },
                                    onStartRoute = { onStartRouteToSaved(it) },
                                    modifier = Modifier.weight(1f).testTag("saved_slot_3")
                                )
                                QuickSavedSlotCard(
                                    slotTag = "FAVORITE",
                                    defaultTitleAr = "موقع مفضل 4",
                                    defaultTitleEn = "Saved Place 4",
                                    saved = slot4,
                                    origin = uiState.effectiveOriginPoint,
                                    isAr = isAr,
                                    onAddClick = {
                                        presetPinTag = "FAVORITE"
                                        showPinModal = true
                                    },
                                    onStartRoute = { onStartRouteToSaved(it) },
                                    modifier = Modifier.weight(1f).testTag("saved_slot_4")
                                )
                            }
                        }
                    }

                    if (uiState.savedPlaces.isNotEmpty()) {
                        item {
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = if (isAr) "جميع الأماكن المحفوظة" else "All Saved Places",
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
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
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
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
                            Surface(
                                color = CharcoalSurface,
                                shape = RoundedCornerShape(20.dp),
                                border = BorderStroke(1.dp, SaudiGoldBorder.copy(alpha = 0.55f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(20.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.AddLocationAlt, contentDescription = null, tint = RoyalEmerald, modifier = Modifier.size(40.dp))
                                    Text(
                                        text = if (isAr) "أضف منزلك أو عملك بالضغط على زر (+)" else "Pin Your Home or Work with (+)",
                                        style = MaterialTheme.typography.titleMedium,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        text = if (isAr) {
                                            "حدد الموقع بدبوس على الخريطة وسمّه بالاسم الذي تريده، ثم اضغط ابدأ المسار للانطلاق فوراً."
                                        } else {
                                            "Pin any location on the map, give it a custom name, and tap Start Route anytime for instant ETA and turn-by-turn guidance."
                                        },
                                        style = MaterialTheme.typography.bodySmall,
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
                    presetPinTag = when {
                        homeSaved == null -> "HOME"
                        workSaved == null -> "WORK"
                        else -> "FAVORITE"
                    }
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
}

@Composable
private fun QuickSavedSlotCard(
    slotTag: String,
    defaultTitleAr: String,
    defaultTitleEn: String,
    saved: SavedPlaceEntity?,
    origin: GeoPoint,
    isAr: Boolean,
    onAddClick: () -> Unit,
    onStartRoute: (SavedPlaceEntity) -> Unit,
    modifier: Modifier = Modifier
) {
    val icon = when (slotTag) {
        "HOME" -> Icons.Default.Home
        "WORK" -> Icons.Default.Work
        else -> Icons.Default.Place
    }
    Surface(
        onClick = {
            if (saved != null) onStartRoute(saved) else onAddClick()
        },
        color = if (saved != null) CharcoalSurface else CharcoalCard,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(
            width = if (saved != null) 1.3.dp else 1.dp,
            color = if (saved != null) SaudiGoldBorder else CharcoalBorder
        ),
        shadowElevation = if (saved != null) 4.dp else 0.dp,
        modifier = modifier.heightIn(min = 112.dp)
    ) {
        Column(
            modifier = Modifier.padding(12.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(34.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (saved != null) RoyalEmeraldGlow else CharcoalElevated),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (saved != null) icon else Icons.Default.AddLocationAlt,
                        contentDescription = null,
                        tint = if (saved != null) RoyalEmerald else TextSecondary,
                        modifier = Modifier.size(19.dp)
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = saved?.let {
                            SaudiLanguagePurifier.purify(
                                if (isAr) it.nameAr else it.nameEn,
                                if (isAr) AppLanguage.ARABIC else AppLanguage.ENGLISH
                            )
                        } ?: if (isAr) defaultTitleAr else defaultTitleEn,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (saved != null) {
                        val mins = estimateLiveDrivingMinutes(origin, GeoPoint(saved.latitude, saved.longitude))
                        Text(
                            text = if (isAr) "$mins دقيقة من موقعك" else "$mins min away",
                            style = MaterialTheme.typography.labelSmall,
                            color = RoyalEmerald,
                            fontWeight = FontWeight.Bold
                        )
                    } else {
                        Text(
                            text = if (isAr) "اضغط للتثبيت بدبوس" else "Tap to pin",
                            style = MaterialTheme.typography.labelSmall,
                            color = TextMuted
                        )
                    }
                }
            }

            Spacer(Modifier.height(8.dp))
            if (saved != null) {
                Surface(
                    color = RoyalEmerald,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            Icons.Default.Navigation,
                            contentDescription = null,
                            tint = SaudiGoldBright,
                            modifier = Modifier.size(14.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isAr) "ابدأ المسار" else "Start Route",
                            style = MaterialTheme.typography.labelSmall,
                            color = NavWhite,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            } else {
                Surface(
                    color = RoyalEmeraldGlow,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = if (isAr) "+ إضافة" else "+ Add Pin",
                        style = MaterialTheme.typography.labelSmall,
                        color = RoyalEmerald,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(vertical = 6.dp, horizontal = 8.dp)
                    )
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
