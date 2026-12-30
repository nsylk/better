package dev.better.core.pip.display

import android.annotation.SuppressLint
import android.content.Context
import android.graphics.Point
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.view.Surface

/** Виртуальный дисплей слота. Интерфейс нужен, чтобы проверять движок без Android. */
internal interface SlotScreen {
    val displayId: Int
    fun resize(size: PixelSize, densityDpi: Int)
    /** `null` гасит дисплей: приложение не рисует и считает себя невидимым. */
    fun setSurface(surface: Surface?)

    /** Картинка не нужна, но приложение должно считать себя видимым. */
    fun keepOn()

    /** Система закрывает всё, что осталось на дисплее. */
    fun release()
}

internal fun interface SlotScreenFactory {
    /** `null`, если система отказала. */
    fun create(name: String, size: PixelSize, densityDpi: Int, surface: Surface): SlotScreen?
}

internal class VirtualDisplayFactory(context: Context) : SlotScreenFactory {

    private val manager = context.getSystemService(DisplayManager::class.java)

    /** Среди флагов есть скрытый, поэтому проверка констант отключена. */
    @SuppressLint("WrongConstant")
    override fun create(name: String, size: PixelSize, densityDpi: Int, surface: Surface): SlotScreen? {
        val display = manager.createVirtualDisplay(name, size.width, size.height, densityDpi, surface, FLAGS)
        return display?.let { VirtualSlotScreen(it, size) }
    }

    private class VirtualSlotScreen(private val display: VirtualDisplay, size: PixelSize) : SlotScreen {
        override val displayId: Int = display.display.displayId
        private val handler = Handler(Looper.getMainLooper())
        private val resizer = DisplayResizer(
            initial = size,
            cropsGrowth = Build.VERSION.SDK_INT <= Build.VERSION_CODES.R,
            apply = { target, densityDpi -> display.resize(target.width, target.height, densityDpi) },
            isApplied = { it == realSize() },
            postpone = { delayMs, action ->
                handler.removeCallbacksAndMessages(null)
                handler.postDelayed(action, delayMs)
            },
            cancelPostponed = { handler.removeCallbacksAndMessages(null) },
        )

        /** Размер, который система сообщает приложениям на этом дисплее. */
        @Suppress("DEPRECATION")
        private fun realSize() = Point().also(display.display::getRealSize).let { PixelSize(it.x, it.y) }

        override fun resize(size: PixelSize, densityDpi: Int) = resizer.resize(size, densityDpi)
        private var hidden: HiddenPicture? = null

        override fun setSurface(surface: Surface?) {
            display.surface = surface
            hidden?.release()
            hidden = null
        }

        override fun keepOn() {
            if (hidden != null) return
            hidden = HiddenPicture(realSize()).also { display.surface = it.surface }
        }

        override fun release() {
            handler.removeCallbacksAndMessages(null)
            display.release()
            hidden?.release()
        }
    }

    private companion object {
        /** Константа скрыта в SDK, но принимается от обычного приложения. */
        const val FLAG_SUPPORTS_TOUCH = 1 shl 6
        const val FLAGS = DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or
            DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or
            FLAG_SUPPORTS_TOUCH
    }
}
