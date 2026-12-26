package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import com.example.R
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsBike
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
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
import com.example.data.saudi.SaudiAtlasData
import com.example.engine.TileCacheManager
import com.example.model.*
import com.example.ui.components.*
import com.example.ui.map.SaudiInteractiveMap
import com.example.ui.theme.*
import com.example.viewmodel.SaudiGpsUiState
import kotlinx.coroutines.flow.StateFlow

private data class NearbyCategoryOption(
    val category: PlaceCategory,
    val labelAr: String,
    val labelEn: String,
    val color: Color
)

private val nearbyCategories = listOf(
    NearbyCategoryOption(PlaceCategory.RESTAURANT, "المطاعم", "Food", PoiRestaurantColor),
    NearbyCategoryOption(PlaceCategory.CAFE, "المقاهي", "Cafés", PoiCafeColor),
    NearbyCategoryOption(PlaceCategory.GROCERY, "التموينات", "Grocery", PoiGroceryColor),
    NearbyCategoryOption(PlaceCategory.MALL, "المولات", "Malls", PoiMallColor),
    NearbyCategoryOption(PlaceCategory.MOSQUE, "المساجد", "Mosques", PoiMosqueColor),
    NearbyCategoryOption(PlaceCategory.PARK, "الحدائق", "Parks", PoiParkColor),
    NearbyCategoryOption(PlaceCategory.BOOKSTORE, "المكتبات", "Books", PoiBookstoreColor),
    NearbyCategoryOption(PlaceCategory.UNIVERSITY, "الجامعات", "Universities", PoiSchoolColor),
    NearbyCategoryOption(PlaceCategory.SCHOOL, "المدارس", "Schools", PoiSchoolColor),
    NearbyCategoryOption(PlaceCategory.HOSPITAL, "المستشفيات والعيادات", "Hospitals", PoiHospitalColor),
    NearbyCategoryOption(PlaceCategory.PHARMACY, "الصيدليات", "Pharmacies", PoiPharmacyColor),
    NearbyCategoryOption(PlaceCategory.FUEL, "الوقود", "Fuel", PoiFuelColor),
    NearbyCategoryOption(PlaceCategory.RAILWAY, "المترو", "Metro", PoiMetroColor),
    NearbyCategoryOption(PlaceCategory.BUS_STOP, "الحافلات", "Bus Stops", PoiBusStopColor),
    NearbyCategoryOption(PlaceCategory.AIRPORT, "المطارات", "Airports", PoiAirportColor),
    NearbyCategoryOption(PlaceCategory.CEMETERY, "المقابر", "Cemeteries", PoiCemeteryColor),
    NearbyCategoryOption(PlaceCategory.HOTEL, "الفنادق", "Hotels", PoiHotelColor),
    NearbyCategoryOption(PlaceCategory.SERVICED_APARTMENT, "الشقق المخدومة", "Serviced Apts", PoiApartmentColor)
)

