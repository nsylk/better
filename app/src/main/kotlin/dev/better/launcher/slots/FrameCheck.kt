package dev.better.launcher.slots

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Rect
import kotlin.math.abs

/** На кадре есть что-то кроме чёрного. */
internal fun Bitmap.isDrawn(): Boolean = pixels().let { all -> all.count(::isLit) > all.size * LIT_SHARE }

/**
 * Приложение ещё занимает прежний размер [last], а остаток слота чёрный. Система показывает это двумя способами:
 * прежний кадр стоит у левого края или вписан в слот целиком, с чёрными полосами по краям.
 */
internal fun Bitmap.isUnfilledAfter(last: Bitmap): Boolean = isBlankRightOf(last) || isLetterboxOf(last)

private fun Bitmap.isBlankRightOf(last: Bitmap): Boolean =
    width > last.width &&
        matches(last, last.width, minOf(height, last.height)) &&
        !isLit(Rect(last.width, 0, width, height))

private fun Bitmap.isLetterboxOf(last: Bitmap): Boolean {
    val scale = minOf(width / last.width.toFloat(), height / last.height.toFloat())
    val x = ((width - last.width * scale) / 2).toInt()
    val y = ((height - last.height * scale) / 2).toInt()
    if (maxOf(x, y) < MIN_BAR) return false
    val bars = if (y > x) {
        listOf(Rect(0, 0, width, y), Rect(0, height - y, width, height))
    } else {
        listOf(Rect(0, 0, x, height), Rect(width - x, 0, width, height))
    }
    if (bars.any(::isLit)) return false
    val expected = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
    expected.eraseColor(Color.BLACK)
    Canvas(expected).drawBitmap(last, null, Rect(x, y, width - x, height - y), Paint(Paint.FILTER_BITMAP_FLAG))
    return matches(expected, width, height, SCALED_SHARE)
}

/**
 * Кадр похож на прежний [last]: растянут на новый размер или обрезан справа. Не доказательство:
 * перестроенный экран узкого слота может выглядеть так же.
 */
internal fun Bitmap.looksLike(last: Bitmap): Boolean =
    matches(Bitmap.createScaledBitmap(last, width, height, true), width, height) ||
        (width < last.width && matches(last, width, minOf(height, last.height)))

/** Кадр, который был в слоте до смены размера или приложения [app]. */
internal class OldFrame(private val frame: Bitmap, private val app: String?) {

    /**
     * В поверхности всё ещё этот кадр. Экран того же приложения после перестройки иногда неотличим от прежнего,
     * поэтому дольше [DOUBT_LIMIT_MS] похожий кадр старым не считается. У другого приложения сомнений нет.
     */
    fun isStill(current: Bitmap, currentApp: String, waitedMs: Long): Boolean =
        current.isUnfilledAfter(frame) ||
            (currentApp != app || waitedMs < DOUBT_LIMIT_MS) && current.looksLike(frame)

    companion object {
        const val DOUBT_LIMIT_MS = 4_000L
    }
}

/** Экран с прошлого раза не изменился. */
internal fun Bitmap.isSameAs(other: Bitmap): Boolean =
    width == other.width && height == other.height && matches(other, width, height)

private fun Bitmap.matches(other: Bitmap, width: Int, height: Int, share: Float = CHANGED_SHARE): Boolean {
    val mine = pixels(width, height)
    val theirs = other.pixels(width, height)
    val limit = (mine.size * share).toInt()
    var far = 0
    for (index in mine.indices) {
        // Кадры разные, дальше сравнивать незачем.
        if (isFar(mine[index], theirs[index]) && ++far > limit) return false
    }
    return true
}

private fun Bitmap.isLit(area: Rect): Boolean {
    val pixels = IntArray(area.width() * area.height())
    getPixels(pixels, 0, area.width(), area.left, area.top, area.width(), area.height())
    return pixels.count(::isLit) > pixels.size * LIT_SHARE
}

private fun Bitmap.pixels(width: Int = this.width, height: Int = this.height) =
    IntArray(width * height).also { getPixels(it, 0, width, 0, 0, width, height) }

private fun isLit(color: Int) = color and 0xF0F0F0 != 0

/** Вызывается на каждую точку кадра, поэтому без диапазонов и лямбд. */
private fun isFar(a: Int, b: Int): Boolean =
    abs((a and 0xFF) - (b and 0xFF)) > FAR ||
        abs((a shr 8 and 0xFF) - (b shr 8 and 0xFF)) > FAR ||
        abs((a shr 16 and 0xFF) - (b shr 16 and 0xFF)) > FAR

/** Тёмное приложение с одной строкой текста — уже кадр. */
private const val LIT_SHARE = 0.005f

/** Пара сдвинувшихся значков — уже другой экран. */
private const val CHANGED_SHARE = 0.002f

/** Вписанный кадр уменьшен другим способом, чем это делает система: края букв совпадают не точно. */
private const val SCALED_SHARE = 0.1f

/** Полоса тоньше двух точек — это округление, а не полоса. */
private const val MIN_BAR = 2
private const val FAR = 40
