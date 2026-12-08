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
    alarmSurface = Color(0xFF0E1117),
    alarmOnSurface = Color(0xFFF4F8FB)
)

internal val DarkNovaSemanticColors = NovaSemanticColors(
    isDark = true,
    greenAccent = Color(0xFF56E37E),
    greenSoft = Color(0xFF112A19),
    onGreenSoft = Color(0xFFD6F9DC),
    skyAccent = Color(0xFF56C8FF),
    skySoft = Color(0xFF0D2838),
    onSkySoft = Color(0xFFD2F0FF),
    goldAccent = Color(0xFFFFD043),
    goldSoft = Color(0xFF332609),
    onGoldSoft = Color(0xFFFFF0C2),
    purpleAccent = Color(0xFFD99BFF),
    purpleSoft = Color(0xFF2B1640),
    onPurpleSoft = Color(0xFFF3E2FF),
    orangeAccent = NovaFocusAmber,
    orangeSoft = NovaFocusAmberSoft,
    onOrangeSoft = NovaFocusAmberSoftText,
    coralAccent = Color(0xFFFF7B7B),
    coralSoft = Color(0xFF3A1416),
    onCoralSoft = Color(0xFFFFDCDC),
    actionGreenBg = NovaFocusAmber,
    actionGreenShadow = NovaFocusAmberPressed,
    actionGreenText = NovaOledBlack,
    actionSkyBg = Color(0xFF4CC3FF),
    actionSkyShadow = Color(0xFF0E7AB0),
    actionSkyText = Color(0xFF001C2B),
    readingRoomBg = NovaOledBlack,
    readingRoomDeskSurface = NovaOledSurface,
    readingRoomLampGlow = Color(0xFF3D2410),
    alarmSurface = NovaOledBlack,
    alarmOnSurface = NovaOledInk
)

val LocalNovaColors = staticCompositionLocalOf { DarkNovaSemanticColors }

val MaterialTheme.novaColors: NovaSemanticColors
    @Composable
    @ReadOnlyComposable
    get() = LocalNovaColors.current

val NovaLightColorScheme = lightColorScheme(
    primary = NovaOrangeAction,
    onPrimary = NovaWhite,
    primaryContainer = NovaOrangeSoft,
    onPrimaryContainer = NovaOrangeDarkText,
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
    primary = NovaFocusAmber,
    onPrimary = NovaOledBlack,
    primaryContainer = NovaFocusAmberSoft,
    onPrimaryContainer = NovaFocusAmberSoftText,
    secondary = Color(0xFF4CC3FF),
    onSecondary = Color(0xFF001D2D),
    secondaryContainer = Color(0xFF0D2838),
    onSecondaryContainer = Color(0xFFD2F0FF),
    tertiary = Color(0xFFFFCA28),
    onTertiary = Color(0xFF241900),
    tertiaryContainer = Color(0xFF332609),
    onTertiaryContainer = Color(0xFFFFF0C2),
    background = NovaOledBlack,
    onBackground = NovaOledInk,
    surface = NovaOledSurface,
    onSurface = NovaOledInk,
    surfaceVariant = NovaOledSurfaceElevated,
    onSurfaceVariant = NovaOledInkMuted,
    outline = Color(0xFF6B7484),
    outlineVariant = NovaOledBorder,
    error = Color(0xFFFF7B7B),
    onError = Color(0xFF380000),
    errorContainer = Color(0xFF3A1416),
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
    darkTheme: Boolean = true,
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
