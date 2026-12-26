package com.example

import android.Manifest
import android.app.PictureInPictureParams
import android.content.Intent
import android.content.pm.PackageManager
import android.content.res.Configuration
import android.net.Uri
import android.os.Bundle
import android.util.Rational
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import android.os.Build
import androidx.core.content.ContextCompat
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material.icons.outlined.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.example.model.AppLanguage
import com.example.ui.screens.*
import com.example.ui.theme.*
import com.example.viewmodel.MainSection
import com.example.viewmodel.SaudiGpsViewModel
import kotlinx.coroutines.flow.MutableStateFlow

class MainActivity : ComponentActivity() {
    private val pendingVoiceIntent = MutableStateFlow<Intent?>(null)
    private val isInPipModeFlow = MutableStateFlow(false)
    @Volatile
    private var canAutoEnterPip: Boolean = false

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        pendingVoiceIntent.value = intent
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
            isInPipModeFlow.value = isInPictureInPictureMode
        }
        lockHighRefreshRate(isNavigating = false)

        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            ),
            navigationBarStyle = SystemBarStyle.light(
                android.graphics.Color.TRANSPARENT,
                android.graphics.Color.TRANSPARENT
            )
        )
        setContent {
            val incomingIntent by pendingVoiceIntent.collectAsStateWithLifecycle()
            val isInPipMode by isInPipModeFlow.collectAsStateWithLifecycle()
            SaudiGpsRootApp(
                incomingIntent = incomingIntent,
                onIntentConsumed = { pendingVoiceIntent.value = null },
                isInPipMode = isInPipMode,
                onActiveNavigationChanged = { active -> updateNavigationPipState(active) }
            )
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingVoiceIntent.value = intent
    }

    override fun onPictureInPictureModeChanged(
        isInPictureInPictureMode: Boolean,
        newConfig: Configuration
    ) {
        super.onPictureInPictureModeChanged(isInPictureInPictureMode, newConfig)
        isInPipModeFlow.value = isInPictureInPictureMode
    }

    override fun onUserLeaveHint() {
        super.onUserLeaveHint()
        if (canAutoEnterPip &&
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            Build.VERSION.SDK_INT < Build.VERSION_CODES.S
        ) {
            runCatching {
                enterPictureInPictureMode(buildNavigationPipParams(autoEnter = true))
            }
        }
    }

    private fun updateNavigationPipState(isNavigating: Boolean) {
        canAutoEnterPip = isNavigating
        lockHighRefreshRate(isNavigating = isNavigating)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O &&
            packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
        ) {
            runCatching {
                setPictureInPictureParams(buildNavigationPipParams(autoEnter = isNavigating))
            }
        }
    }

    /**
     * Forces hardware display refresh rate >= 60 Hz (up to 120 Hz on adaptive LTPO screens)
     * so active turn-by-turn navigation NEVER drops into 10-30 Hz power-saving stutter.
     */
    private fun lockHighRefreshRate(isNavigating: Boolean) {
        runCatching {
            if (isNavigating) {
                window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            } else {
                window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
            val currentDisplay = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                display
            } else {
                @Suppress("DEPRECATION")
                windowManager.defaultDisplay
            }
            if (currentDisplay != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) {
                val curMode = currentDisplay.mode
                val bestMode = currentDisplay.supportedModes
                    ?.filter { it.physicalWidth == curMode.physicalWidth && it.physicalHeight == curMode.physicalHeight && it.refreshRate >= 59.5f }
                    ?.maxByOrNull { it.refreshRate }
                val lp = window.attributes
                if (bestMode != null) {
                    lp.preferredDisplayModeId = bestMode.modeId
                    lp.preferredRefreshRate = bestMode.refreshRate
                } else {
                    lp.preferredRefreshRate = 60f
                }
                window.attributes = lp
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                window.decorView.post {
                    runCatching {
                        val method = window.javaClass.getMethod("setFrameRate", Float::class.javaPrimitiveType, Int::class.javaPrimitiveType)
                        method.invoke(window, 60f, 0)
                    }
                }
            }
        }
    }

    private fun buildNavigationPipParams(autoEnter: Boolean): PictureInPictureParams {
        val builder = PictureInPictureParams.Builder()
            .setAspectRatio(Rational(16, 10))
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
            builder.setAutoEnterEnabled(autoEnter)
            builder.setSeamlessResizeEnabled(true)
        }
        return builder.build()
    }
}

