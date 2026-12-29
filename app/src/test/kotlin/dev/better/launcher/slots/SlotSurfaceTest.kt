package dev.better.launcher.slots

import dev.better.core.pip.SlotDisplay
import dev.better.core.pip.SlotFailure
import dev.better.core.pip.SlotState
import dev.better.core.shell.ComponentRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SlotSurfaceTest {

    private val app = ComponentRef("app.maps", "app.maps.Main")

    @Test
    fun `slot that waited too long for its surface gets one`() {
        val withSurface = SlotFailure.entries.filter { SlotState.Lost(app, it).needsSurface }
        assertEquals(listOf(SlotFailure.DISPLAY_FAILED), withSurface)
    }

    @Test
    fun `surface appears before the app does and stays while it runs`() {
        assertTrue(SlotState.Starting(app).needsSurface)
        assertTrue(SlotState.Running(app, SlotDisplay(2, 1152, 948, 240)).needsSurface)
        assertFalse(SlotState.Running(app, null).needsSurface)
        assertFalse(SlotState.Empty.needsSurface)
    }
}
