package dev.better.core.design.effect

import android.graphics.Paint
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.addOutline
import androidx.compose.ui.graphics.asAndroidPath
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.better.core.design.theme.ShadowSpec

/**
 * Мягкая тень как `box-shadow` в макетах. Под самой фигурой не рисуется,
 * поэтому подходит полупрозрачным поверхностям.
 */
fun Modifier.softShadow(shape: Shape, blur: Dp, color: Color, offsetY: Dp = 0.dp): Modifier =
    if (color.alpha == 0f || blur <= 0.dp) {
        this
    } else {
        drawWithCache {
            val outline: Outline = shape.createOutline(size, layoutDirection, this)
            val path = Path().apply { addOutline(outline) }
            val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                this.color = color.copy(alpha = 1f).toArgb()
                // Радиус CSS — это два сигма, Skia считает сигма от радиуса по своей формуле.
                val sigma = blur.toPx() / 2
                setShadowLayer(((sigma - 0.5f) / SKIA_SIGMA_SCALE).coerceAtLeast(0.1f), 0f, offsetY.toPx(), color.toArgb())
            }
            onDrawBehind {
                clipPath(path, ClipOp.Difference) {
                    drawIntoCanvas { it.nativeCanvas.drawPath(path.asAndroidPath(), paint) }
                }
            }
        }
    }

fun Modifier.softShadow(shape: Shape, spec: ShadowSpec): Modifier =
    softShadow(shape, spec.blur, spec.color, spec.offsetY)

private const val SKIA_SIGMA_SCALE = 0.57735f
