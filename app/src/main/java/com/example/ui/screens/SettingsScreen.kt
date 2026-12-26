package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.model.*
import com.example.ui.components.ConstructionWorkerStickManIcon
import com.example.ui.theme.*
import com.example.viewmodel.SaudiGpsUiState
import kotlin.math.roundToInt

@Composable
fun SettingsScreen(
    uiState: SaudiGpsUiState,
    onSetLanguage: (AppLanguage) -> Unit,
    onSetDistanceUnit: (DistanceUnit) -> Unit,
    onSetVoiceGuidance: (Boolean) -> Unit,
    onTestArabicVoice: () -> Unit,
    onTestCameraChime: () -> Unit,
    onTestHazardChime: () -> Unit,
    onTestConstructionChime: () -> Unit = {},
    onSelectVoiceId: (String) -> Unit = {},
    onSelectVoiceStylePreset: (VoiceStylePreset) -> Unit = {},
    onSetRealisticMode: (Boolean) -> Unit,
    onSetDefaultMapLayer: (MapLayer) -> Unit = {},
    onSetAutoReroute: (Boolean) -> Unit,
    onSetMapMatching: (Boolean) -> Unit,
    onSetForceOffline: (Boolean) -> Unit,
    onClearTileCache: () -> Unit,
    onRequestLocationPermission: () -> Unit,
    onCheckForUpdate: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val isAr = uiState.settings.language == AppLanguage.ARABIC
    val gps = uiState.gpsTelemetry
    val cacheMb = uiState.cacheSizeBytes / (1024.0 * 1024.0)

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(CharcoalVoid)
            .statusBarsPadding()
            .testTag("settings_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Surface(
                color = NavWhite,
                shape = RoundedCornerShape(24.dp),
                border = BorderStroke(1.dp, RoyalEmerald.copy(alpha = 0.16f)),
                shadowElevation = 4.dp,
                modifier = Modifier.fillMaxWidth().testTag("settings_brand_header")
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Surface(
                        color = NavWhite,
                        shape = RoundedCornerShape(16.dp),
                        border = BorderStroke(1.dp, SaudiGoldBorder.copy(alpha = 0.55f)),
                        shadowElevation = 2.dp,
                        modifier = Modifier.size(56.dp)
                    ) {
                        Image(
                            painter = painterResource(id = R.drawable.ic_saudi_gps_emblem),
                            contentDescription = "Saudi GPS Logo",
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize().padding(3.dp)
                        )
                    }
                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = if (isAr) "جي بي إس السعودي" else "Saudi GPS",
                            style = MaterialTheme.typography.titleLarge,
                            color = RoyalEmeraldDeep,
                            fontWeight = FontWeight.ExtraBold
                        )
                        Text(
                            text = if (isAr) {
                                "الإعدادات وحالة الأقمار • الإصدار ${com.example.BuildConfig.VERSION_NAME}"
                            } else {
                                "Settings & GPS Diagnostics • Version ${com.example.BuildConfig.VERSION_NAME}"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onCheckForUpdate,
                        shape = RoundedCornerShape(14.dp),
                        border = BorderStroke(1.dp, RoyalEmerald.copy(alpha = 0.45f)),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                        modifier = Modifier.testTag("settings_check_update_button")
                    ) {
                        Icon(
                            imageVector = Icons.Default.SystemUpdate,
                            contentDescription = if (isAr) "التحقق من التحديث" else "Check for update",
                            tint = RoyalEmerald,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (isAr) "تحديث" else "Update",
                            style = MaterialTheme.typography.labelSmall,
                            color = RoyalEmeraldDeep,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }
            }
        }

        // 1. Language Switcher (100% Pure Single-Language Labels)
        item {
            SettingsCard(title = if (isAr) "اللغة واتجاه العرض" else "Language & Layout Direction") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    val langs = if (isAr) {
                        listOf(
                            AppLanguage.ARABIC to "العربية",
                            AppLanguage.ENGLISH to "الإنجليزية"
                        )
                    } else {
                        listOf(
                            AppLanguage.ARABIC to "Arabic",
                            AppLanguage.ENGLISH to "English"
                        )
                    }
                    for ((lang, label) in langs) {
                        val selected = uiState.settings.language == lang
                        Surface(
                            onClick = { onSetLanguage(lang) },
                            color = if (selected) RoyalEmeraldGlow else CharcoalElevated,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.5.dp, if (selected) SaudiGold else CharcoalBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("lang_${lang.code}")
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = label,
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (selected) RoyalEmerald else TextPrimary,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }
            }
        }

        // 2. Default Map Layer (Satellite Default) & Realistic 3D Controls
        item {
            SettingsCard(title = if (isAr) "طبقة الخريطة الافتراضية وتفضيلات الملاحة" else "Default Map Layer & Navigation") {
                Text(
                    text = if (isAr) "طبقة الخريطة الافتراضية" else "Default Map Layer",
                    style = MaterialTheme.typography.labelLarge,
                    color = RoyalEmeraldDeep,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = if (isAr) {
                        "وضع القمر الصناعي عالي الدقة هو الافتراضي لعرض أوضح للشوارع والمباني دون تشويش"
                    } else {
                        "High-resolution Satellite Mode is the default layer for crisp, unblurred roads and buildings"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary
                )
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    val layerChoices = listOf(
                        MapLayer.SATELLITE,
                        MapLayer.STANDARD,
                        MapLayer.TERRAIN
                    )
                    for (layer in layerChoices) {
                        val selected = uiState.settings.defaultMapLayer == layer
                        Surface(
                            onClick = { onSetDefaultMapLayer(layer) },
                            color = if (selected) RoyalEmeraldGlow else CharcoalElevated,
                            shape = RoundedCornerShape(14.dp),
                            border = BorderStroke(1.5.dp, if (selected) SaudiGold else CharcoalBorder),
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .testTag("setting_default_layer_${layer.id}")
                        ) {
                            Box(contentAlignment = Alignment.Center, modifier = Modifier.padding(horizontal = 6.dp)) {
                                Text(
                                    text = if (isAr) layer.labelAr else layer.labelEn,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) RoyalEmerald else TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
                HorizontalDivider(color = CharcoalBorder, modifier = Modifier.padding(vertical = 10.dp))
                Surface(
                    color = if (uiState.settings.realisticModeEnabled) RoyalEmeraldGlow else CharcoalElevated,
                    shape = RoundedCornerShape(16.dp),
                    border = BorderStroke(
                        1.5.dp,
                        if (uiState.settings.realisticModeEnabled) SaudiGold else CharcoalBorder
                    ),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Box(modifier = Modifier.padding(12.dp)) {
                        SettingToggleRow(
                            title = if (isAr) "الوضع الواقعي ثلاثي الأبعاد" else "Realistic 3D Mode",
                            subtitle = if (isAr) {
                                "إضافة المنظور ثلاثي الأبعاد المائل والمباني المجسمة فوق خريطة القمر الصناعي"
                            } else {
                                "Adds tilted 3D driving view and extruded landmarks on top of HD Satellite imagery"
                            },
                            checked = uiState.settings.realisticModeEnabled,
                            onCheckedChange = onSetRealisticMode,
                            testTag = "setting_realistic_mode_toggle"
                        )
                    }
                }
                HorizontalDivider(color = CharcoalBorder, modifier = Modifier.padding(vertical = 10.dp))
                SettingToggleRow(
                    title = if (isAr) "إعادة التوجيه التلقائي عبر الأقمار" else "Automatic GPS Rerouting",
                    subtitle = if (isAr) "إعادة حساب المسار تلقائياً عند الانعطاف أو الانحراف — يعمل بالإنترنت ودون إنترنت" else "Recalculates automatically when you turn off-route — pure GPS online & offline",
                    checked = uiState.settings.autoRerouteEnabled,
                    onCheckedChange = onSetAutoReroute,
                    testTag = "setting_reroute_toggle"
                )
                HorizontalDivider(color = CharcoalBorder, modifier = Modifier.padding(vertical = 8.dp))
                SettingToggleRow(
                    title = if (isAr) "مطابقة الموقع مع الطريق" else "Road Network Map Matching",
                    subtitle = if (isAr) "تثبيت سهم الملاحة ثلاثي الأبعاد بدقة على المسار النشط" else "Snap 3D navigation arrow smoothly onto active road geometry",
                    checked = uiState.settings.mapMatchingEnabled,
                    onCheckedChange = onSetMapMatching,
                    testTag = "setting_mapmatch_toggle"
                )
                HorizontalDivider(color = CharcoalBorder, modifier = Modifier.padding(vertical = 8.dp))
                SettingToggleRow(
                    title = if (isAr) "وضع عدم الاتصال الإجباري" else "Force Offline Mode",
                    subtitle = if (isAr) "استخدام خرائط السعودية المحلية وجميع المدن والمحافظات دون إنترنت" else "Use offline Saudi maps, all 13 provinces & offline routing only",
                    checked = uiState.settings.forceOfflineMode,
                    onCheckedChange = onSetForceOffline,
                    testTag = "setting_force_offline_toggle"
                )
                HorizontalDivider(color = CharcoalBorder, modifier = Modifier.padding(vertical = 8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(if (isAr) "وحدة المسافة" else "Distance Units", style = MaterialTheme.typography.titleMedium, color = TextPrimary)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        FilterChip(
                            selected = uiState.settings.distanceUnit == DistanceUnit.KILOMETERS,
                            onClick = { onSetDistanceUnit(DistanceUnit.KILOMETERS) },
                            label = { Text(if (isAr) "كم" else "KM") }
                        )
                        FilterChip(
                            selected = uiState.settings.distanceUnit == DistanceUnit.MILES,
                            onClick = { onSetDistanceUnit(DistanceUnit.MILES) },
                            label = { Text(if (isAr) "ميل" else "MI") }
                        )
                    }
                }
            }
        }

        // 3. Free Offline Multi-Voice Picker & Built-in Alert Chimes
        item {
            SettingsCard(
                title = if (isAr) "تغيير الصوت (مجاني دون إنترنت) ونغمات التنبيه" else "Free Offline Voices & Road Alert Chimes"
            ) {
                SettingToggleRow(
                    title = if (isAr) "تفعيل التوجيه الصوتي والتنبيهات" else "Enable Offline Voice & Alert Chimes",
                    subtitle = if (isAr) {
                        "تبديل مجاني بين جميع أصوات الجهاز ونبرات الصوت. رادار السرعة يصدر نغمة تنبيه سريعة مرة واحدة فقط دون كلام المعلق"
                    } else {
                        "Switch freely between device voices & style presets. Speed radar plays the quick beep ONCE with no narrator chatter"
                    },
                    checked = uiState.settings.voiceGuidanceEnabled,
                    onCheckedChange = onSetVoiceGuidance,
                    testTag = "setting_voice_toggle"
                )
                HorizontalDivider(color = CharcoalBorder, modifier = Modifier.padding(vertical = 10.dp))

                // Voice Style Presets (Clear / Deep / Fast / Calm)
                Text(
                    text = if (isAr) "نبرة وأسلوب المعلق الصوتي" else "Voice Style Preset",
                    style = MaterialTheme.typography.labelLarge,
                    color = RoyalEmeraldDeep,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    items(VoiceStylePreset.entries.size) { idx ->
                        val preset = VoiceStylePreset.entries[idx]
                        val selected = uiState.settings.voiceStylePreset == preset
                        Surface(
                            onClick = { onSelectVoiceStylePreset(preset) },
                            color = if (selected) RoyalEmeraldGlow else CharcoalElevated,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.3.dp, if (selected) SaudiGold else CharcoalBorder),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("voice_preset_${preset.id}")
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            ) {
                                Text(
                                    text = if (isAr) preset.labelAr else preset.labelEn,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) RoyalEmerald else TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }

                // Installed Offline Device Arabic & English Voices
                Spacer(Modifier.height(10.dp))
                Text(
                    text = if (isAr) "أصوات الجهاز المثبتة (عربي / إنجليزي)" else "Installed Offline Device Voices",
                    style = MaterialTheme.typography.labelLarge,
                    color = RoyalEmeraldDeep,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(6.dp))
                LazyRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    item {
                        val isAuto = uiState.settings.selectedVoiceId.isBlank()
                        FilterChip(
                            selected = isAuto,
                            onClick = { onSelectVoiceId("") },
                            label = {
                                Text(
                                    text = if (isAr) "تلقائي (سعودي)" else "Auto (Default)",
                                    fontWeight = FontWeight.SemiBold
                                )
                            },
                            modifier = Modifier.testTag("voice_option_auto")
                        )
                    }
                    itemsIndexed(uiState.availableVoices) { idx, option ->
                        val isSelected = uiState.settings.selectedVoiceId == option.id
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectVoiceId(option.id) },
                            label = {
                                Text(
                                    text = SaudiLanguagePurifier.purify(option.displayName, uiState.settings.language),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            },
                            modifier = Modifier.testTag("voice_option_$idx")
                        )
                    }
                }

                Spacer(Modifier.height(10.dp))
                Button(
                    onClick = onTestArabicVoice,
                    colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald, contentColor = NavWhite),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("test_arabic_voice_button")
                ) {
                    Icon(Icons.AutoMirrored.Filled.VolumeUp, contentDescription = null, tint = SaudiGoldBright)
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isAr) "تجربة الصوت المختار" else "Preview Selected Voice",
                        fontWeight = FontWeight.Bold
                    )
                }
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onTestCameraChime,
                        border = BorderStroke(1.2.dp, Color(0xFFE66800)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("test_camera_chime_button")
                    ) {
                        Icon(Icons.Default.Radar, contentDescription = null, tint = Color(0xFFE66800), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isAr) "صوت الرادار (مرة)" else "Radar Beep",
                            color = Color(0xFFE66800),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    OutlinedButton(
                        onClick = onTestHazardChime,
                        border = BorderStroke(1.2.dp, Color(0xFFC93B2B)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("test_hazard_chime_button")
                    ) {
                        Icon(Icons.Default.CarCrash, contentDescription = null, tint = Color(0xFFC93B2B), modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = if (isAr) "نغمة الحادث" else "Crash Chime",
                            color = Color(0xFFC93B2B),
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                Spacer(Modifier.height(8.dp))
                OutlinedButton(
                    onClick = onTestConstructionChime,
                    border = BorderStroke(1.3.dp, Color(0xFFCC7A00)),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("test_construction_chime_button")
                ) {
                    Surface(
                        color = Color(0xFFF5A623),
                        shape = CircleShape,
                        modifier = Modifier.size(26.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = ConstructionWorkerStickManIcon,
                                contentDescription = if (isAr) "أعمال طرق" else "Construction",
                                tint = Color(0xFF1A1A1A),
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        text = if (isAr) "تجربة نغمة أعمال الطرق" else "Construction Chime",
                        color = Color(0xFF9A5C00),
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        // 4. Car Display & External Voice Launch
        item {
            SettingsCard(title = if (isAr) "شاشة السيارة والتشغيل الصوتي الخارجي" else "Android Auto & System Voice Launch") {
                ProviderStatusRow(
                    name = if (isAr) "شاشة السيارة (تلقائي ليلي ونهاري)" else "Android Auto Car Companion (Auto Day/Night)",
                    status = if (isAr) "متوافق مع مشغّل تطبيقات السيارة لقراءة التوجيهات الصوتية، تنبيهات ساهر، والوجهات السريعة" else "Ready for Android Auto Customize Launcher with live voice guidance, radar alerts, and quick destinations"
                )
                ProviderStatusRow(
                    name = if (isAr) "التشغيل الصوتي الخارجي عبر المساعد" else "External Voice Launch (Hey Google / Gemini)",
                    status = if (isAr) "قل «يا جوجل، افتح جي بي إس السعودي» أو «اتجه إلى الرياض في جي بي إس السعودي» لفتح التطبيق مباشرة" else "Say \"Hey Google, open Saudi GPS\" or \"Navigate to Riyadh in Saudi GPS\" on phone or Android Auto"
                )
            }
        }

        // 5. Live Satellite Diagnostics
        item {
            val signalLabel = when (gps.signalState) {
                GpsSignalState.PERMISSION_REQUIRED -> if (isAr) "مطلوب إذن الموقع" else "Permission Required"
                GpsSignalState.SEARCHING -> if (isAr) "جاري البحث عن الأقمار" else "Searching"
                GpsSignalState.ACTIVE_FIX -> if (isAr) "إشارة نشطة" else "Active Fix"
                GpsSignalState.SIGNAL_LOST_RECOVERING -> if (isAr) "استعادة الإشارة" else "Recovering Signal"
                GpsSignalState.PROVIDER_DISABLED -> if (isAr) "الموقع متوقف" else "Provider Disabled"
            }
            SettingsCard(title = if (isAr) "حالة الأقمار الملاحية" else "Live GPS & GNSS Telemetry") {
                TelemetryRow(
                    label = if (isAr) "الحالة" else "Signal State",
                    value = signalLabel,
                    highlight = gps.signalState == GpsSignalState.ACTIVE_FIX
                )
                TelemetryRow(
                    label = if (isAr) "الإحداثيات" else "Coordinates",
                    value = gps.rawLocation?.let {
                        String.format(java.util.Locale.US, "%.5f, %.5f", it.latitude, it.longitude)
                    } ?: if (isAr) "بانتظار الإشارة" else "Waiting for fix"
                )
                TelemetryRow(
                    label = if (isAr) "الدقة / الارتفاع / السرعة" else "Accuracy / Alt / Speed",
                    value = buildString {
                        val meterUnit = if (isAr) " م" else "m"
                        val speedUnit = if (isAr) " كم/س" else " km/h"
                        append(gps.accuracyMeters?.let { "±${it.roundToInt()}$meterUnit" } ?: "—")
                        append("  •  ")
                        append(if (gps.isAltitudeAvailable && gps.altitudeMeters != null) "${gps.altitudeMeters.roundToInt()}$meterUnit" else "—")
                        append("  •  ")
                        append(gps.speedKmh?.let { "${it.roundToInt()}$speedUnit" } ?: "—")
                    }
                )
                TelemetryRow(
                    label = if (isAr) "الأقمار الملاحية المتصلة" else "GNSS (GPS/GAL/GLO/BDS)",
                    value = "${gps.gnssStats.gpsCount} / ${gps.gnssStats.galileoCount} / ${gps.gnssStats.glonassCount} / ${gps.gnssStats.beidouCount} (${gps.gnssStats.usedInFixTotal})"
                )
                if (gps.signalState == GpsSignalState.PERMISSION_REQUIRED) {
                    Spacer(Modifier.height(10.dp))
                    Button(
                        onClick = onRequestLocationPermission,
                        colors = ButtonDefaults.buttonColors(containerColor = RoyalEmerald, contentColor = NavWhite),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text(if (isAr) "طلب إذن الموقع" else "Grant Live GPS Permission")
                    }
                }
            }
        }

        // 6. Offline Storage Management
        item {
            SettingsCard(title = if (isAr) "تخزين الخرائط دون إنترنت" else "Offline Map Cache") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text(
                            text = if (isAr) {
                                String.format(java.util.Locale.US, "%.2f ميجابايت", cacheMb)
                            } else {
                                String.format(java.util.Locale.US, "%.2f MB", cacheMb)
                            },
                            style = MaterialTheme.typography.titleLarge,
                            color = RoyalEmerald,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = if (isAr) "مساحة البلاطات المخزنة محلياً" else "Stored in app-private offline storage",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary
                        )
                    }
                    OutlinedButton(
                        onClick = onClearTileCache,
                        border = BorderStroke(1.dp, AlertRed.copy(alpha = 0.6f)),
                        modifier = Modifier.height(48.dp).testTag("clear_cache_button")
                    ) {
                        Icon(Icons.Default.DeleteSweep, contentDescription = null, tint = AlertRed)
                        Spacer(Modifier.width(6.dp))
                        Text(if (isAr) "مسح الكاش" else "Clear Cache", color = AlertRed)
                    }
                }
            }
        }

        // 7. Android Auto Real Navigation Status Card
        item {
            SettingsCard(
                title = if (isAr) "شاشة السيارة (Android Auto)" else "Car Display (Android Auto)"
            ) {
                ProviderStatusRow(
                    name = if (isAr) "خرائط ملاحة حقيقية متوافقة مع Android Auto" else "Play-Compliant Android Auto Navigation App",
                    status = if (isAr) {
                        "• تم إزالة مشغّل الوسائط نهائياً — التطبيق الآن خريطة ملاحة حقيقية (CarAppService) مثل Google Maps و Waze مع بحث صوتي.\n• لظهور تطبيقات خرائط الملاحة الحقيقية على شاشة السيارة، تتطلب جوجل التثبيت عبر Google Play (مثل Internal App Sharing أو Internal Testing أو المتجر).\n• الوضع الواقعي بالأقمار الصناعية متاح على شاشة الهاتف فقط."
                    } else {
                        "• Media/Podcast mode is permanently removed — this is strictly a real Navigation Map app (CarAppService) like Google Maps & Waze with voice search.\n• Google requires real Android Auto Navigation Map apps to be installed through Google Play (Internal App Sharing, Internal Testing, or Play Store) to appear on real car screens.\n• Realistic satellite mode stays strictly on phone settings."
                    }
                )
            }
        }
    }
}

@Composable
private fun SettingsCard(title: String, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        color = CharcoalSurface,
        shape = RoundedCornerShape(22.dp),
        border = BorderStroke(1.dp, SaudiGoldBorder.copy(alpha = 0.55f)),
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = RoyalEmerald, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SettingToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, color = TextPrimary)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = NavWhite,
                checkedTrackColor = RoyalEmerald
            ),
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun TelemetryRow(label: String, value: String, highlight: Boolean = false) {
    Row(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary, modifier = Modifier.weight(0.45f))
        Text(
            text = value,
            style = MaterialTheme.typography.labelLarge,
            color = if (highlight) RoyalEmerald else TextPrimary,
            modifier = Modifier.weight(0.55f)
        )
    }
}

@Composable
private fun ProviderStatusRow(name: String, status: String) {
    Column(modifier = Modifier.fillMaxWidth().padding(vertical = 5.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = RoyalEmerald, modifier = Modifier.size(15.dp))
            Text(name, style = MaterialTheme.typography.labelLarge, color = TextPrimary)
        }
        Text(status, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
    }
}
