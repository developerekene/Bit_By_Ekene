package com.devekene.bit.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val BitLightColorScheme = lightColorScheme(
    primary = BitPurple,
    onPrimary = BitWhite,
    primaryContainer = BitPurpleContainer,
    onPrimaryContainer = BitPurpleDeep,
    secondary = BitPurpleBright,
    onSecondary = BitWhite,
    secondaryContainer = BitPurpleContainerStrong,
    onSecondaryContainer = BitPurpleDeep,
    tertiary = BitPurpleDeep,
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

private val BitShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun BitTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = BitLightColorScheme,
        typography = BitTypography,
        shapes = BitShapes,
        content = content
    )
}
