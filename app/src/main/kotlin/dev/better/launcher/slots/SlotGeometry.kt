package dev.better.launcher.slots

import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotLayout
import dev.better.core.pip.SlotRatio
import kotlin.math.abs

/**
 * Места слотов по горизонтали, в долях dp от левого края области слотов.
 *
 * Пропорция в [SlotLayout] считается от меню. На экране она читается слева направо,
 * поэтому при меню справа порядок и подписи отражаются.
 */
data class SlotGeometry(val leftSlot: SlotId, val leftWidth: Float, val rightWidth: Float, val gutter: Float) {

    val rightSlot: SlotId get() = leftSlot.other
    val rightX: Float get() = leftWidth + gutter

    /** Середина промежутка: сюда ставится полоса между слотами. */
    val dividerX: Float get() = leftWidth + gutter / 2

    fun widthOf(slot: SlotId): Float = if (slot == leftSlot) leftWidth else rightWidth

    fun xOf(slot: SlotId): Float = if (slot == leftSlot) 0f else rightX

    companion object {
        fun of(layout: SlotLayout, menuOnRight: Boolean, areaWidth: Float, gutter: Float): SlotGeometry {
            val ratio = visibleRatio(layout.ratio, menuOnRight)
            val free = areaWidth - gutter
            val left = free * ratio.first / (ratio.first + ratio.second)
            return SlotGeometry(if (menuOnRight) layout.second else layout.first, left, free - left, gutter)
        }

        /** Пропорция слева направо. Преобразование обратимо: им же переводится выбор пользователя. */
        fun visibleRatio(ratio: SlotRatio, menuOnRight: Boolean): SlotRatio = if (menuOnRight) ratio.mirrored else ratio

        /** Ближайшая пропорция к тому месту, где отпустили полосу. */
        fun nearestVisibleRatio(leftWidth: Float, areaWidth: Float, gutter: Float): SlotRatio {
            val share = leftWidth / (areaWidth - gutter)
            return SlotRatio.entries.minBy { abs(it.first / (it.first + it.second).toFloat() - share) }
        }
    }
}
