package dev.better.launcher.widgets

import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.SlotWidget
import dev.better.core.data.settings.WidgetMode
import dev.better.core.data.settings.WidgetSettings
import dev.better.core.pip.SlotId
import dev.better.launcher.shell.SidePage

/** Раздел меню с теми же данными. У музыки его нет. */
val SlotWidget.page: SidePage?
    get() = when (this) {
        SlotWidget.MUSIC -> null
        SlotWidget.CHARGE -> SidePage.CHARGE
        SlotWidget.STATIONS -> SidePage.STATIONS
        SlotWidget.WEATHER -> SidePage.WEATHER
        SlotWidget.VEHICLE -> SidePage.VEHICLE
    }

/**
 * Слот, который показывает виджеты вместо приложения.
 *
 * @param all включённые виджеты в порядке владельца
 * @param isPinned режим «Один»: [shown] закреплён, остальные не листаются
 * @param turn сколько раз виджет сменили кнопкой меню, точками или настройкой. По нему карусель отличает команду
 * от собственного сообщения о сдвиге, которое вернулось к ней с опозданием
 */
data class SlotWidgets(
    val slot: SlotId,
    val all: List<SlotWidget>,
    val shown: SlotWidget,
    val isPinned: Boolean,
    val turn: Int = 0,
) {

    /** Один виджет в наборе ведёт себя как закреплённый. */
    val canSwipe: Boolean get() = !isPinned && all.size > 1

    /**
     * На сколько страниц и в какую сторону листать до [target]. Карусель замкнута, поэтому путь ближайший,
     * а из двух равных — вперёд.
     */
    fun stepsTo(target: SlotWidget): Int {
        val forward = Math.floorMod(all.indexOf(target) - all.indexOf(shown), all.size)
        return if (forward * 2 <= all.size) forward else forward - all.size
    }

    /** Виджеты, которые можно увидеть в слоте. */
    private val reachable: List<SlotWidget> get() = if (canSwipe) all else listOf(shown)

    /** Что делает кнопка раздела в меню, пока слот на экране. */
    fun onMenu(page: SidePage, before: SlotWidget?): MenuTap {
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

/** @param shown виджет, до которого долистали, но настройки ещё не записаны */
fun slotWidgets(slot: SlotId?, settings: WidgetSettings, shown: SlotWidget? = null): SlotWidgets? {
    if (slot == null) return null
    val isPinned = settings.mode == WidgetMode.SINGLE
    val current = shown ?: settings.current
    val all = settings.enabledItems
    return SlotWidgets(slot, all, if (isPinned || current in all) current else all.first(), isPinned)
}

/**
 * Настройки без виджета, на котором стоит карусель. Он меняется с каждым сдвигом и приходит на экран через
 * [SlotWidgets], а вместе с настройками перерисовывал бы меню, страницы и второй слот.
 */
fun LauncherSettings.withoutShownWidget(): LauncherSettings =
    if (widgets.mode == WidgetMode.SINGLE) this else copy(widgets = widgets.copy(current = SlotWidget.MUSIC))

sealed interface MenuTap {
    /** Раздела в слоте нет: открывается боковая страница. */
    data object OpenPage : MenuTap

    data object AlreadyShown : MenuTap

    data class Show(val widget: SlotWidget) : MenuTap
}
