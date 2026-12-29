package dev.better.core.design.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.LinearGradientShader
import androidx.compose.ui.graphics.Shader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.SolidColor
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.sin

/** Заливка поверхности: ровная в Rivian, градиент под 165° в HyperOS. */
@Immutable
data class SurfaceFill(val start: Color, val end: Color = start) {

    val brush: Brush get() = if (start == end) SolidColor(start) else SlantedGradient(start, end)
}

/** Повторяет `linear-gradient(165deg, …)` из макетов: длина линии считается по правилам CSS. */
private data class SlantedGradient(val start: Color, val end: Color) : ShaderBrush() {

    override fun createShader(size: Size): Shader {
        val angle = Math.toRadians(ANGLE)
        val dx = sin(angle).toFloat()
        val dy = -cos(angle).toFloat()
        val half = (abs(size.width * dx) + abs(size.height * dy)) / 2
        val center = Offset(size.width / 2, size.height / 2)
        val shift = Offset(dx * half, dy * half)
        return LinearGradientShader(center - shift, center + shift, listOf(start, end))
    }

    private companion object {
        const val ANGLE = 165.0
    }
}
