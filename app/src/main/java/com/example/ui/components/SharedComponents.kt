package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.*
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.example.engine.PlacePhotoEngine
import com.example.model.*
import com.example.ui.theme.*
import kotlin.math.roundToInt

fun iconForCategory(category: PlaceCategory): ImageVector = when (category) {
    PlaceCategory.CITY -> Icons.Default.LocationCity
    PlaceCategory.DISTRICT -> Icons.Default.Apartment
    PlaceCategory.AIRPORT -> Icons.Default.Flight
    PlaceCategory.RAILWAY -> Icons.Default.Train
    PlaceCategory.BUS_STOP -> Icons.Default.DirectionsBus
    PlaceCategory.HOSPITAL -> Icons.Default.LocalHospital
    PlaceCategory.PHARMACY -> Icons.Default.Medication
    PlaceCategory.SCHOOL -> Icons.Default.School
    PlaceCategory.UNIVERSITY -> Icons.Default.School
    PlaceCategory.MOSQUE -> Icons.Default.Mosque
    PlaceCategory.FUEL -> Icons.Default.LocalGasStation
    PlaceCategory.MALL -> Icons.Default.ShoppingBag
    PlaceCategory.RESTAURANT -> Icons.Default.Restaurant
    PlaceCategory.CAFE -> Icons.Default.LocalCafe
    PlaceCategory.BOOKSTORE -> Icons.Default.MenuBook
    PlaceCategory.PARK -> Icons.Default.Park
    PlaceCategory.GROCERY -> Icons.Default.ShoppingCart
    PlaceCategory.CEMETERY -> Icons.Default.AccountBalance
    PlaceCategory.TOURISM -> Icons.Default.Landscape
    PlaceCategory.HOTEL -> Icons.Default.Hotel
    PlaceCategory.SERVICED_APARTMENT -> Icons.Default.Apartment
}

fun iconForManeuver(maneuver: ManeuverType): ImageVector = when (maneuver) {
    ManeuverType.DEPART -> Icons.Default.Navigation
    ManeuverType.STRAIGHT -> Icons.Default.Straight
    ManeuverType.TURN_LEFT -> Icons.Default.TurnLeft
    ManeuverType.TURN_RIGHT -> Icons.Default.TurnRight
    ManeuverType.SLIGHT_LEFT -> Icons.Default.TurnSlightLeft
    ManeuverType.SLIGHT_RIGHT -> Icons.Default.TurnSlightRight
    ManeuverType.SHARP_LEFT -> Icons.Default.TurnSharpLeft
    ManeuverType.SHARP_RIGHT -> Icons.Default.TurnSharpRight
    ManeuverType.UTURN -> Icons.Default.UTurnLeft
    ManeuverType.ROUNDABOUT -> Icons.Default.RoundaboutRight
    ManeuverType.MERGE -> Icons.AutoMirrored.Filled.MergeType
    ManeuverType.EXIT_HIGHWAY -> Icons.AutoMirrored.Filled.CallSplit
    ManeuverType.ARRIVE -> Icons.Default.Flag
}

/**
 * Custom Saudi GPS Stick-Man Roadworker shoveling a gravel mound (pure vector path — ZERO emoji).
 * Used on the map pins, HUD banner, Report sheet, and Settings Construction Demo Sound button.
 */
val ConstructionWorkerStickManIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "ConstructionWorkerStickMan",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // Head
        path(fill = SolidColor(Color.Black), pathFillType = PathFillType.NonZero) {
            moveTo(9.8f, 4.1f)
            arcTo(1.75f, 1.75f, 0f, isMoreThanHalf = true, isPositiveArc = true, 9.79f, 4.1f)
            close()
        }
        // Body, braced legs, and arms holding the shovel shaft
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.9f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round
        ) {
            // Spine leaning forward slightly
            moveTo(9.3f, 7.6f)
            lineTo(7.7f, 13.3f)
            // Back leg
            moveTo(7.7f, 13.3f)
            lineTo(5.2f, 19.6f)
            // Front leg
            moveTo(7.7f, 13.3f)
            lineTo(10.8f, 19.6f)
            // Arms gripping shovel handle
            moveTo(9.0f, 8.9f)
            lineTo(12.2f, 11.4f)
            moveTo(8.5f, 10.6f)
            lineTo(13.8f, 13.2f)
        }
        // Diagonal shovel shaft
        path(
            stroke = SolidColor(Color.Black),
            strokeLineWidth = 1.55f,
            strokeLineCap = StrokeCap.Round
        ) {
            moveTo(10.6f, 8.9f)
            lineTo(16.2f, 15.8f)
        }
        // Shovel blade
        path(fill = SolidColor(Color.Black)) {
            moveTo(15.2f, 14.9f)
            lineTo(17.7f, 15.1f)
            lineTo(17.1f, 18.0f)
            lineTo(14.8f, 17.0f)
            close()
        }
        // Dirt / gravel mound
        path(fill = SolidColor(Color.Black)) {
            moveTo(12.3f, 20.0f)
            lineTo(17.2f, 15.6f)
            lineTo(20.6f, 20.0f)
            close()
        }
    }.build()
}

/**
 * Custom vector icon for Saudi Seatbelt & Mobile Phone enforcement cameras
 * (diagonal seatbelt strap + handheld smartphone silhouette — zero emojis!).
 */
val SeatbeltPhoneCameraIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "SeatbeltPhoneCamera",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // Diagonal seatbelt sash across driver torso
        path(fill = SolidColor(Color.White)) {
            moveTo(4.2f, 4.0f)
            lineTo(7.4f, 4.0f)
            lineTo(15.4f, 19.5f)
            lineTo(12.2f, 19.5f)
            close()
        }
        // Seatbelt buckle square
        path(fill = SolidColor(Color.White)) {
            moveTo(5.2f, 15.0f)
            lineTo(9.8f, 15.0f)
            lineTo(9.8f, 19.2f)
            lineTo(5.2f, 19.2f)
            close()
        }
        // Compact smartphone silhouette on upper-right side
        path(fill = SolidColor(Color.White)) {
            moveTo(14.5f, 3.8f)
            lineTo(19.8f, 3.8f)
            lineTo(19.8f, 13.6f)
            lineTo(14.5f, 13.6f)
            close()
        }
        path(fill = SolidColor(Color(0xFF6A1B9A))) {
            moveTo(15.6f, 5.2f)
            lineTo(18.7f, 5.2f)
            lineTo(18.7f, 11.4f)
            lineTo(15.6f, 11.4f)
            close()
        }
    }.build()
}

/**
 * Custom vector icon for Saudi Reckless Driving / Lane-Violation enforcement cameras
 * (warning diamond + exclamation shield — zero emojis!).
 */
val RecklessViolationCameraIcon: ImageVector by lazy {
    ImageVector.Builder(
        name = "RecklessViolationCamera",
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f
    ).apply {
        // Bold warning triangle
        path(fill = SolidColor(Color.White)) {
            moveTo(12.0f, 3.0f)
            lineTo(21.5f, 19.8f)
            lineTo(2.5f, 19.8f)
            close()
        }
        // Inner exclamation bar + dot
        path(fill = SolidColor(Color(0xFFC2185B))) {
            moveTo(11.0f, 8.6f)
            lineTo(13.0f, 8.6f)
            lineTo(12.7f, 14.3f)
            lineTo(11.3f, 14.3f)
            close()
        }
        path(fill = SolidColor(Color(0xFFC2185B))) {
            moveTo(11.0f, 15.8f)
            lineTo(13.0f, 15.8f)
            lineTo(13.0f, 17.8f)
            lineTo(11.0f, 17.8f)
            close()
        }
    }.build()
}

