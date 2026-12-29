package dev.better.launcher.slots

import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotLayout
import dev.better.core.pip.SlotRatio
import org.junit.Assert.assertEquals
import org.junit.Test

class SlotGeometryTest {

    private fun geometry(layout: SlotLayout, right: Boolean = false) = SlotGeometry.of(layout, right, 1164f, 12f)

    @Test
    fun `sizes match the grid of the UI spec`() {
        val default = geometry(SlotLayout())
        assertEquals(384f, default.leftWidth)
        assertEquals(768f, default.rightWidth)
        assertEquals(396f, default.rightX)
        assertEquals(576f, geometry(SlotLayout(SlotRatio.ONE_ONE)).leftWidth)
        assertEquals(768f, geometry(SlotLayout(SlotRatio.TWO_ONE)).leftWidth)
    }

    @Test
    fun `menu on the right mirrors the slots`() {
        val left = geometry(SlotLayout())
        val right = geometry(SlotLayout(), right = true)
        assertEquals(SlotId.B, left.leftSlot)
        assertEquals(SlotId.A, right.leftSlot)
        SlotId.entries.forEach { assertEquals(left.widthOf(it), right.widthOf(it)) }
        assertEquals(780f, right.xOf(SlotId.B))
    }

    @Test
    fun `ratio labels read from left to right`() {
        assertEquals(SlotRatio.ONE_TWO, SlotGeometry.visibleRatio(SlotRatio.ONE_TWO, menuOnRight = false))
        assertEquals(SlotRatio.TWO_ONE, SlotGeometry.visibleRatio(SlotRatio.ONE_TWO, menuOnRight = true))
    }

    @Test
    fun `swap keeps the width of every app`() {
        val before = geometry(SlotLayout())
        val after = geometry(SlotLayout().swapped())
        SlotId.entries.forEach { assertEquals(before.widthOf(it), after.widthOf(it)) }
        assertEquals(before.leftSlot.other, after.leftSlot)
    }

    @Test
    fun `released divider snaps to the nearest ratio`() {
        fun snap(width: Float) = SlotGeometry.nearestVisibleRatio(width, 1164f, 12f)
        assertEquals(SlotRatio.ONE_TWO, snap(420f))
        assertEquals(SlotRatio.ONE_ONE, snap(520f))
        assertEquals(SlotRatio.TWO_ONE, snap(700f))
    }
}
