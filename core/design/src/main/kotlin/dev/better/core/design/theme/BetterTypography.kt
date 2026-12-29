package dev.better.core.design.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.better.core.design.R

val Inter = FontFamily(
    Font(R.font.inter_medium, FontWeight.Medium),
    Font(R.font.inter_semibold, FontWeight.SemiBold),
    Font(R.font.inter_bold, FontWeight.Bold),
)

/** Роли текста из `design/tokens.json`. Цифры везде табличные, чтобы строка не дрожала. */
@Immutable
data class BetterTypography(
    /** Главное число страницы. */
    val display: TextStyle = style(64, 68, FontWeight.SemiBold, -0.03),
    /** Заголовок шага первого запуска. */
    val hero: TextStyle = style(40, 48, FontWeight.SemiBold, -0.02),
    val value: TextStyle = style(32, 38, FontWeight.SemiBold, -0.015),
    /** Число в плитке и давление у колеса, `num`. */
    val number: TextStyle = style(28, 34, FontWeight.SemiBold),
    val title: TextStyle = style(26, 32, FontWeight.SemiBold),
    /** Главная кнопка, названия и числа на боковых страницах. */
    val action: TextStyle = style(22, 28, FontWeight.SemiBold),
    val clock: TextStyle = style(22, 26, FontWeight.SemiBold, -0.02),
    val strong: TextStyle = style(20, 26, FontWeight.SemiBold),
    val body: TextStyle = style(20, 26, FontWeight.Medium),
    val caption: TextStyle = style(18, 24, FontWeight.Medium),
)

private fun style(size: Int, lineHeight: Int, weight: FontWeight, tracking: Double = 0.0) = TextStyle(
    fontFamily = Inter,
    fontWeight = weight,
    fontSize = size.sp,
    lineHeight = lineHeight.sp,
    letterSpacing = tracking.em,
    fontFeatureSettings = "tnum",
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.None),
)
