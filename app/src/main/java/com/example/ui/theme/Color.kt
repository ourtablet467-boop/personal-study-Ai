package com.example.ui.theme

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import kotlin.math.max
import kotlin.math.min

// Precision OLED Dark & Crisp Focus Accents (100% original NOVA design system)
val NovaOledBlack = Color(0xFF0B0D10)
val NovaOledSurface = Color(0xFF14171C)
val NovaOledSurfaceElevated = Color(0xFF1B1F26)
val NovaOledBorder = Color(0xFF2B313C)
val NovaOledInk = Color(0xFFF3F5F8)
val NovaOledInkMuted = Color(0xFFA0A8B5)

val NovaFocusAmber = Color(0xFFFF8F3D) // >= 8.0:1 contrast with NovaOledBlack
val NovaFocusAmberPressed = Color(0xFFE06614)
val NovaFocusAmberSoft = Color(0xFF2B1B0E)
val NovaFocusAmberSoftText = Color(0xFFFFB780)

// Playful / Semantic High-Contrast Accents (preserved for compatibility + analytics)
val NovaGreen = Color(0xFF38D366)
val NovaGreenAction = Color(0xFF2B7A00)
val NovaGreenShadow = Color(0xFF1F5800)
val NovaGreenBright = Color(0xFF56E37E)
val NovaGreenSoft = Color(0xFFE3F9D2)
val NovaGreenDarkText = Color(0xFF1E5400)

val NovaSky = Color(0xFF38BDF8)
val NovaSkyAction = Color(0xFF006799)
val NovaSkyShadow = Color(0xFF004B70)
val NovaSkySoft = Color(0xFFDDF4FF)
val NovaSkyDarkText = Color(0xFF00496E)

val NovaGold = Color(0xFFFBBF24)
val NovaGoldAction = Color(0xFF8C5A00)
val NovaGoldShadow = Color(0xFF6B4400)
val NovaGoldSoft = Color(0xFFFFF4CC)
val NovaGoldDarkText = Color(0xFF5E3C00)

val NovaCoral = Color(0xFFFF6B6B)
val NovaCoralAction = Color(0xFFC62828)
val NovaCoralShadow = Color(0xFF931B1B)
val NovaCoralSoft = Color(0xFFFFE6E6)
val NovaCoralDarkText = Color(0xFF8E1212)

val NovaPurple = Color(0xFFC084FC)
val NovaPurpleAction = Color(0xFF6F2DA8)
val NovaPurpleShadow = Color(0xFF531F82)
val NovaPurpleSoft = Color(0xFFF3E6FF)
val NovaPurpleDarkText = Color(0xFF521C82)

val NovaOrange = Color(0xFFFF7A28)
val NovaOrangeAction = Color(0xFF9E4B00)
val NovaOrangeShadow = Color(0xFF753600)
val NovaOrangeSoft = Color(0xFFFFF0D9)
val NovaOrangeDarkText = Color(0xFF6E3300)

// Crisp light neutral studio surfaces
val NovaPaper = Color(0xFFF6F7F9)
val NovaWhite = Color(0xFFFFFFFF)
val NovaMist = Color(0xFFECEFF3)
val NovaBorder = Color(0xFFDADFE5)
val NovaBorderStrong = Color(0xFF848D96)
val NovaInk = Color(0xFF191D23)
val NovaInkMuted = Color(0xFF4B5560)

// OLED dark tokens aliased cleanly
val NovaDarkPaper = NovaOledBlack
val NovaDarkSurface = NovaOledSurface
val NovaDarkSurfaceVariant = NovaOledSurfaceElevated
val NovaDarkBorder = NovaOledBorder
val NovaDarkInk = NovaOledInk
val NovaDarkInkMuted = NovaOledInkMuted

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
val SproutDarkGreen = NovaFocusAmber
val SproutDarkGreenContainer = NovaFocusAmberSoft
val SproutDarkInk = NovaDarkInk
val SproutDarkInkMuted = NovaDarkInkMuted
val SproutDarkBorder = NovaDarkBorder

// Subject vibrant tags (distinct circular play badge hues matching crisp study aesthetic)
val SubjectPalette = listOf(
    Color(0xFF64748B), // Slate Charcoal
    Color(0xFFA855F7), // Iris Violet
    Color(0xFF14B8A6), // Precision Teal
    Color(0xFF38BDF8), // Sky Blue
    Color(0xFF7C3AED), // Indigo Purple
    Color(0xFF22C55E)  // Emerald Green
)

// NOVA Celestial Cyber-Owl Character Palette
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

val MascotBodyCream = NovaVisorWhite
val MascotBodyOutline = NovaBorder
val MascotLeafLight = NovaGreenBright
val MascotLeafDark = NovaGreen
val MascotCheekPink = NovaBlushCoral
val MascotFeatureInk = NovaOutlineInk
val MascotSparkle = NovaGold

fun wcagContrastRatio(foreground: Color, background: Color): Float {
    val l1 = foreground.luminance()
    val l2 = background.luminance()
    val lighter = max(l1, l2)
    val darker = min(l1, l2)
    return ((lighter + 0.05f) / (darker + 0.05f))
}

fun ensureReadableTextColor(
    preferred: Color,
    background: Color,
    minRatio: Float = 4.5f
): Color {
    if (wcagContrastRatio(preferred, background) >= minRatio) return preferred
    val darkCandidate = Color(0xFF0B0D10)
    val lightCandidate = Color(0xFFFFFFFF)
    val darkScore = wcagContrastRatio(darkCandidate, background)
    val lightScore = wcagContrastRatio(lightCandidate, background)
    return if (darkScore >= lightScore) darkCandidate else lightCandidate
}
