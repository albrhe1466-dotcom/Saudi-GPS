package com.example.ui.components

import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.DirectionsWalk
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.DirectionsBus
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage
import com.example.model.GeoMath
import com.example.model.TransitLeg
import com.example.model.TransitLegType
import com.example.ui.theme.*
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

/**
 * Official-style circular Riyadh Metro logo emblem (front-view metro train inside circular badge),
 * used on the Transit mode switcher chip and multimodal Riyadh Metro + Bus timeline sheet.
 */
@Composable
fun RiyadhMetroLogoBadge(
    selected: Boolean = false,
    size: Dp = 24.dp,
    accentColor: Color? = null,
    modifier: Modifier = Modifier
) {
    val ringColor = accentColor ?: if (selected) RoyalEmerald else Color(0xFF1F2937)
    val bgColor = if (selected) NavWhite else Color.White

    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(bgColor),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(1.5.dp)) {
            val w = this.size.width
            val h = this.size.height
            val cx = w / 2f
            val cy = h / 2f
            val r = minOf(w, h) * 0.46f

            // Outer circular medallion ring
            drawCircle(
                color = ringColor,
                radius = r,
                center = Offset(cx, cy),
                style = Stroke(width = w * 0.085f)
            )

            // Stylized Riyadh Metro aerodynamic train body
            val bodyW = w * 0.44f
            val bodyH = h * 0.48f
            val bodyLeft = cx - bodyW / 2f
            val bodyTop = cy - bodyH * 0.56f
            drawRoundRect(
                color = ringColor,
                topLeft = Offset(bodyLeft, bodyTop),
                size = Size(bodyW, bodyH),
                cornerRadius = CornerRadius(w * 0.14f, w * 0.14f)
            )

            // Curved panoramic front windshield
            drawRoundRect(
                color = Color.White,
                topLeft = Offset(bodyLeft + bodyW * 0.14f, bodyTop + bodyH * 0.18f),
                size = Size(bodyW * 0.72f, bodyH * 0.36f),
                cornerRadius = CornerRadius(w * 0.07f, w * 0.07f)
            )

            // Twin metro LED headlights
            val lightR = w * 0.052f
            drawCircle(
                color = Color.White,
                radius = lightR,
                center = Offset(cx - bodyW * 0.24f, bodyTop + bodyH * 0.76f)
            )
            drawCircle(
                color = Color.White,
                radius = lightR,
                center = Offset(cx + bodyW * 0.24f, bodyTop + bodyH * 0.76f)
            )

            // Converging metro rails underneath
            drawLine(
                color = ringColor,
                start = Offset(cx - bodyW * 0.26f, bodyTop + bodyH + h * 0.03f),
                end = Offset(cx - bodyW * 0.42f, cy + r * 0.80f),
                strokeWidth = w * 0.07f,
                cap = StrokeCap.Round
            )
            drawLine(
                color = ringColor,
                start = Offset(cx + bodyW * 0.26f, bodyTop + bodyH + h * 0.03f),
                end = Offset(cx + bodyW * 0.42f, cy + r * 0.80f),
                strokeWidth = w * 0.07f,
                cap = StrokeCap.Round
            )
        }
    }
}

/**
 * Google Maps–style Multimodal Riyadh Metro & Riyadh Bus Transit Timeline Sheet:
 * - Top compact leg summary strip (`Walk 6m > [231] > Walk 3m > [Metro 1] > Walk 2m`)
 * - Vertical color-coded timeline with dotted walking connectors, green Riyadh Bus pills,
 *   official colored Metro 1–6 pills with the Riyadh Metro logo, stop counts, and scheduled times.
 */
