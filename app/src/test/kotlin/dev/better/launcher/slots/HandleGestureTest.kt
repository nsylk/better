package dev.better.launcher.slots

import dev.better.launcher.slots.HandleGesture.Verdict
import org.junit.Assert.assertEquals
import org.junit.Test

class HandleGestureTest {

    private fun inside(overApp: Boolean = true) = HandleGesture(60f, 40f, overApp)
    private fun onMargin(overApp: Boolean = true) = HandleGesture(60f, 8f, overApp)

    @Test
    fun `tap inside the slot belongs to the app, on the margin to the launcher`() {
        assertEquals(Verdict.APP, inside().onUp())
        assertEquals(Verdict.CONTROLS, onMargin().onUp())
        assertEquals(Verdict.CONTROLS, inside(overApp = false).onUp())
    }

    @Test
    fun `pulling down and holding open the controls everywhere`() {
        listOf(inside(), onMargin(), inside(overApp = false)).forEach {
            assertEquals(Verdict.WAIT, it.onMove(60f, it.startOf() + 11f))
            assertEquals(Verdict.CONTROLS, it.onMove(63f, it.startOf() + 12f))
            assertEquals(Verdict.CONTROLS, it.onHold())
        }
    }

    @Test
    fun `swipe aside or up goes to the app only when it started over it`() {
        assertEquals(Verdict.APP, inside().onMove(70f, 42f))
        assertEquals(Verdict.APP, inside().onMove(60f, 30f))
        assertEquals(Verdict.NOTHING, onMargin().onMove(80f, 8f))
        assertEquals(Verdict.NOTHING, inside(overApp = false).onMove(80f, 40f))
        // Дрожание пальца ничего не решает.
        assertEquals(Verdict.WAIT, inside().onMove(66f, 45f))
    }

    private fun HandleGesture.startOf() = if (onMove(60f, 8f) == Verdict.WAIT) 8f else 40f
}
