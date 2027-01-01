package dev.better.core.pip

import dev.better.core.pip.engine.SlotEvent
import dev.better.core.pip.engine.SlotStateMachine
import dev.better.core.shell.ComponentRef
import org.junit.Assert.assertEquals
import org.junit.Test

class SlotStateMachineTest {

    private val app = ComponentRef("com.maps", "com.maps.Main")
    private val display = SlotDisplay(displayId = 3, widthPx = 1152, heightPx = 936, densityDpi = 240)

    private fun run(vararg events: SlotEvent, from: SlotState = SlotState.Empty): SlotState =
        events.fold(from, SlotStateMachine::reduce)

    @Test
    fun `main path from the spec`() {
        val running = run(SlotEvent.Launch(app), SlotEvent.Opened(display))
        assertEquals(SlotState.Running(app, display), running)

        val lost = run(SlotEvent.TaskGone, from = running)
        assertEquals(SlotState.Lost(app, SlotFailure.TASK_GONE), lost)

        val restoring = run(SlotEvent.Restore, from = lost)
        assertEquals(SlotState.Restoring(app), restoring)
        assertEquals(running, run(SlotEvent.Opened(display), from = restoring))
    }

    @Test
    fun `failure keeps the app so that it can be retried`() {
        assertEquals(
            SlotState.Lost(app, SlotFailure.LAUNCH_FAILED),
            run(SlotEvent.Launch(app), SlotEvent.Failed(SlotFailure.LAUNCH_FAILED)),
        )
    }

    @Test
    fun `fallback branch returns to the slot by launching again`() {
        val fallback = run(SlotEvent.Launch(app), SlotEvent.OpenedElsewhere(OpenMode.DILINK_SPLIT))
        assertEquals(SlotState.Fallback(app, OpenMode.DILINK_SPLIT), fallback)
        assertEquals(
            SlotState.Running(app, display),
            run(SlotEvent.Launch(app), SlotEvent.Opened(display), from = fallback),
        )
    }

    @Test
    fun `late events do not revive a slot`() {
        assertEquals(SlotState.Empty, run(SlotEvent.Launch(app), SlotEvent.Cleared, SlotEvent.Opened(display)))
        assertEquals(SlotState.Empty, run(SlotEvent.TaskGone))
        assertEquals(SlotState.Empty, run(SlotEvent.Restore))
        assertEquals(SlotState.Empty, run(SlotEvent.Failed(SlotFailure.LAUNCH_FAILED)))
        val lost = SlotState.Lost(app, SlotFailure.LAUNCH_FAILED)
        assertEquals(lost, run(SlotEvent.Opened(display), from = lost))
    }

    @Test
    fun `task disappearing during launch is not a loss`() {
        assertEquals(SlotState.Starting(app), run(SlotEvent.Launch(app), SlotEvent.TaskGone))
    }

    @Test
    fun `autostart off waits for the user`() {
        assertEquals(
            SlotState.Lost(app, SlotFailure.NOT_STARTED),
            run(SlotEvent.Assigned(app, autostart = false)),
        )
    }

    @Test
    fun `resize updates the display of a running slot`() {
        val larger = display.copy(widthPx = 1728)
        assertEquals(
            SlotState.Running(app, larger),
            run(SlotEvent.Opened(larger), from = SlotState.Running(app, display)),
        )
    }

    @Test
    fun `drawn belongs to the running app and is forgotten with it`() {
        val maps = ComponentRef("com.maps", "com.maps.Main")
        val display = SlotDisplay(5, 100, 100, 160)
        fun SlotState.on(vararg events: SlotEvent) = events.fold(this, SlotStateMachine::reduce)
        val running = SlotState.Starting(maps).on(SlotEvent.Drawn(true), SlotEvent.Opened(display))
        assertEquals("ответ о прежнем приложении не засчитан", SlotState.Running(maps, display, null), running)

        assertEquals(
            "только что запущенное ещё не нарисовано, ждать ответа системы для этого не нужно",
            SlotState.Running(maps, display, isDrawn = false),
            SlotState.Starting(maps).on(SlotEvent.Opened(display, isDrawn = false)),
        )
        assertEquals(SlotState.Running(maps, display, null), running.on(SlotEvent.Drawn(false), SlotEvent.Drawn(null)))
        val blank = running.on(SlotEvent.Drawn(false))
        assertEquals(SlotState.Running(maps, display, isDrawn = false), blank)
        val resized = display.copy(widthPx = 200)
        assertEquals("смена размера ответа не стирает", SlotState.Running(maps, resized, false), blank.on(SlotEvent.Opened(resized)))
        assertEquals(true, (blank.on(SlotEvent.Drawn(true)) as SlotState.Running).isDrawn)
        assertEquals(SlotState.Lost(maps, SlotFailure.TASK_GONE), blank.on(SlotEvent.TaskGone))
        assertEquals(SlotState.Running(maps, display), blank.on(SlotEvent.Launch(maps), SlotEvent.Opened(display)))
    }
}