fun iconForCameraKind(kind: SpeedCameraKind): ImageVector = when (kind) {
    SpeedCameraKind.SPEED_RADAR -> Icons.Default.Radar
    SpeedCameraKind.SEATBELT_PHONE_CAMERA -> SeatbeltPhoneCameraIcon
    SpeedCameraKind.RECKLESS_VIOLATION_CAMERA -> RecklessViolationCameraIcon
    SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA -> Icons.Default.Traffic
}

fun colorForCameraKind(kind: SpeedCameraKind): Color = when (kind) {
    SpeedCameraKind.SPEED_RADAR -> Color(0xFFE66800)             // Vivid Orange — Speeding Radar
    SpeedCameraKind.SEATBELT_PHONE_CAMERA -> Color(0xFF6A1B9A)   // Royal Purple — Seatbelt & Phone
    SpeedCameraKind.RECKLESS_VIOLATION_CAMERA -> Color(0xFFC2185B) // Deep Magenta — Reckless / Violation
    SpeedCameraKind.TRAFFIC_SIGNAL_CAMERA -> Color(0xFFD32F2F)   // Signal Crimson — Red-Light
}

fun iconForHazard(type: HazardType): ImageVector = when (type) {
    HazardType.SPEED_CAMERA -> Icons.Default.Radar
    HazardType.CRASH -> Icons.Default.CarCrash
    HazardType.SLOWDOWN -> Icons.Default.Commute
    HazardType.CONSTRUCTION -> ConstructionWorkerStickManIcon
    HazardType.LANE_CLOSURE -> Icons.Default.DoNotDisturbOn
}

fun colorForHazard(type: HazardType): Color = when (type) {
    HazardType.CRASH, HazardType.SLOWDOWN -> Color(0xFFC93B2B)
    HazardType.SPEED_CAMERA -> Color(0xFFE66800)
    HazardType.CONSTRUCTION -> Color(0xFFDF8B00)
    HazardType.LANE_CLOSURE -> Color(0xFFD97724)
}

/**
 * Custom Royal Saudi Emerald & Warm Gold Saudi GPS Bus Logo Badge for the 5th transport mode.
 */
@Composable
fun SaudiBusLogoBadge(
    selected: Boolean,
    modifier: Modifier = Modifier
) {
    val bg = if (selected) RoyalEmerald else RoyalEmeraldDeep
    val accent = if (selected) SaudiGoldBright else SaudiGold
    Box(
        modifier = modifier
            .size(22.dp)
            .clip(RoundedCornerShape(6.dp))
            .background(bg),
        contentAlignment = Alignment.Center
    ) {
        androidx.compose.foundation.Canvas(modifier = Modifier.fillMaxSize().padding(2.dp)) {
            val w = size.width
            val h = size.height
            // Outer warm gold crest border
            drawRoundRect(
                color = accent,
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(4f, 4f),
                style = androidx.compose.ui.graphics.drawscope.Stroke(width = 1.6f)
            )
            // Stylized bus windshield
            drawRoundRect(
                color = Color.White.copy(alpha = 0.95f),
                topLeft = androidx.compose.ui.geometry.Offset(w * 0.18f, h * 0.22f),
                size = androidx.compose.ui.geometry.Size(w * 0.64f, h * 0.34f),
                cornerRadius = androidx.compose.ui.geometry.CornerRadius(2.5f, 2.5f)
            )
            // Twin gold headlights
            drawCircle(
                color = accent,
                radius = w * 0.09f,
                center = androidx.compose.ui.geometry.Offset(w * 0.28f, h * 0.72f)
            )
            drawCircle(
                color = accent,
                radius = w * 0.09f,
                center = androidx.compose.ui.geometry.Offset(w * 0.72f, h * 0.72f)
            )
            // Center emerald/gold grill dash
            drawLine(
                color = Color.White.copy(alpha = 0.85f),
                start = androidx.compose.ui.geometry.Offset(w * 0.41f, h * 0.72f),
                end = androidx.compose.ui.geometry.Offset(w * 0.59f, h * 0.72f),
                strokeWidth = 1.6f
            )
        }
    }
}

