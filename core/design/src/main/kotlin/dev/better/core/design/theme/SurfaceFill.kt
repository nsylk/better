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

    val brush: Brush get() = if (start == end) SolidColor(start) else CssGradient(165.0, 0f to start, 1f to end)
}

/** Повторяет `linear-gradient(<angle>deg, …)` из макетов: длина линии считается по правилам CSS. */
class CssGradient(private val angle: Double, private vararg val stops: Pair<Float, Color>) : ShaderBrush() {

    override fun createShader(size: Size): Shader {
        val radians = Math.toRadians(angle)
        val dx = sin(radians).toFloat()
        val dy = -cos(radians).toFloat()
        val half = (abs(size.width * dx) + abs(size.height * dy)) / 2
        val center = Offset(size.width / 2, size.height / 2)
        val shift = Offset(dx * half, dy * half)
        return LinearGradientShader(center - shift, center + shift, stops.map { it.second }, stops.map { it.first })
    }

    override fun equals(other: Any?): Boolean =
        other is CssGradient && other.angle == angle && other.stops.contentEquals(stops)

    override fun hashCode(): Int = 31 * angle.hashCode() + stops.contentHashCode()
}
