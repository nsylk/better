package dev.better.core.design.theme

import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Радиусы темы, ключи `r` в `design/tokens.json`. */
@Immutable
data class BetterRadii(
    val menu: Dp,
    val button: Dp,
    val sheet: Dp,
    val slot: Dp,
    val card: Dp,
    /** Широкая кнопка. */
    val pill: Dp,
    /** Сегменты и поле поиска. */
    val segment: Dp,
    val chip: Dp,
    val small: Dp = 12.dp,
    /** Скругление плитки приложения как доля размера. */
    val tileFraction: Float,
)

@Immutable
data class ShadowSpec(val offsetY: Dp, val blur: Dp, val color: Color)

/** Эффекты темы. У HyperOS свечения, размытия и ореола нет. */
@Immutable
data class BetterEffects(
    val shadow: ShadowSpec,
    /** Размытие снимка слота под страницей. Ноль — под страницей ровный фон. */
    val sheetBlur: Dp,
    /** Сила свечения, 1 соответствует макету при 60 %. */
    val glow: Float,
    /** Ореол слота. */
    val slotHalo: Boolean,
)

object BetterSpace {
    val xs = 4.dp
    val s = 8.dp
    val m = 12.dp
    val l = 16.dp
    val xl = 20.dp
    val xxl = 24.dp
}

object BetterMotion {
    /** Свечение у меню при запуске: без проявления фон вспыхивал бы. */
    const val GLOW_IN = 250

    const val PRESS = 90
    const val STATE = 150
    const val PAGE = 220
    const val PAGE_CLOSE = 160
    const val PANEL = 250
    const val PANEL_CLOSE = 180
    const val SLOT_RESIZE = 250
    const val CONTROLS_HIDE_AFTER = 4_000L
    const val PAGE_AUTO_CLOSE = 30_000L
    const val TOAST = 6_000L
    const val SPINNER_TURN = 900
    val EasingIn = CubicBezierEasing(0.2f, 0f, 0f, 1f)
    val EasingOut = CubicBezierEasing(0.3f, 0f, 1f, 1f)
}

internal val RivianRadii = BetterRadii(
    menu = 36.dp,
    button = 28.dp,
    sheet = 28.dp,
    slot = 28.dp,
    card = 22.dp,
    pill = 32.dp,
    segment = 28.dp,
    chip = 18.dp,
    tileFraction = 0.28f,
)

internal val HyperRadii = BetterRadii(
    menu = 28.dp,
    button = 20.dp,
    sheet = 32.dp,
    slot = 32.dp,
    card = 22.dp,
    pill = 20.dp,
    segment = 18.dp,
    chip = 12.dp,
    tileFraction = 0.32f,
)