private data class NavTabItem(
    val section: MainSection,
    val labelEn: String,
    val labelAr: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector
)

private val mainNavTabs = listOf(
    NavTabItem(MainSection.MAP, "Map", "الخريطة", Icons.Filled.Map, Icons.Outlined.Map),
    NavTabItem(MainSection.REAL_LIFE, "Real Life", "الواقع", Icons.Filled.ViewInAr, Icons.Outlined.ViewInAr),
    NavTabItem(MainSection.SAVED, "Saved", "المحفوظات", Icons.Filled.Bookmark, Icons.Outlined.BookmarkBorder),
    NavTabItem(MainSection.SETTINGS, "Settings", "الإعدادات", Icons.Filled.Settings, Icons.Outlined.Settings)
)

@Composable
fun SaudiGpsRootApp(
    viewModel: SaudiGpsViewModel = viewModel(),
    incomingIntent: Intent? = null,
    onIntentConsumed: () -> Unit = {},
    isInPipMode: Boolean = false,
    onActiveNavigationChanged: (Boolean) -> Unit = {}
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val appContext = androidx.compose.ui.platform.LocalContext.current

    val notificationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted && uiState.activeSession != null) {
            com.example.service.SaudiNavigationForegroundService.startOrUpdate(appContext, uiState)
        }
    }

    val isNavigatingNow = uiState.activeSession != null
    LaunchedEffect(isNavigatingNow) {
        onActiveNavigationChanged(isNavigatingNow)
        if (isNavigatingNow && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            val granted = ContextCompat.checkSelfPermission(
                appContext,
                Manifest.permission.POST_NOTIFICATIONS
            ) == PackageManager.PERMISSION_GRANTED
            if (!granted) {
                notificationPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            }
        }
    }

    LaunchedEffect(incomingIntent) {
        if (incomingIntent != null) {
            viewModel.handleExternalVoiceIntent(incomingIntent)
            onIntentConsumed()
        }
    }

    val locationPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val granted = results[Manifest.permission.ACCESS_FINE_LOCATION] == true ||
            results[Manifest.permission.ACCESS_COARSE_LOCATION] == true
        viewModel.onLocationPermissionResult(granted)
    }

    LaunchedEffect(Unit) {
        if (viewModel.locationEngine.hasLocationPermission()) {
            viewModel.ensureLocationTrackingStarted()
        } else {
            val reqPerms = buildList {
                add(Manifest.permission.ACCESS_FINE_LOCATION)
                add(Manifest.permission.ACCESS_COARSE_LOCATION)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    add(Manifest.permission.POST_NOTIFICATIONS)
                }
            }.toTypedArray()
            locationPermissionLauncher.launch(reqPerms)
        }
    }

    val isRobolectric = remember { Build.FINGERPRINT.equals("robolectric", ignoreCase = true) }
    var showBrandSplash by remember { mutableStateOf(!isRobolectric && incomingIntent == null) }
    LaunchedEffect(showBrandSplash) {
        if (showBrandSplash) {
            delay(850L)
            showBrandSplash = false
        }
    }

    LaunchedEffect(uiState.statusSnackbar) {
        val msg = uiState.statusSnackbar
        if (msg != null) {
            snackbarHostState.showSnackbar(msg, duration = SnackbarDuration.Short)
            viewModel.clearSnackbar()
        }
    }

    val requestLocationPermission: () -> Unit = {
        locationPermissionLauncher.launch(
            arrayOf(
                Manifest.permission.ACCESS_FINE_LOCATION,
                Manifest.permission.ACCESS_COARSE_LOCATION
            )
        )
    }

    if (uiState.currentSection != MainSection.MAP && uiState.activeSession == null) {
        BackHandler { viewModel.navigateToSection(MainSection.MAP) }
    }

    SaudiGpsTheme(language = uiState.settings.language) {
        val isAr = uiState.settings.language == AppLanguage.ARABIC
        val hideBottomChrome = isInPipMode || (uiState.currentSection == MainSection.MAP && uiState.activeSession != null)

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .background(CharcoalVoid)
        ) {
            val useNavigationRail = !isInPipMode && (maxWidth >= 700.dp || (maxWidth > maxHeight && maxWidth >= 600.dp))

            Row(modifier = Modifier.fillMaxSize()) {
                if (useNavigationRail && !hideBottomChrome) {
                    NavigationRail(
                        containerColor = CharcoalSurface,
                        contentColor = TextPrimary,
                        modifier = Modifier.statusBarsPadding().navigationBarsPadding()
                    ) {
                        Spacer(Modifier.height(12.dp))
                        mainNavTabs.forEach { tab ->
                            val selected = uiState.currentSection == tab.section
                            NavigationRailItem(
                                selected = selected,
                                onClick = { viewModel.navigateToSection(tab.section) },
                                icon = {
                                    Icon(
                                        imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                        contentDescription = tab.labelEn
                                    )
                                },
                                label = {
                                    Text(
                                        text = if (isAr) tab.labelAr else tab.labelEn,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = RoyalEmerald,
                                    selectedTextColor = RoyalEmerald,
                                    indicatorColor = SaudiGoldGlow,
                                    unselectedIconColor = TextSecondary,
                                    unselectedTextColor = TextSecondary
                                ),
                                modifier = Modifier.testTag("nav_tab_${tab.section.route}")
                            )
                        }
                    }
                }

                Scaffold(
                    containerColor = CharcoalVoid,
                    contentWindowInsets = WindowInsets(0, 0, 0, 0),
                    snackbarHost = {
                        SnackbarHost(
                            hostState = snackbarHostState,
                            modifier = Modifier.padding(bottom = if (hideBottomChrome) 148.dp else 0.dp)
                        ) { data ->
                            Snackbar(
                                snackbarData = data,
                                containerColor = RoyalEmeraldDeep,
                                contentColor = NavWhite
                            )
                        }
                    },
                    bottomBar = {
                        if (!useNavigationRail && !hideBottomChrome) {
                            NavigationBar(
                                containerColor = CharcoalSurface,
                                tonalElevation = 6.dp,
                                windowInsets = WindowInsets.navigationBars
                            ) {
                                mainNavTabs.forEach { tab ->
                                    val selected = uiState.currentSection == tab.section
                                    NavigationBarItem(
                                        selected = selected,
                                        onClick = { viewModel.navigateToSection(tab.section) },
                                        icon = {
                                            Icon(
                                                imageVector = if (selected) tab.selectedIcon else tab.unselectedIcon,
                                                contentDescription = tab.labelEn,
                                                modifier = Modifier.size(22.dp)
                                            )
                                        },
                                        label = {
                                            Text(
                                                text = if (isAr) tab.labelAr else tab.labelEn,
                                                style = MaterialTheme.typography.labelSmall,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        },
                                        colors = NavigationBarItemDefaults.colors(
                                            selectedIconColor = RoyalEmerald,
                                            selectedTextColor = RoyalEmerald,
                                            indicatorColor = SaudiGoldGlow,
                                            unselectedIconColor = TextSecondary,
                                            unselectedTextColor = TextSecondary
                                        ),
                                        modifier = Modifier.testTag("nav_tab_${tab.section.route}")
                                    )
                                }
                            }
                        }
                    },
                    modifier = Modifier.weight(1f)
                ) { innerPadding ->
                    AnimatedContent(
                        targetState = uiState.currentSection,
                        transitionSpec = { fadeIn(tween(220)) togetherWith fadeOut(tween(180)) },
                        label = "section_transition",
                        modifier = Modifier
                            .fillMaxSize()
                            .padding(innerPadding)
                    ) { section ->
                        when (section) {
                            MainSection.MAP -> HomeScreen(
                                uiState = uiState,
                                cameraState = viewModel.cameraState,
                                tileCacheManager = viewModel.tileCacheManager,
                                onRequestLocationPermission = requestLocationPermission,
                                onCameraGesture = viewModel::onCameraGesture,
                                onMapTapped = viewModel::dropPinAt,
                                onPoiMarkerTapped = viewModel::onPoiMarkerTapped,
                                onTogglePoiCategory = viewModel::togglePoiCategoryFilter,
                                onZoomBy = viewModel::zoomBy,
                                onToggle2D3D = viewModel::toggle2D3DMode,
                                onResetCompass = viewModel::resetCompassNorth,
                                onRecenterGps = viewModel::recenterOnGps,
                                onRecenterNavigation = viewModel::recenterNavigationCamera,
                                onRerouteNow = viewModel::rerouteNow,
                                onSelectSearchResult = { viewModel.focusOnPlace(it, zoom = 15.2) },
                                onClearSelectedPin = viewModel::clearSelectedPinAndRoute,
                                onSearchQueryChange = viewModel::updateSearchQuery,
                                onRecordSearch = viewModel::recordRecentSearch,
                                onNavigateToPlace = { viewModel.planRouteTo(it, switchToMap = true) },
                                onUpdateRouteOptions = viewModel::updateRouteOptions,
                                onSelectRouteIndex = viewModel::selectRouteVariant,
                                onStartNavigation = viewModel::startNavigation,
                                onStopNavigation = viewModel::stopNavigation,
                                onToggleVoiceMute = viewModel::toggleNavigationVoiceMute,
                                onPreviewStep = viewModel::previewNextManeuverStep,
                                onToggleSavePlace = viewModel::toggleSavePlace,
                                onSaveRoute = viewModel::saveRoute,
                                onRenameSavedPlace = viewModel::renameSavedPlace,
                                onSelectLayer = viewModel::selectMapLayer,
                                onToggle3D = viewModel::toggle3DBuildings,
                                onToggleTraffic = viewModel::toggleTrafficOverlay,
                                onToggleTransit = viewModel::toggleTransitOverlay,
                                onSubmitReport = viewModel::submitCommunityReport,
                                onOpenRealLife = { viewModel.navigateToSection(MainSection.REAL_LIFE) },
                                onSetCustomStartPoint = viewModel::setCustomStartPoint,
                                onStartPickingOrigin = viewModel::startPickingOriginOnMap,
                                onCancelPickingOrigin = viewModel::cancelPickingOriginOnMap,
                                isInPipMode = isInPipMode
                            )
                            MainSection.REAL_LIFE -> RealLifeScreen(
                                uiState = uiState,
                                cameraState = viewModel.cameraState,
                                tileCacheManager = viewModel.tileCacheManager,
                                hasCompassSensor = viewModel.locationEngine.hasHardwareCompass(),
                                onSelectMode = viewModel::selectRealLifeMode,
                                onRequestLocationPermission = requestLocationPermission,
                                onCameraGesture = viewModel::onCameraGesture,
                                onMapTapped = { pt ->
                                    viewModel.dropPinAt(pt)
                                    viewModel.navigateToSection(MainSection.MAP)
                                },
                                onSetTilt = viewModel::setTilt,
                                onZoomBy = viewModel::zoomBy,
                                onResetCompass = viewModel::resetCompassNorth,
                                onRecenterGps = viewModel::recenterOnGps,
                                onToggleSatelliteLabels = viewModel::toggleSatelliteLabels,
                                onFallbackFromAr = viewModel::fallbackFromArToStandardWalking
                            )
                            MainSection.SAVED -> SavedScreen(
                                uiState = uiState,
                                tileCacheManager = viewModel.tileCacheManager,
                                onNavigateToPlace = { viewModel.planRouteTo(it, switchToMap = true) },
                                onStartRouteToSaved = viewModel::startRouteToSavedPlace,
                                onSaveCustomPin = viewModel::saveCustomPinnedPlace,
                                onShowOnMap = { viewModel.focusOnPlace(it, zoom = 15.2, switchToMap = true) },
                                onRenameSavedPlace = viewModel::renameSavedPlace,
                                onDeleteSavedPlace = viewModel::deleteSavedPlace,
                                onStartSavedRoute = viewModel::startSavedRoute,
                                onDeleteSavedRoute = viewModel::deleteSavedRoute,
                                onDownloadRegion = viewModel::downloadOfflineRegion,
                                onDeleteRegion = viewModel::deleteOfflineRegion
                            )
                            MainSection.SETTINGS -> SettingsScreen(
                                uiState = uiState,
                                onSetLanguage = viewModel::setLanguage,
                                onSetDistanceUnit = viewModel::setDistanceUnit,
                                onSetVoiceGuidance = viewModel::setVoiceGuidance,
                                onTestArabicVoice = viewModel::testArabicVoice,
                                onTestCameraChime = viewModel::testCameraChime,
                                onTestHazardChime = viewModel::testHazardChime,
                                onTestConstructionChime = viewModel::testConstructionChime,
                                onSelectVoiceId = { viewModel.setSelectedVoiceId(it) },
                                onSelectVoiceStylePreset = { viewModel.setVoiceStylePreset(it) },
                                onSetRealisticMode = viewModel::setRealisticMode,
                                onSetDefaultMapLayer = viewModel::setDefaultMapLayer,
                                onSetAutoReroute = viewModel::setAutoReroute,
                                onSetMapMatching = viewModel::setMapMatching,
                                onSetForceOffline = viewModel::setForceOffline,
                                onClearTileCache = viewModel::clearTileCache,
                                onRequestLocationPermission = requestLocationPermission,
                                onCheckForUpdate = viewModel::checkForAppUpdateManual
                            )
                        }
                    }
                }
            }

            // Centered In-App Update Available Dialog (uses Dialog — never AlertDialog — for crisp Robolectric compatibility!)
            val updateInfo = uiState.availableUpdate
            if (updateInfo != null && uiState.activeSession == null && !isInPipMode) {
                Dialog(
                    onDismissRequest = { viewModel.dismissUpdateDialog() },
                    properties = DialogProperties(usePlatformDefaultWidth = true)
                ) {
                    Surface(
                        color = CharcoalSurface,
                        shape = RoundedCornerShape(26.dp),
                        border = BorderStroke(1.5.dp, SaudiGoldBorder),
                        shadowElevation = 12.dp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("app_update_dialog")
                    ) {
                        Column(
                            modifier = Modifier.padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Image(
                                painter = painterResource(id = R.drawable.ic_saudi_gps_emblem),
                                contentDescription = "Saudi GPS",
                                contentScale = ContentScale.Fit,
                                modifier = Modifier.size(64.dp)
                            )
                            Text(
                                text = if (isAr) {
                                    "يتوفر تحديث جديد • الإصدار ${updateInfo.versionName}"
                                } else {
                                    "Update Available • v${updateInfo.versionName}"
                                },
                                style = MaterialTheme.typography.titleLarge,
                                color = RoyalEmeraldDeep,
                                fontWeight = FontWeight.ExtraBold,
                                textAlign = TextAlign.Center
                            )
                            val notes = if (isAr) updateInfo.notesAr else updateInfo.notesEn
                            if (notes.isNotBlank()) {
                                Text(
                                    text = notes,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = TextSecondary,
                                    textAlign = TextAlign.Center
                                )
                            }
                            Surface(
                                color = RoyalEmeraldGlow,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, RoyalEmerald.copy(alpha = 0.35f)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = if (isAr) {
                                        "جميع مواقعك ومساراتك المحفوظة محمية تلقائياً — ثبّت التحديث مباشرة فوق التطبيق دون حذفه"
                                    } else {
                                        "Your saved places & routes are auto-backed up — install directly over the app without uninstalling"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RoyalEmeraldDeep,
                                    fontWeight = FontWeight.SemiBold,
                                    textAlign = TextAlign.Center,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                                )
                            }
                            Button(
                                onClick = {
                                    viewModel.backupSavedDataNow()
                                    runCatching {
                                        val openIntent = Intent(Intent.ACTION_VIEW, Uri.parse(updateInfo.downloadUrl))
                                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        appContext.startActivity(openIntent)
                                    }
                                    viewModel.dismissUpdateDialog()
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = RoyalEmerald,
                                    contentColor = NavWhite
                                ),
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(50.dp)
                                    .testTag("app_update_download_button")
                            ) {
                                Icon(Icons.Default.SystemUpdate, contentDescription = null, tint = SaudiGoldBright)
                                Spacer(Modifier.width(8.dp))
                                Text(
                                    text = if (isAr) "تحديث الآن عبر GitHub" else "Update Now on GitHub",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            TextButton(
                                onClick = { viewModel.dismissUpdateDialog() },
                                modifier = Modifier.testTag("app_update_dismiss_button")
                            ) {
                                Text(
                                    text = if (isAr) "لاحقاً" else "Later",
                                    color = TextSecondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }

            // Instant Animated Brand Splash Reveal featuring the new Saudi GPS Palm-Pin Logo
            AnimatedVisibility(
                visible = showBrandSplash && uiState.activeSession == null && !isInPipMode,
                enter = fadeIn(tween(120)) + scaleIn(initialScale = 0.94f, animationSpec = spring(dampingRatio = 0.85f)),
                exit = fadeOut(tween(340))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.White)
                        .testTag("saudi_gps_brand_splash"),
                    contentAlignment = Alignment.Center
                ) {
                    Image(
                        painter = painterResource(id = R.drawable.img_saudi_gps_brand_full),
                        contentDescription = "Saudi GPS",
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .size(260.dp)
                            .padding(16.dp)
                    )
                }
            }
        }
    }
}
