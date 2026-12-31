package com.scholarbrain.app.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

private val ScholarLightScheme = lightColorScheme(
    primary = ScholarColors.Obsidian,
    onPrimary = ScholarColors.OnColor,
    primaryContainer = ScholarColors.PeriwinkleTint,
    onPrimaryContainer = ScholarColors.PeriwinkleDeep,
    secondary = ScholarColors.DeepTeal,
    onSecondary = ScholarColors.OnColor,
    secondaryContainer = ScholarColors.IceSky,
    onSecondaryContainer = ScholarColors.DeepTeal,
    tertiary = ScholarColors.Orchid,
    onTertiary = ScholarColors.Ink,
    tertiaryContainer = ScholarColors.OrchidTint,
    onTertiaryContainer = ScholarColors.OrchidDeep,
    error = ScholarColors.Coral,
    onError = ScholarColors.OnColor,
    errorContainer = ScholarColors.CoralTint,
    onErrorContainer = ScholarColors.CoralDeep,
    background = ScholarColors.Background,
    onBackground = ScholarColors.Ink,
    surface = ScholarColors.Surface,
    onSurface = ScholarColors.Ink,
    surfaceVariant = ScholarColors.SurfaceSoft,
    onSurfaceVariant = ScholarColors.InkSecondary,
    outline = ScholarColors.Border,
    outlineVariant = ScholarColors.BorderLip
)

private val ScholarShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(ScholarRadius.Sm),
    medium = RoundedCornerShape(ScholarRadius.Md),
    large = RoundedCornerShape(ScholarRadius.Lg),
    extraLarge = RoundedCornerShape(ScholarRadius.Xl)
)

@Composable
fun ScholarBrainTheme(
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = ScholarLightScheme,
        typography = ScholarTypography,
        shapes = ScholarShapes,
        content = content
    )
}
