package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Vibrant Duolingo-inspired playful high-contrast palette (100% original tokens for NOVA)
val NovaGreen = Color(0xFF58CC02)
val NovaGreenShadow = Color(0xFF46A302)
val NovaGreenBright = Color(0xFF78E026)
val NovaGreenSoft = Color(0xFFE3F9D2)
val NovaGreenDarkText = Color(0xFF2D6A00)

val NovaSky = Color(0xFF1CB0F6)
val NovaSkyShadow = Color(0xFF1899D6)
val NovaSkySoft = Color(0xFFDDF4FF)
val NovaSkyDarkText = Color(0xFF0A6694)

val NovaGold = Color(0xFFFFC800)
val NovaGoldShadow = Color(0xFFE5B400)
val NovaGoldSoft = Color(0xFFFFF5CC)
val NovaGoldDarkText = Color(0xFF8C6400)

val NovaCoral = Color(0xFFFF4B4B)
val NovaCoralShadow = Color(0xFFEA2B2B)
val NovaCoralSoft = Color(0xFFFFE5E5)

val NovaPurple = Color(0xFFCE82FF)
val NovaPurpleShadow = Color(0xFFA560E8)
val NovaPurpleSoft = Color(0xFFF3E6FF)

val NovaOrange = Color(0xFFFF9600)
val NovaOrangeShadow = Color(0xFFCC7800)
val NovaOrangeSoft = Color(0xFFFFF0D9)

// Crisp light neutral studio surfaces
val NovaPaper = Color(0xFFF7F7F7)
val NovaWhite = Color(0xFFFFFFFF)
val NovaMist = Color(0xFFF0F2F5)
val NovaBorder = Color(0xFFE5E5E5)
val NovaBorderStrong = Color(0xFFD4D4D4)
val NovaInk = Color(0xFF3C3C3C)
val NovaInkMuted = Color(0xFF777777)

// Crisp dark slate counterparts
val NovaDarkPaper = Color(0xFF131F24)
val NovaDarkSurface = Color(0xFF1B2B33)
val NovaDarkSurfaceVariant = Color(0xFF233640)
val NovaDarkBorder = Color(0xFF37464F)
val NovaDarkInk = Color(0xFFFFFFFF)
val NovaDarkInkMuted = Color(0xFFAFC0C9)

// Backward-compatible semantic aliases used by existing components/screens
val SproutPaper = NovaPaper
val SproutWhite = NovaWhite
val SproutMintMist = NovaMist
val SproutMintSoft = NovaGreenSoft
val SproutGreen = NovaGreen
val SproutGreenBright = NovaGreenBright
val SproutGreenDark = NovaGreenDarkText

val SproutInk = NovaInk
val SproutInkMuted = NovaInkMuted
val SproutBorder = NovaBorder

val SproutHoney = NovaGold
val SproutHoneySoft = NovaGoldSoft
val SproutTerracotta = NovaCoral
val SproutTerracottaSoft = NovaCoralSoft

val SproutDarkPaper = NovaDarkPaper
val SproutDarkSurface = NovaDarkSurface
val SproutDarkSurfaceVariant = NovaDarkSurfaceVariant
val SproutDarkGreen = NovaGreen
val SproutDarkGreenContainer = Color(0xFF214A14)
val SproutDarkInk = NovaDarkInk
val SproutDarkInkMuted = NovaDarkInkMuted
val SproutDarkBorder = NovaDarkBorder

// Subject vibrant tags
val SubjectPalette = listOf(
    NovaGreen,   // Feather Green
    NovaSky,     // Sky Blue
    NovaOrange,  // Streak Orange
    NovaCoral,   // Energy Coral
    NovaPurple,  // League Purple
    Color(0xFF00CD9C) // Mint Teal
)

// NOVA Celestial Cyber-Owl Character Palette (zero plant/radish cream-pear palette)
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