/**
 * Animated bottom-anchored loading bar ("Loading the best directions" / "جاري تحميل أفضل الاتجاهات").
 */
@Composable
fun AnimatedBottomDirectionsLoader(
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    val isAr = language == AppLanguage.ARABIC
    val transition = rememberInfiniteTransition(label = "dir_loader")
    val pulse by transition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(700),
            repeatMode = RepeatMode.Reverse
        ),
        label = "dir_pulse"
    )
    Surface(
        color = RoyalEmeraldDeep,
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.2.dp, SaudiGoldBright.copy(alpha = 0.7f)),
        shadowElevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .testTag("bottom_directions_loader")
    ) {
        Column(modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                CircularProgressIndicator(
                    color = SaudiGoldBright,
                    trackColor = NavWhite.copy(alpha = 0.18f),
                    strokeWidth = 2.6.dp,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = if (isAr) "جاري تحميل أفضل الاتجاهات…" else "Loading the best directions…",
                    style = MaterialTheme.typography.titleSmall,
                    color = NavWhite.copy(alpha = 0.75f + pulse * 0.25f),
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.height(8.dp))
            LinearProgressIndicator(
                color = SaudiGoldBright,
                trackColor = NavWhite.copy(alpha = 0.16f),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(4.dp)
                    .clip(CircleShape)
            )
        }
    }
}

/**
 * Custom 4-Square Map Loading Animation (browse/map-load only, NEVER during active driving):
 * - Center square rotates & pulses smoothly in place.
 * - Square 2 orbits clockwise around the center.
 * - Square 3 orbits counter-clockwise (opposite direction).
 * - Square 4 glides along the opposing diagonal axis.
 */
