package com.uncap.navigator.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color

data class UncapColors(
    val bg: Color,
    val bgSecondary: Color,
    val glass: Color,
    val glassElevated: Color,
    val glassBorder: Color,
    val glassBorderAccent: Color,
    val primary: Color,
    val secondary: Color,
    val success: Color,
    val warning: Color,
    val error: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val isDark: Boolean
)

val DarkUncapColors = UncapColors(
    bg = Color(0xFF050810),
    bgSecondary = Color(0xFF0B1220),
    glass = Color(0xB80E182B),
    glassElevated = Color(0xCC14213B),
    glassBorder = Color(0x2EFFFFFF),
    glassBorderAccent = Color(0x66387BFF),
    primary = Color(0xFF387BFF),
    secondary = Color(0xFF00D4FF),
    success = Color(0xFF32E6A1),
    warning = Color(0xFFFFB547),
    error = Color(0xFFFF526C),
    textPrimary = Color(0xFFF6F8FF),
    textSecondary = Color(0xFF94A3B8),
    isDark = true
)

val LightUncapColors = UncapColors(
    bg = Color(0xFFF2F6FF),
    bgSecondary = Color(0xFFE6EEFF),
    glass = Color(0xD9FFFFFF),
    glassElevated = Color(0xF0FFFFFF),
    glassBorder = Color(0x260F172A),
    glassBorderAccent = Color(0x66387BFF),
    primary = Color(0xFF1D62F0),
    secondary = Color(0xFF0099C2),
    success = Color(0xFF059669),
    warning = Color(0xFFD97706),
    error = Color(0xFFE11D48),
    textPrimary = Color(0xFF0F172A),
    textSecondary = Color(0xFF475569),
    isDark = false
)

val LocalUncapColors = staticCompositionLocalOf { DarkUncapColors }

object UncapTheme {
    val colors: UncapColors
        @Composable get() = LocalUncapColors.current
}

@Composable
fun UNCAPTheme(darkTheme: Boolean = true, content: @Composable () -> Unit) {
    val uc = if (darkTheme) DarkUncapColors else LightUncapColors
    val scheme = if (darkTheme) {
        darkColorScheme(
            primary = uc.primary,
            secondary = uc.secondary,
            background = uc.bg,
            surface = uc.bgSecondary,
            onPrimary = Color.White,
            onBackground = uc.textPrimary,
            onSurface = uc.textPrimary,
            error = uc.error
        )
    } else {
        lightColorScheme(
            primary = uc.primary,
            secondary = uc.secondary,
            background = uc.bg,
            surface = uc.bgSecondary,
            onPrimary = Color.White,
            onBackground = uc.textPrimary,
            onSurface = uc.textPrimary,
            error = uc.error
        )
    }
    CompositionLocalProvider(LocalUncapColors provides uc) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}
