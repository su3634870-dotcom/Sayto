package com.sayto.gtastudio.core.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable

private val SaytoDarkColorScheme = darkColorScheme(
    primary = SaytoColors.ElectricBlue,
    onPrimary = SaytoColors.PureWhite,
    primaryContainer = SaytoColors.ElectricBlueMuted,
    onPrimaryContainer = SaytoColors.PureWhite,
    secondary = SaytoColors.CyanBlue,
    onSecondary = SaytoColors.DeepCharcoal,
    secondaryContainer = SaytoColors.CyanBlueMuted,
    onSecondaryContainer = SaytoColors.CyanBlue,
    tertiary = SaytoColors.ElectricBlueBright,
    onTertiary = SaytoColors.DeepCharcoal,
    background = SaytoColors.DeepCharcoal,
    onBackground = SaytoColors.PureWhite,
    surface = SaytoColors.DarkNavy,
    onSurface = SaytoColors.PureWhite,
    surfaceVariant = SaytoColors.DarkNavyElevated,
    onSurfaceVariant = SaytoColors.SoftGrey,
    surfaceContainerLowest = SaytoColors.DeepCharcoal,
    surfaceContainerLow = SaytoColors.CharcoalElevated,
    surfaceContainer = SaytoColors.DarkNavy,
    surfaceContainerHigh = SaytoColors.DarkNavyElevated,
    surfaceContainerHighest = SaytoColors.DarkNavyOverlay,
    outline = SaytoColors.SubtleBlueGreyBorder,
    outlineVariant = SaytoColors.SubtleBlueGreyBorder.copy(alpha = 0.6f),
    error = SaytoColors.ErrorCrimson,
    onError = SaytoColors.PureWhite,
    errorContainer = SaytoColors.ErrorContainer,
    onErrorContainer = SaytoColors.ErrorCrimson
)

@Composable
fun SaytoGtaStudioTheme(
    isArabic: Boolean = true,
    content: @Composable () -> Unit
) {
    MaterialTheme(
        colorScheme = SaytoDarkColorScheme,
        typography = buildSaytoTypography(isArabic = isArabic),
        shapes = SaytoShapes,
        content = content
    )
}
