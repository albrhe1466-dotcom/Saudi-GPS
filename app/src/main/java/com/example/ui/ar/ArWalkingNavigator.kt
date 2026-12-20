package com.example.ui.ar

import android.Manifest
import android.content.pm.PackageManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.camera.core.CameraSelector
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.Explore
import androidx.compose.material.icons.filled.Navigation
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.example.model.*
import com.example.ui.theme.*
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * REAL LIFE MODE — MODE C: Augmented Reality Walking Navigation.
 *
 * Uses live CameraX viewfinder + hardware compass/rotation-vector orientation sensors +
 * real GPS bearing & distance to project floating 3D directional arrows, turn distance,
 * street labels, and azimuth-locked destination beacons.
 *
 * Falls back cleanly to standard walking navigation if camera permission is denied
 * or device hardware is unavailable.
 */
@Composable
fun ArWalkingNavigator(
    gpsTelemetry: GpsTelemetry,
    devicePitchDegrees: Float,
    activeSession: ActiveNavigationSession?,
    selectedPlace: SaudiPlace?,
    language: AppLanguage,
    distanceUnit: DistanceUnit,
    hasCompassSensor: Boolean,
    onFallbackToStandardWalking: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val isAr = language == AppLanguage.ARABIC

    var hasCameraPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    var cameraError by remember { mutableStateOf<String?>(null) }

    val cameraPermissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasCameraPermission = granted
    }

    val targetPlace = activeSession?.activeRoute?.destination ?: selectedPlace
    val nextStep = activeSession?.activeRoute?.steps?.getOrNull(activeSession.currentStepIndex)
    val targetPoint = nextStep?.location ?: targetPlace?.location

    val currentGps = gpsTelemetry.displayLocation
    val bearingToTarget: Float? = remember(currentGps, targetPoint) {
        if (currentGps != null && targetPoint != null) {
            GeoMath.bearingDegrees(currentGps, targetPoint)
        } else null
    }
    val distanceToTarget: Double? = remember(currentGps, targetPoint) {
        if (currentGps != null && targetPoint != null) {
            GeoMath.distanceMeters(currentGps, targetPoint)
        } else null
    }

    // Relative angle between where the phone camera is pointing and the target bearing (-180..+180)
    val relativeAngle = remember(bearingToTarget, gpsTelemetry.compassHeadingDegrees) {
        if (bearingToTarget != null) {
            GeoMath.normalizeAngleDiff(bearingToTarget, gpsTelemetry.compassHeadingDegrees)
        } else 0f
    }

    val infiniteTransition = rememberInfiniteTransition(label = "ar_anim")
    val chevronShift by infiniteTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "chevron_flow"
    )
    val beaconFloat by infiniteTransition.animateFloat(
        initialValue = -8f,
        targetValue = 8f,
        animationSpec = infiniteRepeatable(
            animation = tween(1600, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "beacon_float"
    )

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(CharcoalVoid)
            .testTag("ar_walking_navigator")
    ) {
        if (hasCameraPermission && cameraError == null) {
            // Live CameraX Preview
            AndroidView(
                factory = { ctx ->
                    val previewView = PreviewView(ctx).apply {
                        scaleType = PreviewView.ScaleType.FILL_CENTER
                    }
                    val providerFuture = ProcessCameraProvider.getInstance(ctx)
                    providerFuture.addListener({
                        runCatching {
                            val cameraProvider = providerFuture.get()
                            val preview = Preview.Builder().build().also {
                                it.surfaceProvider = previewView.surfaceProvider
                            }
                            cameraProvider.unbindAll()
                            cameraProvider.bindToLifecycle(
                                lifecycleOwner,
                                CameraSelector.DEFAULT_BACK_CAMERA,
                                preview
                            )
                        }.onFailure { err ->
                            cameraError = err.localizedMessage ?: "Camera unavailable"
                        }
                    }, ContextCompat.getMainExecutor(ctx))
                    previewView
                },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            // Clean Permission / Hardware Fallback Card
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(listOf(CharcoalVoid, Color(0xFF101929), CharcoalVoid))
                    )
                    .padding(28.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Box(
                    modifier = Modifier
                        .size(72.dp)
                        .clip(CircleShape)
                        .background(ElectricCyanGlow)
                        .border(1.dp, ElectricCyan, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (cameraError != null) Icons.Default.Warning else Icons.Default.CameraAlt,
                        contentDescription = null,
                        tint = ElectricCyan,
                        modifier = Modifier.size(34.dp)
                    )
                }
                Spacer(Modifier.height(16.dp))
                Text(
                    text = when {
                        cameraError != null && isAr -> "الكاميرا أو الواقع المعزز غير متوفر على هذا الجهاز"
                        cameraError != null -> "Camera / AR Hardware Unavailable"
                        isAr -> "مطلوب إذن الكاميرا للملاحة بالواقع المعزز"
                        else -> "Camera Permission Required for AR Walking"
                    },
                    style = MaterialTheme.typography.titleLarge,
                    color = TextPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = if (isAr) {
                        "وجّه الكاميرا نحو الشارع لعرض أسهم الاتجاه العائمة وأسماء الشوارع، أو انتقل للملاحة القياسية للمشي."
                    } else {
                        "Point your camera down the street to see floating 3D turn arrows, street names, and distance markers—or switch to standard walking navigation."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    textAlign = TextAlign.Center
                )
                Spacer(Modifier.height(20.dp))
                if (!hasCameraPermission && cameraError == null) {
                    Button(
                        onClick = { cameraPermissionLauncher.launch(Manifest.permission.CAMERA) },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(52.dp)
                            .testTag("grant_camera_permission_button"),
                        colors = ButtonDefaults.buttonColors(containerColor = ElectricCyan, contentColor = CharcoalVoid),
                        shape = RoundedCornerShape(16.dp)
                    ) {
                        Icon(Icons.Default.CameraAlt, contentDescription = null)
                        Spacer(Modifier.width(8.dp))
                        Text(if (isAr) "تفعيل الكاميرا للواقع المعزز" else "Enable AR Camera")
                    }
                    Spacer(Modifier.height(12.dp))
                }
                OutlinedButton(
                    onClick = onFallbackToStandardWalking,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("fallback_standard_walking_button"),
                    shape = RoundedCornerShape(16.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.DirectionsWalk, contentDescription = null, tint = ElectricCyan)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        if (isAr) "التبديل إلى ملاحة المشي القياسية" else "Switch to Standard Walking Map",
                        color = TextPrimary
                    )
                }
            }
        }

        // === LIVE AR HUD OVERLAY (Rendered when Camera is active) ===
        if (hasCameraPermission && cameraError == null) {
            // 1. Perspective 3D Ground Chevrons & Azimuth-Tracked Floating Beacon
            Canvas(modifier = Modifier.fillMaxSize()) {
                val w = size.width
                val h = size.height
                val centerX = w / 2f

                // Horizon gradient scrim for readability
                drawRect(
                    brush = Brush.verticalGradient(
                        colors = listOf(CharcoalVoid.copy(alpha = 0.65f), Color.Transparent, CharcoalVoid.copy(alpha = 0.72f))
                    )
                )

                // Project relative bearing onto horizontal camera FOV (~64 degrees)
                val clampedAngle = relativeAngle.coerceIn(-45f, 45f)
                val targetScreenX = centerX + (clampedAngle / 35f) * (w * 0.42f)
                val horizonY = (h * 0.42f + (devicePitchDegrees.coerceIn(-35f, 35f) * 3f)).coerceIn(h * 0.25f, h * 0.56f)

                // Draw 4 animated 3D perspective directional chevrons leading toward the target bearing
                if (targetPoint != null && currentGps != null) {
                    for (i in 0..3) {
                        val t = ((i / 4f) + chevronShift * 0.25f) % 1f
                        val y = h * 0.80f - t * (h * 0.80f - horizonY - 40f)
                        val x = centerX + (targetScreenX - centerX) * t
                        val halfSpan = (1f - t * 0.65f) * 76f
                        val depth = (1f - t * 0.65f) * 28f
                        val alpha = (1f - abs(t - 0.5f) * 1.4f).coerceIn(0.2f, 0.95f)

                        val chevron = Path().apply {
                            moveTo(x - halfSpan, y + depth)
                            lineTo(x, y - depth)
                            lineTo(x + halfSpan, y + depth)
                        }
                        drawPath(
                            path = chevron,
                            color = ElectricCyan.copy(alpha = alpha * 0.35f),
                            style = Stroke(width = 18f * (1f - t * 0.4f), cap = StrokeCap.Round)
                        )
                        drawPath(
                            path = chevron,
                            color = ElectricCyan.copy(alpha = alpha),
                            style = Stroke(width = 7f * (1f - t * 0.4f), cap = StrokeCap.Round)
                        )
                    }

                    // Destination floating beacon line & anchor dot
                    val beaconY = horizonY - 48f + beaconFloat
                    drawLine(
                        color = ElectricCyan.copy(alpha = 0.7f),
                        start = Offset(targetScreenX, beaconY + 26f),
                        end = Offset(targetScreenX, horizonY + 18f),
                        strokeWidth = 3f
                    )
                    drawCircle(
                        color = ElectricCyan.copy(alpha = 0.28f),
                        radius = 30f,
                        center = Offset(targetScreenX, beaconY)
                    )
                    drawCircle(
                        color = ElectricCyan,
                        radius = 12f,
                        center = Offset(targetScreenX, beaconY)
                    )
                }
            }

            // 2. Top Live Compass Ribbon & Guidance Card
            Column(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 14.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Compass telemetry pill
                Surface(
                    color = CharcoalVoid.copy(alpha = 0.78f),
                    shape = RoundedCornerShape(20.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(Icons.Default.Explore, contentDescription = null, tint = ElectricCyan, modifier = Modifier.size(16.dp))
                        Text(
                            text = "${gpsTelemetry.compassHeadingDegrees.roundToInt()}° ${cardinalLabel(gpsTelemetry.compassHeadingDegrees, isAr)}",
                            style = MaterialTheme.typography.labelLarge,
                            color = TextPrimary
                        )
                        if (!hasCompassSensor) {
                            Text(
                                text = if (isAr) "• بدون بوصلة" else "• No Compass",
                                style = MaterialTheme.typography.labelSmall,
                                color = TrafficModerate
                            )
                        }
                    }
                }

                Spacer(Modifier.height(10.dp))

                // Floating Street & Distance Guidance Card
                Surface(
                    color = CharcoalSurface.copy(alpha = 0.88f),
                    shape = RoundedCornerShape(20.dp),
                    border = androidx.compose.foundation.BorderStroke(1.dp, ElectricCyan.copy(alpha = 0.5f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(14.dp))
                                .background(ElectricCyan),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(
                                imageVector = Icons.Default.Navigation,
                                contentDescription = null,
                                tint = CharcoalVoid,
                                modifier = Modifier.size(26.dp)
                            )
                        }
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = when {
                                    currentGps == null -> if (isAr) "بانتظار إشارة الموقع الفعلية..." else "Waiting for live GPS fix..."
                                    nextStep != null -> nextStep.instruction(language)
                                    targetPlace != null -> if (isAr) "اتجه نحو ${targetPlace.displayName(language)}" else "Walk toward ${targetPlace.displayName(language)}"
                                    else -> if (isAr) "اختر وجهة لعرض أسهم الواقع المعزز" else "Select a destination for AR arrows"
                                },
                                style = MaterialTheme.typography.titleMedium,
                                color = TextPrimary,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(2.dp))
                            val sub = when {
                                distanceToTarget != null && targetPlace != null -> {
                                    val distStr = GeoMath.formatDistance(distanceToTarget, distanceUnit, language)
                                    val turnHint = when {
                                        relativeAngle < -25f -> if (isAr) "أدر الهاتف يساراً" else "Turn phone left"
                                        relativeAngle > 25f -> if (isAr) "أدر الهاتف يميناً" else "Turn phone right"
                                        else -> if (isAr) "أمامك مباشرة" else "Straight ahead"
                                    }
                                    "$distStr • $turnHint • ${nextStep?.roadName(language) ?: targetPlace.displayName(language)}"
                                }
                                else -> if (isAr) "وضع الكاميرا الحية مفعل" else "Live CameraX + Sensor AR Active"
                            }
                            Text(
                                text = sub,
                                style = MaterialTheme.typography.bodyMedium,
                                color = ElectricCyan
                            )
                        }
                    }
                }
            }

            // 3. Bottom Quick Switch to Standard Walking Map
            Surface(
                color = CharcoalVoid.copy(alpha = 0.82f),
                shape = RoundedCornerShape(18.dp),
                border = androidx.compose.foundation.BorderStroke(1.dp, CharcoalBorder),
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(16.dp)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = if (isAr) "توجيه المشي بالواقع المعزز" else "AR Walking Guidance",
                        style = MaterialTheme.typography.labelLarge,
                        color = TextSecondary
                    )
                    TextButton(
                        onClick = onFallbackToStandardWalking,
                        modifier = Modifier.testTag("ar_switch_standard_walk")
                    ) {
                        Text(if (isAr) "خريطة المشي" else "2D Walk Map", color = ElectricCyan)
                    }
                }
            }
        }
    }
}

private fun cardinalLabel(deg: Float, isAr: Boolean): String {
    val norm = ((deg % 360f) + 360f) % 360f
    return when {
        norm < 22.5f || norm >= 337.5f -> if (isAr) "شمال" else "N"
        norm < 67.5f -> if (isAr) "شمال شرق" else "NE"
        norm < 112.5f -> if (isAr) "شرق" else "E"
        norm < 157.5f -> if (isAr) "جنوب شرق" else "SE"
        norm < 202.5f -> if (isAr) "جنوب" else "S"
        norm < 247.5f -> if (isAr) "جنوب غرب" else "SW"
        norm < 292.5f -> if (isAr) "غرب" else "W"
        else -> if (isAr) "شمال غرب" else "NW"
    }
}
