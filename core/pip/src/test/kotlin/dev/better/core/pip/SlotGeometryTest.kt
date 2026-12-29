package dev.better.core.pip

import dev.better.core.pip.display.PixelSize
import dev.better.core.pip.display.SlotGeometry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SlotGeometryTest {

    @Test
    fun `without scale the display equals the slot`() {
        assertEquals(PixelSize(1151, 935), SlotGeometry.displaySize(1151, 935, 1f))
        listOf(0f, 0.5f, 577.25f, 1150f).forEach {
            assertEquals(it, SlotGeometry.toDisplay(it, viewSide = 1151, displaySide = 1151), 0.001f)
        }
    }

    @Test
    fun `display size is the slot divided by scale`() {
        assertEquals(PixelSize(768, 1246), SlotGeometry.displaySize(576, 935, 0.75f))
        assertEquals(PixelSize(460, 748), SlotGeometry.displaySize(576, 935, 1.25f))
    }

    @Test
    fun `scaled sides are even`() {
        for (percent in 75..125) {
            val size = SlotGeometry.displaySize(577, 937, percent / 100f)
            if (percent != 100) {
                assertEquals("масштаб $percent", 0, size.width % 2)
                assertEquals("масштаб $percent", 0, size.height % 2)
            }
        }
    }

    @Test
    fun `scale outside the allowed range is clamped`() {
        assertEquals(SlotGeometry.displaySize(576, 936, 1.25f), SlotGeometry.displaySize(576, 936, 4f))
        assertEquals(SlotGeometry.displaySize(576, 936, 0.75f), SlotGeometry.displaySize(576, 936, 0f))
    }

    @Test
    fun `touch lands on the same place of the picture`() {
        for (percent in 75..125 step 5) {
            val display = SlotGeometry.displaySize(576, 936, percent / 100f)
            for (part in listOf(0.1f, 0.33f, 0.5f, 0.9f)) {
                val mapped = SlotGeometry.toDisplay(576 * part, 576, display.width)
                assertEquals(part, mapped / display.width, 0.0001f)
            }
        }
    }

    @Test
    fun `finger outside the slot stays on the edge`() {
        assertEquals(0f, SlotGeometry.toDisplay(-40f, 576, 768), 0f)
        assertEquals(767f, SlotGeometry.toDisplay(900f, 576, 768), 0f)
        assertTrue(SlotGeometry.toDisplay(576f, 576, 768) < 768f)
        assertEquals(0f, SlotGeometry.toDisplay(Float.NaN, 576, 768), 0f)
        assertEquals(0f, SlotGeometry.toDisplay(10f, 0, 768), 0f)
    }
}
