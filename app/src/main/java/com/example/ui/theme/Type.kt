package com.example.ui.theme

import android.content.Context
import android.graphics.Typeface
import android.graphics.fonts.Font as PlatformFont
import android.graphics.fonts.FontFamily as PlatformFontFamily
import android.os.Build
import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.example.R
import com.example.core.i18n.AppLanguage

val InterFontFamily = FontFamily(
  Font(R.font.inter, FontWeight.Normal),
  Font(R.font.inter, FontWeight.Medium),
  Font(R.font.inter, FontWeight.SemiBold),
  Font(R.font.inter, FontWeight.Bold),
)

val NotoSansUnicodeFontFamily = FontFamily(Font(R.font.noto_sans, FontWeight.Normal))
val NotoDevanagariFontFamily = FontFamily(Font(R.font.noto_sans_devanagari, FontWeight.Normal))
val NotoOriyaFontFamily = FontFamily(Font(R.font.noto_sans_oriya, FontWeight.Normal))
val NotoBengaliFontFamily = FontFamily(Font(R.font.noto_sans_bengali, FontWeight.Normal))
val NotoGujaratiFontFamily = FontFamily(Font(R.font.noto_sans_gujarati, FontWeight.Normal))
val NotoGurmukhiFontFamily = FontFamily(Font(R.font.noto_sans_gurmukhi, FontWeight.Normal))
val NotoTamilFontFamily = FontFamily(Font(R.font.noto_sans_tamil, FontWeight.Normal))
val NotoTeluguFontFamily = FontFamily(Font(R.font.noto_sans_telugu, FontWeight.Normal))
val NotoKannadaFontFamily = FontFamily(Font(R.font.noto_sans_kannada, FontWeight.Normal))
val NotoMalayalamFontFamily = FontFamily(Font(R.font.noto_sans_malayalam, FontWeight.Normal))

/**
 * Builds a multi-script Unicode fallback FontFamily using Inter for Latin/numbers
 * and all bundled regional Noto Sans .ttf fonts on API 29+.
 */
fun unicodeFallbackFontFamily(context: Context?): FontFamily {
  if (context == null || Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
    return InterFontFamily
  }
  return runCatching {
    val res = context.resources
    val primary = PlatformFontFamily.Builder(PlatformFont.Builder(res, R.font.inter).build()).build()
    val builder = Typeface.CustomFallbackBuilder(primary)
    listOf(
      R.font.noto_sans,
      R.font.noto_sans_devanagari,
      R.font.noto_sans_oriya,
      R.font.noto_sans_bengali,
      R.font.noto_sans_gujarati,
      R.font.noto_sans_gurmukhi,
      R.font.noto_sans_tamil,
      R.font.noto_sans_telugu,
      R.font.noto_sans_kannada,
      R.font.noto_sans_malayalam,
    ).forEach { fontRes ->
      builder.addCustomFallback(
        PlatformFontFamily.Builder(PlatformFont.Builder(res, fontRes).build()).build(),
      )
    }
    FontFamily(builder.build())
  }.getOrElse { InterFontFamily }
}

fun scriptFontFamilyForLanguage(language: AppLanguage): FontFamily = when (language) {
  AppLanguage.EN -> InterFontFamily
  AppLanguage.HI, AppLanguage.MR -> NotoDevanagariFontFamily
  AppLanguage.OR -> NotoOriyaFontFamily
  AppLanguage.BN -> NotoBengaliFontFamily
  AppLanguage.GU -> NotoGujaratiFontFamily
  AppLanguage.PA -> NotoGurmukhiFontFamily
  AppLanguage.TA -> NotoTamilFontFamily
  AppLanguage.TE -> NotoTeluguFontFamily
  AppLanguage.KN -> NotoKannadaFontFamily
  AppLanguage.ML -> NotoMalayalamFontFamily
}

fun buildOskhetriTypography(primaryFamily: FontFamily = InterFontFamily): Typography = Typography(
  displaySmall = TextStyle(
    fontFamily = primaryFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 30.sp,
    lineHeight = 36.sp,
    letterSpacing = (-0.5).sp,
  ),
  headlineMedium = TextStyle(
    fontFamily = primaryFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 24.sp,
    lineHeight = 32.sp,
    letterSpacing = (-0.3).sp,
  ),
  headlineSmall = TextStyle(
    fontFamily = primaryFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 20.sp,
    lineHeight = 28.sp,
    letterSpacing = (-0.2).sp,
  ),
  titleLarge = TextStyle(
    fontFamily = primaryFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 18.sp,
    lineHeight = 24.sp,
    letterSpacing = (-0.1).sp,
  ),
  titleMedium = TextStyle(
    fontFamily = primaryFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 16.sp,
    lineHeight = 22.sp,
    letterSpacing = 0.sp,
  ),
  titleSmall = TextStyle(
    fontFamily = primaryFamily,
    fontWeight = FontWeight.SemiBold,
    fontSize = 14.sp,
    lineHeight = 20.sp,
    letterSpacing = 0.sp,
  ),
  bodyLarge = TextStyle(
    fontFamily = primaryFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 15.sp,
    lineHeight = 22.sp,
    letterSpacing = 0.sp,
  ),
  bodyMedium = TextStyle(
    fontFamily = primaryFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 14.sp,
    lineHeight = 20.sp,
    letterSpacing = 0.1.sp,
  ),
  bodySmall = TextStyle(
    fontFamily = primaryFamily,
    fontWeight = FontWeight.Normal,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.2.sp,
  ),
  labelLarge = TextStyle(
    fontFamily = primaryFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 14.sp,
    lineHeight = 20.sp,
    letterSpacing = 0.1.sp,
  ),
  labelMedium = TextStyle(
    fontFamily = primaryFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 12.sp,
    lineHeight = 16.sp,
    letterSpacing = 0.2.sp,
  ),
  labelSmall = TextStyle(
    fontFamily = primaryFamily,
    fontWeight = FontWeight.Medium,
    fontSize = 11.sp,
    lineHeight = 14.sp,
    letterSpacing = 0.3.sp,
  ),
)

val OskhetriTypography = buildOskhetriTypography(InterFontFamily)
