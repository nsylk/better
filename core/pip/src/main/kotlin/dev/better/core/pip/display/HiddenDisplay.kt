package dev.better.core.pip.display

import android.content.Context
import android.graphics.PixelFormat
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.media.ImageReader

/** Дисплей, который никто не видит. Интерфейс нужен, чтобы проверять логику без Android. */
internal interface HiddenDisplay {
    val displayId: Int
    fun setOn(isOn: Boolean)
    fun release()
}

internal fun interface HiddenDisplayFactory {
    /** `null`, если система отказала. */
    fun create(): HiddenDisplay?
}

/** Размер и плотность обычного телефона: на такой экран плееры рассчитаны в первую очередь. */
internal class VirtualHiddenDisplayFactory(private val context: Context) : HiddenDisplayFactory {

    override fun create(): HiddenDisplay? = context.getSystemService(DisplayManager::class.java)
        .createVirtualDisplay("better-hidden", WIDTH, HEIGHT, DENSITY, null, FLAGS)
        ?.let(::VirtualHiddenDisplay)

    private class VirtualHiddenDisplay(private val display: VirtualDisplay) : HiddenDisplay {
        override val displayId: Int = display.display.displayId
        private var picture: ImageReader? = null

        override fun setOn(isOn: Boolean) {
            if (isOn == (picture != null)) return
            val next = if (isOn) ImageReader.newInstance(WIDTH, HEIGHT, PixelFormat.RGBA_8888, 2) else null
            display.surface = next?.surface
            picture?.close()
            picture = next
        }

        override fun release() {
            display.release()
            picture?.close()
            picture = null
        }
    }

    private companion object {
        const val WIDTH = 540
        const val HEIGHT = 960
        const val DENSITY = 240
        const val FLAGS = DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or
            DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION
    }
}