@Composable
fun MultimodalTransitTimelineCard(
    legs: List<TransitLeg>,
    language: AppLanguage,
    modifier: Modifier = Modifier
) {
    if (legs.isEmpty()) return
    val isAr = language == AppLanguage.ARABIC
    var expanded by remember(legs) { mutableStateOf(true) }

    val baseMillis = remember(legs) { System.currentTimeMillis() }
    val timeFormatter = remember(language) {
        SimpleDateFormat("h:mm a", if (isAr) Locale("ar", "SA") else Locale.US)
    }

    Surface(
        color = CharcoalCard,
        shape = RoundedCornerShape(18.dp),
        border = BorderStroke(1.1.dp, SaudiGoldBorder.copy(alpha = 0.7f)),
        modifier = modifier
            .fillMaxWidth()
            .animateContentSize(spring(stiffness = Spring.StiffnessMediumLow, dampingRatio = 0.86f))
            .testTag("multimodal_transit_timeline")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // 1. Top Horizontal Leg Summary Strip (matches user screenshots!)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                LazyRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.weight(1f)
                ) {
                    itemsIndexed(legs) { idx, leg ->
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            when (leg.type) {
                                TransitLegType.WALK -> {
                                    val mins = (leg.durationSeconds / 60.0).roundToInt().coerceAtLeast(1)
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.DirectionsWalk,
                                        contentDescription = "Walk",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = "$mins",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = TextSecondary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                                TransitLegType.BUS -> {
                                    Icon(
                                        imageVector = Icons.Default.DirectionsBus,
                                        contentDescription = "Riyadh Bus",
                                        tint = Color(0xFF4B7A22),
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Surface(
                                        color = Color(leg.badgeColorHex),
                                        shape = RoundedCornerShape(7.dp)
                                    ) {
                                        Text(
                                            text = leg.badgeCode,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = Color(0xFF102A12),
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                TransitLegType.METRO -> {
                                    RiyadhMetroLogoBadge(selected = false, size = 20.dp)
                                    Surface(
                                        color = Color(leg.badgeColorHex),
                                        shape = RoundedCornerShape(7.dp)
                                    ) {
                                        Text(
                                            text = leg.badgeCode,
                                            style = MaterialTheme.typography.labelSmall,
                                            color = if (leg.badgeColorHex == 0xFFF5C400L) Color(0xFF1A1A1A) else NavWhite,
                                            fontWeight = FontWeight.ExtraBold,
                                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                            }
                            if (idx < legs.lastIndex) {
                                Icon(
                                    imageVector = if (isAr) Icons.Default.ChevronLeft else Icons.Default.ChevronRight,
                                    contentDescription = null,
                                    tint = TextMuted,
                                    modifier = Modifier.size(14.dp)
                                )
                            }
                        }
                    }
                }
                TextButton(
                    onClick = { expanded = !expanded },
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("transit_timeline_toggle")
                ) {
                    Text(
                        text = if (expanded) {
                            if (isAr) "إخفاء" else "Hide"
                        } else {
                            if (isAr) "التفاصيل" else "Steps"
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = RoyalEmerald,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            // 2. Vertical Color-Coded Timeline
            if (expanded) {
                HorizontalDivider(color = CharcoalBorder)
                var elapsedSec = 0.0
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    legs.forEachIndexed { idx, leg ->
                        val depTime = timeFormatter.format(Date(baseMillis + (elapsedSec * 1000.0).toLong()))
                        elapsedSec += leg.durationSeconds
                        val arrTime = timeFormatter.format(Date(baseMillis + (elapsedSec * 1000.0).toLong()))
                        TransitTimelineLegRow(
                            leg = leg,
                            departureClock = depTime,
                            arrivalClock = arrTime,
                            isFirst = idx == 0,
                            isLast = idx == legs.lastIndex,
                            isAr = isAr,
                            language = language
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun TransitTimelineLegRow(
    leg: TransitLeg,
    departureClock: String,
    arrivalClock: String,
    isFirst: Boolean,
    isLast: Boolean,
    isAr: Boolean,
    language: AppLanguage
) {
    val legColor = Color(leg.badgeColorHex)
    val mins = (leg.durationSeconds / 60.0).roundToInt().coerceAtLeast(1)
    val distLabel = GeoMath.formatDistance(leg.distanceMeters, com.example.model.DistanceUnit.KILOMETERS, language)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalAlignment = Alignment.Top
    ) {
        // Left/Start vertical timeline rail (dotted for Walk, solid colored track for Metro/Bus)
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.width(28.dp)
        ) {
            when (leg.type) {
                TransitLegType.WALK -> {
                    if (isFirst) {
                        Box(
                            modifier = Modifier
                                .size(12.dp)
                                .clip(CircleShape)
                                .background(Color(0xFF1A73E8))
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    repeat(2) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFB0BEC5))
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.DirectionsWalk,
                        contentDescription = null,
                        tint = TextSecondary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(Modifier.height(4.dp))
                    repeat(2) {
                        Box(
                            modifier = Modifier
                                .size(5.dp)
                                .clip(CircleShape)
                                .background(Color(0xFFB0BEC5))
                        )
                        Spacer(Modifier.height(4.dp))
                    }
                }
                TransitLegType.BUS -> {
                    Surface(
                        color = Color.White,
                        shape = CircleShape,
                        border = BorderStroke(1.5.dp, legColor),
                        modifier = Modifier.size(24.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.Default.DirectionsBus,
                                contentDescription = null,
                                tint = Color(0xFF2E5913),
                                modifier = Modifier.size(15.dp)
                            )
                        }
                    }
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height(54.dp)
                            .background(legColor)
                    )
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(legColor)
                    )
                }
                TransitLegType.METRO -> {
                    RiyadhMetroLogoBadge(selected = false, size = 24.dp)
                    Box(
                        modifier = Modifier
                            .width(6.dp)
                            .height(58.dp)
                            .background(legColor)
                    )
                    Box(
                        modifier = Modifier
                            .size(12.dp)
                            .clip(CircleShape)
                            .background(Color.White)
                            .padding(2.dp)
                            .clip(CircleShape)
                            .background(legColor)
                    )
                }
            }
        }

        // Right/Main leg details (stop names, line badge, scheduled time, stop count)
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            if (leg.type == TransitLegType.WALK) {
                Text(
                    text = if (isAr) {
                        "المشي ($distLabel) لمدة $mins د"
                    } else {
                        "Walk ($distLabel) • $mins min"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextPrimary,
                    fontWeight = FontWeight.SemiBold
                )
                if (isLast) {
                    Text(
                        text = if (isAr) (leg.alightingAr ?: leg.titleAr) else (leg.alightingEn ?: leg.titleEn),
                        style = MaterialTheme.typography.labelMedium,
                        color = RoyalEmeraldDeep,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isAr) leg.titleAr else leg.titleEn,
                        style = MaterialTheme.typography.titleSmall,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = departureClock,
                        style = MaterialTheme.typography.labelMedium,
                        color = TextPrimary,
                        fontWeight = FontWeight.Bold
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Surface(
                        color = legColor,
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = leg.badgeCode,
                            style = MaterialTheme.typography.labelSmall,
                            color = if (leg.type == TransitLegType.BUS || leg.badgeColorHex == 0xFFF5C400L) {
                                Color(0xFF102A12)
                            } else {
                                NavWhite
                            },
                            fontWeight = FontWeight.ExtraBold,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = if (isAr) leg.subtitleAr else leg.subtitleEn,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Schedule,
                        contentDescription = null,
                        tint = RoyalEmerald,
                        modifier = Modifier.size(13.dp)
                    )
                    Text(
                        text = if (isAr) {
                            "وفق الجدول المحدّد (كل ${leg.headwayMinutes} د) • ${leg.stopCount} محطات ($mins د)"
                        } else {
                            "Scheduled (every ${leg.headwayMinutes} min) • ${leg.stopCount} stops ($mins min)"
                        },
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = if (isAr) (leg.alightingAr ?: leg.subtitleAr) else (leg.alightingEn ?: leg.subtitleEn),
                        style = MaterialTheme.typography.labelLarge,
                        color = RoyalEmeraldDeep,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f)
                    )
                    Text(
                        text = arrivalClock,
                        style = MaterialTheme.typography.labelSmall,
                        color = TextMuted
                    )
                }
            }
        }
    }
}
