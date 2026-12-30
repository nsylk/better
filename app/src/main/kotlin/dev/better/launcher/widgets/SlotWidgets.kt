package dev.better.launcher.widgets

import dev.better.core.pip.SlotId
import dev.better.launcher.shell.SidePage

/** Виджет слота. [page] — раздел меню с теми же данными, у музыки его нет. */
enum class Widget(val page: SidePage?) {
    MUSIC(null),
    CHARGE(SidePage.CHARGE),
    STATIONS(SidePage.STATIONS),
    WEATHER(SidePage.WEATHER),
    VEHICLE(SidePage.VEHICLE),
}

/**
 * Слот, который показывает виджеты вместо приложения.
 *
 * @param all включённые виджеты в порядке владельца
 * @param isPinned режим «Один»: [shown] закреплён, остальные не листаются
 */
data class SlotWidgets(val slot: SlotId, val all: List<Widget>, val shown: Widget, val isPinned: Boolean) {

    /** Один виджет в наборе ведёт себя как закреплённый. */
    val canSwipe: Boolean get() = !isPinned && all.size > 1

    val next: Widget get() = all[(all.indexOf(shown) + 1) % all.size]

    /**
     * На сколько страниц и в какую сторону листать до [target]. Карусель замкнута, поэтому путь ближайший,
     * а из двух равных — вперёд.
     */
    fun stepsTo(target: Widget): Int {
        val forward = Math.floorMod(all.indexOf(target) - all.indexOf(shown), all.size)
        return if (forward * 2 <= all.size) forward else forward - all.size
    }

    /** Виджеты, которые можно увидеть в слоте. */
    private val reachable: List<Widget> get() = if (canSwipe) all else listOf(shown)

    /** Что делает кнопка раздела в меню, пока слот на экране. */
    fun onMenu(page: SidePage, before: Widget?): MenuTap {
        val widget = reachable.find { it.page == page } ?: return MenuTap.OpenPage
        return when {
            !canSwipe -> MenuTap.AlreadyShown
            widget != shown -> MenuTap.Show(widget)
            // Повторное касание возвращает то, что было до первого.
            before != null && before != shown && before in all -> MenuTap.Show(before)
            else -> MenuTap.AlreadyShown
        }
    }
}

sealed interface MenuTap {
    /** Раздела в слоте нет: открывается боковая страница. */
    data object OpenPage : MenuTap

    data object AlreadyShown : MenuTap

    data class Show(val widget: Widget) : MenuTap
}
