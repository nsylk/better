package dev.better.launcher.widgets

import androidx.compose.ui.unit.dp
import dev.better.core.data.settings.SlotWidget
import dev.better.core.data.settings.Toggleable
import dev.better.core.data.settings.WidgetMode
import dev.better.core.data.settings.WidgetSettings
import dev.better.core.pip.SlotId
import dev.better.launcher.shell.SidePage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SlotWidgetsTest {
    private fun widgets(shown: SlotWidget, all: List<SlotWidget> = SlotWidget.entries, isPinned: Boolean = false) =
        SlotWidgets(SlotId.B, all, shown, isPinned)

    @Test
    fun `carousel is a circle and takes the shorter way`() {
        assertEquals(SlotWidget.MUSIC, widgets(SlotWidget.VEHICLE).next)
        assertEquals(1, widgets(SlotWidget.VEHICLE).stepsTo(SlotWidget.MUSIC))
        assertEquals(-1, widgets(SlotWidget.MUSIC).stepsTo(SlotWidget.VEHICLE))
        assertEquals(2, widgets(SlotWidget.MUSIC).stepsTo(SlotWidget.STATIONS))
        assertEquals(0, widgets(SlotWidget.MUSIC).stepsTo(SlotWidget.MUSIC))
        // Из двух виджетов «следующий» — это всегда вперёд.
        val two = listOf(SlotWidget.CHARGE, SlotWidget.WEATHER)
        assertEquals(1, widgets(SlotWidget.WEATHER, two).stepsTo(SlotWidget.CHARGE))
    }

    @Test
    fun `menu turns the carousel and turns it back`() {
        assertEquals(MenuTap.Show(SlotWidget.WEATHER), widgets(SlotWidget.MUSIC).onMenu(SidePage.WEATHER, before = null))
        assertEquals(MenuTap.Show(SlotWidget.MUSIC), widgets(SlotWidget.WEATHER).onMenu(SidePage.WEATHER, before = SlotWidget.MUSIC))
        // До этого виджета долистали сами: возвращаться некуда.
        assertEquals(MenuTap.AlreadyShown, widgets(SlotWidget.WEATHER).onMenu(SidePage.WEATHER, before = null))
        // Прежний виджет за это время убрали из набора.
        val rest = listOf(SlotWidget.WEATHER, SlotWidget.CHARGE)
        assertEquals(MenuTap.AlreadyShown, widgets(SlotWidget.WEATHER, rest).onMenu(SidePage.WEATHER, before = SlotWidget.MUSIC))
    }

    @Test
    fun `section that is not in the slot opens its page`() {
        assertEquals(MenuTap.OpenPage, widgets(SlotWidget.MUSIC, listOf(SlotWidget.MUSIC, SlotWidget.CHARGE)).onMenu(SidePage.WEATHER, null))
        // Закреплённый виджет не листается, даже если раздел есть в наборе.
        val pinned = widgets(SlotWidget.CHARGE, isPinned = true)
        assertEquals(MenuTap.OpenPage, pinned.onMenu(SidePage.WEATHER, null))
        assertEquals(MenuTap.AlreadyShown, pinned.onMenu(SidePage.CHARGE, before = SlotWidget.MUSIC))
    }

    @Test
    fun `single widget behaves as a pinned one`() {
        assertFalse(widgets(SlotWidget.CHARGE, listOf(SlotWidget.CHARGE)).canSwipe)
        assertFalse(widgets(SlotWidget.CHARGE, isPinned = true).canSwipe)
    }

    @Test
    fun `slot shows widgets only when it is chosen for them`() {
        assertEquals(null, slotWidgets(slot = null, WidgetSettings()))
        assertEquals(widgets(SlotWidget.MUSIC), slotWidgets(SlotId.B, WidgetSettings()))
    }

    @Test
    fun `pinned widget may be off in the carousel`() {
        val set = WidgetSettings(
            items = SlotWidget.entries.map { Toggleable(it, enabled = it != SlotWidget.WEATHER) },
            mode = WidgetMode.SINGLE,
            current = SlotWidget.WEATHER,
        )
        assertEquals(SlotWidget.WEATHER, slotWidgets(SlotId.A, set)?.shown)
        assertEquals(SlotWidget.MUSIC, slotWidgets(SlotId.A, set.copy(mode = WidgetMode.CAROUSEL))?.shown)
    }

    @Test
    fun `lifted finger turns by the way or by the speed`() {
        assertEquals(0, turnAfter(moved = (-63).dp, perSecond = 0.dp))
        assertEquals(1, turnAfter(moved = (-64).dp, perSecond = 0.dp))
        assertEquals(-1, turnAfter(moved = 64.dp, perSecond = 0.dp))
        // Короткий бросок листает, а бросок назад отменяет длинный путь.
        assertEquals(1, turnAfter(moved = (-20).dp, perSecond = (-900).dp))
        assertEquals(0, turnAfter(moved = (-150).dp, perSecond = 900.dp))
    }
}
