package dev.better.core.pip.display

import android.graphics.PixelFormat
import android.media.ImageReader
import android.os.Handler
import android.os.HandlerThread
import android.view.Surface

/**
 * Поверхность, которую никто не видит. С ней дисплей остаётся включённым, и приложение считает себя видимым.
 * Кадры сразу отбрасываются: невостребованные остановили бы композитор.
 */
internal class HiddenPicture(size: PixelSize) {

    private val reader = ImageReader.newInstance(size.width, size.height, PixelFormat.RGBA_8888, 2).apply {
        setOnImageAvailableListener({ it.acquireLatestImage()?.close() }, worker)
    }

    val surface: Surface get() = reader.surface

    fun release() = reader.close()

    private companion object {
        val worker by lazy { Handler(HandlerThread("better-hidden").apply { start() }.looper) }
    }
}
