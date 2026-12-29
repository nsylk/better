package dev.better.core.pip.display

import android.annotation.SuppressLint
import android.content.Context
import android.hardware.display.DisplayManager
import android.hardware.display.VirtualDisplay
import android.view.Surface

/** Виртуальный дисплей слота. Интерфейс нужен, чтобы проверять движок без Android. */
internal interface SlotScreen {
    val displayId: Int
    fun resize(size: PixelSize, densityDpi: Int)
    fun setSurface(surface: Surface?)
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
        return display?.let(::VirtualSlotScreen)
    }

    private class VirtualSlotScreen(private val display: VirtualDisplay) : SlotScreen {
        override val displayId: Int = display.display.displayId
        override fun resize(size: PixelSize, densityDpi: Int) = display.resize(size.width, size.height, densityDpi)
        override fun setSurface(surface: Surface?) = display.setSurface(surface)
    }

    private companion object {
        /** Константа скрыта в SDK, но принимается от обычного приложения. */
        const val FLAG_SUPPORTS_TOUCH = 1 shl 6
        const val FLAGS = DisplayManager.VIRTUAL_DISPLAY_FLAG_OWN_CONTENT_ONLY or
            DisplayManager.VIRTUAL_DISPLAY_FLAG_PRESENTATION or
            FLAG_SUPPORTS_TOUCH
    }
}
