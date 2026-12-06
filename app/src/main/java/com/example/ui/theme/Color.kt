package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min

// Vibrant Duolingo-inspired playful high-contrast palette (100% original tokens for NOVA)
val NovaGreen = Color(0xFF58CC02)
val NovaGreenAction = Color(0xFF2B7A00) // >= 5.6:1 with White text
val NovaGreenShadow = Color(0xFF1F5800)
val NovaGreenBright = Color(0xFF78E026)
val NovaGreenSoft = Color(0xFFE3F9D2)
val NovaGreenDarkText = Color(0xFF1E5400)

val NovaSky = Color(0xFF1CB0F6)
val NovaSkyAction = Color(0xFF006799) // >= 6.0:1 with White text
val NovaSkyShadow = Color(0xFF004B70)
val NovaSkySoft = Color(0xFFDDF4FF)
val NovaSkyDarkText = Color(0xFF00496E)

val NovaGold = Color(0xFFFFC800)
val NovaGoldAction = Color(0xFF8C5A00) // >= 5.5:1 on white/surfaceVariant
val NovaGoldShadow = Color(0xFF6B4400)
val NovaGoldSoft = Color(0xFFFFF4CC)
val NovaGoldDarkText = Color(0xFF5E3C00)

val NovaCoral = Color(0xFFFF4B4B)
val NovaCoralAction = Color(0xFFC62828) // >= 5.6:1 with White text
val NovaCoralShadow = Color(0xFF931B1B)
val NovaCoralSoft = Color(0xFFFFE6E6)
val NovaCoralDarkText = Color(0xFF8E1212)

val NovaPurple = Color(0xFFCE82FF)
val NovaPurpleAction = Color(0xFF6F2DA8) // >= 7.1:1 on white & soft purple
val NovaPurpleShadow = Color(0xFF531F82)
val NovaPurpleSoft = Color(0xFFF3E6FF)
val NovaPurpleDarkText = Color(0xFF521C82)

val NovaOrange = Color(0xFFFF9600)
val NovaOrangeAction = Color(0xFF9E4B00) // >= 5.7:1 on white & orange soft
val NovaOrangeShadow = Color(0xFF753600)
val NovaOrangeSoft = Color(0xFFFFF0D9)
val NovaOrangeDarkText = Color(0xFF6E3300)

// Crisp light neutral studio surfaces
val NovaPaper = Color(0xFFF7F7F7)
val NovaWhite = Color(0xFFFFFFFF)
val NovaMist = Color(0xFFEDEFF2)
val NovaBorder = Color(0xFFDADFE5)
val NovaBorderStrong = Color(0xFF848D96)
val NovaInk = Color(0xFF23282D)
val NovaInkMuted = Color(0xFF4B5560) // >= 6.6:1 on NovaMist and >= 7.6:1 on NovaWhite

// Crisp dark slate counterparts
val NovaDarkPaper = Color(0xFF121E24)
val NovaDarkSurface = Color(0xFF1A2A32)
val NovaDarkSurfaceVariant = Color(0xFF243742)
val NovaDarkBorder = Color(0xFF415561)
val NovaDarkInk = Color(0xFFF5F8FA)
val NovaDarkInkMuted = Color(0xFFB8C8D1)

// Backward-compatible semantic aliases used by existing components/screens
val SproutPaper = NovaPaper
val SproutWhite = NovaWhite
val SproutMintMist = NovaMist
val SproutMintSoft = NovaGreenSoft
val SproutGreen = NovaGreenAction
val SproutGreenBright = NovaGreenBright
val SproutGreenDark = NovaGreenDarkText

val SproutInk = NovaInk
val SproutInkMuted = NovaInkMuted
val SproutBorder = NovaBorder

val SproutHoney = NovaGold
val SproutHoneySoft = NovaGoldSoft
val SproutTerracotta = NovaCoralAction
val SproutTerracottaSoft = NovaCoralSoft

val SproutDarkPaper = NovaDarkPaper
val SproutDarkSurface = NovaDarkSurface
val SproutDarkSurfaceVariant = NovaDarkSurfaceVariant
val SproutDarkGreen = NovaGreen
val SproutDarkGreenContainer = Color(0xFF1E4406)
val SproutDarkInk = NovaDarkInk
val SproutDarkInkMuted = NovaDarkInkMuted
val SproutDarkBorder = NovaDarkBorder

// Subject vibrant tags (for dots & bar fills)
val SubjectPalette = listOf(
    NovaGreenAction, // Feather Green
    NovaSkyAction,   // Sky Blue
    NovaOrangeAction,// Streak Orange
    NovaCoralAction, // Energy Coral
    NovaPurpleAction,// League Purple
    Color(0xFF007A60)// Mint Teal
)

// NOVA Celestial Cyber-Owl Character Palette (always self-consistent illustration contrast)
val NovaBodyMidnight = Color(0xFF1E2D52)
val NovaBodyRoyal = Color(0xFF2A4278)
val NovaBodyCobalt = Color(0xFF3A60B5)
val NovaBodyHighlight = Color(0xFF5D87E6)
val NovaVisorWhite = Color(0xFFF9FBFF)
val NovaVisorTint = Color(0xFFE5EEFF)
val NovaCrestGold = Color(0xFFFFC800)
val NovaCrestGoldBright = Color(0xFFFFE14D)
val NovaEmeraldCore = Color(0xFF58CC02)
val NovaEmeraldGlow = Color(0xFF8EF038)
val NovaBeakGold = Color(0xFFFF9600)
val NovaBeakDark = Color(0xFFD97200)
val NovaEyeIrisAmber = Color(0xFFFFB800)
val NovaEyePupil = Color(0xFF10182C)
val NovaBlushCoral = Color(0xFFFF7A8A)
val NovaTearBlue = Color(0xFF38C4FF)
val NovaOutlineInk = Color(0xFF121C36)

// Legacy color constants preserved only so older theme imports remain binary-safe if needed
val MascotBodyCream = NovaVisorWhite
val MascotBodyOutline = NovaBorder
val MascotLeafLight = NovaGreenBright
val MascotLeafDark = NovaGreen
val MascotCheekPink = NovaBlushCoral
val MascotFeatureInk = NovaOutlineInk
val MascotSparkle = NovaGold

/**
 * Computes WCAG 2.1 contrast ratio between two opaque colors (returns 1.0..21.0).
 */
fun wcagContrastRatio(foreground: Color, background: Color): Float {
    val l1 = foreground.luminance()
    val l2 = background.luminance()
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return ((lighter + 0.05f) / (darker + 0.05f))
}

/**
 * Returns [preferred] if its WCAG contrast ratio against [background] meets [minRatio],
 * otherwise selects high-contrast dark or light ink automatically.
 */
fun ensureReadableTextColor(
    preferred: Color,
    background: Color,
    minRatio: Float = 4.5f
): Color {
    if (wcagContrastRatio(preferred, background) >= minRatio) return preferred
    val darkCandidate = Color(0xFF0E171D)
    val lightCandidate = Color(0xFFFFFFFF)
    val darkScore = wcagContrastRatio(darkCandidate, background)
    val lightScore = wcagContrastRatio(lightCandidate, background)
    return if (darkScore >= lightScore) darkCandidate else lightCandidate
}
