package dev.better.core.design.effect

import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.better.core.design.theme.BetterThemeTokens

/**
 * Свечение акцента за меню: два размытых пятна у края экрана.
 *
 * Размытие заменено радиальными градиентами с тем же профилем: `RenderEffect` есть только с Android 12,
 * а градиент ничего не стоит при перерисовке.
 *
 * @param alpha насколько свечение проявилось
 */
fun Modifier.ambientGlow(theme: BetterThemeTokens, onRight: Boolean, alpha: () -> Float = { 1f }): Modifier {
    if (theme.effects.glow <= 0f) return this
    val strength = (if (theme.colors.isLight) 0.55f else 0.36f) * theme.effects.glow
    val color = theme.colors.accent
    return drawBehind {
        val shown = alpha()
        if (shown <= 0f) return@drawBehind
        spot(TOP, color, strength.coerceAtMost(1f) * shown, onRight)
        spot(BOTTOM, color, (strength * 0.6f).coerceAtMost(1f) * shown, onRight)
    }
}

private class Spot(
    val centerX: Dp,
    val centerY: Dp,
    val scaleX: Dp,
    val scaleY: Dp,
    /** Непрозрачность на расстояниях 0, 0.3, 0.6… в долях масштаба: свёртка овала с гауссом. */
    val profile: List<Float>,
)

private fun DrawScope.spot(spot: Spot, color: Color, strength: Float, onRight: Boolean) {
    val radius = STEP * (spot.profile.size - 1)
    val center = Offset(
        x = if (onRight) size.width - spot.centerX.toPx() else spot.centerX.toPx(),
        y = spot.centerY.toPx(),
    )
    val rx = spot.scaleX.toPx() * radius
    val ry = spot.scaleY.toPx() * radius
    val stops = spot.profile.mapIndexed { index, alpha ->
        index / (spot.profile.size - 1f) to color.copy(alpha = alpha * strength)
    }.toTypedArray()
    withTransform({
        scale(1f, ry / rx, center)
    }) {
        drawCircle(
            brush = Brush.radialGradient(*stops, center = center, radius = rx),
            radius = rx,
            center = center,
        )
    }
}

private const val STEP = 0.3f

/** Овал 230 × 280 dp у верхнего угла, размытие 72. */
private val TOP = Spot(
    centerX = 45.dp,
    centerY = 140.dp,
    scaleX = 92.dp,
    scaleY = 100.dp,
    profile = listOf(0.788f, 0.762f, 0.687f, 0.573f, 0.437f, 0.302f, 0.187f, 0.102f, 0.049f, 0.021f, 0.008f, 0f),
)

/** Овал 200 × 220 dp у нижнего угла, размытие 80. */
private val BOTTOM = Spot(
    centerX = 40.dp,
    centerY = 570.dp,
    scaleX = 94.dp,
    scaleY = 97.dp,
    profile = listOf(0.577f, 0.554f, 0.490f, 0.398f, 0.296f, 0.200f, 0.123f, 0.068f, 0.034f, 0.015f, 0.006f, 0f),
)
