package dev.better.core.design.component

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.better.core.design.effect.softShadow
import dev.better.core.design.theme.BetterMotion
import dev.better.core.design.theme.BetterTheme
import dev.better.core.design.theme.ThemeFamily

enum class GaugeTone { NORMAL, WARN, STALE }

/** Чёрная подложка кольца и полосы в светлой Rivian: лайм на белом не читается. */
private val darkTrack: Boolean
    @Composable get() = BetterTheme.colors.isLight && BetterTheme.family == ThemeFamily.RIVIAN

private val WarnOnDark = Color(0xFFFFB52E)

@Composable
private fun GaugeTone.color(): Color = when (this) {
    GaugeTone.NORMAL -> BetterTheme.colors.accent
    // На тёмной дорожке светлой темы её собственный оранжевый слишком тусклый.
    GaugeTone.WARN -> if (darkTrack) WarnOnDark else BetterTheme.colors.warn
    GaugeTone.STALE -> BetterTheme.colors.mute
}

/** Кольцо заряда. [percent] `null` — данных нет, остаётся одна подложка. */
@Composable
fun ChargeRing(
    percent: Float?,
    modifier: Modifier = Modifier,
    size: Dp = 54.dp,
    tone: GaugeTone = GaugeTone.NORMAL,
    content: @Composable BoxScope.() -> Unit,
) {
    val dark = darkTrack && tone != GaugeTone.STALE && percent != null
    val track = if (dark) BetterTheme.colors.gaugeTrack else BetterTheme.colors.control
    val color = tone.color()
    Box(
        modifier.size(size).drawBehind {
            val radius = (this.size.minDimension - 7.dp.toPx()) / 2
            val topLeft = Offset(center.x - radius, center.y - radius)
            val arcSize = Size(radius * 2, radius * 2)
            drawCircle(track, radius, style = Stroke((if (dark) 7.dp else 5.dp).toPx()))
            if (percent != null) {
                drawArc(
                    color = color,
                    startAngle = -90f,
                    sweepAngle = 360f * percent.coerceIn(0f, 100f) / 100f,
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke((if (dark) 4.dp else 5.dp).toPx(), cap = StrokeCap.Round),
                )
            }
        },
        contentAlignment = Alignment.Center,
        content = content,
    )
}

/**
 * Полоса заряда с меткой порога или цели зарядки.
 *
 * @param description для чтения с экрана: у полосы нет подписи
 */
@Composable
fun ChargeBar(
    percent: Float,
    description: String,
    modifier: Modifier = Modifier,
    thresholdPercent: Int? = null,
    targetPercent: Int? = null,
    tone: GaugeTone = GaugeTone.NORMAL,
) {
    val colors = BetterTheme.colors
    val dark = darkTrack
    val track = if (dark) colors.gaugeTrack else colors.control
    val color = tone.color()
    val marker = targetPercent ?: thresholdPercent
    val markerColor = if (targetPercent != null) colors.ink else colors.warn
    val glow = if (tone == GaugeTone.NORMAL && !colors.isLight) 0.4f * BetterTheme.effects.glow else 0f
    Box(
        modifier.fillMaxWidth().height(24.dp).semantics { contentDescription = description },
    ) {
        Box(
            Modifier
                .fillMaxWidth((percent / 100f).coerceIn(0f, 1f))
                .height(24.dp)
                .softShadow(RoundedCornerShape(12.dp), 16.dp, colors.accent.copy(alpha = glow.coerceAtMost(1f))),
        )
        Box(Modifier.fillMaxWidth().height(24.dp).drawBehind {
            val radius = CornerRadius(12.dp.toPx())
            val inset = if (dark) 4.dp.toPx() else 0f
            drawRoundRect(track, cornerRadius = radius)
            val height = size.height - 2 * inset
            val width = (size.width - 2 * inset) * percent.coerceIn(0f, 100f) / 100f
            drawRoundRect(
                color,
                Offset(inset, inset),
                Size(width.coerceAtLeast(height), height),
                CornerRadius(height / 2),
            )
            if (marker != null) {
                val x = size.width * marker / 100f
                val gap = 2.dp.toPx()
                val top = -5.dp.toPx()
                drawRoundRect(
                    colors.markerOutline,
                    Offset(x - gap * 2, top - gap),
                    Size(gap * 4, 34.dp.toPx() + gap * 2),
                    CornerRadius(4.dp.toPx()),
                )
                drawRoundRect(markerColor, Offset(x - gap, top), Size(gap * 2, 34.dp.toPx()), CornerRadius(gap))
            }
        })
    }
}

/** Столбики без осей: важна форма, а не точное значение. [highlighted] выделен цветом. */
@Composable
fun Bars(
    values: List<Float>,
    highlighted: Int,
    modifier: Modifier = Modifier,
    height: Dp = 64.dp,
    gap: Dp = 6.dp,
    labels: List<String>? = null,
) {
    val colors = BetterTheme.colors
    val max = values.maxOrNull()?.takeIf { it > 0f } ?: 1f
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(gap), Alignment.Bottom) {
        values.forEachIndexed { index, value ->
            val isHighlighted = index == highlighted
            Column(
                Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height((height * (value / max)).coerceAtLeast(4.dp))
                        .background(if (isHighlighted) colors.selected else colors.control, RoundedCornerShape(8.dp)),
                )
                labels?.let {
                    Text(
                        it[index],
                        style = BetterTheme.type.caption,
                        color = if (isHighlighted) colors.ink else colors.mute,
                    )
                }
            }
        }
    }
}

/** Ожидание: дуга в 28 % окружности, оборот за 900 мс. */
@Composable
fun Spinner(
    modifier: Modifier = Modifier,
    size: Dp = 40.dp,
    strokeWidth: Dp = 4.dp,
    color: Color = BetterTheme.colors.accentInk,
) {
    val angle by rememberInfiniteTransition(label = "spinner").animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(BetterMotion.SPINNER_TURN, easing = LinearEasing), RepeatMode.Restart),
        label = "angle",
    )
    val track = BetterTheme.colors.line
    Box(
        modifier.size(size).drawBehind {
            val stroke = strokeWidth.toPx()
            val inset = Offset(stroke / 2, stroke / 2)
            val arc = Size(this.size.width - stroke, this.size.height - stroke)
            drawCircle(track, arc.width / 2, style = Stroke(stroke))
            drawArc(color, angle - 60f, 101f, false, inset, arc, style = Stroke(stroke, cap = StrokeCap.Round))
        },
    )
}
