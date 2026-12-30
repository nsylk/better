package dev.better.launcher.slots

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.view.PixelCopy
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotSurfaceView
import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.coroutines.resume

/**
 * Уменьшенные кадры слотов. Живое размытие `SurfaceView` внутри окна невозможно,
 * поэтому ореол и фон страниц берутся из снимка.
 */
@Stable
class SlotPictures {
    private val frames = mutableStateMapOf<SlotId, Bitmap>()

    /** Приложения, которые ещё не нарисовались в текущем размере. */
    private val redrawing = mutableStateMapOf<SlotId, Unit>()

    /** Кадры перед сменой размера. */
    private val last = mutableMapOf<SlotId, Bitmap?>()

    operator fun get(slot: SlotId): Bitmap? = frames[slot]

    fun isRedrawing(slot: SlotId): Boolean = slot in redrawing

    /** `false`, если кадра нет: поверхность не готова или приложение запрещает снимки. */
    suspend fun capture(slot: SlotId, view: SlotSurfaceView): Boolean {
        val frame = copy(view) ?: return false
        frames[slot] = frame
        return true
    }

    /** Слот начал менять размер: его кадр больше не годится, пока [awaitRedraw] не дождётся нового. */
    fun expectRedraw(slot: SlotId) {
        redrawing[slot] = Unit
    }

    /** Запоминает кадр перед сменой размера: сразу после неё в поверхности какое-то время лежит он же. */
    suspend fun keepLast(slot: SlotId, view: SlotSurfaceView) {
        last[slot] = copy(view)
    }

    /**
     * Ждёт первый кадр приложения. Система не сообщает о нём, поэтому поверхность опрашивается: сначала в ней
     * прежний кадр, затем чёрный цвет, пока приложение перестраивается, и только потом новый. Два годных кадра
     * подряд отсекают случайное попадание между ними.
     */
    suspend fun awaitRedraw(slot: SlotId, view: SlotSurfaceView) {
        expectRedraw(slot)
        withTimeoutOrNull(REDRAW_TIMEOUT_MS) {
            val start = SystemClock.uptimeMillis()
            var good = 0
            while (good < GOOD_IN_A_ROW) {
                delay(REDRAW_POLL_MS)
                val frame = copy(view)
                // Перестроенный экран иногда неотличим от прежнего: дольше этого срока не сомневаемся.
                val inDoubt = SystemClock.uptimeMillis() - start < DOUBT_LIMIT_MS
                if (frame != null && frame.isDrawn() && !frame.isOld(last[slot], inDoubt)) {
                    good++
                    frames[slot] = frame
                } else {
                    good = 0
                }
            }
        }
        // Отменённое ожидание сюда не доходит: его место уже заняло следующее.
        redrawing.remove(slot)
        last.remove(slot)
    }

    private fun Bitmap.isOld(last: Bitmap?, inDoubt: Boolean): Boolean =
        last != null && (isUnfilledAfter(last) || inDoubt && looksLike(last))

    private suspend fun copy(view: SlotSurfaceView): Bitmap? {
        val width = view.width / FRAME_SCALE
        val height = view.height / FRAME_SCALE
        if (width == 0 || height == 0 || view.holder.surface?.isValid != true) return null
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val copied = suspendCancellableCoroutine { continuation ->
            runCatching {
                PixelCopy.request(view, bitmap, { continuation.resume(it == PixelCopy.SUCCESS) }, mainHandler)
            }.onFailure { continuation.resume(false) }
        }
        return bitmap.takeIf { copied }
    }

    private companion object {
        /** Кадр в 1/8 размера слота: для размытия больше не нужно. */
        const val FRAME_SCALE = 8
        const val REDRAW_POLL_MS = 100L
        const val GOOD_IN_A_ROW = 2
        const val DOUBT_LIMIT_MS = 4_000L

        /** Приложение с совсем чёрным экраном или запретом снимков не должно остаться под завесой навсегда. */
        const val REDRAW_TIMEOUT_MS = 15_000L
        val mainHandler = Handler(Looper.getMainLooper())
    }
}

/** Картинка приложения, у которого нет живой поверхности: снимки экрана в тестах и превью. */
fun interface SlotPreviews {
    fun of(app: ComponentRef): Bitmap?
}

val LocalSlotPreviews = staticCompositionLocalOf { SlotPreviews { null } }
