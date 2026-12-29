package dev.better.launcher.shell

import dev.better.core.data.settings.VehicleTab
import dev.better.core.pip.SlotId

/** Страницы шириной с малый слот, открываются у меню. */
enum class SidePage { CHARGE, WEATHER, STATIONS, VEHICLE }

enum class SettingsSection { SLOTS, MENU, APPEARANCE, VEHICLE, ACCESS }

/** Панели на всю рабочую область. */
sealed interface Panel {

    /** Список приложений. [menuFor] — ярлык или приложение с открытым меню, [iconsFor] — выбор иконки из набора. */
    data class Apps(val menuFor: String? = null, val iconsFor: String? = null) : Panel

    /** [picker] — слот, для которого выбирается приложение. */
    data class Settings(val section: SettingsSection = SettingsSection.SLOTS, val picker: SlotId? = null) : Panel
}

/**
 * Что открыто поверх рабочего стола. Неизменяемое состояние и чистые переходы:
 * правила навигации проверяются тестами без экрана.
 */
data class ShellNavigation(
    val page: SidePage? = null,
    val panel: Panel? = null,
    /** Слот с показанными контролами. */
    val controls: SlotId? = null,
    /** Раскрыта капсула с Wi-Fi и Bluetooth, когда они свёрнуты в «Сети». */
    val networksOpen: Boolean = false,
    /** Вкладка «Машины», на которой закрыли страницу. */
    val vehicleTab: VehicleTab? = null,
) {
    val isSheetOpen: Boolean get() = page != null || panel != null

    /** Повторный тап по кнопке меню закрывает страницу, тап по другой заменяет содержимое. */
    fun togglePage(target: SidePage) = cleared().copy(page = target.takeIf { page != target })

    fun toggleApps() = cleared().copy(panel = if (panel is Panel.Apps) null else Panel.Apps())

    fun toggleSettings() = cleared().copy(panel = if (panel is Panel.Settings) null else Panel.Settings())

    fun openSettings(section: SettingsSection) = cleared().copy(panel = Panel.Settings(section))

    fun openPicker(slot: SlotId) = cleared().copy(panel = Panel.Settings(picker = slot))

    fun closeSheet() = copy(page = null, panel = null)

    fun toggleNetworks() = copy(networksOpen = !networksOpen, controls = null)

    fun showControls(slot: SlotId) = copy(controls = slot, networksOpen = false)

    fun hideControls() = copy(controls = null)

    fun selectVehicleTab(tab: VehicleTab) = copy(vehicleTab = tab)

    /** Кнопка «Домой»: закрывает всё. Слот на весь экран сворачивает вызывающий код. */
    fun home() = cleared()

    /** «Назад» закрывает по одному. `null` — закрывать нечего, дальше очередь слота на весь экран. */
    fun back(): ShellNavigation? = when {
        networksOpen -> copy(networksOpen = false)
        panel is Panel.Apps && panel.menuFor != null -> copy(panel = panel.copy(menuFor = null))
        panel is Panel.Apps && panel.iconsFor != null -> copy(panel = panel.copy(iconsFor = null))
        panel is Panel.Settings && panel.picker != null -> copy(panel = panel.copy(picker = null))
        isSheetOpen -> closeSheet()
        controls != null -> hideControls()
        else -> null
    }

    private fun cleared() = ShellNavigation(vehicleTab = vehicleTab)
}
