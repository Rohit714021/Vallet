package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

private val VaultDarkColorScheme = darkColorScheme(
  primary = VioletAccent,
  onPrimary = Color.White,
  primaryContainer = VioletContainer,
  onPrimaryContainer = VioletText,
  secondary = ElectricMint,
  onSecondary = ObsidianBg,
  secondaryContainer = ElectricMintDark,
  onSecondaryContainer = ElectricMint,
  tertiary = WarmAmber,
  onTertiary = ObsidianBg,
  tertiaryContainer = WarmAmberDark,
  onTertiaryContainer = WarmAmber,
  error = CoralCrimson,
  onError = ObsidianBg,
  errorContainer = CoralCrimsonDark,
  onErrorContainer = CoralCrimson,
  background = ObsidianBg,
  onBackground = TextPrimary,
  surface = VaultSurface,
  onSurface = TextPrimary,
  surfaceVariant = VaultCard,
  onSurfaceVariant = TextSecondary,
  surfaceContainerLowest = ObsidianBg,
  surfaceContainerLow = VaultSurface,
  surfaceContainer = VaultSurfaceElevated,
  surfaceContainerHigh = VaultCard,
  surfaceContainerHighest = Color(0xFF1A1A22),
  outline = VaultBorder,
  outlineVariant = Color(0xFF191921),
)

private val VaultLightColorScheme = lightColorScheme(
  primary = LightPrimary,
  onPrimary = Color.White,
  primaryContainer = Color(0xFFEDE7FA),
  onPrimaryContainer = Color(0xFF3E2287),
  secondary = Color(0xFF0B7A3E),
  onSecondary = Color.White,
  secondaryContainer = Color(0xFFEEF8F1),
  onSecondaryContainer = Color(0xFF0B7A3E),
  tertiary = LightTertiary,
  onTertiary = Color.White,
  tertiaryContainer = Color(0xFFFFF6E6),
  onTertiaryContainer = Color(0xFF78350F),
  error = LightError,
  onError = Color.White,
  errorContainer = Color(0xFFFDF1EF),
  onErrorContainer = Color(0xFF881337),
  background = LightBg,
  onBackground = Color(0xFF17181A),
  surface = LightSurface,
  onSurface = Color(0xFF17181A),
  surfaceVariant = LightSurfaceVariant,
  onSurfaceVariant = Color(0xFF63666C),
  outline = Color(0xFFE4E5E8),
)

val VaultShapes = Shapes(
  small = RoundedCornerShape(10.dp),
  medium = RoundedCornerShape(12.dp),
  large = RoundedCornerShape(18.dp),
  extraLarge = RoundedCornerShape(24.dp),
)

@Composable
fun ObsidianVaultTheme(
  darkTheme: Boolean = true,
  content: @Composable () -> Unit,
) {
  val colorScheme = if (darkTheme) VaultDarkColorScheme else VaultLightColorScheme
  MaterialTheme(
    colorScheme = colorScheme,
    typography = VaultTypography,
    shapes = VaultShapes,
    content = content,
  )
}
