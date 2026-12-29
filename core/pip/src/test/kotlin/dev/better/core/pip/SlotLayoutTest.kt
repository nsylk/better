package dev.better.core.pip

import dev.better.core.shell.ComponentRef
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class SlotLayoutTest {

    @Test
    fun `player sits next to the menu by default`() {
        val layout = SlotLayout()
        assertEquals(listOf(SlotId.B, SlotId.A), layout.order)
        assertEquals(1, layout.weightOf(SlotId.B))
        assertEquals(2, layout.weightOf(SlotId.A))
        assertEquals(SlotId.B, layout.small)
    }

    @Test
    fun `swapping keeps the width of each window`() {
        SlotRatio.entries.forEach { ratio ->
            val layout = SlotLayout(ratio)
            val swapped = layout.swapped()
            assertEquals(layout.order.reversed(), swapped.order)
            SlotId.entries.forEach { slot ->
                // Отношение к сумме, а не вес: 1:1 и 2:1 имеют разные суммы.
                val sum = { l: SlotLayout -> l.ratio.first + l.ratio.second }
                assertEquals(
                    layout.weightOf(slot).toFloat() / sum(layout),
                    swapped.weightOf(slot).toFloat() / sum(swapped),
                    0f,
                )
            }
            assertEquals(layout, swapped.swapped())
        }
    }

    @Test
    fun `defaults are seeded once from installed apps`() {
        val navigator = ComponentRef("ru.yandex.yandexnavi", "ru.yandex.yandexnavi.Main")
        val music = ComponentRef("ru.yandex.music", "ru.yandex.music.Main")
        val seeded = SlotDefaults.seed(SlotsConfig(), listOf(music, navigator))
        assertEquals(navigator, seeded.a.app)
        assertEquals(music, seeded.b.app)

        val cleared = seeded.with(SlotId.B, seeded.b.copy(app = null))
        assertNull(SlotDefaults.seed(cleared, listOf(music, navigator)).b.app)
        assertEquals(SlotsConfig(), SlotDefaults.seed(SlotsConfig(), emptyList()))
    }
}