@Composable
fun FourSquareMapLoader(
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    val isAr = language == AppLanguage.ARABIC
    val transition = rememberInfiniteTransition(label = "four_square_map_loader")
    val phase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 1500, easing = androidx.compose.animation.core.LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "four_square_phase"
    )

    Surface(
        color = NavWhite.copy(alpha = 0.94f),
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.2.dp, SaudiGoldBorder.copy(alpha = 0.65f)),
        shadowElevation = 10.dp,
        modifier = modifier.testTag("four_square_map_loader")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Canvas(modifier = Modifier.size(52.dp)) {
                val cx = size.width * 0.5f
                val cy = size.height * 0.5f
                val angle = phase * 2.0 * Math.PI
                val orbitR = size.minDimension * 0.30f
                val corner = androidx.compose.ui.geometry.CornerRadius(4f, 4f)

                fun drawSquareAt(x: Float, y: Float, side: Float, rotDeg: Float, color: Color) {
                    drawContext.canvas.save()
                    drawContext.canvas.translate(x, y)
                    drawContext.canvas.rotate(rotDeg)
                    drawRoundRect(
                        color = color,
                        topLeft = androidx.compose.ui.geometry.Offset(-side * 0.5f, -side * 0.5f),
                        size = androidx.compose.ui.geometry.Size(side, side),
                        cornerRadius = corner
                    )
                    drawContext.canvas.restore()
                }

                // 1. Center square (rotating + gentle pulse)
                val pulse = 1f + 0.14f * kotlin.math.sin(angle * 2.0).toFloat()
                drawSquareAt(cx, cy, 13f * pulse, phase * 360f, RoyalEmerald)

                // 2. Square orbiting clockwise
                drawSquareAt(
                    x = cx + (kotlin.math.cos(angle) * orbitR).toFloat(),
                    y = cy + (kotlin.math.sin(angle) * orbitR).toFloat(),
                    side = 10.5f,
                    rotDeg = phase * 360f,
                    color = SaudiGold
                )

                // 3. Square orbiting counter-clockwise (opposite direction)
                drawSquareAt(
                    x = cx + (kotlin.math.cos(-angle + Math.PI * 0.5) * orbitR).toFloat(),
                    y = cy + (kotlin.math.sin(-angle + Math.PI * 0.5) * orbitR).toFloat(),
                    side = 10f,
                    rotDeg = -phase * 360f,
                    color = RoyalEmeraldDeep
                )

                // 4. Square gliding along opposing diagonal axis
                val diag = (kotlin.math.sin(angle) * orbitR * 1.1f).toFloat()
                drawSquareAt(
                    x = cx - diag,
                    y = cy + diag,
                    side = 9.5f,
                    rotDeg = phase * 180f,
                    color = Color(0xFF10B981)
                )
            }
            Text(
                text = if (isAr) "جاري تحميل الخريطة..." else "Loading map...",
                style = MaterialTheme.typography.labelLarge,
                color = RoyalEmeraldDeep,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
fun GpsStatusChip(
    telemetry: GpsTelemetry,
    isOnline: Boolean,
    language: AppLanguage,
    onRequestPermission: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isAr = language == AppLanguage.ARABIC
    val (label, dotColor) = when (telemetry.signalState) {
        GpsSignalState.ACTIVE_FIX -> {
            val acc = telemetry.accuracyMeters?.roundToInt()?.let { if (isAr) "±$it م" else "±${it}m" } ?: ""
            val txt = if (isAr) "الموقع متصل $acc".trim() else "GPS Live $acc".trim()
            txt to SaudiEmerald
        }
        GpsSignalState.SEARCHING -> {
            (if (isAr) "جاري تحديد الموقع..." else "Acquiring GPS…") to TrafficModerate
        }
        GpsSignalState.SIGNAL_LOST_RECOVERING -> {
            (if (isAr) "استعادة إشارة الموقع..." else "Recovering GPS…") to TrafficModerate
        }
        GpsSignalState.PROVIDER_DISABLED -> {
            (if (isAr) "الموقع مغلق" else "GPS Off") to AlertRed
        }
        GpsSignalState.PERMISSION_REQUIRED -> {
            (if (isAr) "تفعيل الموقع" else "Enable GPS") to ElectricCyan
        }
    }

    val animatedDot by animateColorAsState(targetValue = dotColor, label = "gps_dot")

    Surface(
        color = CharcoalSurface.copy(alpha = 0.90f),
        shape = RoundedCornerShape(20.dp),
        border = BorderStroke(1.dp, animatedDot.copy(alpha = 0.45f)),
        modifier = modifier
            .minimumInteractiveComponentSize()
            .clickable(enabled = telemetry.signalState == GpsSignalState.PERMISSION_REQUIRED) {
                onRequestPermission()
            }
            .testTag("gps_status_chip")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(animatedDot)
            )
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = TextPrimary,
                maxLines = 1
            )
            if (!isOnline) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(8.dp))
                        .background(SubtleVioletGlow)
                        .padding(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Text(
                        text = if (isAr) "دون إنترنت" else "OFFLINE",
                        style = MaterialTheme.typography.labelSmall,
                        color = SubtleViolet,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }
}

