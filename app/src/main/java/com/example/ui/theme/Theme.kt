package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DarkStudioColorScheme = darkColorScheme(
    primary = JadeElectric,
    onPrimary = JadeOnPrimary,
    primaryContainer = JadeElectricMuted,
    onPrimaryContainer = JadeContainerText,
    secondary = ChampagneAmber,
    onSecondary = ChampagneOnSecondary,
    secondaryContainer = ChampagneMuted,
    onSecondaryContainer = ChampagneContainerText,
    tertiary = PrismIndigo,
    onTertiary = ObsidianCanvas,
    tertiaryContainer = PrismIndigoMuted,
    onTertiaryContainer = PrismIndigoText,
    background = ObsidianCanvas,
    onBackground = InkTextPrimary,
    surface = ObsidianSurface,
    onSurface = InkTextPrimary,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = InkTextSecondary,
    surfaceContainerLowest = ObsidianCanvas,
    surfaceContainerLow = ObsidianSurface,
    surfaceContainer = ObsidianSurfaceHigh,
    surfaceContainerHigh = ObsidianSurfaceHighest,
    surfaceContainerHighest = ObsidianSurfaceHighest,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
    error = CoralErrorDark,
    onError = ObsidianCanvas,
    errorContainer = CoralErrorContainerDark,
    onErrorContainer = CoralErrorDark
)

private val LightStudioColorScheme = lightColorScheme(
    primary = JadeDeep,
    onPrimary = PearlSurface,
    primaryContainer = JadeLightContainer,
    onPrimaryContainer = JadeLightOnContainer,
    secondary = AmberDeep,
    onSecondary = PearlSurface,
    secondaryContainer = AmberLightContainer,
    onSecondaryContainer = AmberLightOnContainer,
    tertiary = IndigoDeep,
    onTertiary = PearlSurface,
    tertiaryContainer = IndigoLightContainer,
    onTertiaryContainer = IndigoLightOnContainer,
    background = PearlCanvas,
    onBackground = SlateTextPrimary,
    surface = PearlSurface,
    onSurface = SlateTextPrimary,
    surfaceVariant = PearlSurfaceHigh,
    onSurfaceVariant = SlateTextSecondary,
    surfaceContainerLowest = PearlSurface,
    surfaceContainerLow = PearlCanvas,
    surfaceContainer = PearlSurfaceHigh,
    surfaceContainerHigh = PearlSurfaceHighest,
    surfaceContainerHighest = PearlSurfaceHighest,
    outline = PearlOutline,
    outlineVariant = PearlOutlineSubtle,
    error = CoralErrorLight,
    onError = PearlSurface,
    errorContainer = CoralErrorContainerLight,
    onErrorContainer = CoralErrorLight
)

val StudioShapes = Shapes(
    extraSmall = RoundedCornerShape(8.dp),
    small = RoundedCornerShape(12.dp),
    medium = RoundedCornerShape(18.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(30.dp)
)

@Composable
fun LingshuTheme(
    darkTheme: Boolean = true,
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) DarkStudioColorScheme else LightStudioColorScheme
    MaterialTheme(
        colorScheme = colorScheme,
        typography = StudioTypography,
        shapes = StudioShapes,
        content = content
    )
}
