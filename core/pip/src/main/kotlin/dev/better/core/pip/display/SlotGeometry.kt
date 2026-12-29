package dev.better.core.pip.display

import dev.better.core.pip.SlotConfig
import kotlin.math.roundToInt

internal data class PixelSize(val width: Int, val height: Int)

/** Раздел 5.2 спецификации: размер виртуального дисплея и пересчёт касаний при масштабе слота. */
internal object SlotGeometry {

    /** Меньше этого Android не раскладывает большинство приложений. */
    private const val MIN_SIDE = 120

    /**
     * При масштабе 1 дисплей совпадает со слотом пиксель в пиксель. Крупнее масштаб — меньше дисплей:
     * приложение раскладывается на меньшей площади, а картинка растягивается на слот.
     * Стороны чётные: этого требуют видеодекодеры.
     */
    fun displaySize(viewWidth: Int, viewHeight: Int, scale: Float): PixelSize {
        val s = scale.coerceIn(SlotConfig.MIN_SCALE, SlotConfig.MAX_SCALE)
        fun side(view: Int) = if (s == 1f) view else ((view / s).roundToInt() and 1.inv())
        return PixelSize(side(viewWidth).coerceAtLeast(MIN_SIDE), side(viewHeight).coerceAtLeast(MIN_SIDE))
    }

    /** Координата слота в координату дисплея. Палец за краем слота остаётся на краю дисплея. */
    fun toDisplay(position: Float, viewSide: Int, displaySide: Int): Float {
        if (viewSide <= 0 || !position.isFinite()) return 0f
        return (position * displaySide / viewSide).coerceIn(0f, (displaySide - 1).toFloat())
    }
}