@Composable
fun MapLayerSelectorSheet(
    activeLayer: MapLayer,
    show3DBuildings: Boolean,
    showTraffic: Boolean,
    showTransit: Boolean,
    trafficStatus: TrafficStatus,
    language: AppLanguage,
    onSelectLayer: (MapLayer) -> Unit,
    onToggle3D: () -> Unit,
    onToggleTraffic: () -> Unit,
    onToggleTransit: () -> Unit,
    onDismiss: () -> Unit
) {
    val isAr = language == AppLanguage.ARABIC
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .navigationBarsPadding()
            .testTag("map_layer_selector_sheet")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isAr) "طبقات الخريطة" else "Map Layers",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "Close layers", tint = TextSecondary)
            }
        }
        Spacer(Modifier.height(12.dp))

        // Base map styles grid
        val baseLayers = listOf(
            MapLayer.STANDARD to Icons.Default.Map,
            MapLayer.SATELLITE to Icons.Default.SatelliteAlt,
            MapLayer.TERRAIN to Icons.Default.Terrain,
            MapLayer.NAVIGATION to Icons.Default.Navigation
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            for ((layer, icon) in baseLayers) {
                val selected = activeLayer == layer
                Surface(
                    onClick = { onSelectLayer(layer) },
                    shape = RoundedCornerShape(16.dp),
                    color = if (selected) ElectricCyanGlow else CharcoalCard,
                    border = BorderStroke(1.dp, if (selected) ElectricCyan else CharcoalBorder),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 78.dp)
                        .testTag("layer_${layer.id}")
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = icon,
                            contentDescription = layer.labelEn,
                            tint = if (selected) ElectricCyan else TextSecondary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (isAr) layer.labelAr else layer.labelEn,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (selected) ElectricCyan else TextPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }

        Spacer(Modifier.height(16.dp))
        Text(
            text = if (isAr) "التفاصيل والطبقات التفاعلية" else "Map Details & Overlays",
            style = MaterialTheme.typography.labelLarge,
            color = TextSecondary
        )
        Spacer(Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OverlayToggleTile(
                label = if (isAr) "مبانٍ ثلاثية" else "3D Buildings",
                icon = Icons.Default.LocationCity,
                active = show3DBuildings || activeLayer == MapLayer.BUILDINGS_3D,
                onClick = onToggle3D,
                modifier = Modifier.weight(1f).testTag("toggle_3d_buildings")
            )
            OverlayToggleTile(
                label = if (isAr) "حركة المرور" else "Live Traffic",
                icon = Icons.Default.Traffic,
                active = showTraffic || activeLayer == MapLayer.TRAFFIC,
                onClick = onToggleTraffic,
                modifier = Modifier.weight(1f).testTag("toggle_traffic_layer")
            )
            OverlayToggleTile(
                label = if (isAr) "النقل العام" else "Public Transit",
                icon = Icons.Default.Train,
                active = showTransit || activeLayer == MapLayer.PUBLIC_TRANSIT,
                onClick = onToggleTransit,
                modifier = Modifier.weight(1f).testTag("toggle_transit_layer")
            )
        }

        // Honest Traffic Legend / Unavailability Notice
        if (showTraffic || activeLayer == MapLayer.TRAFFIC) {
            Spacer(Modifier.height(14.dp))
            Surface(
                color = CharcoalCard,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, CharcoalBorder),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(12.dp)) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TrafficLegendDot(Color(0xFF1A73E8), if (isAr) "سالك" else "Clear")
                        TrafficLegendDot(Color(0xFFF9AB00), if (isAr) "زحام خفيف" else "Mild")
                        TrafficLegendDot(Color(0xFFD93025), if (isAr) "ازدحام" else "Heavy")
                    }
                    if (trafficStatus is TrafficStatus.Unavailable) {
                        Spacer(Modifier.height(6.dp))
                        Text(
                            text = if (isAr) trafficStatus.reasonAr else trafficStatus.reasonEn,
                            style = MaterialTheme.typography.bodySmall,
                            color = TrafficModerate
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun OverlayToggleTile(
    label: String,
    icon: ImageVector,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = if (active) SubtleVioletGlow else CharcoalCard,
        border = BorderStroke(1.dp, if (active) SubtleViolet else CharcoalBorder),
        modifier = modifier.heightIn(min = 68.dp)
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = label, tint = if (active) SubtleViolet else TextSecondary, modifier = Modifier.size(22.dp))
            Spacer(Modifier.height(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = if (active) TextPrimary else TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun TrafficLegendDot(color: Color, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(text, style = MaterialTheme.typography.labelSmall, color = TextSecondary)
    }
}

@Composable
fun CommunityReportSheet(
    language: AppLanguage,
    onSubmitReport: (HazardType, String) -> Unit,
    onDismiss: () -> Unit
) {
    val isAr = language == AppLanguage.ARABIC
    var selectedType by remember { mutableStateOf(HazardType.SPEED_CAMERA) }
    var note by remember { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 12.dp)
            .navigationBarsPadding()
            .testTag("community_report_sheet")
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (isAr) "إضافة تنبيه على الطريق" else "Report on Road",
                style = MaterialTheme.typography.titleLarge,
                color = TextPrimary,
                fontWeight = FontWeight.ExtraBold
            )
            IconButton(onClick = onDismiss) {
                Icon(Icons.Default.Close, contentDescription = "Close report", tint = TextSecondary)
            }
        }
        Text(
            text = if (isAr) "اختر نوع التنبيه ليظهر على الخريطة ويصدر نغمة التحذير" else "Select an alert to show on map with proximity audio warning",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary
        )
        Spacer(Modifier.height(14.dp))

        // Exact 5 circular red/orange incident & speed-camera badges (NO stalled vehicle, NO object on road)
        val topRow = listOf(HazardType.CRASH, HazardType.SLOWDOWN, HazardType.CONSTRUCTION)
        val bottomRow = listOf(HazardType.LANE_CLOSURE, HazardType.SPEED_CAMERA)

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            for (hazard in topRow) {
                HazardCircleOption(
                    hazard = hazard,
                    isAr = isAr,
                    isSelected = selectedType == hazard,
                    onClick = { selectedType = hazard },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            for (hazard in bottomRow) {
                HazardCircleOption(
                    hazard = hazard,
                    isAr = isAr,
                    isSelected = selectedType == hazard,
                    onClick = { selectedType = hazard },
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(Modifier.height(14.dp))

        OutlinedTextField(
            value = note,
            onValueChange = { note = it },
            placeholder = {
                Text(if (isAr) "تفاصيل إضافية (اختياري)..." else "Optional note (e.g., right lane closed)…")
            },
            singleLine = true,
            shape = RoundedCornerShape(14.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(14.dp))
        Button(
            onClick = {
                onSubmitReport(selectedType, note)
                onDismiss()
            },
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .testTag("submit_community_report_button"),
            colors = ButtonDefaults.buttonColors(
                containerColor = colorForHazard(selectedType),
                contentColor = NavWhite
            ),
            shape = RoundedCornerShape(16.dp)
        ) {
            Icon(iconForHazard(selectedType), contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text(
                text = if (isAr) "إرسال تنبيه ${selectedType.labelAr}" else "Report ${selectedType.labelEn}",
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(Modifier.height(12.dp))
    }
}

@Composable
private fun HazardCircleOption(
    hazard: HazardType,
    isAr: Boolean,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val badgeColor = colorForHazard(hazard)
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(16.dp),
        color = if (isSelected) badgeColor.copy(alpha = 0.14f) else CharcoalCard,
        border = BorderStroke(if (isSelected) 2.dp else 1.dp, if (isSelected) badgeColor else CharcoalBorder),
        modifier = modifier
            .heightIn(min = 96.dp)
            .testTag("hazard_type_${hazard.id}")
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(CircleShape)
                    .background(badgeColor),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = iconForHazard(hazard),
                    contentDescription = hazard.labelEn,
                    tint = Color.White,
                    modifier = Modifier.size(25.dp)
                )
            }
            Spacer(Modifier.height(7.dp))
            Text(
                text = if (isAr) hazard.labelAr else hazard.labelEn,
                style = MaterialTheme.typography.labelSmall,
                color = if (isSelected) badgeColor else TextPrimary,
                fontWeight = if (isSelected) FontWeight.ExtraBold else FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/**
 * Verified Multi-Photo Gallery (up to 4 real web photos) rendered directly below ETA minutes
 * or inside the selected destination card. Never shows "Searching..." text — simply animates in
 * cleanly once verified photos arrive, with a full-screen Prev/Next lightbox dialog on tap.
 */
@Composable
fun DestinationPhotosGallery(
    photos: List<PlacePhoto>,
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    val isAr = language == AppLanguage.ARABIC
    val context = LocalContext.current
    var lightboxIndex by remember { mutableStateOf<Int?>(null) }

    AnimatedVisibility(
        visible = photos.isNotEmpty(),
        enter = expandVertically() + fadeIn(),
        exit = shrinkVertically() + fadeOut(),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .testTag("destination_photos_gallery"),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PhotoLibrary,
                    contentDescription = null,
                    tint = RoyalEmerald,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = if (isAr) "صور المكان (${photos.size})" else "Place Photos (${photos.size})",
                    style = MaterialTheme.typography.labelLarge,
                    color = RoyalEmeraldDeep,
                    fontWeight = FontWeight.Bold
                )
            }
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                itemsIndexed(photos, key = { _, p -> p.id }) { idx, photo ->
                    val req = remember(photo.thumbnailUrl) {
                        ImageRequest.Builder(context)
                            .data(photo.thumbnailUrl)
                            .addHeader("User-Agent", PlacePhotoEngine.USER_AGENT)
                            .crossfade(true)
                            .build()
                    }
                    Surface(
                        onClick = { lightboxIndex = idx },
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, SaudiGoldBorder.copy(alpha = 0.65f)),
                        shadowElevation = 3.dp,
                        color = CharcoalCard,
                        modifier = Modifier
                            .width(142.dp)
                            .height(96.dp)
                            .testTag("destination_photo_item_$idx")
                    ) {
                        AsyncImage(
                            model = req,
                            contentDescription = photo.caption,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
            }
        }
    }

    val openIdx = lightboxIndex
    if (openIdx != null && photos.isNotEmpty()) {
        val safeIdx = openIdx.coerceIn(0, photos.lastIndex)
        val currentPhoto = photos[safeIdx]
        val fullReq = remember(currentPhoto.fullUrl) {
            ImageRequest.Builder(context)
                .data(currentPhoto.fullUrl)
                .addHeader("User-Agent", PlacePhotoEngine.USER_AGENT)
                .crossfade(true)
                .build()
        }
        Dialog(
            onDismissRequest = { lightboxIndex = null },
            properties = DialogProperties(usePlatformDefaultWidth = false)
        ) {
            Surface(
                color = Color(0xEE0C1612),
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("photo_lightbox_dialog")
            ) {
                Box(modifier = Modifier.fillMaxSize().padding(16.dp)) {
                    AsyncImage(
                        model = fullReq,
                        contentDescription = currentPhoto.caption,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(0.76f)
                            .align(Alignment.Center)
                            .clip(RoundedCornerShape(18.dp))
                    )

                    Row(
                        modifier = Modifier
                            .align(Alignment.TopCenter)
                            .fillMaxWidth()
                            .statusBarsPadding(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            color = RoyalEmeraldDeep.copy(alpha = 0.88f),
                            shape = RoundedCornerShape(50),
                            border = BorderStroke(1.dp, SaudiGoldBright.copy(alpha = 0.5f))
                        ) {
                            Text(
                                text = "${safeIdx + 1} / ${photos.size}",
                                style = MaterialTheme.typography.labelLarge,
                                color = NavWhite,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                            )
                        }
                        Surface(
                            onClick = { lightboxIndex = null },
                            color = CharcoalSurface.copy(alpha = 0.92f),
                            shape = CircleShape,
                            modifier = Modifier.size(48.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(Icons.Default.Close, contentDescription = "Close photo", tint = TextPrimary)
                            }
                        }
                    }

                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            .navigationBarsPadding(),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        if (photos.size > 1) {
                            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                                FilledTonalIconButton(
                                    onClick = { lightboxIndex = (safeIdx - 1 + photos.size) % photos.size },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Previous photo")
                                }
                                FilledTonalIconButton(
                                    onClick = { lightboxIndex = (safeIdx + 1) % photos.size },
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = "Next photo")
                                }
                            }
                        }
                        if (currentPhoto.caption.isNotBlank()) {
                            Text(
                                text = currentPhoto.caption,
                                style = MaterialTheme.typography.bodySmall,
                                color = NavWhite.copy(alpha = 0.92f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }
    }
}
