package com.example.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp

private val OskhetriLightColorScheme = lightColorScheme(
  primary = OskhetriColors.Emerald,
  onPrimary = OskhetriColors.WarmWhite,
  primaryContainer = OskhetriColors.EmeraldSubtle,
  onPrimaryContainer = OskhetriColors.Graphite,
  secondary = OskhetriColors.Charcoal,
  onSecondary = OskhetriColors.WarmWhite,
  secondaryContainer = OskhetriColors.Border,
  onSecondaryContainer = OskhetriColors.Graphite,
  tertiary = OskhetriColors.NeutralGrey,
  onTertiary = OskhetriColors.WarmWhite,
  background = OskhetriColors.WarmWhite,
  onBackground = OskhetriColors.Graphite,
  surface = OskhetriColors.PureWarmSurface,
  onSurface = OskhetriColors.Graphite,
  surfaceVariant = OskhetriColors.WarmWhite,
  onSurfaceVariant = OskhetriColors.NeutralGrey,
  outline = OskhetriColors.Border,
  outlineVariant = OskhetriColors.Border,
  error = OskhetriColors.Charcoal,
  onError = OskhetriColors.WarmWhite,
  errorContainer = OskhetriColors.GraphiteSubtle,
  onErrorContainer = OskhetriColors.Graphite,
)

private val OskhetriDarkColorScheme = darkColorScheme(
  primary = OskhetriColors.Emerald,
  onPrimary = OskhetriColors.WarmWhite,
  primaryContainer = OskhetriColors.EmeraldSubtle,
  onPrimaryContainer = OskhetriColors.WarmWhite,
  secondary = OskhetriColors.WarmWhite,
  onSecondary = OskhetriColors.Graphite,
  secondaryContainer = OskhetriColors.Charcoal,
  onSecondaryContainer = OskhetriColors.WarmWhite,
  tertiary = OskhetriColors.NeutralGrey,
  onTertiary = OskhetriColors.Graphite,
  background = OskhetriColors.Graphite,
  onBackground = OskhetriColors.WarmWhite,
  surface = OskhetriColors.Charcoal,
  onSurface = OskhetriColors.WarmWhite,
  surfaceVariant = OskhetriColors.Charcoal,
  onSurfaceVariant = OskhetriColors.NeutralGrey,
  outline = OskhetriColors.CharcoalBorder,
  outlineVariant = OskhetriColors.CharcoalBorder,
  error = OskhetriColors.WarmWhite,
  onError = OskhetriColors.Graphite,
  errorContainer = OskhetriColors.Charcoal,
  onErrorContainer = OskhetriColors.WarmWhite,
)

private val OskhetriShapes = Shapes(
  extraSmall = RoundedCornerShape(6.dp),
  small = RoundedCornerShape(8.dp),
  medium = RoundedCornerShape(10.dp),
  large = RoundedCornerShape(14.dp),
  extraLarge = RoundedCornerShape(18.dp),
)

@Composable
fun OskhetriTheme(
  darkTheme: Boolean = false,
  tokens: OskhetriTokens = OskhetriTokens(),
  content: @Composable () -> Unit,
) {
  val context = LocalContext.current
  val typography = remember(context) {
    buildOskhetriTypography(unicodeFallbackFontFamily(context))
  }
  val colorScheme = if (darkTheme) OskhetriDarkColorScheme else OskhetriLightColorScheme
  CompositionLocalProvider(LocalOskhetriTokens provides tokens) {
    MaterialTheme(
      colorScheme = colorScheme,
      typography = typography,
      shapes = OskhetriShapes,
      content = content,
    )
  }
}
