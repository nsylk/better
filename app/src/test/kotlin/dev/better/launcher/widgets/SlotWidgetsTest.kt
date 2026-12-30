package dev.better.launcher.widgets

import dev.better.core.pip.SlotId
import dev.better.launcher.shell.SidePage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

class SlotWidgetsTest {
    private fun widgets(shown: Widget, all: List<Widget> = Widget.entries, isPinned: Boolean = false) =
        SlotWidgets(SlotId.B, all, shown, isPinned)

    @Test
    fun `carousel is a circle and takes the shorter way`() {
        assertEquals(Widget.MUSIC, widgets(Widget.VEHICLE).next)
        assertEquals(1, widgets(Widget.VEHICLE).stepsTo(Widget.MUSIC))
        assertEquals(-1, widgets(Widget.MUSIC).stepsTo(Widget.VEHICLE))
        assertEquals(2, widgets(Widget.MUSIC).stepsTo(Widget.STATIONS))
        assertEquals(0, widgets(Widget.MUSIC).stepsTo(Widget.MUSIC))
        // Из двух виджетов «следующий» — это всегда вперёд.
        val two = listOf(Widget.CHARGE, Widget.WEATHER)
        assertEquals(1, widgets(Widget.WEATHER, two).stepsTo(Widget.CHARGE))
    }

    @Test
    fun `menu turns the carousel and turns it back`() {
        assertEquals(MenuTap.Show(Widget.WEATHER), widgets(Widget.MUSIC).onMenu(SidePage.WEATHER, before = null))
        assertEquals(MenuTap.Show(Widget.MUSIC), widgets(Widget.WEATHER).onMenu(SidePage.WEATHER, before = Widget.MUSIC))
        // До этого виджета долистали сами: возвращаться некуда.
        assertEquals(MenuTap.AlreadyShown, widgets(Widget.WEATHER).onMenu(SidePage.WEATHER, before = null))
        // Прежний виджет за это время убрали из набора.
        val rest = listOf(Widget.WEATHER, Widget.CHARGE)
        assertEquals(MenuTap.AlreadyShown, widgets(Widget.WEATHER, rest).onMenu(SidePage.WEATHER, before = Widget.MUSIC))
    }

    @Test
    fun `section that is not in the slot opens its page`() {
        assertEquals(MenuTap.OpenPage, widgets(Widget.MUSIC, listOf(Widget.MUSIC, Widget.CHARGE)).onMenu(SidePage.WEATHER, null))
        // Закреплённый виджет не листается, даже если раздел есть в наборе.
        val pinned = widgets(Widget.CHARGE, isPinned = true)
        assertEquals(MenuTap.OpenPage, pinned.onMenu(SidePage.WEATHER, null))
        assertEquals(MenuTap.AlreadyShown, pinned.onMenu(SidePage.CHARGE, before = Widget.MUSIC))
    }

    @Test
    fun `single widget behaves as a pinned one`() {
        assertFalse(widgets(Widget.CHARGE, listOf(Widget.CHARGE)).canSwipe)
        assertFalse(widgets(Widget.CHARGE, isPinned = true).canSwipe)
    }
}
