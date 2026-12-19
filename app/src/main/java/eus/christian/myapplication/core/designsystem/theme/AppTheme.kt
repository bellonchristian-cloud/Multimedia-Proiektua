package eus.christian.myapplication.core.designsystem.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import eus.christian.myapplication.domain.model.ThemeMode

val AppShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(14.dp),
    medium = RoundedCornerShape(20.dp),
    large = RoundedCornerShape(26.dp),
    extraLarge = RoundedCornerShape(32.dp),
)

private fun colorSchemeFor(colors: AppExtendedColors): ColorScheme {
    val base = if (colors.isDark) {
        darkColorScheme(
            primary = colors.ember,
            onPrimary = colors.onEmber,
            primaryContainer = colors.emberSoft,
            onPrimaryContainer = colors.ember,
            secondary = colors.accent,
            onSecondary = colors.onEmber,
            secondaryContainer = colors.accentSoft,
            onSecondaryContainer = colors.accent,
            tertiary = colors.sage,
            onTertiary = colors.onEmber,
            tertiaryContainer = colors.sageSoft,
            onTertiaryContainer = colors.sage,
            background = colors.pageBg,
            onBackground = colors.textPrimary,
            surface = colors.bgRaised,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.bgRaised2,
            onSurfaceVariant = colors.textSecondary,
            surfaceContainer = colors.bgRaised,
            surfaceContainerHigh = colors.bgRaised2,
            outline = colors.border,
            outlineVariant = colors.border,
            error = colors.danger,
            onError = Color.White,
        )
    } else {
        lightColorScheme(
            primary = colors.ember,
            onPrimary = colors.onEmber,
            primaryContainer = colors.emberSoft,
            onPrimaryContainer = colors.ember,
            secondary = colors.accent,
            onSecondary = Color.White,
            secondaryContainer = colors.accentSoft,
            onSecondaryContainer = colors.accent,
            tertiary = colors.sage,
            onTertiary = Color.White,
            tertiaryContainer = colors.sageSoft,
            onTertiaryContainer = colors.sage,
            background = colors.pageBg,
            onBackground = colors.textPrimary,
            surface = colors.bgRaised,
            onSurface = colors.textPrimary,
            surfaceVariant = colors.bgRaised2,
            onSurfaceVariant = colors.textSecondary,
            surfaceContainer = colors.bgRaised,
            surfaceContainerHigh = colors.bgRaised2,
            outline = colors.border,
            outlineVariant = colors.border,
            error = colors.danger,
            onError = Color.White,
        )
    }
    return base
}

@Composable
fun AppTheme(
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    content: @Composable () -> Unit,
) {
    val dark = when (themeMode) {
        ThemeMode.SYSTEM -> isSystemInDarkTheme()
        ThemeMode.DARK, ThemeMode.AMOLED -> true
        ThemeMode.LIGHT -> false
    }
    val extended = when {
        themeMode == ThemeMode.AMOLED -> AmoledExtendedColors
        dark -> DarkExtendedColors
        else -> LightExtendedColors
    }
    val colorScheme = remember(extended) { colorSchemeFor(extended) }
    CompositionLocalProvider(LocalExtendedColors provides extended) {
        MaterialTheme(
            colorScheme = colorScheme,
            typography = AppTypography,
            shapes = AppShapes,
            content = content,
        )
    }
}
