package com.example.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val MoneyLightColorScheme = lightColorScheme(
    primary = DeepEmerald,
    onPrimary = Color.White,
    primaryContainer = SoftMintContainer,
    onPrimaryContainer = OnSoftMint,
    secondary = TealEmerald,
    onSecondary = Color.White,
    secondaryContainer = WarmSandContainer,
    onSecondaryContainer = PineCharcoal,
    tertiary = WarmAmberAlert,
    onTertiary = Color.White,
    tertiaryContainer = SoftAmberContainer,
    onTertiaryContainer = OnSoftAmber,
    error = TerracottaSpend,
    onError = Color.White,
    errorContainer = SoftCoralContainer,
    onErrorContainer = OnSoftCoral,
    background = CreamCanvas,
    onBackground = PineCharcoal,
    surface = PureIvorySurface,
    onSurface = PineCharcoal,
    surfaceVariant = WarmAlabaster,
    onSurfaceVariant = MutedSageSlate,
    outline = SoftSageOutline,
    outlineVariant = WarmSandContainer
)

private val MoneyDarkColorScheme = darkColorScheme(
    primary = EmeraldMintDark,
    onPrimary = OnEmeraldDark,
    primaryContainer = MintContainerDark,
    onPrimaryContainer = CreamInkDark,
    secondary = JadeHighlight,
    onSecondary = OnEmeraldDark,
    secondaryContainer = ObsidianSurfaceHigh,
    onSecondaryContainer = CreamInkDark,
    tertiary = AmberDark,
    onTertiary = Color(0xFF2B1800),
    tertiaryContainer = AmberContainerDark,
    onTertiaryContainer = Color(0xFFFDE68A),
    error = CoralDark,
    onError = Color(0xFF3E1005),
    errorContainer = CoralContainerDark,
    onErrorContainer = Color(0xFFFECACA),
    background = ObsidianCanvas,
    onBackground = CreamInkDark,
    surface = ObsidianSurface,
    onSurface = CreamInkDark,
    surfaceVariant = ObsidianSurfaceHigh,
    onSurfaceVariant = SageMutedDark,
    outline = DarkOutline,
    outlineVariant = ObsidianSurfaceHigh
)

val MoneyShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun MoneyTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    content: @Composable () -> Unit
) {
    val colorScheme = if (darkTheme) MoneyDarkColorScheme else MoneyLightColorScheme

    MaterialTheme(
        colorScheme = colorScheme,
        typography = MoneyTypography,
        shapes = MoneyShapes,
        content = content
    )
}
