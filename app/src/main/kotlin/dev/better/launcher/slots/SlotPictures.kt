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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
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
    private val drawn = mutableStateMapOf<SlotId, Unit>()

    /** Кадры перед сменой размера или приложения. */
    private val last = mutableMapOf<SlotId, OldFrame>()

    /** Чей кадр показан в слоте. */
    private val owners = mutableMapOf<SlotId, String>()

    private val limits = RedrawLimits()

    operator fun get(slot: SlotId): Bitmap? = frames[slot]

    fun isRedrawing(slot: SlotId): Boolean = slot !in drawn

    /** `false`, если кадра нет: поверхность не готова или приложение запрещает снимки. */
    suspend fun capture(slot: SlotId, app: String, view: SlotSurfaceView): Boolean {
        val frame = copy(view) ?: return false
        val previous = frames[slot]
        val (isDrawn, isSame) = compare { frame.isDrawn() to (previous?.let(frame::isSameAs) == true) }
        // Пока кадр сравнивали, слот начал менять размер или приложение: этот кадр уже прежний.
        if (isRedrawing(slot)) return true
        if (isDrawn) {
            limits.onSeen(app)
            owners[slot] = app
        }
        // Неподвижному экрану новое размытие не нужно.
        if (!isSame) frames[slot] = frame
        return true
    }

    /** Слот начал менять размер: его кадр больше не годится, пока [awaitRedraw] не дождётся нового. */
    fun expectRedraw(slot: SlotId) {
        drawn.remove(slot)
    }

    /** Показать слот, не дожидаясь кадра. */
    fun reveal(slot: SlotId) {
        drawn[slot] = Unit
    }

    /** Запоминает кадр перед сменой размера: сразу после неё в поверхности какое-то время лежит он же. */
    suspend fun keepLast(slot: SlotId, view: SlotSurfaceView) {
        val frame = copy(view)
        if (frame == null) last.remove(slot) else last[slot] = OldFrame(frame, owners[slot])
    }

    /**
     * Ждёт первый кадр приложения. Система не сообщает о нём, поэтому поверхность опрашивается: сначала в ней
     * прежний кадр, затем чёрный цвет, пока приложение перестраивается, и только потом новый. Два годных кадра
     * подряд отсекают случайное попадание между ними.
     */
    suspend fun awaitRedraw(slot: SlotId, app: String, view: SlotSurfaceView) {
        expectRedraw(slot)
        val seen = withTimeoutOrNull(limits.of(app)) {
            val start = SystemClock.uptimeMillis()
            var good = 0
            // Завесу мог убрать и владелец касанием.
            while (good < GOOD_IN_A_ROW && isRedrawing(slot)) {
                delay(REDRAW_POLL_MS)
                val frame = copy(view)
                val waited = SystemClock.uptimeMillis() - start
                val old = last[slot]
                if (frame != null && compare { frame.isDrawn() && old?.isStill(frame, app, waited) != true }) {
                    good++
                    frames[slot] = frame
                    owners[slot] = app
                } else {
                    good = 0
                }
            }
            good == GOOD_IN_A_ROW
        }
        when (seen) {
            true -> limits.onSeen(app)
            false -> Unit
            null -> limits.onExpired(app)
        }
        // Отменённое ожидание сюда не доходит: его место уже заняло следующее.
        drawn[slot] = Unit
        last.remove(slot)
    }

    /** Перебор точек идёт каждые 100 мс, пока приложения запускаются: главному потоку в это время не до него. */
    private suspend fun <T> compare(check: () -> T): T = withContext(Dispatchers.Default) { check() }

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
        val mainHandler = Handler(Looper.getMainLooper())
    }
}

/** Картинка приложения, у которого нет живой поверхности: снимки экрана в тестах и превью. */
fun interface SlotPreviews {
    fun of(app: ComponentRef): Bitmap?
}

val LocalSlotPreviews = staticCompositionLocalOf { SlotPreviews { null } }
