package dev.better.launcher.slots

import android.graphics.Bitmap
import android.os.Handler
import android.os.Looper
import android.view.PixelCopy
import androidx.compose.runtime.Stable
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.staticCompositionLocalOf
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotSurfaceView
import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlin.coroutines.resume

/**
 * Уменьшенные кадры слотов. Живое размытие `SurfaceView` внутри окна невозможно,
 * поэтому ореол и фон страниц берутся из снимка.
 */
@Stable
class SlotPictures {
    private val frames = mutableStateMapOf<SlotId, Bitmap>()

    operator fun get(slot: SlotId): Bitmap? = frames[slot]

    fun put(slot: SlotId, frame: Bitmap?) {
        if (frame == null) frames.remove(slot) else frames[slot] = frame
    }

    /** `false`, если кадра нет: поверхность не готова или приложение запрещает снимки. */
    suspend fun capture(slot: SlotId, view: SlotSurfaceView): Boolean {
        val width = view.width / FRAME_SCALE
        val height = view.height / FRAME_SCALE
        if (width == 0 || height == 0 || view.holder.surface?.isValid != true) return false
        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
        val copied = suspendCancellableCoroutine { continuation ->
            runCatching {
                PixelCopy.request(view, bitmap, { continuation.resume(it == PixelCopy.SUCCESS) }, mainHandler)
            }.onFailure { continuation.resume(false) }
        }
        if (copied) frames[slot] = bitmap
        return copied
    }

    private companion object {
        /** Кадр в 1/8 размера слота: для размытия больше не нужно. */
        const val FRAME_SCALE = 8
        val mainHandler = Handler(Looper.getMainLooper())
    }
}

/** Картинка приложения, у которого нет живой поверхности: снимки экрана в тестах и превью. */
fun interface SlotPreviews {
    fun of(app: ComponentRef): Bitmap?
}

val LocalSlotPreviews = staticCompositionLocalOf { SlotPreviews { null } }
