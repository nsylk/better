package dev.better.launcher.slots

import dev.better.core.pip.OpenMode
import dev.better.core.pip.SlotFailure
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotLayout
import dev.better.core.pip.SlotRatio
import dev.better.core.pip.SlotState
import dev.better.core.shell.ComponentRef
import org.junit.Assert.assertEquals
import org.junit.Test

/** Таблица «Где стоит «Подключить»», раздел 5.8 UI-спеки. Большой слот здесь A. */
class MainSlotTest {

    private val app = ComponentRef("app.maps", "app.maps.Main")
    private val closed = SlotState.Lost(app, SlotFailure.SHELL_UNAVAILABLE)
    private val layout = SlotLayout(SlotRatio.ONE_TWO, first = SlotId.B)

    private fun main(a: SlotState, b: SlotState, expanded: SlotId? = null, layout: SlotLayout = this.layout) =
        mainSlot(layout, mapOf(SlotId.A to a, SlotId.B to b), expanded)

    @Test
    fun `of two applications the large one speaks, at equal sizes too`() {
        assertEquals(SlotId.A, main(closed, closed))
        assertEquals(SlotId.A, main(closed, closed, layout = layout.copy(ratio = SlotRatio.ONE_ONE)))
        assertEquals(SlotId.B, main(closed, closed, layout = layout.copy(ratio = SlotRatio.TWO_ONE)))
    }

    @Test
    fun `next to widgets or an empty slot the application speaks whatever its width is`() {
        for (other in listOf(SlotState.Widgets, SlotState.Empty)) {
            assertEquals(SlotId.B, main(other, closed))
            assertEquals(SlotId.A, main(closed, other))
        }
    }

    @Test
    fun `expanded slot speaks for itself only`() {
        assertEquals(SlotId.B, main(closed, closed, expanded = SlotId.B))
        assertEquals(null, main(SlotState.Widgets, SlotState.Empty, expanded = SlotId.A))
    }

    @Test
    fun `without applications nobody speaks`() = assertEquals(null, main(SlotState.Widgets, SlotState.Empty))

    /** Большому о доступе сказать нечего: без малого кнопки не было бы вовсе. */
    @Test
    fun `small one speaks when the large one has another reason to be empty`() {
        assertEquals(SlotId.B, main(SlotState.Lost(app, SlotFailure.NOT_STARTED), closed))
        assertEquals(SlotId.B, main(SlotState.Fallback(app, OpenMode.FULLSCREEN), closed))
    }

    /** Слоты открываются по очереди: кнопка не должна прыгать из малого в большой. */
    @Test
    fun `place is kept for the large one while it starts`() {
        assertEquals(SlotId.A, main(SlotState.Starting(app), closed))
        assertEquals(SlotId.A, main(SlotState.Restoring(app), closed))
    }
}
