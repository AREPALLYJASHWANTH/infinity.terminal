package com.example.ui.theme

import androidx.compose.ui.graphics.Color

// Core Infinity Terminal Palette
val InfinityPrimary = Color(0xFF8B45FF)
val InfinitySecondary = Color(0xFF4285F4)
val InfinityAccent = Color(0xFFB078FF)
val InfinityPrimaryMuted = Color(0xFF5D26B5)
val InfinityBackground = Color(0xFF080910)
val InfinitySurface = Color(0xFF111321)
val InfinitySurfaceElevated = Color(0xFF171A2B)
val InfinitySurfaceBorder = Color(0xFF292C40)
val InfinityTextPrimary = Color(0xFFF5F5FA)
val InfinityTextSecondary = Color(0xFF9295A8)
val InfinityTextMuted = Color(0xFF6B6F85)

// Status Colors
val InfinitySuccess = Color(0xFF22C55E)
val InfinityWarning = Color(0xFFF59E0B)
val InfinityError = Color(0xFFEF4444)

// Distribution Brand Colors
val UbuntuOrange = Color(0xFFE95420)
val UbuntuOrangeContainer = Color(0xFF331810)
val KaliBlue = Color(0xFF367BF0)
val KaliBlueContainer = Color(0xFF102240)

// Light Theme Palette
val LightBackground = Color(0xFFF6F5FA)
val LightSurface = Color(0xFFFFFFFF)
val LightSurfaceVariant = Color(0xFFECE9F6)
val LightTextPrimary = Color(0xFF141122)
val LightTextSecondary = Color(0xFF4F496B)
val LightBorder = Color(0xFFD9D3EA)

// Terminal Color Schemes
data class TerminalColorPalette(
    val id: String,
    val name: String,
    val background: Color,
    val foreground: Color,
    val promptPrimary: Color,
    val promptSecondary: Color,
    val cursor: Color,
    val selection: Color,
    val ansiPalette: List<Color>,
)

object TerminalPalettes {
    val InfinityNeon = TerminalColorPalette(
        id = "Infinity Neon",
        name = "Infinity Neon",
        background = Color(0xFF070710),
        foreground = Color(0xFFF1EEFF),
        promptPrimary = Color(0xFFB04CFF),
        promptSecondary = Color(0xFF22C55E),
        cursor = Color(0xFF8B3DFF),
        selection = Color(0x558B3DFF),
        ansiPalette = listOf(
            Color(0xFF161326), // 0 black
            Color(0xFFEF4444), // 1 red
            Color(0xFF22C55E), // 2 green
            Color(0xFFF59E0B), // 3 yellow
            Color(0xFF60A5FA), // 4 blue
            Color(0xFFB04CFF), // 5 magenta
            Color(0xFF22D3EE), // 6 cyan
            Color(0xFFE2E0F0), // 7 white
            Color(0xFF6F6A8A), // 8 bright black
            Color(0xFFF87171), // 9 bright red
            Color(0xFF4ADE80), // 10 bright green
            Color(0xFFFBBF24), // 11 bright yellow
            Color(0xFF93C5FD), // 12 bright blue
            Color(0xFFD8B4FE), // 13 bright magenta
            Color(0xFF67E8F9), // 14 bright cyan
            Color(0xFFFFFFFF), // 15 bright white
        ),
    )

    val UbuntuClassic = TerminalColorPalette(
        id = "Ubuntu Classic",
        name = "Ubuntu Classic",
        background = Color(0xFF2C001E),
        foreground = Color(0xFFFFFFFF),
        promptPrimary = Color(0xFFE95420),
        promptSecondary = Color(0xFF8AE234),
        cursor = Color(0xFFE95420),
        selection = Color(0x55E95420),
        ansiPalette = listOf(
            Color(0xFF2E3436),
            Color(0xFFCC0000),
            Color(0xFF4E9A06),
            Color(0xFFC4A000),
            Color(0xFF3465A4),
            Color(0xFF75507B),
            Color(0xFF06989A),
            Color(0xFFD3D7CF),
            Color(0xFF555753),
            Color(0xFFEF2929),
            Color(0xFF8AE234),
            Color(0xFFFCE94F),
            Color(0xFF729FCF),
            Color(0xFFAD7FA8),
            Color(0xFF34E2E2),
            Color(0xFFEEEEEC),
        ),
    )

    val KaliCyber = TerminalColorPalette(
        id = "Kali Cyber",
        name = "Kali Cyber",
        background = Color(0xFF07101E),
        foreground = Color(0xFFE6F1FF),
        promptPrimary = Color(0xFF367BF0),
        promptSecondary = Color(0xFF22D3EE),
        cursor = Color(0xFF367BF0),
        selection = Color(0x55367BF0),
        ansiPalette = listOf(
            Color(0xFF0F172A),
            Color(0xFFF43F5E),
            Color(0xFF10B981),
            Color(0xFFF59E0B),
            Color(0xFF367BF0),
            Color(0xFFA855F7),
            Color(0xFF06B6D4),
            Color(0xFFE2E8F0),
            Color(0xFF475569),
            Color(0xFFFB7185),
            Color(0xFF34D399),
            Color(0xFFFBBF24),
            Color(0xFF60A5FA),
            Color(0xFFC084FC),
            Color(0xFF22D3EE),
            Color(0xFFFFFFFF),
        ),
    )

    val SolarizedDark = TerminalColorPalette(
        id = "Solarized Dark",
        name = "Solarized Dark",
        background = Color(0xFF002B36),
        foreground = Color(0xFF839496),
        promptPrimary = Color(0xFF268BD2),
        promptSecondary = Color(0xFF859900),
        cursor = Color(0xFF93A1A1),
        selection = Color(0x55268BD2),
        ansiPalette = InfinityNeon.ansiPalette,
    )

    val Monokai = TerminalColorPalette(
        id = "Monokai",
        name = "Monokai",
        background = Color(0xFF1E1F1C),
        foreground = Color(0xFFF8F8F2),
        promptPrimary = Color(0xFFA6E22E),
        promptSecondary = Color(0xFFF92672),
        cursor = Color(0xFFF8F8F0),
        selection = Color(0x5566D9EF),
        ansiPalette = InfinityNeon.ansiPalette,
    )

    val all = listOf(InfinityNeon, UbuntuClassic, KaliCyber, SolarizedDark, Monokai)

    fun byId(id: String): TerminalColorPalette = all.firstOrNull { it.id == id } ?: InfinityNeon
}
