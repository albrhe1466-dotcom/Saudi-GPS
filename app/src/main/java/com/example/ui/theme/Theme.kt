package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.model.AppLanguage

private val SaudiLightColorScheme = lightColorScheme(
    primary = RoyalEmerald,
    onPrimary = Color.White,
    primaryContainer = Color(0xFFD7EFE6),
    onPrimaryContainer = RoyalEmeraldDeep,
    secondary = SaudiGold,
    onSecondary = Color.White,
    secondaryContainer = Color(0xFFF7ECD1),
    onSecondaryContainer = Color(0xFF5D420A),
    tertiary = RoyalEmeraldBright,
    onTertiary = Color.White,
    background = CharcoalVoid,
    onBackground = TextPrimary,
    surface = CharcoalSurface,
    onSurface = TextPrimary,
    surfaceVariant = CharcoalCard,
    onSurfaceVariant = TextSecondary,
    outline = CharcoalBorder,
    outlineVariant = CharcoalElevated,
    error = AlertRed,
    onError = Color.White
)

val SaudiGpsShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun SaudiGpsTheme(
    language: AppLanguage = AppLanguage.ARABIC,
    content: @Composable () -> Unit
) {
    val direction = if (language.isRtl) LayoutDirection.Rtl else LayoutDirection.Ltr
    CompositionLocalProvider(LocalLayoutDirection provides direction) {
        MaterialTheme(
            colorScheme = SaudiLightColorScheme,
            typography = buildSaudiGpsTypography(isArabic = language == AppLanguage.ARABIC),
            shapes = SaudiGpsShapes,
            content = content
        )
    }
}
