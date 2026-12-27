package com.devekene.bit.ui.theme

import android.os.Build
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.devekene.bit.model.AppAccentPalette
import com.devekene.bit.model.AppThemeMode

private data class AccentTokens(
    val lightPrimary: Color,
    val lightSecondary: Color,
    val lightDeep: Color,
    val lightContainer: Color,
    val lightContainerStrong: Color,
    val darkPrimary: Color,
    val darkOnPrimary: Color,
    val darkContainer: Color,
    val darkContainerStrong: Color
)

private fun accentTokensFor(palette: AppAccentPalette): AccentTokens = when (palette) {
    AppAccentPalette.PURPLE, AppAccentPalette.DYNAMIC -> AccentTokens(
        lightPrimary = BitPurple,
        lightSecondary = BitPurpleBright,
        lightDeep = BitPurpleDeep,
        lightContainer = BitPurpleContainer,
        lightContainerStrong = BitPurpleContainerStrong,
        darkPrimary = BitPurpleLight,
        darkOnPrimary = BitPurpleDarkOnPrimary,
        darkContainer = BitPurpleDarkContainer,
        darkContainerStrong = BitPurpleDarkContainerStrong
    )

    AppAccentPalette.EMERALD -> AccentTokens(
        lightPrimary = Color(0xFF059669),
        lightSecondary = Color(0xFF10B981),
        lightDeep = Color(0xFF065F46),
        lightContainer = Color(0xFFD1FAE5),
        lightContainerStrong = Color(0xFFA7F3D0),
        darkPrimary = Color(0xFF34D399),
        darkOnPrimary = Color(0xFF022C22),
        darkContainer = Color(0xFF064E3B),
        darkContainerStrong = Color(0xFF047857)
    )

    AppAccentPalette.CRIMSON -> AccentTokens(
        lightPrimary = Color(0xFFDC2626),
        lightSecondary = Color(0xFFEF4444),
        lightDeep = Color(0xFF991B1B),
        lightContainer = Color(0xFFFEE2E2),
        lightContainerStrong = Color(0xFFFECACA),
        darkPrimary = Color(0xFFF87171),
        darkOnPrimary = Color(0xFF450A0A),
        darkContainer = Color(0xFF7F1D1D),
        darkContainerStrong = Color(0xFF991B1B)
    )

    AppAccentPalette.MONOCHROME -> AccentTokens(
        lightPrimary = Color(0xFF1F2937),
        lightSecondary = Color(0xFF374151),
        lightDeep = Color(0xFF111827),
        lightContainer = Color(0xFFE5E7EB),
        lightContainerStrong = Color(0xFFD1D5DB),
        darkPrimary = Color(0xFFE5E7EB),
        darkOnPrimary = Color(0xFF111827),
        darkContainer = Color(0xFF27272A),
        darkContainerStrong = Color(0xFF3F3F46)
    )
}

private fun buildLightScheme(accent: AccentTokens): ColorScheme = lightColorScheme(
    primary = accent.lightPrimary,
    onPrimary = BitWhite,
    primaryContainer = accent.lightContainer,
    onPrimaryContainer = accent.lightDeep,
    secondary = accent.lightSecondary,
    onSecondary = BitWhite,
    secondaryContainer = accent.lightContainerStrong,
    onSecondaryContainer = accent.lightDeep,
    tertiary = accent.lightDeep,
    onTertiary = BitWhite,
    background = BitWhite,
    onBackground = BitInk,
    surface = BitWhite,
    onSurface = BitInk,
    surfaceVariant = BitSurface,
    onSurfaceVariant = BitInkMuted,
    surfaceContainerLowest = BitWhite,
    surfaceContainerLow = BitSurfaceLow,
    surfaceContainer = BitSurface,
    surfaceContainerHigh = BitSurfaceHigh,
    outline = BitOutline,
    outlineVariant = BitOutlineSubtle,
    error = BitError,
    onError = BitWhite,
    errorContainer = BitErrorContainer,
    onErrorContainer = BitError
)

private fun buildDarkScheme(accent: AccentTokens, amoled: Boolean): ColorScheme = darkColorScheme(
    primary = accent.darkPrimary,
    onPrimary = accent.darkOnPrimary,
    primaryContainer = accent.darkContainer,
    onPrimaryContainer = BitDarkInk,
    secondary = accent.lightSecondary,
    onSecondary = BitWhite,
    secondaryContainer = accent.darkContainerStrong,
    onSecondaryContainer = BitDarkInk,
    tertiary = accent.lightContainerStrong,
    onTertiary = accent.darkOnPrimary,
    background = if (amoled) BitAmoledBg else BitDarkBg,
    onBackground = BitDarkInk,
    surface = if (amoled) BitAmoledBg else BitDarkBg,
    onSurface = BitDarkInk,
    surfaceVariant = if (amoled) BitAmoledSurface else BitDarkSurface,
    onSurfaceVariant = BitDarkInkMuted,
    surfaceContainerLowest = if (amoled) BitAmoledBg else BitDarkBg,
    surfaceContainerLow = if (amoled) BitAmoledSurfaceLow else BitDarkSurfaceLow,
    surfaceContainer = if (amoled) BitAmoledSurface else BitDarkSurface,
    surfaceContainerHigh = if (amoled) BitAmoledSurfaceHigh else BitDarkSurfaceHigh,
    outline = if (amoled) BitAmoledOutline else BitDarkOutline,
    outlineVariant = if (amoled) BitAmoledOutlineSubtle else BitDarkOutlineSubtle,
    error = BitErrorDark,
    onError = accent.darkOnPrimary,
    errorContainer = BitErrorDarkContainer,
    onErrorContainer = BitErrorDark
)

private val BitShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun BitTheme(
    themeMode: AppThemeMode = AppThemeMode.LIGHT,
    accentPalette: AppAccentPalette = AppAccentPalette.PURPLE,
    content: @Composable () -> Unit
) {
    val context = LocalContext.current
    val scheme = if (accentPalette == AppAccentPalette.DYNAMIC && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        when (themeMode) {
            AppThemeMode.LIGHT -> dynamicLightColorScheme(context).copy(
                background = BitWhite,
                surface = BitWhite
            )
            AppThemeMode.DARK -> dynamicDarkColorScheme(context)
            AppThemeMode.AMOLED -> dynamicDarkColorScheme(context).copy(
                background = BitAmoledBg,
                surface = BitAmoledBg,
                surfaceContainerLowest = BitAmoledBg,
                surfaceContainerLow = BitAmoledSurfaceLow
            )
        }
    } else {
        val tokens = accentTokensFor(accentPalette)
        when (themeMode) {
            AppThemeMode.LIGHT -> buildLightScheme(tokens)
            AppThemeMode.DARK -> buildDarkScheme(tokens, amoled = false)
            AppThemeMode.AMOLED -> buildDarkScheme(tokens, amoled = true)
        }
    }

    MaterialTheme(
        colorScheme = scheme,
        typography = BitTypography,
        shapes = BitShapes,
        content = content
    )
}