/**
 * Full-Screen Royal Saudi Emerald & Warm Gold 2D/3D Street Map Screen (Arabic-First RTL).
 * - Watermark-free daylight street map with 1-tap 2D/3D perspective toggle.
 * - Tappable Saudi Malls, Shopping, Hotels, Mosques, Hospitals & Fuel icons directly on the map
 *   plus 100% offline Nearby discovery sorted by live GPS distance.
 * - Tap anywhere on the map to drop an animated pin and route immediately with accurate Arrival Time.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeScreen(
    uiState: SaudiGpsUiState,
    cameraState: StateFlow<MapCameraState>,
    tileCacheManager: TileCacheManager,
    onRequestLocationPermission: () -> Unit,
    onCameraGesture: (Double, Double, Double, Float) -> Unit,
    onMapTapped: (GeoPoint) -> Unit,
    onPoiMarkerTapped: (SaudiPlace) -> Unit,
    onTogglePoiCategory: (PlaceCategory?) -> Unit,
    onZoomBy: (Double) -> Unit,
    onToggle2D3D: () -> Unit,
    onResetCompass: () -> Unit,
    onRecenterGps: () -> Unit,
    onRecenterNavigation: () -> Unit,
    onRerouteNow: () -> Unit,
    onSelectSearchResult: (SaudiPlace) -> Unit,
    onClearSelectedPin: () -> Unit,
    onSearchQueryChange: (String) -> Unit,
    onRecordSearch: (String) -> Unit,
    onNavigateToPlace: (SaudiPlace) -> Unit,
    onUpdateRouteOptions: ((RouteOptions) -> RouteOptions) -> Unit,
    onSelectRouteIndex: (Int) -> Unit,
    onStartNavigation: () -> Unit,
    onStopNavigation: () -> Unit,
    onToggleVoiceMute: () -> Unit,
    onPreviewStep: (Int) -> Unit,
    onToggleSavePlace: (SaudiPlace) -> Unit,
    onSaveRoute: (NavigationRoute) -> Unit = {},
    onRenameSavedPlace: (id: String, newName: String) -> Unit = { _, _ -> },
    onSelectLayer: (MapLayer) -> Unit,
    onToggle3D: () -> Unit,
    onToggleTraffic: () -> Unit,
    onToggleTransit: () -> Unit,
    onSubmitReport: (HazardType, String) -> Unit,
    onOpenRealLife: () -> Unit,
    onSetCustomStartPoint: (SaudiPlace?) -> Unit,
    onStartPickingOrigin: () -> Unit,
    onCancelPickingOrigin: () -> Unit,
    isInPipMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isAr = uiState.settings.language == AppLanguage.ARABIC
    val session = uiState.activeSession
    val isNavigating = session != null

    var searchExpanded by remember { mutableStateOf(false) }
    var showLayersSheet by remember { mutableStateOf(false) }
    var showReportSheet by remember { mutableStateOf(false) }
    var showOriginPickerSheet by remember { mutableStateOf(false) }

    val hasRoutePreview = uiState.calculatedRoutes.isNotEmpty()
    val isInitialRouteLoading = uiState.isCalculatingRoute && uiState.calculatedRoutes.isEmpty()
    val showNearbyCarousel = uiState.activePoiCategoryFilter != null && !hasRoutePreview && !isInitialRouteLoading && uiState.selectedPlace == null

    val effectiveMapLayer = if (isNavigating) {
        if (uiState.settings.realisticModeEnabled ||
            uiState.activeLayer == MapLayer.SATELLITE ||
            uiState.settings.defaultMapLayer == MapLayer.SATELLITE
        ) {
            MapLayer.SATELLITE
        } else {
            MapLayer.NAVIGATION
        }
    } else {
        uiState.activeLayer
    }

    Box(modifier = modifier.fillMaxSize()) {
        // 1. SINGLE PERSISTENT 2D/3D MAP CANVAS (NEVER destroyed when starting or stopping navigation!)
        //    Reads cameraState strictly in DrawScope -> ZERO recompositions on zoom/pan/rotate/GPS glide!
        SaudiInteractiveMap(
            camera = uiState.camera,
            cameraFlow = cameraState,
            activeLayer = effectiveMapLayer,
            show3DBuildings = if (isNavigating) (uiState.is3DViewActive || uiState.settings.realisticModeEnabled) else uiState.show3DBuildings,
            showTransitLayer = uiState.showTransitOverlay || (session?.activeRoute?.transportMode == TransportMode.TRANSIT),
            showSatelliteLabels = uiState.showSatelliteLabels,
            isOnline = uiState.isEffectivelyOnline,
            language = uiState.settings.language,
            gpsTelemetry = uiState.gpsTelemetry,
            tileCacheManager = tileCacheManager,
            activeRoute = session?.activeRoute ?: uiState.selectedRoute,
            activeRouteTrimIndex = session?.snappedSegmentIndex ?: 0,
            activeRouteTrimPoint = session?.snappedArrowPoint,
            showTrafficLayer = uiState.showTrafficOverlay || effectiveMapLayer == MapLayer.TRAFFIC,
            trafficSegments = (uiState.trafficStatus as? TrafficStatus.Available)?.segments.orEmpty(),
            alternativeRoutes = session?.alternatives ?: uiState.calculatedRoutes,
            selectedPlace = session?.activeRoute?.destination ?: uiState.selectedPlace,
            communityReports = uiState.allRoadReports,
            speedCameras = uiState.allSpeedCameras,
            customStartPoint = uiState.customStartPoint,
            isNavigating = isNavigating,
            navigationArrowLocation = if (isNavigating) uiState.navigationArrowLocation else null,
            navigationArrowHeadingDeg = if (isNavigating) uiState.navigationArrowHeadingDeg else 0f,
            currentRoadName = if (isNavigating) uiState.currentNavigationRoadName() else null,
            activePoiCategoryFilter = if (isNavigating) null else uiState.activePoiCategoryFilter,
            liveNeighborhoodPois = uiState.liveNeighborhoodPois,
            onRouteAlerts = session?.onRouteAlerts.orEmpty(),
            onCameraGesture = onCameraGesture,
            onMapTapped = { tapped ->
                if (!isNavigating) {
                    searchExpanded = false
                    onMapTapped(tapped)
                }
            },
            onPoiMarkerTapped = { poi ->
                if (!isNavigating) {
                    searchExpanded = false
                    onPoiMarkerTapped(poi)
                }
            },
            onAlternativeRouteTapped = onSelectRouteIndex,
            modifier = Modifier.fillMaxSize()
        )

        // 2. LIGHTWEIGHT OVERLAY SLOT: Driving HUD OR Browse Chrome (zero map teardown!)
        if (session != null) {
            BackHandler { onStopNavigation() }
            InlineDrivingHud(
                uiState = uiState,
                session = session,
                tileCacheManager = tileCacheManager,
                onCameraGesture = onCameraGesture,
                onToggle2D3D = onToggle2D3D,
                onStopNavigation = onStopNavigation,
                onToggleVoiceMute = onToggleVoiceMute,
                onSelectRouteIndex = onSelectRouteIndex,
                onRerouteNow = onRerouteNow,
                onPreviewStep = onPreviewStep,
                onRecenterNavigation = onRecenterNavigation,
                onSubmitReport = onSubmitReport,
                onOpenRealLife = onOpenRealLife,
                isInPipMode = isInPipMode,
                modifier = Modifier.fillMaxSize()
            )
        } else {
            BoxWithConstraints(modifier = Modifier.fillMaxSize().testTag("home_screen")) {
                val isCarLandscape = maxWidth > maxHeight && maxWidth >= 600.dp
                val carFabSize = if (isCarLandscape) 56.dp else 48.dp

        // 2. Top Floating Royal Emerald & Gold Search Pill, GPS Status & Offline Nearby Filter Strip
        //    Docks cleanly to TopStart (max 380dp) on wide landscape car screens to keep the map unobstructed!
        Column(
            modifier = Modifier
                .align(if (isCarLandscape) Alignment.TopStart else Alignment.TopCenter)
                .then(
                    if (isCarLandscape) Modifier.widthIn(max = 380.dp) else Modifier.fillMaxWidth()
                )
                .statusBarsPadding()
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            Surface(
                color = CharcoalSurface.copy(alpha = 0.98f),
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.3.dp, if (searchExpanded) RoyalEmerald else SaudiGoldBorder),
                shadowElevation = 7.dp,
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 10.dp, vertical = 2.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = NavWhite,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, SaudiGoldBorder.copy(alpha = 0.55f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier
                            .padding(start = 2.dp, end = 4.dp)
                            .size(34.dp)
                            .testTag("home_brand_logo")
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_saudi_gps_emblem),
                            contentDescription = "Saudi GPS",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().padding(2.dp)
                        )
                    }
                    TextField(
                        value = uiState.searchQuery,
                        onValueChange = {
                            onSearchQueryChange(it)
                            searchExpanded = true
                        },
                        placeholder = {
                            Text(
                                text = if (isAr) "ابحث عن عنوان منزلي، حي، رمز وطني أو شارع…" else "Search home address, district, short code or street…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = TextMuted,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        singleLine = true,
                        colors = TextFieldDefaults.colors(
                            focusedContainerColor = Color.Transparent,
                            unfocusedContainerColor = Color.Transparent,
                            focusedIndicatorColor = Color.Transparent,
                            unfocusedIndicatorColor = Color.Transparent,
                            focusedTextColor = TextPrimary,
                            unfocusedTextColor = TextPrimary,
                            cursorColor = RoyalEmerald
                        ),
                        modifier = Modifier.weight(1f).testTag("home_search_input")
                    )
                    if (uiState.searchQuery.isNotEmpty() || searchExpanded) {
                        IconButton(
                            onClick = {
                                onSearchQueryChange("")
                                searchExpanded = false
                            },
                            modifier = Modifier.testTag("home_search_clear")
                        ) {
                            Icon(Icons.Default.Close, contentDescription = "Clear search", tint = TextSecondary)
                        }
                    } else {
                        IconButton(
                            onClick = { showLayersSheet = true },
                            modifier = Modifier.testTag("home_layers_button")
                        ) {
                            Icon(Icons.Default.Layers, contentDescription = "Map Layers", tint = RoyalEmerald)
                        }
                    }
                }
            }

            // Live + Offline Autocomplete Dropdown with crisp spring expand animation
            AnimatedVisibility(
                visible = searchExpanded && uiState.searchQuery.isNotBlank(),
                enter = expandVertically(
                    animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
                ) + fadeIn(tween(160)),
                exit = shrinkVertically(tween(150)) + fadeOut(tween(140))
            ) {
                Surface(
                    color = CharcoalSurface,
                    shape = RoundedCornerShape(20.dp),
                    border = BorderStroke(1.dp, SaudiGoldBorder),
                    shadowElevation = 9.dp,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = 6.dp)
                        .heightIn(max = 320.dp)
                        .testTag("home_search_results")
                ) {
                    if (uiState.searchResults.isEmpty()) {
                        Box(modifier = Modifier.padding(16.dp)) {
                            Text(
                                text = if (isAr) "لا توجد نتائج — يمكنك الضغط مباشرة على الخريطة" else "No matches — or tap anywhere on the map to drop a pin",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary
                            )
                        }
                    } else {
                        LazyColumn(contentPadding = PaddingValues(vertical = 6.dp)) {
                            items(uiState.searchResults.take(16), key = { it.id }) { place ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable {
                                            onRecordSearch(uiState.searchQuery)
                                            onSelectSearchResult(place)
                                            searchExpanded = false
                                        }
                                        .padding(horizontal = 14.dp, vertical = 10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Icon(
                                        imageVector = iconForCategory(place.category),
                                        contentDescription = null,
                                        tint = RoyalEmerald,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = place.displayName(uiState.settings.language),
                                            style = MaterialTheme.typography.titleMedium,
                                            color = TextPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = place.displaySubtitle(uiState.settings.language),
                                            style = MaterialTheme.typography.bodySmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(7.dp))

            // Compact Live GPS Status + Start Origin Pill
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                GpsStatusChip(
                    telemetry = uiState.gpsTelemetry,
                    isOnline = uiState.isEffectivelyOnline,
                    language = uiState.settings.language,
                    onRequestPermission = onRequestLocationPermission
                )

                Surface(
                    onClick = { showOriginPickerSheet = true },
                    color = CharcoalSurface.copy(alpha = 0.96f),
                    shape = RoundedCornerShape(18.dp),
                    border = BorderStroke(
                        1.dp,
                        if (uiState.customStartPoint != null) RoyalEmerald else SaudiGoldBorder
                    ),
                    shadowElevation = 3.dp,
                    modifier = Modifier.heightIn(min = 48.dp).testTag("start_origin_chip")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.TripOrigin,
                            contentDescription = null,
                            tint = if (uiState.customStartPoint != null) RoyalEmerald else SaudiGold,
                            modifier = Modifier.size(15.dp)
                        )
                        Text(
                            text = uiState.effectiveOriginLabel(uiState.settings.language),
                            style = MaterialTheme.typography.labelSmall,
                            color = TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            // Compact 100% Offline Nearby Saudi POI Filter Strip (Malls, Hotels, Mosques, Hospitals, Fuel)
            if (!hasRoutePreview && !uiState.isPickingOriginOnMap) {
                Spacer(Modifier.height(6.dp))
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.fillMaxWidth().testTag("nearby_poi_filter_row")
                ) {
                    items(nearbyCategories, key = { it.category.name }) { opt ->
                        val selected = uiState.activePoiCategoryFilter == opt.category
                        Surface(
                            onClick = { onTogglePoiCategory(opt.category) },
                            color = if (selected) RoyalEmerald else CharcoalSurface.copy(alpha = 0.96f),
                            shape = RoundedCornerShape(18.dp),
                            border = BorderStroke(
                                1.2.dp,
                                if (selected) SaudiGoldBright else SaudiGoldBorder.copy(alpha = 0.7f)
                            ),
                            shadowElevation = 4.dp,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("poi_filter_${opt.category.name.lowercase()}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = iconForCategory(opt.category),
                                    contentDescription = opt.labelEn,
                                    tint = if (selected) SaudiGoldBright else opt.color,
                                    modifier = Modifier.size(17.dp)
                                )
                                Text(
                                    text = if (isAr) opt.labelAr else opt.labelEn,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) NavWhite else TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }

            // Pick-Origin-On-Map Banner
            AnimatedVisibility(visible = uiState.isPickingOriginOnMap) {
                Surface(
                    color = RoyalEmerald,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.dp, SaudiGoldBright),
                    shadowElevation = 6.dp,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = if (isAr) "اضغط على أي نقطة في الخريطة لتحديد البداية" else "Tap anywhere on the map to set start",
                            style = MaterialTheme.typography.labelLarge,
                            color = NavWhite,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = onCancelPickingOrigin) {
                            Text(if (isAr) "إلغاء" else "Cancel", color = SaudiGoldBright, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // Out-of-Saudi GPS Detection Banner
            AnimatedVisibility(visible = uiState.isGpsOutsideSaudi && uiState.customStartPoint == null && !uiState.isPickingOriginOnMap) {
                Surface(
                    color = CharcoalSurface.copy(alpha = 0.97f),
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(1.2.dp, SaudiGold),
                    shadowElevation = 5.dp,
                    modifier = Modifier.fillMaxWidth().padding(top = 8.dp).testTag("outside_saudi_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Public, contentDescription = null, tint = SaudiGold, modifier = Modifier.size(20.dp))
                        Text(
                            text = if (isAr) "موقع الجهاز خارج السعودية — اختر نقطة بداية داخل المملكة" else "GPS is outside Saudi Arabia — pick a Saudi start point",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextPrimary,
                            modifier = Modifier.weight(1f)
                        )
                        FilledTonalButton(
                            onClick = { showOriginPickerSheet = true },
                            colors = ButtonDefaults.filledTonalButtonColors(
                                containerColor = RoyalEmeraldGlow,
                                contentColor = RoyalEmerald
                            ),
                            contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                            modifier = Modifier.height(48.dp).testTag("choose_saudi_start_button")
                        ) {
                            Text(if (isAr) "اختيار" else "Pick", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }
        }

        // 3. Right Floating Royal Emerald & Gold Control Stack (bounded strictly BELOW top search/chips — ZERO overlap!)
        if (hasRoutePreview) {
            // Compact non-overlapping vertical pair anchored cleanly under the top GPS row while route sheet is open
            Column(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .statusBarsPadding()
                    .padding(top = 128.dp, end = 14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    onClick = onToggle2D3D,
                    color = if (uiState.is3DViewActive) RoyalEmerald else CharcoalSurface.copy(alpha = 0.96f),
                    shape = CircleShape,
                    border = BorderStroke(1.4.dp, if (uiState.is3DViewActive) SaudiGoldBright else SaudiGoldBorder),
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(48.dp).testTag("map_2d_3d_toggle")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (isAr) {
                                if (uiState.is3DViewActive) "ثلاثي" else "ثنائي"
                            } else {
                                if (uiState.is3DViewActive) "3D" else "2D"
                            },
                            style = if (isAr) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                            color = if (uiState.is3DViewActive) SaudiGoldBright else RoyalEmerald,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    onClick = onToggleTransit,
                    color = if (uiState.showTransitOverlay) RoyalEmerald else CharcoalSurface.copy(alpha = 0.96f),
                    shape = CircleShape,
                    border = BorderStroke(1.4.dp, if (uiState.showTransitOverlay) SaudiGoldBright else SaudiGoldBorder),
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(48.dp).testTag("map_transit_toggle")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.DirectionsSubway,
                            contentDescription = if (isAr) "خطوط مترو الرياض" else "Riyadh Metro Lines",
                            tint = if (uiState.showTransitOverlay) SaudiGoldBright else RoyalEmerald,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                }
            }
        } else {
            val bottomControlPad = when {
                isInitialRouteLoading -> 92.dp
                uiState.selectedPlace != null -> 206.dp
                showNearbyCarousel -> 178.dp
                else -> 18.dp
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .statusBarsPadding()
                    .padding(top = if (isCarLandscape) 16.dp else 188.dp, end = 14.dp, bottom = bottomControlPad),
                verticalArrangement = Arrangement.spacedBy(if (isCarLandscape) 10.dp else 8.dp, Alignment.Bottom),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Surface(
                    onClick = onToggle2D3D,
                    color = if (uiState.is3DViewActive) RoyalEmerald else CharcoalSurface.copy(alpha = 0.96f),
                    shape = CircleShape,
                    border = BorderStroke(1.4.dp, if (uiState.is3DViewActive) SaudiGoldBright else SaudiGoldBorder),
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(carFabSize).testTag("map_2d_3d_toggle")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Text(
                            text = if (isAr) {
                                if (uiState.is3DViewActive) "ثلاثي" else "ثنائي"
                            } else {
                                if (uiState.is3DViewActive) "3D" else "2D"
                            },
                            style = if (isAr) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                            color = if (uiState.is3DViewActive) SaudiGoldBright else RoyalEmerald,
                            fontWeight = FontWeight.ExtraBold,
                            maxLines = 1
                        )
                    }
                }
                Surface(
                    onClick = onToggleTransit,
                    color = if (uiState.showTransitOverlay) RoyalEmerald else CharcoalSurface.copy(alpha = 0.96f),
                    shape = CircleShape,
                    border = BorderStroke(1.4.dp, if (uiState.showTransitOverlay) SaudiGoldBright else SaudiGoldBorder),
                    shadowElevation = 6.dp,
                    modifier = Modifier.size(carFabSize).testTag("map_transit_toggle")
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.DirectionsSubway,
                            contentDescription = if (isAr) "خطوط مترو الرياض" else "Riyadh Metro Lines",
                            tint = if (uiState.showTransitOverlay) SaudiGoldBright else RoyalEmerald,
                            modifier = Modifier.size(if (isCarLandscape) 26.dp else 22.dp)
                        )
                    }
                }
                if (uiState.camera.bearing != 0f) {
                    MapControlFab(
                        icon = Icons.Default.Explore,
                        contentDescription = "Reset compass north",
                        tint = RoyalEmerald,
                        onClick = onResetCompass,
                        testTag = "map_compass_button",
                        fabSize = carFabSize
                    )
                }
                MapControlFab(
                    icon = Icons.Default.Add,
                    contentDescription = "Zoom in",
                    tint = TextPrimary,
                    onClick = { onZoomBy(1.1) },
                    testTag = "map_zoom_in_button",
                    fabSize = carFabSize
                )
                MapControlFab(
                    icon = Icons.Default.Remove,
                    contentDescription = "Zoom out",
                    tint = TextPrimary,
                    onClick = { onZoomBy(-1.1) },
                    testTag = "map_zoom_out_button",
                    fabSize = carFabSize
                )
                FloatingActionButton(
                    onClick = {
                        if (uiState.gpsTelemetry.signalState == GpsSignalState.PERMISSION_REQUIRED && uiState.customStartPoint == null) {
                            onRequestLocationPermission()
                        } else {
                            onRecenterGps()
                        }
                    },
                    containerColor = if (uiState.camera.followGps && !uiState.isGpsOutsideSaudi) RoyalEmerald else CharcoalSurface,
                    contentColor = if (uiState.camera.followGps && !uiState.isGpsOutsideSaudi) SaudiGoldBright else RoyalEmerald,
                    shape = CircleShape,
                    modifier = Modifier.size(if (isCarLandscape) 60.dp else 52.dp).testTag("map_my_location_button")
                ) {
                    Icon(Icons.Default.MyLocation, contentDescription = "Current GPS location")
                }
            }
        }

        // 3b. Free-Drive Saudi Speed Limit Sign + Speedometer (visible while moving freely even without a route or internet!)
        val freeDriveSpeed = uiState.gpsTelemetry.speedKmh
        AnimatedVisibility(
            visible = !hasRoutePreview && !showNearbyCarousel && uiState.selectedPlace == null &&
                !uiState.isPickingOriginOnMap && freeDriveSpeed != null && freeDriveSpeed >= 5f,
            enter = scaleIn(initialScale = 0.85f, animationSpec = spring(dampingRatio = 0.8f)) + fadeIn(tween(220)),
            exit = scaleOut(targetScale = 0.85f, animationSpec = tween(160)) + fadeOut(tween(160)),
            modifier = Modifier
                .align(Alignment.BottomStart)
                .padding(start = 14.dp, bottom = 18.dp)
        ) {
            SaudiSpeedometerWithLimitSign(
                speedKmh = freeDriveSpeed,
                speedLimitKmh = uiState.currentSpeedLimit?.limitKmh,
                distanceUnit = uiState.settings.distanceUnit,
                isAr = isAr,
                dialSize = 64.dp,
                signSize = 44.dp,
                signTag = "free_drive_speed_limit_sign",
                dialTag = "free_drive_speed_badge"
            )
        }

        // 4. Offline Nearby Saudi POIs Carousel (Malls, Hotels, Mosques, Hospitals, Fuel sorted by GPS distance)
        AnimatedVisibility(
            visible = showNearbyCarousel,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(bottom = 12.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth().testTag("nearby_poi_carousel"),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = RoyalEmeraldDeep.copy(alpha = 0.92f),
                        shape = RoundedCornerShape(14.dp)
                    ) {
                        Text(
                            text = if (isAr) "أقرب الأماكن إليك (يعمل دون إنترنت)" else "Nearest Places (Works Offline)",
                            style = MaterialTheme.typography.labelSmall,
                            color = SaudiGoldBright,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                    Surface(
                        onClick = { onTogglePoiCategory(null) },
                        color = CharcoalSurface,
                        shape = CircleShape,
                        border = BorderStroke(1.dp, CharcoalBorder),
                        modifier = Modifier.size(48.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.Close, contentDescription = "Close nearby", tint = TextSecondary, modifier = Modifier.size(18.dp))
                        }
                    }
                }
                LazyRow(
                    contentPadding = PaddingValues(horizontal = 14.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    items(uiState.nearbyFilteredPois, key = { it.id }) { poi ->
                        val distText = GeoMath.formatDistance(
                            GeoMath.distanceMeters(uiState.effectiveOriginPoint, poi.location),
                            uiState.settings.distanceUnit,
                            uiState.settings.language
                        )
                        Surface(
                            onClick = { onPoiMarkerTapped(poi) },
                            color = CharcoalSurface,
                            shape = RoundedCornerShape(20.dp),
                            border = BorderStroke(1.2.dp, SaudiGoldBorder),
                            shadowElevation = 8.dp,
                            modifier = Modifier
                                .width(236.dp)
                                .testTag("nearby_card_${poi.id}")
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Box(
                                        modifier = Modifier
                                            .size(34.dp)
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(RoyalEmeraldGlow),
                                        contentAlignment = Alignment.Center
                                    ) {
                                        Icon(iconForCategory(poi.category), contentDescription = null, tint = RoyalEmerald, modifier = Modifier.size(18.dp))
                                    }
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = poi.displayName(uiState.settings.language),
                                            style = MaterialTheme.typography.titleSmall,
                                            color = TextPrimary,
                                            fontWeight = FontWeight.Bold,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "$distText • ${poi.displayRegion(uiState.settings.language)}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RoyalEmerald,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Button(
                                    onClick = { onNavigateToPlace(poi) },
                                    colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald, contentColor = NavWhite),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                                    modifier = Modifier.fillMaxWidth().height(48.dp)
                                ) {
                                    Icon(Icons.Default.Directions, contentDescription = null, tint = SaudiGoldBright, modifier = Modifier.size(16.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text(if (isAr) "الاتجاهات" else "Directions", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Sleek Modern Floating Dropped Pin / Selected Saudi Place Card
        AnimatedVisibility(
            visible = uiState.selectedPlace != null && !hasRoutePreview && !isInitialRouteLoading,
            enter = slideInVertically(
                animationSpec = spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMediumLow)
            ) { it } + scaleIn(
                initialScale = 0.95f,
                animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow)
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 12.dp)
        ) {
            uiState.selectedPlace?.let { pin ->
                val savedMatch = uiState.savedPlaces.firstOrNull { it.id == pin.id }
                val isSaved = savedMatch != null
                var showRenamePinDialog by remember(pin.id) { mutableStateOf(false) }
                var renamePinText by remember(pin.id, savedMatch?.nameEn, savedMatch?.nameAr) {
                    mutableStateOf(
                        savedMatch?.let { if (isAr) it.nameAr else it.nameEn }
                            ?: pin.displayName(uiState.settings.language)
                    )
                }
                val displayTitle = savedMatch?.let {
                    SaudiLanguagePurifier.purify(if (isAr) it.nameAr else it.nameEn, uiState.settings.language)
                } ?: pin.displayName(uiState.settings.language)
                val distStr = GeoMath.formatDistance(
                    GeoMath.distanceMeters(uiState.effectiveOriginPoint, pin.location),
                    uiState.settings.distanceUnit,
                    uiState.settings.language
                )

                Surface(
                    color = NavWhite,
                    shape = RoundedCornerShape(28.dp),
                    border = BorderStroke(1.dp, RoyalEmerald.copy(alpha = 0.14f)),
                    shadowElevation = 16.dp,
                    modifier = Modifier.fillMaxWidth().testTag("dropped_pin_card")
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                color = RoyalEmeraldGlow,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, RoyalEmerald.copy(alpha = 0.18f)),
                                modifier = Modifier.size(48.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = iconForCategory(pin.category),
                                        contentDescription = null,
                                        tint = RoyalEmerald,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.width(12.dp))
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = displayTitle,
                                    style = MaterialTheme.typography.titleLarge,
                                    color = TextPrimary,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Surface(
                                        color = RoyalEmeraldGlow,
                                        shape = RoundedCornerShape(50)
                                    ) {
                                        Text(
                                            text = distStr,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = RoyalEmeraldDeep,
                                            fontWeight = FontWeight.Bold,
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                        )
                                    }
                                    Text(
                                        text = pin.displaySubtitle(uiState.settings.language),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = TextSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (savedMatch != null) {
                                IconButton(
                                    onClick = { showRenamePinDialog = true },
                                    modifier = Modifier.testTag("pin_rename_button")
                                ) {
                                    Icon(
                                        imageVector = Icons.Default.Edit,
                                        contentDescription = if (isAr) "إعادة التسمية" else "Rename saved place",
                                        tint = RoyalEmerald
                                    )
                                }
                            }
                            IconButton(onClick = onClearSelectedPin) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss pin", tint = TextSecondary)
                            }
                        }
                        if (uiState.selectedPlacePhotos.isNotEmpty()) {
                            Spacer(Modifier.height(12.dp))
                            DestinationPhotosGallery(
                                photos = uiState.selectedPlacePhotos,
                                language = uiState.settings.language
                            )
                        }
                        Spacer(Modifier.height(14.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = { onNavigateToPlace(pin) },
                                colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald, contentColor = NavWhite),
                                shape = RoundedCornerShape(18.dp),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 4.dp),
                                modifier = Modifier.weight(1f).height(50.dp).testTag("pin_navigate_button")
                            ) {
                                Icon(Icons.Default.Directions, contentDescription = null, tint = SaudiGoldBright, modifier = Modifier.size(19.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (isAr) "الاتجاهات" else "Directions",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            Surface(
                                onClick = { onToggleSavePlace(pin) },
                                color = if (isSaved) SaudiGold.copy(alpha = 0.14f) else CharcoalCard,
                                shape = RoundedCornerShape(18.dp),
                                border = BorderStroke(1.2.dp, if (isSaved) SaudiGold else CharcoalBorder),
                                modifier = Modifier.size(50.dp).testTag("pin_save_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = if (isSaved) Icons.Default.Bookmark else Icons.Default.BookmarkBorder,
                                        contentDescription = "Save pin",
                                        tint = if (isSaved) SaudiGold else TextPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }
                        }
                    }
                }

                if (showRenamePinDialog && savedMatch != null) {
                    androidx.compose.ui.window.Dialog(
                        onDismissRequest = { showRenamePinDialog = false },
                        properties = androidx.compose.ui.window.DialogProperties(usePlatformDefaultWidth = false)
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
                                    value = renamePinText,
                                    onValueChange = { renamePinText = it },
                                    label = { Text(if (isAr) "الاسم الجديد" else "New Name") },
                                    singleLine = true,
                                    shape = RoundedCornerShape(14.dp),
                                    modifier = Modifier.fillMaxWidth().testTag("rename_saved_input")
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.End
                                ) {
                                    TextButton(onClick = { showRenamePinDialog = false }) {
                                        Text(if (isAr) "إلغاء" else "Cancel", color = TextSecondary)
                                    }
                                    Spacer(Modifier.width(8.dp))
                                    Button(
                                        onClick = {
                                            if (renamePinText.isNotBlank()) {
                                                onRenameSavedPlace(savedMatch.id, renamePinText.trim())
                                            }
                                            showRenamePinDialog = false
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
            }
        }

        // 6. Sleek Modern Floating Route Preview Card WITH Prominent Arrival Badge & Multimodal Transit Timeline
        AnimatedVisibility(
            visible = hasRoutePreview,
            enter = slideInVertically(
                animationSpec = spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow)
            ) { it } + scaleIn(
                initialScale = 0.96f,
                animationSpec = spring(dampingRatio = 0.86f, stiffness = Spring.StiffnessMediumLow)
            ) + fadeIn(tween(180)),
            exit = slideOutVertically(tween(180)) { it } + fadeOut(tween(150)),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp)
        ) {
            Surface(
                color = NavWhite,
                shape = RoundedCornerShape(28.dp),
                border = BorderStroke(1.dp, RoyalEmerald.copy(alpha = 0.14f)),
                shadowElevation = 18.dp,
                modifier = Modifier
                    .fillMaxWidth()
                    .animateContentSize(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
                    .testTag("inline_route_sheet")
            ) {
                Column(
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    // Minimal top grabber pill
                    Box(
                        modifier = Modifier
                            .align(Alignment.CenterHorizontally)
                            .width(36.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(RoyalEmerald.copy(alpha = 0.22f))
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = uiState.destinationPlace?.displayName(uiState.settings.language) ?: "",
                                style = MaterialTheme.typography.titleLarge,
                                color = TextPrimary,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                modifier = Modifier.clickable { showOriginPickerSheet = true }
                            ) {
                                Surface(
                                    color = RoyalEmeraldGlow,
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = uiState.effectiveOriginLabel(uiState.settings.language),
                                        style = MaterialTheme.typography.labelSmall,
                                        color = RoyalEmeraldDeep,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                    )
                                }
                                uiState.selectedRoute?.let { r ->
                                    Text(
                                        text = if (isAr) r.source.labelAr else r.source.labelEn,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SaudiGold,
                                        fontWeight = FontWeight.Bold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                        Surface(
                            onClick = onClearSelectedPin,
                            color = CharcoalCard,
                            shape = CircleShape,
                            modifier = Modifier.size(48.dp).testTag("close_route_sheet")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Close, contentDescription = "Close route", tint = TextSecondary, modifier = Modifier.size(20.dp))
                            }
                        }
                    }

                    // 5-Mode Animated Pill Transport Switcher (Car / Walk / Bike / Metro / Bus)
                    LazyRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth().testTag("transport_mode_switcher")
                    ) {
                        items(TransportMode.entries, key = { it.id }) { mode ->
                            val selected = uiState.routeOptions.transportMode == mode
                            val bgColor by animateColorAsState(
                                targetValue = if (selected) RoyalEmerald else CharcoalCard,
                                animationSpec = tween(220),
                                label = "mode_bg_${mode.id}"
                            )
                            val borderColor by animateColorAsState(
                                targetValue = if (selected) RoyalEmerald else CharcoalBorder,
                                animationSpec = tween(220),
                                label = "mode_border_${mode.id}"
                            )
                            Surface(
                                onClick = { onUpdateRouteOptions { it.copy(transportMode = mode) } },
                                color = bgColor,
                                shape = RoundedCornerShape(16.dp),
                                border = BorderStroke(1.dp, borderColor),
                                shadowElevation = if (selected) 4.dp else 0.dp,
                                modifier = Modifier.height(48.dp).testTag("mode_${mode.id}")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 13.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    when (mode) {
                                        TransportMode.DRIVING -> Icon(
                                            Icons.Default.DirectionsCar,
                                            contentDescription = mode.labelEn,
                                            tint = if (selected) NavWhite else TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        TransportMode.WALKING -> Icon(
                                            Icons.AutoMirrored.Filled.DirectionsWalk,
                                            contentDescription = mode.labelEn,
                                            tint = if (selected) NavWhite else TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        TransportMode.CYCLING -> Icon(
                                            Icons.AutoMirrored.Filled.DirectionsBike,
                                            contentDescription = mode.labelEn,
                                            tint = if (selected) NavWhite else TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                        TransportMode.TRANSIT -> RiyadhMetroLogoBadge(
                                            selected = selected,
                                            size = 22.dp
                                        )
                                        TransportMode.BUS -> SaudiBusLogoBadge(selected = selected)
                                    }
                                    Text(
                                        text = if (isAr) mode.labelAr else mode.labelEn,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (selected) NavWhite else TextPrimary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }

                    // Route preference chips
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(RoutePreference.entries) { pref ->
                            FilterChip(
                                selected = uiState.routeOptions.preference == pref,
                                onClick = { onUpdateRouteOptions { it.copy(preference = pref) } },
                                label = { Text(if (isAr) pref.labelAr else pref.labelEn) }
                            )
                        }
                        item {
                            FilterChip(
                                selected = uiState.routeOptions.avoidHighways,
                                onClick = { onUpdateRouteOptions { it.copy(avoidHighways = !it.avoidHighways) } },
                                label = { Text(if (isAr) "تجنب السريع" else "Avoid Highways") }
                            )
                        }
                    }

                    if (uiState.isCalculatingRoute) {
                        AnimatedBottomDirectionsLoader(
                            language = uiState.settings.language,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        AnimatedContent(
                            targetState = Pair(uiState.routeOptions.transportMode, uiState.calculatedRoutes.firstOrNull()?.id),
                            transitionSpec = {
                                (fadeIn(tween(220)) + scaleIn(initialScale = 0.98f, animationSpec = tween(220))) togetherWith
                                    fadeOut(tween(140))
                            },
                            label = "route_cards_anim"
                        ) { _ ->
                            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                                uiState.calculatedRoutes.take(2).forEachIndexed { idx, route ->
                                    val isSel = idx == uiState.selectedRouteIndex
                                    val durText = GeoMath.formatDuration(route.totalDurationSeconds, uiState.settings.language)
                                    val arrivalLabel = GeoMath.formatArrivalLabel(route.totalDurationSeconds, uiState.settings.language)
                                    val distText = GeoMath.formatDistance(route.totalDistanceMeters, uiState.settings.distanceUnit, uiState.settings.language)
                                    val cardBg by animateColorAsState(
                                        targetValue = if (isSel) RoyalEmeraldGlow else CharcoalCard,
                                        animationSpec = tween(200),
                                        label = "route_card_bg_$idx"
                                    )
                                    val cardBorder by animateColorAsState(
                                        targetValue = if (isSel) RoyalEmerald else CharcoalBorder,
                                        animationSpec = tween(200),
                                        label = "route_card_border_$idx"
                                    )
                                    Surface(
                                        onClick = { onSelectRouteIndex(idx) },
                                        color = cardBg,
                                        shape = RoundedCornerShape(18.dp),
                                        border = BorderStroke(if (isSel) 1.6.dp else 1.dp, cardBorder),
                                        shadowElevation = if (isSel) 3.dp else 0.dp,
                                        modifier = Modifier.weight(1f).testTag("route_option_$idx")
                                    ) {
                                        Column(
                                            modifier = Modifier.padding(12.dp),
                                            verticalArrangement = Arrangement.spacedBy(4.dp)
                                        ) {
                                            Text(
                                                text = durText,
                                                style = MaterialTheme.typography.titleLarge,
                                                color = if (isSel) RoyalEmerald else TextPrimary,
                                                fontWeight = FontWeight.ExtraBold
                                            )
                                            Surface(
                                                color = if (isSel) NavWhite.copy(alpha = 0.88f) else NavWhite,
                                                shape = RoundedCornerShape(50)
                                            ) {
                                                Text(
                                                    text = arrivalLabel,
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = SaudiGold,
                                                    fontWeight = FontWeight.ExtraBold,
                                                    modifier = Modifier
                                                        .padding(horizontal = 8.dp, vertical = 2.dp)
                                                        .testTag("route_arrival_time_$idx")
                                                )
                                            }
                                            Text(
                                                text = distText,
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (isSel) RoyalEmeraldDeep else TextSecondary,
                                                fontWeight = FontWeight.SemiBold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        uiState.selectedRoute?.takeIf { it.transitLegs.isNotEmpty() }?.let { transitRoute ->
                            MultimodalTransitTimelineCard(
                                legs = transitRoute.transitLegs,
                                language = uiState.settings.language,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        // Verified 3–4 Real Destination Photos right below ETA minutes!
                        DestinationPhotosGallery(
                            photos = uiState.selectedPlacePhotos,
                            language = uiState.settings.language,
                            modifier = Modifier.fillMaxWidth()
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Button(
                                onClick = onStartNavigation,
                                colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald, contentColor = NavWhite),
                                shape = RoundedCornerShape(20.dp),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 5.dp),
                                modifier = Modifier.weight(1f).height(52.dp).testTag("start_navigation_button")
                            ) {
                                Icon(Icons.Default.Navigation, contentDescription = null, tint = SaudiGoldBright, modifier = Modifier.size(20.dp))
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (isAr) "بدء الملاحة الآن" else "Start Navigation",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                            uiState.selectedRoute?.let { targetRoute ->
                                val alreadySaved = uiState.savedRoutes.any {
                                    it.destinationId == targetRoute.destination.id &&
                                        it.transportModeName == targetRoute.transportMode.name
                                }
                                OutlinedButton(
                                    onClick = { onSaveRoute(targetRoute) },
                                    shape = RoundedCornerShape(20.dp),
                                    border = BorderStroke(1.3.dp, if (alreadySaved) SaudiGold else RoyalEmerald.copy(alpha = 0.55f)),
                                    contentPadding = PaddingValues(horizontal = 12.dp),
                                    modifier = Modifier.height(52.dp).testTag("save_route_button")
                                ) {
                                    Icon(
                                        imageVector = if (alreadySaved) Icons.Default.BookmarkAdded else Icons.Default.BookmarkAdd,
                                        contentDescription = if (isAr) "حفظ المسار" else "Save Route",
                                        tint = if (alreadySaved) SaudiGold else RoyalEmerald,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(Modifier.width(5.dp))
                                    Text(
                                        text = if (isAr) {
                                            if (alreadySaved) "محفوظ" else "حفظ المسار"
                                        } else {
                                            if (alreadySaved) "Saved" else "Save"
                                        },
                                        color = RoyalEmeraldDeep,
                                        style = MaterialTheme.typography.labelLarge,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        // 7. Bottom-Anchored Animated "Loading the best directions…" Pill when initially starting a route (NEVER centered)
        AnimatedVisibility(
            visible = isInitialRouteLoading,
            enter = slideInVertically { it } + fadeIn(),
            exit = slideOutVertically { it } + fadeOut(),
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp)
        ) {
            AnimatedBottomDirectionsLoader(
                language = uiState.settings.language,
                modifier = Modifier.fillMaxWidth()
            )
        }
            }
        }
    }

    if (showLayersSheet) {
        ModalBottomSheet(onDismissRequest = { showLayersSheet = false }, containerColor = CharcoalSurface) {
            MapLayerSelectorSheet(
                activeLayer = uiState.activeLayer,
                show3DBuildings = uiState.show3DBuildings,
                showTraffic = uiState.showTrafficOverlay,
                showTransit = uiState.showTransitOverlay,
                trafficStatus = uiState.trafficStatus,
                language = uiState.settings.language,
                onSelectLayer = {
                    onSelectLayer(it)
                    showLayersSheet = false
                },
                onToggle3D = onToggle3D,
                onToggleTraffic = onToggleTraffic,
                onToggleTransit = onToggleTransit,
                onDismiss = { showLayersSheet = false }
            )
        }
    }

    if (showReportSheet) {
        ModalBottomSheet(onDismissRequest = { showReportSheet = false }, containerColor = CharcoalSurface) {
            CommunityReportSheet(
                language = uiState.settings.language,
                onSubmitReport = onSubmitReport,
                onDismiss = { showReportSheet = false }
            )
        }
    }

    if (showOriginPickerSheet) {
        ModalBottomSheet(onDismissRequest = { showOriginPickerSheet = false }, containerColor = CharcoalSurface) {
            SaudiOriginPickerSheet(
                language = uiState.settings.language,
                hasCustomStart = uiState.customStartPoint != null,
                isGpsOutsideSaudi = uiState.isGpsOutsideSaudi,
                onPickFromMap = {
                    showOriginPickerSheet = false
                    onStartPickingOrigin()
                },
                onUseLiveGps = {
                    showOriginPickerSheet = false
                    onSetCustomStartPoint(null)
                },
                onSelectHub = { place ->
                    showOriginPickerSheet = false
                    onSetCustomStartPoint(place)
                },
                onDismiss = { showOriginPickerSheet = false }
            )
        }
    }
}

@Composable
private fun SaudiOriginPickerSheet(
    language: AppLanguage,
    hasCustomStart: Boolean,
    isGpsOutsideSaudi: Boolean,
    onPickFromMap: () -> Unit,
    onUseLiveGps: () -> Unit,
    onSelectHub: (SaudiPlace) -> Unit,
    onDismiss: () -> Unit
) {
    val isAr = language == AppLanguage.ARABIC
    val quickHubs = remember {
        val preferredIds = listOf("city_riyadh", "city_jeddah", "city_dammam", "city_makkah", "city_madinah", "city_abha", "city_tabuk", "city_hail")
        preferredIds.mapNotNull { id -> SaudiAtlasData.allPlaces.find { it.id == id } }
    }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp)
            .navigationBarsPadding()
            .testTag("saudi_origin_picker_sheet"),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isAr) "اختيار نقطة البداية داخل السعودية" else "Choose Saudi Starting Point",
                style = MaterialTheme.typography.titleLarge,
                color = RoyalEmeraldDeep,
                fontWeight = FontWeight.Bold
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "Close", tint = TextSecondary)
            }
        }

        if (isGpsOutsideSaudi) {
            Text(
                text = if (isAr) {
                    "إشارة الموقع الحالية خارج المملكة. اختر نقطة انطلاق داخل السعودية لحساب المسافة ووقت الوصول بدقة."
                } else {
                    "Your current GPS signal is outside Saudi Arabia. Pick a start point inside KSA for accurate Saudi routes and arrival times."
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary
            )
        }

        Button(
            onClick = onPickFromMap,
            colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald, contentColor = NavWhite),
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("pick_start_on_map_button")
        ) {
            Icon(Icons.Default.TouchApp, contentDescription = null, tint = SaudiGoldBright)
            Spacer(Modifier.width(8.dp))
            Text(if (isAr) "تحديد نقطة البداية بالضغط على الخريطة" else "Tap Anywhere on Map to Set Start", fontWeight = FontWeight.Bold)
        }

        if (hasCustomStart) {
            OutlinedButton(
                onClick = onUseLiveGps,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, SaudiGoldBorder),
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Icon(Icons.Default.MyLocation, contentDescription = null, tint = RoyalEmerald)
                Spacer(Modifier.width(8.dp))
                Text(if (isAr) "العودة إلى موقعي الفعلي" else "Use Live Device GPS", color = TextPrimary)
            }
        }

        Text(
            text = if (isAr) "نقاط انطلاق سريعة" else "Quick Start Points",
            style = MaterialTheme.typography.labelLarge,
            color = TextSecondary
        )

        val rows = quickHubs.chunked(2)
        for (row in rows) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                for (hub in row) {
                    Surface(
                        onClick = { onSelectHub(hub) },
                        color = CharcoalCard,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, SaudiGoldBorder.copy(alpha = 0.6f)),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("start_hub_${hub.id}")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.TripOrigin, contentDescription = null, tint = RoyalEmerald, modifier = Modifier.size(16.dp))
                            Text(
                                text = hub.displayName(language),
                                style = MaterialTheme.typography.labelLarge,
                                color = TextPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun MapControlFab(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    testTag: String,
    fabSize: androidx.compose.ui.unit.Dp = 48.dp
) {
    Surface(
        onClick = onClick,
        color = CharcoalSurface.copy(alpha = 0.96f),
        shape = CircleShape,
        border = BorderStroke(1.2.dp, CharcoalBorder),
        shadowElevation = 5.dp,
        modifier = Modifier.size(fabSize).testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(if (fabSize > 50.dp) 26.dp else 22.dp)
            )
        }
    }
}
