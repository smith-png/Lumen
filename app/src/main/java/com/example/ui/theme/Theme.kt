package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable

/**
 * Default light editorial theme: Warm Cream (#F6EDE3) canvas,
 * Deep Charcoal (#171615) ink & structure, Matte Burnt Orange (#C8733F) accent.
 */
val LumenLightColorScheme = lightColorScheme(
    primary = LumenMatteOrange,
    onPrimary = LumenCharcoal,
    primaryContainer = OrangeContainerLight,
    onPrimaryContainer = LumenCharcoal,
    secondary = LumenCharcoal,
    onSecondary = LumenCream,
    secondaryContainer = CreamHigh,
    onSecondaryContainer = LumenCharcoal,
    tertiary = LumenMatteOrange,
    onTertiary = LumenCharcoal,
    tertiaryContainer = OrangeContainerLight,
    onTertiaryContainer = LumenCharcoal,
    background = LumenCream,
    onBackground = LumenCharcoal,
    surface = LumenCream,
    onSurface = LumenCharcoal,
    surfaceVariant = CreamHigh,
    onSurfaceVariant = CharcoalMutedInk,
    surfaceContainerLowest = CreamLowest,
    surfaceContainerLow = CreamLow,
    surfaceContainer = CreamSurface,
    surfaceContainerHigh = CreamHigh,
    surfaceContainerHighest = CreamHighest,
    outline = CreamOutline,
    outlineVariant = CreamOutlineSubtle,
    error = ErrorTerracottaLight,
    onError = LumenCream,
    errorContainer = ErrorContainerLight,
    onErrorContainer = LumenCharcoal,
    scrim = LumenCharcoal,
)

/**
 * Dark editorial theme: Deep Charcoal (#171615) canvas,
 * Warm Cream (#F6EDE3) ink, Matte Burnt Orange (#C8733F) accent.
 */
val LumenDarkColorScheme = darkColorScheme(
    primary = LumenMatteOrange,
    onPrimary = LumenCharcoal,
    primaryContainer = OrangeContainerDark,
    onPrimaryContainer = LumenCream,
    secondary = LumenCream,
    onSecondary = LumenCharcoal,
    secondaryContainer = CharcoalHigh,
    onSecondaryContainer = LumenCream,
    tertiary = LumenMatteOrange,
    onTertiary = LumenCharcoal,
    tertiaryContainer = OrangeContainerDark,
    onTertiaryContainer = LumenCream,
    background = LumenCharcoal,
    onBackground = LumenCream,
    surface = LumenCharcoal,
    onSurface = LumenCream,
    surfaceVariant = CharcoalHigh,
    onSurfaceVariant = CreamMutedInk,
    surfaceContainerLowest = CharcoalLowest,
    surfaceContainerLow = CharcoalLow,
    surfaceContainer = CharcoalSurface,
    surfaceContainerHigh = CharcoalHigh,
    surfaceContainerHighest = CharcoalHighest,
    outline = CharcoalOutline,
    outlineVariant = CharcoalOutlineSubtle,
    error = ErrorTerracottaDark,
    onError = LumenCharcoal,
    errorContainer = ErrorContainerDark,
    onErrorContainer = LumenCream,
    scrim = LumenCharcoal,
)

@Composable
fun LumenTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit,
) {
    val accent = AccentStore.current
    val base = if (darkTheme) LumenDarkColorScheme else LumenLightColorScheme
    val container = if (darkTheme) accent.containerDark else accent.containerLight
    val colorScheme = base.copy(
        primary = accent.color,
        primaryContainer = container,
        tertiary = accent.color,
        tertiaryContainer = container,
        surfaceTint = accent.color,
        inversePrimary = accent.color,
    )

    MaterialTheme(
        colorScheme = colorScheme,
        typography = LumenTypography,
        shapes = LumenShapes,
        content = content,
    )
}
