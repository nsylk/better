package dev.better.core.data.settings

/** Приводит прочитанное или присланное интерфейсом к допустимому виду. */
internal fun LauncherSettings.normalized(): LauncherSettings = copy(
    appearance = appearance.copy(glowPercent = appearance.glowPercent.coerceIn(0, 100)),
    menu = MenuSettings(
        items = menu.items.completed(MenuItem.entries) { it.enabledByDefault }
            .map { if (it.item.canBeDisabled) it else it.copy(enabled = true) },
    ),
    vehiclePage = VehiclePageSettings(
        vehiclePage.tabs.completed(VehicleTab.entries) { it.enabledByDefault }.let { tabs ->
            // Страница без вкладок не имеет смысла: возвращается «Сводка».
            if (tabs.any { it.enabled }) tabs else tabs.map { it.copy(enabled = it.item == VehicleTab.SUMMARY) }
        },
    ),
    vehicle = vehicle.copy(
        chargeThresholdPercent = vehicle.chargeThresholdPercent.coerceIn(5, 50),
        car = vehicle.car.normalized(),
    ),
    widgets = widgets.normalized(),
    insets = InsetsSettings(insets.topDp.coerceIn(0, 200), insets.bottomDp.coerceIn(0, 200)),
    shortcuts = shortcuts.distinctBy { it.id },
    favoriteStations = favoriteStations.distinctBy { it.stationId },
)

private fun WidgetSettings.normalized(): WidgetSettings {
    val all = items.completed(SlotWidget.entries) { true }
    // Пустой набор не имеет смысла: остаётся тот виджет, который виден сейчас.
    val usable = if (all.any { it.enabled }) all else all.map { it.copy(enabled = it.item == current) }
    val enabled = usable.filter { it.enabled }.map { it.item }
    val isAllowed = mode == WidgetMode.SINGLE || current in enabled
    return copy(items = usable, current = if (isAllowed) current else enabled.first())
}

/** Убирает повторы и дописывает в конец пункты, появившиеся в новой версии. */
private fun <T> List<Toggleable<T>>.completed(all: List<T>, default: (T) -> Boolean): List<Toggleable<T>> {
    val known = distinctBy { it.item }
    val present = known.map { it.item }.toSet()
    return known + all.filter { it !in present }.map { Toggleable(it, default(it)) }
}
