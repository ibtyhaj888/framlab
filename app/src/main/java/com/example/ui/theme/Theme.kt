package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val FrameLabColorScheme = darkColorScheme(
    primary = AmberGold,
    onPrimary = Obsidian,
    primaryContainer = AmberGoldContainer,
    onPrimaryContainer = AmberOnContainer,
    secondary = EmeraldLock,
    onSecondary = Obsidian,
    secondaryContainer = EmeraldLockContainer,
    onSecondaryContainer = EmeraldLock,
    tertiary = SkyInfo,
    onTertiary = Obsidian,
    tertiaryContainer = SkyInfoContainer,
    onTertiaryContainer = SkyInfo,
    error = CoralWarn,
    onError = Obsidian,
    errorContainer = CoralWarnContainer,
    onErrorContainer = CoralWarn,
    background = Obsidian,
    onBackground = OpticalIvory,
    surface = CharcoalSurface,
    onSurface = OpticalIvory,
    surfaceVariant = GraphiteCard,
    onSurfaceVariant = MutedSilver,
    surfaceContainerLowest = Obsidian,
    surfaceContainerLow = CharcoalSurface,
    surfaceContainer = GraphiteCard,
    surfaceContainerHigh = SlateElevated,
    surfaceContainerHighest = SlateElevated,
    outline = HairlineBorder,
    outlineVariant = GraphiteCard
)

val FrameLabShapes = Shapes(
    extraSmall = RoundedCornerShape(6.dp),
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FrameLabTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = FrameLabColorScheme,
        typography = AppTypography,
        shapes = FrameLabShapes,
        content = content
    )
}
