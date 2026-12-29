package dev.better.core.design.effect

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.Paint
import android.graphics.Rect
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import kotlin.math.roundToInt
import kotlin.math.sqrt

/**
 * Размытие маленькой копии картинки. Считается на процессоре и работает на всех версиях Android:
 * `RenderEffect` появился в 12-й, а на части машин с DiLink 5.0 стоит 11-я.
 *
 * Картинка уменьшается в [SCALE] раз, поэтому вся операция занимает доли миллисекунды.
 */
object LowResBlur {

    /** Во сколько раз копия меньше слота в dp. */
    const val SCALE = 8

    /**
     * @param widthDp и [heightDp] размер области, которую занимает картинка
     * @param marginDp прозрачные поля вокруг: ореолу нужно место, чтобы растечься за край
     * @param sigmaDp размытие, как `filter: blur()` в макетах
     */
    fun blur(
        source: Bitmap,
        widthDp: Float,
        heightDp: Float,
        marginDp: Float,
        sigmaDp: Float,
        saturation: Float,
    ): ImageBitmap {
        val margin = (marginDp / SCALE).roundToInt()
        val w = (widthDp / SCALE).roundToInt().coerceAtLeast(1)
        val h = (heightDp / SCALE).roundToInt().coerceAtLeast(1)
        val out = Bitmap.createBitmap(w + 2 * margin, h + 2 * margin, Bitmap.Config.ARGB_8888)
        val paint = Paint(Paint.FILTER_BITMAP_FLAG).apply {
            colorFilter = ColorMatrixColorFilter(ColorMatrix().apply { setSaturation(saturation) })
        }
        Canvas(out).drawBitmap(shrink(source, w, h), null, Rect(margin, margin, margin + w, margin + h), paint)

        val pixels = IntArray(out.width * out.height)
        out.getPixels(pixels, 0, out.width, 0, 0, out.width, out.height)
        blur(pixels, out.width, out.height, sigmaDp / SCALE)
        out.setPixels(pixels, 0, out.width, 0, 0, out.width, out.height)
        return out.asImageBitmap()
    }

    /** Уменьшает вдвое за шаг: один прыжок в десятки раз оставил бы случайные точки вместо средних. */
    private fun shrink(source: Bitmap, width: Int, height: Int): Bitmap {
        // Кадрирование по центру, как `object-fit: cover`.
        val scale = maxOf(width / source.width.toFloat(), height / source.height.toFloat())
        val cropW = (width / scale).roundToInt().coerceIn(1, source.width)
        val cropH = (height / scale).roundToInt().coerceIn(1, source.height)
        var current = Bitmap.createBitmap(source, (source.width - cropW) / 2, (source.height - cropH) / 2, cropW, cropH)
        while (current.width >= width * 2 && current.height >= height * 2) {
            current = Bitmap.createScaledBitmap(current, current.width / 2, current.height / 2, true)
        }
        return Bitmap.createScaledBitmap(current, width, height, true)
    }

    /** Три прохода усреднения по строкам и столбцам, вместе почти неотличимы от гаусса. */
    internal fun blur(pixels: IntArray, width: Int, height: Int, sigma: Float) {
        if (sigma <= 0f) return
        val radius = ((sqrt(4 * sigma * sigma + 1) - 1) / 2).roundToInt().coerceAtLeast(1)
        // Складывать можно только умноженные на прозрачность каналы, иначе поля дают тёмную кайму.
        val channels = Array(4) { FloatArray(pixels.size) }
        pixels.forEachIndexed { index, argb ->
            val alpha = (argb ushr 24) / 255f
            channels[0][index] = alpha * 255f
            channels[1][index] = (argb shr 16 and 0xFF) * alpha
            channels[2][index] = (argb shr 8 and 0xFF) * alpha
            channels[3][index] = (argb and 0xFF) * alpha
        }
        val buffer = FloatArray(maxOf(width, height))
        channels.forEach { channel ->
            repeat(PASSES) {
                for (y in 0 until height) average(channel, y * width, 1, width, radius, buffer)
                for (x in 0 until width) average(channel, x, width, height, radius, buffer)
            }
        }
        for (index in pixels.indices) {
            val alpha = channels[0][index]
            val k = if (alpha > 0f) 255f / alpha else 0f
            pixels[index] = (alpha.toChannel() shl 24) or
                ((channels[1][index] * k).toChannel() shl 16) or
                ((channels[2][index] * k).toChannel() shl 8) or
                (channels[3][index] * k).toChannel()
        }
    }

    private fun average(data: FloatArray, start: Int, step: Int, count: Int, radius: Int, buffer: FloatArray) {
        fun at(i: Int) = data[start + i.coerceIn(0, count - 1) * step]
        var sum = 0f
        for (i in -radius..radius) sum += at(i)
        val size = 2 * radius + 1
        for (i in 0 until count) {
            buffer[i] = sum / size
            sum += at(i + radius + 1) - at(i - radius)
        }
        for (i in 0 until count) data[start + i * step] = buffer[i]
    }

    private fun Float.toChannel(): Int = roundToInt().coerceIn(0, 255)

    private const val PASSES = 3
}
