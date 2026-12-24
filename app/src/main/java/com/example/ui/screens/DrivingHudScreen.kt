package com.example.ui.screens

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.engine.TileCacheManager
import com.example.engine.openInGoogleMapsNavigation
import com.example.model.*
import com.example.ui.components.CommunityReportSheet
import com.example.ui.components.colorForHazard
import com.example.ui.components.iconForHazard
import com.example.ui.components.iconForManeuver
import com.example.ui.map.SaudiInteractiveMap
import com.example.ui.theme.*
import com.example.viewmodel.SaudiGpsUiState
import kotlin.math.roundToInt

/**
 * Active Turn-by-Turn Driving HUD — Flush, Zero-Overlap Royal Saudi Emerald & Warm Gold UI.
 *
 * Layout fixes & capabilities:
 * - Single-layer sleek Royal Emerald top maneuver card (no double nested boxes).
 * - Animated Proximity Road Alert card for Speed Cameras (orange + unique radar chime)
 *   and Crash / Slowdown / Construction / Lane Closure (red/orange + unified hazard chime).
 * - Bottom-anchored column ensures the circular Speedometer, Re-centre capsule, and right
 *   action stack ALWAYS sit cleanly ABOVE the bottom ETA drawer with zero clipping or overlap.
 * - Bottom ETA drawer sits 100% flush with the bottom of the screen (internal navigationBarsPadding
 *   only — zero map gap peeking underneath!).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun InlineDrivingHud(
    uiState: SaudiGpsUiState,
    session: ActiveNavigationSession,
    tileCacheManager: TileCacheManager,
    onCameraGesture: (Double, Double, Double, Float) -> Unit,
    onToggle2D3D: () -> Unit,
    onStopNavigation: () -> Unit,
    onToggleVoiceMute: () -> Unit,
    onSelectRouteIndex: (Int) -> Unit,
    onRerouteNow: () -> Unit,
    onPreviewStep: (Int) -> Unit,
    onRecenterNavigation: () -> Unit,
    onSubmitReport: (HazardType, String) -> Unit,
    onOpenRealLife: () -> Unit,
    isInPipMode: Boolean = false,
    modifier: Modifier = Modifier
) {
    val isAr = uiState.settings.language == AppLanguage.ARABIC
    val currentStep = session.activeRoute.steps.getOrNull(session.currentStepIndex)
    val nextStep = session.activeRoute.steps.getOrNull(session.currentStepIndex + 1)
    var stepsExpanded by remember { mutableStateOf(false) }

    val arrivalLabel = remember(session.remainingDurationSeconds, uiState.settings.language) {
        GeoMath.formatArrivalLabel(session.remainingDurationSeconds, uiState.settings.language)
    }

    val speedRaw = uiState.gpsTelemetry.speedKmh
    val displaySpeedTarget = if (speedRaw != null) {
        val converted = if (uiState.settings.distanceUnit == DistanceUnit.KILOMETERS) speedRaw else speedRaw * 0.621371f
        converted.roundToInt().coerceAtLeast(0)
    } else null
    val animatedSpeedInt by animateIntAsState(
        targetValue = displaySpeedTarget ?: 0,
        animationSpec = spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.85f),
        label = "speedometer_anim"
    )
    val speedBorderColor by animateColorAsState(
        targetValue = when {
            speedRaw == null -> RoyalEmerald
            speedRaw >= 125f -> AlertRed
            speedRaw >= 100f -> TrafficModerate
            else -> RoyalEmerald
        },
        label = "speed_ring"
    )

    BoxWithConstraints(modifier = modifier.fillMaxSize().testTag("active_driving_hud")) {
        if (isInPipMode) {
            // Compact Picture-in-Picture Floating Mini-Map HUD (just like Google Maps / HERE WeGo / Sygic!)
            Surface(
                color = RoyalEmeraldDeep.copy(alpha = 0.94f),
                shape = RoundedCornerShape(12.dp),
                border = BorderStroke(1.dp, NavWhite.copy(alpha = 0.22f)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 6.dp, vertical = 6.dp)
                    .testTag("hud_pip_maneuver_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Icon(
                        imageVector = iconForManeuver(currentStep?.maneuver ?: ManeuverType.STRAIGHT),
                        contentDescription = "Next maneuver",
                        tint = SaudiGoldBright,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = GeoMath.formatDistance(
                            session.distanceToNextStepMeters,
                            uiState.settings.distanceUnit,
                            uiState.settings.language
                        ),
                        style = MaterialTheme.typography.labelLarge,
                        color = NavWhite,
                        fontWeight = FontWeight.ExtraBold,
                        maxLines = 1
                    )
                    Text(
                        text = currentStep?.roadName(uiState.settings.language)
                            ?: session.activeRoute.destination.displayName(uiState.settings.language),
                        style = MaterialTheme.typography.labelSmall,
                        color = NavWhite.copy(alpha = 0.90f),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            Surface(
                color = NavWhite.copy(alpha = 0.95f),
                shape = RoundedCornerShape(50),
                border = BorderStroke(1.dp, RoyalEmerald.copy(alpha = 0.30f)),
                shadowElevation = 6.dp,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(bottom = 6.dp)
                    .testTag("hud_pip_eta_pill")
            ) {
                val etaShort = GeoMath.formatDuration(session.remainingDurationSeconds, uiState.settings.language)
                val remShort = GeoMath.formatDistance(
                    session.remainingDistanceMeters,
                    uiState.settings.distanceUnit,
                    uiState.settings.language
                )
                Text(
                    text = "$etaShort • $remShort",
                    style = MaterialTheme.typography.labelMedium,
                    color = RoyalEmeraldDeep,
                    fontWeight = FontWeight.ExtraBold,
                    maxLines = 1,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                )
            }
            return@BoxWithConstraints
        }

        val isCarLandscape = maxWidth > maxHeight && maxWidth >= 600.dp
        val carButtonSize = if (isCarLandscape) 58.dp else 48.dp

        // Persistent single SaudiInteractiveMap stays mounted in HomeScreen underneath this HUD overlay
        // so tapping Start Navigation never destroys/recreates the map Canvas or drops a single frame!

        // 2. Sculpted Floating Royal Emerald Maneuver Card + Detached Compact "Then" Pill + Live Alert / Status Strips
        //    In wide landscape car screens, docks cleanly to TopStart (max 360dp) so the driving horizon stays wide open!
        Column(
            modifier = Modifier
                .align(if (isCarLandscape) Alignment.TopStart else Alignment.TopCenter)
                .then(
                    if (isCarLandscape) Modifier.widthIn(max = 360.dp) else Modifier.fillMaxWidth()
                )
                .statusBarsPadding()
                .padding(horizontal = 12.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Column(
                modifier = Modifier.fillMaxWidth(),
                horizontalAlignment = Alignment.Start
            ) {
                Surface(
                    shape = RoundedCornerShape(
                        topStart = 24.dp,
                        topEnd = 24.dp,
                        bottomStart = if (nextStep != null) 8.dp else 24.dp,
                        bottomEnd = 24.dp
                    ),
                    color = Color.Transparent,
                    shadowElevation = 12.dp,
                    border = BorderStroke(1.dp, NavWhite.copy(alpha = 0.16f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("hud_maneuver_banner")
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.linearGradient(
                                    colors = listOf(RoyalEmerald, RoyalEmeraldDeep)
                                )
                            )
                            .padding(horizontal = 16.dp, vertical = 14.dp)
                    ) {
                        AnimatedContent(
                            targetState = session.currentStepIndex,
                            transitionSpec = {
                                (slideInVertically(
                                    animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = 0.85f)
                                ) { it / 3 } + fadeIn(tween(200))) togetherWith
                                    (slideOutVertically(tween(150)) { -it / 3 } + fadeOut(tween(140)))
                            },
                            label = "maneuver_step_anim"
                        ) { _ ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                                Surface(
                                    shape = RoundedCornerShape(16.dp),
                                    color = NavWhite.copy(alpha = 0.16f),
                                    border = BorderStroke(1.dp, NavWhite.copy(alpha = 0.18f)),
                                    modifier = Modifier.size(54.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = iconForManeuver(currentStep?.maneuver ?: ManeuverType.STRAIGHT),
                                            contentDescription = "Next maneuver",
                                            tint = NavWhite,
                                            modifier = Modifier.size(34.dp)
                                        )
                                    }
                                }
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp)
                                ) {
                                    Text(
                                        text = GeoMath.formatDistance(
                                            session.distanceToNextStepMeters,
                                            uiState.settings.distanceUnit,
                                            uiState.settings.language
                                        ),
                                        style = MaterialTheme.typography.headlineMedium,
                                        color = NavWhite,
                                        fontWeight = FontWeight.ExtraBold
                                    )
                                    Text(
                                        text = currentStep?.instruction(uiState.settings.language)
                                            ?: session.activeRoute.destination.displayName(uiState.settings.language),
                                        style = MaterialTheme.typography.titleMedium,
                                        color = NavWhite.copy(alpha = 0.94f),
                                        fontWeight = FontWeight.SemiBold,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }

                // Sleek detached compact "Then / ثم" sub-pill tucked cleanly below the top banner
                AnimatedVisibility(
                    visible = nextStep != null,
                    enter = expandVertically(spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMedium)) + fadeIn(tween(180)),
                    exit = shrinkVertically(tween(160)) + fadeOut(tween(140))
                ) {
                    nextStep?.let { upcoming ->
                        Surface(
                            color = RoyalEmeraldDeep,
                            shape = RoundedCornerShape(
                                topStart = 4.dp,
                                topEnd = 4.dp,
                                bottomStart = 18.dp,
                                bottomEnd = 18.dp
                            ),
                            border = BorderStroke(1.dp, NavWhite.copy(alpha = 0.14f)),
                            shadowElevation = 8.dp,
                            modifier = Modifier.padding(top = 2.dp)
                        ) {
                            Row(
                                modifier = Modifier
                                    .widthIn(min = 196.dp, max = 330.dp)
                                    .padding(start = 14.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text(
                                    text = if (isAr) "ثم" else "Then",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = SaudiGoldBright,
                                    fontWeight = FontWeight.ExtraBold
                                )
                                Icon(
                                    imageVector = iconForManeuver(upcoming.maneuver),
                                    contentDescription = null,
                                    tint = NavWhite,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = upcoming.roadName(uiState.settings.language),
                                    style = MaterialTheme.typography.labelLarge,
                                    color = NavWhite.copy(alpha = 0.95f),
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false)
                                )
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = { onPreviewStep(-1) },
                                        modifier = Modifier.testTag("hud_prev_step_button")
                                    ) {
                                        Icon(
                                            Icons.Default.ChevronLeft,
                                            contentDescription = "Previous step",
                                            tint = NavWhite.copy(alpha = 0.85f),
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                    IconButton(
                                        onClick = { onPreviewStep(1) },
                                        modifier = Modifier.testTag("hud_next_step_button")
                                    ) {
                                        Icon(
                                            Icons.Default.ChevronRight,
                                            contentDescription = "Next step",
                                            tint = SaudiGoldBright,
                                            modifier = Modifier.size(20.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Compact Floating 600 m On-Route HUD Warning Pill with crisp spring entrance
            AnimatedVisibility(
                visible = session.activeRoadAlert != null,
                enter = slideInVertically(
                    animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = 0.80f)
                ) { -it } + scaleIn(
                    initialScale = 0.88f,
                    animationSpec = spring(stiffness = Spring.StiffnessMedium, dampingRatio = 0.80f)
                ) + fadeIn(tween(180)),
                exit = slideOutVertically(tween(180)) { -it } + scaleOut(targetScale = 0.90f, animationSpec = tween(160)) + fadeOut(tween(160))
            ) {
                session.activeRoadAlert?.let { alert ->
                    val isSignalCam = alert.type == HazardType.SPEED_CAMERA &&
                        (alert.titleEn.startsWith("Red-Light") || alert.titleAr.contains("إشارة"))
                    val isConstruction = alert.type == HazardType.CONSTRUCTION
                    val badgeColor = when {
                        isSignalCam -> Color(0xFFD32F2F)
                        alert.type == HazardType.SPEED_CAMERA -> Color(0xFFE66800)
                        isConstruction -> Color(0xFFF5A623)
                        alert.type == HazardType.CRASH || alert.type == HazardType.SLOWDOWN -> Color(0xFFC93B2B)
                        else -> colorForHazard(alert.type)
                    }
                    val iconTint = if (isConstruction) Color(0xFF1A1A1A) else NavWhite
                    val shortTitle = when {
                        isSignalCam -> if (isAr) "كاميرا إشارة" else "Red-Light Cam"
                        alert.type == HazardType.SPEED_CAMERA -> if (isAr) "رادار سرعة" else "Speed Radar"
                        alert.type == HazardType.CRASH -> if (isAr) "حادث مروري" else "Crash Ahead"
                        alert.type == HazardType.SLOWDOWN -> if (isAr) "تباطؤ مروري" else "Slowdown"
                        alert.type == HazardType.CONSTRUCTION -> if (isAr) "أعمال طرق" else "Construction"
                        else -> if (isAr) "مسار مغلق" else "Lane Closed"
                    }
                    Box(modifier = Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Surface(
                            color = NavWhite.copy(alpha = 0.98f),
                            shape = RoundedCornerShape(28.dp),
                            border = BorderStroke(1.8.dp, badgeColor),
                            shadowElevation = 10.dp,
                            modifier = Modifier
                                .wrapContentWidth()
                                .widthIn(max = 356.dp)
                                .testTag("hud_proximity_alert_banner")
                        ) {
                            Row(
                                modifier = Modifier.padding(start = 7.dp, end = 10.dp, top = 6.dp, bottom = 6.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Surface(
                                    color = badgeColor,
                                    shape = CircleShape,
                                    border = BorderStroke(2.dp, NavWhite),
                                    shadowElevation = 2.dp,
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = iconForHazard(alert.type),
                                            contentDescription = alert.type.labelEn,
                                            tint = iconTint,
                                            modifier = Modifier.size(21.dp)
                                        )
                                    }
                                }
                                Column(modifier = Modifier.weight(1f, fill = false)) {
                                    Text(
                                        text = shortTitle,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = TextPrimary,
                                        fontWeight = FontWeight.ExtraBold,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    if (alert.subtitleAr.isNotBlank() || alert.subtitleEn.isNotBlank()) {
                                        Text(
                                            text = if (isAr) {
                                                SaudiLanguagePurifier.toPureArabic(alert.subtitleAr)
                                            } else {
                                                SaudiLanguagePurifier.toPureEnglish(alert.subtitleEn)
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = TextSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                }
                                Surface(
                                    color = badgeColor.copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(14.dp)
                                ) {
                                    Text(
                                        text = GeoMath.formatDistance(
                                            alert.distanceMeters,
                                            uiState.settings.distanceUnit,
                                            uiState.settings.language
                                        ),
                                        style = MaterialTheme.typography.labelLarge,
                                        color = badgeColor,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                    )
                                }
                                if (alert.type != HazardType.SPEED_CAMERA) {
                                    Surface(
                                        color = badgeColor,
                                        shape = RoundedCornerShape(14.dp),
                                        modifier = Modifier
                                            .clickable { onRerouteNow() }
                                            .testTag("hud_alert_avoid_reroute_button")
                                    ) {
                                        Text(
                                            text = if (isAr) "طريق بديل" else "Avoid",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = NavWhite,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // NOTE: Zero middle/upper loading spinner, reroute banner, or arrival banner!
            // Rerouting happens silently via GPS & offline street corridor cache, and arrival is
            // announced cleanly inside the bottom ETA minutes card before auto-closing.
        }

        // 3. Bottom-Anchored Container: Floating Speedometer + Action Stack cleanly ABOVE Sleek Floating ETA Island
        Column(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .navigationBarsPadding()
        ) {
            // Row 1: Floating Controls strictly ABOVE the floating ETA island (ZERO overlap / clipping!)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Bottom
            ) {
                // Start Side: Crisp Modern Speedometer + Floating "Re-centre / إعادة التمركز" Pill
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.Start
                ) {
                    Surface(
                        color = NavWhite.copy(alpha = 0.97f),
                        shape = CircleShape,
                        border = BorderStroke(2.2.dp, speedBorderColor),
                        shadowElevation = 10.dp,
                        modifier = Modifier
                            .size(if (isCarLandscape) 76.dp else 68.dp)
                            .testTag("hud_speed_badge")
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            Text(
                                text = if (displaySpeedTarget != null) "$animatedSpeedInt" else "0",
                                fontSize = 23.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = if (speedRaw != null && speedRaw >= 125f) AlertRed else TextPrimary
                            )
                            Text(
                                text = if (uiState.settings.distanceUnit == DistanceUnit.KILOMETERS) {
                                    if (isAr) "كم/س" else "km/h"
                                } else {
                                    if (isAr) "ميل/س" else "mph"
                                },
                                style = MaterialTheme.typography.labelSmall,
                                color = RoyalEmerald,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    AnimatedVisibility(
                        visible = !uiState.isCameraFollowingGps,
                        enter = slideInHorizontally(spring(dampingRatio = 0.82f)) { -it } + scaleIn(initialScale = 0.92f) + fadeIn(tween(180)),
                        exit = slideOutHorizontally(tween(160)) { -it } + fadeOut(tween(140))
                    ) {
                        Surface(
                            onClick = onRecenterNavigation,
                            color = NavWhite.copy(alpha = 0.98f),
                            shape = RoundedCornerShape(26.dp),
                            border = BorderStroke(1.2.dp, RoyalEmerald.copy(alpha = 0.25f)),
                            shadowElevation = 10.dp,
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .testTag("hud_recenter_pill")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Navigation,
                                    contentDescription = "Re-centre",
                                    tint = RoyalEmerald,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (isAr) "إعادة التمركز" else "Re-centre",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = RoyalEmeraldDeep,
                                    fontWeight = FontWeight.ExtraBold
                                )
                            }
                        }
                    }
                }

                // End Side: Crisp Glass-White Floating Action Stack (3D/2D, Voice, Real Life — single route button on bottom bar!)
                Column(
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Surface(
                        onClick = onToggle2D3D,
                        color = if (uiState.is3DViewActive) RoyalEmerald else NavWhite.copy(alpha = 0.97f),
                        shape = CircleShape,
                        border = BorderStroke(1.2.dp, if (uiState.is3DViewActive) NavWhite.copy(alpha = 0.35f) else CharcoalBorder),
                        shadowElevation = 8.dp,
                        modifier = Modifier.size(carButtonSize).testTag("hud_2d_3d_toggle")
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = if (isAr) {
                                    if (uiState.is3DViewActive) "ثلاثي" else "ثنائي"
                                } else {
                                    if (uiState.is3DViewActive) "3D" else "2D"
                                },
                                style = if (isAr) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge,
                                color = if (uiState.is3DViewActive) NavWhite else RoyalEmerald,
                                fontWeight = FontWeight.ExtraBold,
                                maxLines = 1
                            )
                        }
                    }
                    HudCircleButton(
                        icon = if (session.voiceMuted) Icons.AutoMirrored.Filled.VolumeOff else Icons.AutoMirrored.Filled.VolumeUp,
                        contentDescription = "Toggle voice guidance",
                        tint = if (session.voiceMuted) AlertRed else RoyalEmerald,
                        onClick = onToggleVoiceMute,
                        testTag = "hud_voice_toggle",
                        buttonSize = carButtonSize
                    )
                    HudCircleButton(
                        icon = Icons.Default.ViewInAr,
                        contentDescription = "Real Life Mode",
                        tint = SaudiGold,
                        onClick = onOpenRealLife,
                        testTag = "hud_reallife_button",
                        buttonSize = carButtonSize
                    )
                }
            }

            // Row 2: Sleek Modern Floating Bottom ETA Island Card with Crisp Hierarchy & Spring Animations
            //        In wide landscape car screens, docks compactly to the start edge (max 380dp)!
            val chevronRotation by animateFloatAsState(
                targetValue = if (stepsExpanded) 180f else 0f,
                animationSpec = spring(dampingRatio = 0.80f, stiffness = Spring.StiffnessMedium),
                label = "expand_chevron_rot"
            )
            Surface(
                color = NavWhite,
                shape = RoundedCornerShape(28.dp),
                border = BorderStroke(1.dp, RoyalEmerald.copy(alpha = 0.14f)),
                shadowElevation = 18.dp,
                modifier = Modifier
                    .then(
                        if (isCarLandscape) {
                            Modifier.align(Alignment.Start).widthIn(max = 380.dp)
                        } else {
                            Modifier.fillMaxWidth()
                        }
                    )
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.84f))
                    .testTag("hud_bottom_eta_sheet")
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    // Subtle Minimal Grabber Pill
                    Box(
                        modifier = Modifier
                            .width(36.dp)
                            .height(4.dp)
                            .clip(CircleShape)
                            .background(RoyalEmerald.copy(alpha = 0.22f))
                            .clickable { stepsExpanded = !stepsExpanded }
                    )
                    Spacer(Modifier.height(10.dp))

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        // Tactile Soft-Red Circular Exit Button (48.dp touch target)
                        Surface(
                            onClick = onStopNavigation,
                            color = AlertRed.copy(alpha = 0.10f),
                            shape = CircleShape,
                            border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.28f)),
                            modifier = Modifier.size(48.dp).testTag("exit_navigation_button")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Close,
                                    contentDescription = "Exit navigation",
                                    tint = AlertRed,
                                    modifier = Modifier.size(22.dp)
                                )
                            }
                        }

                        // Crisp Hierarchical ETA Duration OR Pinpoint Arrival Message in Bottom Minutes Card
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(horizontal = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            val primaryBottomText = when {
                                session.hasArrived -> if (isAr) "لقد وصلت بنجاح" else "You have arrived"
                                session.isRerouting -> if (isAr) "إعادة حساب المسار…" else "Rerouting…"
                                else -> GeoMath.formatDuration(
                                    session.remainingDurationSeconds,
                                    uiState.settings.language
                                )
                            }
                            AnimatedContent(
                                targetState = primaryBottomText,
                                transitionSpec = { fadeIn(tween(180)) togetherWith fadeOut(tween(120)) },
                                label = "eta_duration_anim"
                            ) { label ->
                                Text(
                                    text = label,
                                    fontSize = if (session.hasArrived || session.isRerouting) 18.sp else 26.sp,
                                    lineHeight = if (session.hasArrived || session.isRerouting) 23.sp else 30.sp,
                                    color = RoyalEmerald,
                                    fontWeight = FontWeight.ExtraBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (session.isRerouting) {
                                LinearProgressIndicator(
                                    color = RoyalEmerald,
                                    trackColor = RoyalEmerald.copy(alpha = 0.16f),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .height(3.dp)
                                        .clip(RoundedCornerShape(2.dp))
                                        .testTag("hud_rerouting_indicator")
                                )
                            }
                            val subPillText = if (session.hasArrived) {
                                val destName = session.activeRoute.destination.displayName(uiState.settings.language)
                                if (isAr) "وصلت إلى $destName" else "Arrived at $destName"
                            } else {
                                val distText = GeoMath.formatDistance(
                                    session.remainingDistanceMeters,
                                    uiState.settings.distanceUnit,
                                    uiState.settings.language
                                )
                                "$distText  •  $arrivalLabel"
                            }
                            Surface(
                                color = RoyalEmeraldGlow,
                                shape = RoundedCornerShape(50),
                                border = BorderStroke(0.8.dp, RoyalEmerald.copy(alpha = 0.16f))
                            ) {
                                Text(
                                    text = subPillText,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = RoyalEmeraldDeep,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier
                                        .padding(horizontal = 10.dp, vertical = 3.dp)
                                        .testTag("hud_arrival_time")
                                )
                            }
                        }

                        // End Circular Controls: Alt Route / Reroute + Animated Expand Steps Chevron
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                onClick = {
                                    if (session.alternatives.size > 1) {
                                        val nextIdx = (uiState.selectedRouteIndex + 1) % session.alternatives.size
                                        onSelectRouteIndex(nextIdx)
                                    } else {
                                        onRerouteNow()
                                    }
                                },
                                color = RoyalEmeraldGlow,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, RoyalEmerald.copy(alpha = 0.20f)),
                                modifier = Modifier.size(48.dp).testTag("hud_alt_route_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.AltRoute,
                                        contentDescription = if (isAr) "مسار بديل" else "Switch route",
                                        tint = RoyalEmerald,
                                        modifier = Modifier.size(22.dp)
                                    )
                                }
                            }

                            Surface(
                                onClick = { stepsExpanded = !stepsExpanded },
                                color = CharcoalCard,
                                shape = CircleShape,
                                border = BorderStroke(1.dp, CharcoalBorder),
                                modifier = Modifier.size(48.dp).testTag("hud_expand_steps_button")
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.KeyboardArrowUp,
                                        contentDescription = if (isAr) "تفاصيل المسار" else "Turn list",
                                        tint = TextPrimary,
                                        modifier = Modifier
                                            .size(24.dp)
                                            .rotate(chevronRotation)
                                    )
                                }
                            }
                        }
                    }

                    // Expandable Upcoming Turn-by-Turn Steps & Reroute Strip
                    AnimatedVisibility(
                        visible = stepsExpanded,
                        enter = expandVertically(spring(dampingRatio = 0.84f, stiffness = Spring.StiffnessMediumLow)) + fadeIn(tween(180)),
                        exit = shrinkVertically(tween(170)) + fadeOut(tween(130))
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(top = 12.dp)
                                .heightIn(max = 188.dp)
                        ) {
                            HorizontalDivider(color = CharcoalBorder.copy(alpha = 0.7f))
                            Spacer(Modifier.height(6.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(bottom = 6.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Surface(
                                    color = SaudiGold.copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(50)
                                ) {
                                    Text(
                                        text = if (isAr) session.activeRoute.source.labelAr else session.activeRoute.source.labelEn,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = SaudiGold,
                                        fontWeight = FontWeight.Bold,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                                Text(
                                    text = if (isAr) "${session.activeRoute.steps.size} خطوات" else "${session.activeRoute.steps.size} steps",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = TextSecondary,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                            LazyColumn(
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                                contentPadding = PaddingValues(bottom = 4.dp)
                            ) {
                                itemsIndexed(session.activeRoute.steps) { idx, step ->
                                    val isCurrent = idx == session.currentStepIndex
                                    Surface(
                                        color = if (isCurrent) RoyalEmeraldGlow else CharcoalCard,
                                        shape = RoundedCornerShape(14.dp),
                                        border = BorderStroke(
                                            width = 1.dp,
                                            color = if (isCurrent) RoyalEmerald.copy(alpha = 0.28f) else Color.Transparent
                                        )
                                    ) {
                                        Row(
                                            modifier = Modifier
                                                .fillMaxWidth()
                                                .padding(horizontal = 10.dp, vertical = 9.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(30.dp)
                                                    .clip(RoundedCornerShape(9.dp))
                                                    .background(if (isCurrent) RoyalEmerald else NavWhite),
                                                contentAlignment = Alignment.Center
                                            ) {
                                                Icon(
                                                    imageVector = iconForManeuver(step.maneuver),
                                                    contentDescription = null,
                                                    tint = if (isCurrent) NavWhite else TextSecondary,
                                                    modifier = Modifier.size(18.dp)
                                                )
                                            }
                                            Text(
                                                text = step.instruction(uiState.settings.language),
                                                style = MaterialTheme.typography.bodySmall,
                                                color = if (isCurrent) RoyalEmeraldDeep else TextPrimary,
                                                fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.Medium,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                                modifier = Modifier.weight(1f)
                                            )
                                            Text(
                                                text = GeoMath.formatDistance(
                                                    step.distanceMeters,
                                                    uiState.settings.distanceUnit,
                                                    uiState.settings.language
                                                ),
                                                style = MaterialTheme.typography.labelSmall,
                                                color = if (isCurrent) RoyalEmerald else TextMuted,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                            val hudContext = LocalContext.current
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(
                                onClick = {
                                    openInGoogleMapsNavigation(
                                        context = hudContext,
                                        destination = session.activeRoute.destination,
                                        mode = session.activeRoute.transportMode
                                    )
                                },
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, RoyalEmerald.copy(alpha = 0.45f)),
                                modifier = Modifier.fillMaxWidth().height(42.dp).testTag("hud_pair_google_maps_button")
                            ) {
                                Icon(Icons.Default.Map, contentDescription = null, tint = RoyalEmerald, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    text = if (isAr) "خرائط جوجل (الحوادث والرادارات)" else "Google Maps (Crashes & Radars)",
                                    color = RoyalEmeraldDeep,
                                    fontWeight = FontWeight.Bold,
                                    style = MaterialTheme.typography.labelLarge
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HudCircleButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    tint: Color,
    onClick: () -> Unit,
    testTag: String,
    buttonSize: Dp = 48.dp
) {
    Surface(
        onClick = onClick,
        color = NavWhite.copy(alpha = 0.97f),
        shape = CircleShape,
        border = BorderStroke(1.dp, CharcoalBorder),
        shadowElevation = 8.dp,
        modifier = Modifier.size(buttonSize).testTag(testTag)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Icon(
                icon,
                contentDescription = contentDescription,
                tint = tint,
                modifier = Modifier.size(if (buttonSize > 50.dp) 26.dp else 22.dp)
            )
        }
    }
}
