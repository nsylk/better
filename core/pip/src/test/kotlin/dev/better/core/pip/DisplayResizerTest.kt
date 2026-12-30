package dev.better.core.pip

import dev.better.core.pip.display.DisplayResizer
import dev.better.core.pip.display.PixelSize
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DisplayResizerTest {

    private val sizes = mutableListOf<PixelSize>()
    private var applied: PixelSize? = null
    private var last: (() -> Unit)? = null
    private var waitedMs = 0L

    private fun resizer(cropsGrowth: Boolean = true) = DisplayResizer(
        initial = PixelSize(592, 1032),
        cropsGrowth = cropsGrowth,
        apply = { size, _ -> sizes += size },
        isApplied = { it == applied },
        postpone = { delayMs, action ->
            waitedMs += delayMs
            last = action
        },
        cancelPostponed = { last = null },
    )

    private fun step() {
        val action = last
        last = null
        action?.invoke()
    }

    /** Система применила последний размер, отложенные шаги доходят до конца. */
    private fun settle() {
        applied = sizes.last()
        while (last != null) step()
    }

    @Test
    fun `growth ends with a shrink to the exact size`() {
        resizer().resize(PixelSize(1184, 1032), 240)
        assertEquals(listOf(PixelSize(1185, 1033)), sizes)
        settle()
        assertEquals(PixelSize(1184, 1032), sizes.last())
    }

    @Test
    fun `exact size waits until the system knows the larger one`() {
        resizer().resize(PixelSize(1184, 1032), 240)
        repeat(20) { step() }
        assertEquals(listOf(PixelSize(1185, 1033)), sizes)
        settle()
        assertEquals(listOf(PixelSize(1185, 1033), PixelSize(1184, 1032)), sizes)
    }

    @Test
    fun `silent system does not leave the larger size forever`() {
        resizer().resize(PixelSize(1184, 1032), 240)
        while (last != null) step()
        assertEquals(PixelSize(1184, 1032), sizes.last())
        assertEquals(DisplayResizer.WAIT_LIMIT_MS + DisplayResizer.SETTLE_MS, waitedMs)
    }

    @Test
    fun `shrink takes one step`() {
        resizer().resize(PixelSize(400, 1032), 240)
        assertEquals(listOf(PixelSize(400, 1032)), sizes)
        assertNull(last)
    }

    @Test
    fun `interrupted growth is still a growth`() {
        val resizer = resizer()
        resizer.resize(PixelSize(1794, 1032), 240)
        // Больше применённого 592, хотя меньше запрошенного 1794.
        resizer.resize(PixelSize(1184, 1032), 240)
        assertEquals(PixelSize(1185, 1033), sizes.last())
        settle()
        assertEquals(PixelSize(1184, 1032), sizes.last())
    }

    @Test
    fun `return to the previous size cancels the postponed step`() {
        val resizer = resizer()
        resizer.resize(PixelSize(1184, 1032), 240)
        resizer.resize(PixelSize(592, 1032), 240)
        assertNull(last)
        assertEquals(PixelSize(592, 1032), sizes.last())
    }

    @Test
    fun `newer Android resizes at once`() {
        resizer(cropsGrowth = false).resize(PixelSize(1184, 1032), 240)
        assertEquals(listOf(PixelSize(1184, 1032)), sizes)
        assertNull(last)
    }
}
