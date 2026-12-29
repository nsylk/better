package dev.better.core.data.settings

/** Приводит прочитанное или присланное интерфейсом к допустимому виду. */
internal fun LauncherSettings.normalized(): LauncherSettings = copy(
    appearance = appearance.copy(glowPercent = appearance.glowPercent.coerceIn(0, 100)),
    menu = MenuSettings(
        items = menu.items.completed(MenuItem.entries) { it.enabledByDefault }
            .map { if (it.item.canBeDisabled) it else it.copy(enabled = true) },
        widgets = menu.widgets.completed(SideWidget.entries) { false },
    ),
    vehiclePage = VehiclePageSettings(
        vehiclePage.tabs.completed(VehicleTab.entries) { it.enabledByDefault }.let { tabs ->
            // Страница без вкладок не имеет смысла: возвращается «Сводка».
            if (tabs.any { it.enabled }) tabs else tabs.map { it.copy(enabled = it.item == VehicleTab.SUMMARY) }
        },
    ),
    vehicle = vehicle.copy(
        chargeThresholdPercent = vehicle.chargeThresholdPercent.coerceIn(5, 50),
        lowPressureKpa = vehicle.lowPressureKpa.coerceIn(180, 260),
        usableCapacityKwh = vehicle.usableCapacityKwh.takeIf { it.isFinite() }?.coerceIn(10f, 200f)
            ?: VehicleSettings().usableCapacityKwh,
    ),
    insets = InsetsSettings(insets.topDp.coerceIn(0, 200), insets.bottomDp.coerceIn(0, 200)),
    shortcuts = shortcuts.distinctBy { it.id },
    favoriteStations = favoriteStations.distinctBy { it.stationId },
)

/** Убирает повторы и дописывает в конец пункты, появившиеся в новой версии. */
private fun <T> List<Toggleable<T>>.completed(all: List<T>, default: (T) -> Boolean): List<Toggleable<T>> {
    val known = distinctBy { it.item }
    val present = known.map { it.item }.toSet()
    return known + all.filter { it !in present }.map { Toggleable(it, default(it)) }
}
