package com.example.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

enum class LayoutWidthClass {
  COMPACT,
  MEDIUM,
  EXPANDED,
}

@Immutable
data class OskhetriTokens(
  val spaceXs: Dp = 4.dp,
  val spaceSm: Dp = 8.dp,
  val spaceMd: Dp = 12.dp,
  val spaceLg: Dp = 16.dp,
  val spaceXl: Dp = 24.dp,
  val space2xl: Dp = 32.dp,
  val radiusSm: Dp = 6.dp,
  val radiusMd: Dp = 10.dp,
  val radiusLg: Dp = 14.dp,
  val borderWidth: Dp = 1.dp,
  val minTouchTarget: Dp = 48.dp,
  val sidebarWidth: Dp = 256.dp,
  val railWidth: Dp = 80.dp,
  val maxContentWidth: Dp = 1200.dp,
  val widthClass: LayoutWidthClass = LayoutWidthClass.COMPACT,
)

fun tokensForWidth(availableWidth: Dp): OskhetriTokens {
  val widthClass = when {
    availableWidth >= 840.dp -> LayoutWidthClass.EXPANDED
    availableWidth >= 600.dp -> LayoutWidthClass.MEDIUM
    else -> LayoutWidthClass.COMPACT
  }
  return when (widthClass) {
    LayoutWidthClass.COMPACT -> OskhetriTokens(
      spaceLg = 16.dp,
      spaceXl = 20.dp,
      widthClass = widthClass,
    )
    LayoutWidthClass.MEDIUM -> OskhetriTokens(
      spaceLg = 20.dp,
      spaceXl = 24.dp,
      widthClass = widthClass,
    )
    LayoutWidthClass.EXPANDED -> OskhetriTokens(
      spaceLg = 24.dp,
      spaceXl = 28.dp,
      widthClass = widthClass,
    )
  }
}

val LocalOskhetriTokens = staticCompositionLocalOf { OskhetriTokens() }
