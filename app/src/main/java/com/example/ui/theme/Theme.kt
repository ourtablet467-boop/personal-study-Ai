package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

@Immutable
data class NovaSemanticColors(
    val isDark: Boolean,
    val greenAccent: Color,
    val greenSoft: Color,
    val onGreenSoft: Color,
    val skyAccent: Color,
    val skySoft: Color,
    val onSkySoft: Color,
    val goldAccent: Color,
    val goldSoft: Color,
    val onGoldSoft: Color,
    val purpleAccent: Color,
    val purpleSoft: Color,
    val onPurpleSoft: Color,
    val orangeAccent: Color,
    val orangeSoft: Color,
    val onOrangeSoft: Color,
    val coralAccent: Color,
    val coralSoft: Color,
    val onCoralSoft: Color,
    val actionGreenBg: Color,
    val actionGreenShadow: Color,
    val actionGreenText: Color,
    val actionSkyBg: Color,
    val actionSkyShadow: Color,
    val actionSkyText: Color,
    val readingRoomBg: Color,
    val readingRoomDeskSurface: Color,
    val readingRoomLampGlow: Color,
    val alarmSurface: Color,
    val alarmOnSurface: Color
)

internal val LightNovaSemanticColors = NovaSemanticColors(
    isDark = false,
    greenAccent = NovaGreenAction,
    greenSoft = NovaGreenSoft,
    onGreenSoft = NovaGreenDarkText,
    skyAccent = NovaSkyAction,
    skySoft = NovaSkySoft,
    onSkySoft = NovaSkyDarkText,
    goldAccent = NovaGoldAction,
    goldSoft = NovaGoldSoft,
    onGoldSoft = NovaGoldDarkText,
    purpleAccent = NovaPurpleAction,
    purpleSoft = NovaPurpleSoft,
    onPurpleSoft = NovaPurpleDarkText,
    orangeAccent = NovaOrangeAction,
    orangeSoft = NovaOrangeSoft,
    onOrangeSoft = NovaOrangeDarkText,
    coralAccent = NovaCoralAction,
    coralSoft = NovaCoralSoft,
    onCoralSoft = NovaCoralDarkText,
    actionGreenBg = NovaGreenAction,
    actionGreenShadow = NovaGreenShadow,
    actionGreenText = Color.White,
    actionSkyBg = NovaSkyAction,
    actionSkyShadow = NovaSkyShadow,
    actionSkyText = Color.White,
    readingRoomBg = Color(0xFFF6F2E9),
    readingRoomDeskSurface = Color(0xFFFFFCF6),
    readingRoomLampGlow = Color(0xFFFFE59D),
    alarmSurface = Color(0xFF14212B),
    alarmOnSurface = Color(0xFFF4F8FB)
)

internal val DarkNovaSemanticColors = NovaSemanticColors(
    isDark = true,
    greenAccent = Color(0xFF7BE82E),
    greenSoft = Color(0xFF1E4406),
    onGreenSoft = Color(0xFFD6F9BA),
    skyAccent = Color(0xFF56C8FF),
    skySoft = Color(0xFF0C3B54),
    onSkySoft = Color(0xFFD2F0FF),
    goldAccent = Color(0xFFFFD043),
    goldSoft = Color(0xFF4A3500),
    onGoldSoft = Color(0xFFFFF0C2),
    purpleAccent = Color(0xFFD99BFF),
    purpleSoft = Color(0xFF3E1C5E),
    onPurpleSoft = Color(0xFFF3E2FF),
    orangeAccent = Color(0xFFFFAA3B),
    orangeSoft = Color(0xFF4D2900),
    onOrangeSoft = Color(0xFFFFE6C4),
    coralAccent = Color(0xFFFF8282),
    coralSoft = Color(0xFF541818),
    onCoralSoft = Color(0xFFFFDCDC),
    actionGreenBg = Color(0xFF6FE01F),
    actionGreenShadow = Color(0xFF3B8F00),
    actionGreenText = Color(0xFF0A2100),
    actionSkyBg = Color(0xFF4CC3FF),
    actionSkyShadow = Color(0xFF0E7AB0),
    actionSkyText = Color(0xFF002133),
    readingRoomBg = Color(0xFF121C22),
    readingRoomDeskSurface = Color(0xFF1B2B33),
    readingRoomLampGlow = Color(0xFF4A3B12),
    alarmSurface = Color(0xFF0E171F),
    alarmOnSurface = Color(0xFFF5F8FA)
)

val LocalNovaColors = staticCompositionLocalOf { LightNovaSemanticColors }

val MaterialTheme.novaColors: NovaSemanticColors
    @Composable
    @ReadOnlyComposable
    get() = LocalNovaColors.current

val NovaLightColorScheme = lightColorScheme(
    primary = NovaGreenAction,
    onPrimary = NovaWhite,
    primaryContainer = NovaGreenSoft,
    onPrimaryContainer = NovaGreenDarkText,
    secondary = NovaSkyAction,
    onSecondary = NovaWhite,
    secondaryContainer = NovaSkySoft,
    onSecondaryContainer = NovaSkyDarkText,
    tertiary = NovaGoldAction,
    onTertiary = NovaWhite,
    tertiaryContainer = NovaGoldSoft,
    onTertiaryContainer = NovaGoldDarkText,
    background = NovaPaper,
    onBackground = NovaInk,
    surface = NovaWhite,
    onSurface = NovaInk,
    surfaceVariant = NovaMist,
    onSurfaceVariant = NovaInkMuted,
    outline = NovaBorderStrong,
    outlineVariant = NovaBorder,
    error = NovaCoralAction,
    onError = NovaWhite,
    errorContainer = NovaCoralSoft,
    onErrorContainer = NovaCoralDarkText
)

val NovaDarkColorScheme = darkColorScheme(
    primary = Color(0xFF6FE01F),
    onPrimary = Color(0xFF0A2100),
    primaryContainer = Color(0xFF1E4406),
    onPrimaryContainer = Color(0xFFD6F9BA),
    secondary = Color(0xFF4CC3FF),
    onSecondary = Color(0xFF002133),
    secondaryContainer = Color(0xFF0C3B54),
    onSecondaryContainer = Color(0xFFD2F0FF),
    tertiary = Color(0xFFFFCA28),
    onTertiary = Color(0xFF2B1E00),
    tertiaryContainer = Color(0xFF4A3500),
    onTertiaryContainer = Color(0xFFFFF0C2),
    background = NovaDarkPaper,
    onBackground = NovaDarkInk,
    surface = NovaDarkSurface,
    onSurface = NovaDarkInk,
    surfaceVariant = NovaDarkSurfaceVariant,
    onSurfaceVariant = NovaDarkInkMuted,
    outline = Color(0xFF7B93A1),
    outlineVariant = NovaDarkBorder,
    error = Color(0xFFFF7B7B),
    onError = Color(0xFF3D0000),
    errorContainer = Color(0xFF541818),
    onErrorContainer = Color(0xFFFFDCDC)
)

val SproutShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun SproutTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    isBangla: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) NovaDarkColorScheme else NovaLightColorScheme
    val semanticColors = if (darkTheme) DarkNovaSemanticColors else LightNovaSemanticColors
    val typography = buildNovaTypography(isBangla = isBangla)
    CompositionLocalProvider(LocalNovaColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = typography,
            shapes = SproutShapes,
            content = content
        )
    }
}
