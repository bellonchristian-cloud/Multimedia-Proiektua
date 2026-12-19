package eus.christian.myapplication.core.designsystem.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import eus.christian.myapplication.R

@OptIn(ExperimentalTextApi::class)
private fun nunito(weight: FontWeight) = Font(
    resId = R.font.nunito_variable,
    weight = weight,
    variationSettings = FontVariation.Settings(FontVariation.weight(weight.weight)),
)

val NunitoFontFamily = FontFamily(
    nunito(FontWeight.Normal),
    nunito(FontWeight.Medium),
    nunito(FontWeight.SemiBold),
    nunito(FontWeight.Bold),
    nunito(FontWeight.ExtraBold),
    nunito(FontWeight.Black),
)

private fun style(
    size: Int,
    lineHeight: Int,
    weight: FontWeight = FontWeight.SemiBold,
    letterSpacing: Double = 0.0,
) = TextStyle(
    fontFamily = NunitoFontFamily,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = letterSpacing.sp,
)

val AppTypography = Typography(
    displayLarge = style(38, 42, FontWeight.ExtraBold, -0.5),
    displayMedium = style(32, 36, FontWeight.ExtraBold, -0.4),
    displaySmall = style(28, 32, FontWeight.Bold, -0.3),
    headlineLarge = style(26, 30, FontWeight.Bold),
    headlineMedium = style(24, 28, FontWeight.Bold),
    headlineSmall = style(22, 26, FontWeight.Bold),
    titleLarge = style(20, 24, FontWeight.Bold),
    titleMedium = style(17, 22, FontWeight.SemiBold),
    titleSmall = style(15, 20, FontWeight.SemiBold),
    bodyLarge = style(16, 23, FontWeight.Normal),
    bodyMedium = style(14, 20, FontWeight.Normal),
    bodySmall = style(12, 17, FontWeight.Normal),
    labelLarge = style(14, 18, FontWeight.Bold),
    labelMedium = style(12, 16, FontWeight.SemiBold),
    labelSmall = style(11, 14, FontWeight.Bold, 1.2),
)
