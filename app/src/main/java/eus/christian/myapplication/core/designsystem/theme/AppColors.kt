package eus.christian.myapplication.core.designsystem.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

@Immutable
data class AppExtendedColors(
    val pageBg: Color,
    val bgRaised: Color,
    val bgRaised2: Color,
    val border: Color,
    val navBg: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val textTertiary: Color,
    val ember: Color,
    val emberDeep: Color,
    val onEmber: Color,
    val emberSoft: Color,
    val accent: Color,
    val accentSoft: Color,
    val brass: Color,
    val sage: Color,
    val sageSoft: Color,
    val mutedFill: Color,
    val heatEmpty: Color,
    val info: Color,
    val warn: Color,
    val danger: Color,
    val isDark: Boolean,
)

val DarkExtendedColors = AppExtendedColors(
    pageBg = Color(0xFF0A0A0A),
    bgRaised = Color(0xFF1C1C1C),
    bgRaised2 = Color(0xFF2B2B2B),
    border = Color(0xFF3E3E3E),
    navBg = Color(0xD90A0A0A),
    textPrimary = Color(0xFFFFFFFF),
    textSecondary = Color(0xFF9A9A9A),
    textTertiary = Color(0xFF666666),
    ember = Color(0xFFFFFFFF),
    emberDeep = Color(0xFFD0D0D0),
    onEmber = Color(0xFF0A0A0A),
    emberSoft = Color(0x1AFFFFFF),
    accent = Color(0xFFD9A184),
    accentSoft = Color(0x29D9A184),
    brass = Color(0xFFB98F72),
    sage = Color(0xFF8FA377),
    sageSoft = Color(0x298FA377),
    mutedFill = Color(0xFF2A2A2A),
    heatEmpty = Color(0xFF242424),
    info = Color(0xFF7FA8C9),
    warn = Color(0xFFE0B15A),
    danger = Color(0xFFE5674C),
    isDark = true,
)

val AmoledExtendedColors = DarkExtendedColors.copy(
    pageBg = Color(0xFF000000),
    bgRaised = Color(0xFF111111),
    bgRaised2 = Color(0xFF1E1E1E),
    border = Color(0xFF2E2E2E),
    navBg = Color(0xE6000000),
    mutedFill = Color(0xFF1A1A1A),
    heatEmpty = Color(0xFF161616),
)

val LightExtendedColors = AppExtendedColors(
    pageBg = Color(0xFFFFFEFD),
    bgRaised = Color(0xFFFFFFFF),
    bgRaised2 = Color(0xFFECE8E3),
    border = Color(0xFFE0DBD5),
    navBg = Color(0xF2FFFEFD),
    textPrimary = Color(0xFF1A1713),
    textSecondary = Color(0xFF5F574F),
    textTertiary = Color(0xFF8A8179),
    ember = Color(0xFF1A1713),
    emberDeep = Color(0xFF000000),
    onEmber = Color(0xFFFFFFFF),
    emberSoft = Color(0x121A1713),
    accent = Color(0xFF9E4E27),
    accentSoft = Color(0x1F9E4E27),
    brass = Color(0xFF8A6B41),
    sage = Color(0xFF3D7A52),
    sageSoft = Color(0x1F3D7A52),
    mutedFill = Color(0xFFE9E4DE),
    heatEmpty = Color(0xFFE7E2DC),
    info = Color(0xFF3268A0),
    warn = Color(0xFF9A6A12),
    danger = Color(0xFFC0392B),
    isDark = false,
)

val LocalExtendedColors = staticCompositionLocalOf { DarkExtendedColors }
