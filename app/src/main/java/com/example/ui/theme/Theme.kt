package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val NovaLightColorScheme = lightColorScheme(
    primary = NovaGreen,
    onPrimary = NovaWhite,
    primaryContainer = NovaGreenSoft,
    onPrimaryContainer = NovaGreenDarkText,
    secondary = NovaSky,
    onSecondary = NovaWhite,
    secondaryContainer = NovaSkySoft,
    onSecondaryContainer = NovaSkyDarkText,
    tertiary = NovaGold,
    onTertiary = Color(0xFF423000),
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
    error = NovaCoral,
    onError = NovaWhite,
    errorContainer = NovaCoralSoft,
    onErrorContainer = Color(0xFF9E1515)
)

private val NovaDarkColorScheme = darkColorScheme(
    primary = NovaGreen,
    onPrimary = Color(0xFF0E2600),
    primaryContainer = Color(0xFF1D4300),
    onPrimaryContainer = NovaGreenSoft,
    secondary = NovaSky,
    onSecondary = Color(0xFF002336),
    secondaryContainer = Color(0xFF0A3A54),
    onSecondaryContainer = NovaSkySoft,
    tertiary = NovaGold,
    onTertiary = Color(0xFF2E2200),
    tertiaryContainer = Color(0xFF473400),
    onTertiaryContainer = NovaGoldSoft,
    background = NovaDarkPaper,
    onBackground = NovaDarkInk,
    surface = NovaDarkSurface,
    onSurface = NovaDarkInk,
    surfaceVariant = NovaDarkSurfaceVariant,
    onSurfaceVariant = NovaDarkInkMuted,
    outline = NovaDarkBorder,
    outlineVariant = NovaDarkBorder,
    error = NovaCoral,
    onError = NovaWhite,
    errorContainer = Color(0xFF4A1818),
    onErrorContainer = NovaCoralSoft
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
    val typography = buildNovaTypography(isBangla = isBangla)
    MaterialTheme(
        colorScheme = colorScheme,
        typography = typography,
        shapes = SproutShapes,
        content = content
    )
}
