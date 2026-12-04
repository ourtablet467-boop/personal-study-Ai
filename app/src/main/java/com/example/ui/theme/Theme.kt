package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val SproutLightColorScheme = lightColorScheme(
    primary = SproutGreen,
    onPrimary = SproutWhite,
    primaryContainer = SproutMintSoft,
    onPrimaryContainer = SproutGreenDark,
    secondary = SproutGreenBright,
    onSecondary = SproutWhite,
    secondaryContainer = SproutMintMist,
    onSecondaryContainer = SproutInk,
    tertiary = SproutHoney,
    onTertiary = SproutWhite,
    tertiaryContainer = SproutHoneySoft,
    onTertiaryContainer = SproutInk,
    background = SproutPaper,
    onBackground = SproutInk,
    surface = SproutWhite,
    onSurface = SproutInk,
    surfaceVariant = SproutMintMist,
    onSurfaceVariant = SproutInkMuted,
    outline = SproutBorder,
    outlineVariant = SproutBorder,
    error = SproutTerracotta,
    onError = SproutWhite,
    errorContainer = SproutTerracottaSoft,
    onErrorContainer = SproutTerracotta
)

private val SproutDarkColorScheme = darkColorScheme(
    primary = SproutDarkGreen,
    onPrimary = SproutDarkPaper,
    primaryContainer = SproutDarkGreenContainer,
    onPrimaryContainer = SproutDarkInk,
    secondary = SproutGreenBright,
    onSecondary = SproutDarkPaper,
    secondaryContainer = SproutDarkSurfaceVariant,
    onSecondaryContainer = SproutDarkInk,
    tertiary = SproutHoney,
    onTertiary = SproutDarkPaper,
    tertiaryContainer = SproutDarkSurfaceVariant,
    onTertiaryContainer = SproutHoneySoft,
    background = SproutDarkPaper,
    onBackground = SproutDarkInk,
    surface = SproutDarkSurface,
    onSurface = SproutDarkInk,
    surfaceVariant = SproutDarkSurfaceVariant,
    onSurfaceVariant = SproutDarkInkMuted,
    outline = SproutDarkBorder,
    outlineVariant = SproutDarkBorder,
    error = SproutTerracotta,
    onError = SproutWhite,
    errorContainer = SproutDarkSurfaceVariant,
    onErrorContainer = SproutTerracottaSoft
)

val SproutShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp)
)

@Composable
fun SproutTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) SproutDarkColorScheme else SproutLightColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = SproutTypography,
        shapes = SproutShapes,
        content = content
    )
}
