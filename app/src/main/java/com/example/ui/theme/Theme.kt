package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val DesertSlateColorScheme = darkColorScheme(
    primary = SandstoneGold,
    onPrimary = SlateObsidian,
    primaryContainer = SandstoneWarm,
    onPrimaryContainer = SlateObsidian,
    secondary = OasisTeal,
    onSecondary = SlateObsidian,
    secondaryContainer = OasisTealDeep,
    onSecondaryContainer = SandstoneCream,
    tertiary = TerracottaAccent,
    onTertiary = TextPrimary,
    background = SlateObsidian,
    onBackground = TextPrimary,
    surface = SlateSurface,
    onSurface = TextPrimary,
    surfaceVariant = SlateSurfaceHigh,
    onSurfaceVariant = TextSecondary,
    outline = SlateBorder,
)

private val AppShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(14.dp),
    large = RoundedCornerShape(20.dp),
)

@Composable
fun MyApplicationTheme(
    content: @Composable () -> Unit,
) {
    MaterialTheme(
        colorScheme = DesertSlateColorScheme,
        typography = Typography,
        shapes = AppShapes,
        content = content,
    )
}
