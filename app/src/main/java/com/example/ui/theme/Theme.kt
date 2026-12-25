package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ColorHighlight = androidx.compose.ui.graphics.Color(0xFF2B241D)

private val ObsidianAmberColorScheme = darkColorScheme(
    primary = AmberPrimary,
    onPrimary = ObsidianVoid,
    primaryContainer = AmberContainer,
    onPrimaryContainer = AmberBright,
    secondary = AmberSoft,
    onSecondary = ObsidianVoid,
    secondaryContainer = AmberGlow,
    onSecondaryContainer = AmberSoft,
    tertiary = AmberDeep,
    onTertiary = WarmIvory,
    background = ObsidianVoid,
    onBackground = WarmIvory,
    surface = ObsidianBase,
    onSurface = WarmIvory,
    surfaceVariant = ObsidianElevated,
    onSurfaceVariant = MutedSand,
    surfaceContainerLowest = ObsidianVoid,
    surfaceContainerLow = ObsidianBase,
    surfaceContainer = ObsidianElevated,
    surfaceContainerHigh = ObsidianHigh,
    surfaceContainerHighest = ColorHighlight,
    outline = ObsidianOutline,
    outlineVariant = ObsidianOutlineSubtle,
    error = EmberError,
    onError = WarmIvory,
    errorContainer = EmberErrorContainer,
    onErrorContainer = WarmIvory,
)

val MyPlayerShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp),
)

@Composable
fun MyPlayerTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = ObsidianAmberColorScheme,
        typography = MyPlayerTypography,
        shapes = MyPlayerShapes,
        content = content,
    )
}
