package dev.better.launcher.shell

import dev.better.core.data.settings.VehicleTab
import dev.better.core.pip.SlotId
import dev.better.core.shell.ComponentRef

/** Страницы шириной с малый слот, открываются у меню. */
enum class SidePage { CHARGE, WEATHER, STATIONS, VEHICLE }

enum class SettingsSection { SLOTS, MENU, APPEARANCE, VEHICLE, ACCESS }

/** Экраны, которые открываются из раздела настроек и закрываются кнопкой «Назад». */
sealed interface SettingsChild {
    data class AppPicker(val slot: SlotId) : SettingsChild
    data object Stations : SettingsChild
    data object CommandChecks : SettingsChild
    data object Licenses : SettingsChild

    /** Каталог автомобилей. */
    data object Cars : SettingsChild
}

/** Меню по удержанию в списке приложений. */
sealed interface AppsMenu {
    data class Shortcut(val id: String) : AppsMenu
    data class App(val component: ComponentRef) : AppsMenu
}

/** Панели на всю рабочую область. */
sealed interface Panel {

    /**
     * Список приложений.
     *
     * @param iconsFor ярлык, для которого выбирается иконка из набора
     * @param adding следующий тап по приложению добавляет ярлык, а не запускает
     */
    data class Apps(
        val menu: AppsMenu? = null,
        val iconsFor: String? = null,
        val adding: Boolean = false,
    ) : Panel

    /** [child] — экран внутри раздела. */
    data class Settings(
        val section: SettingsSection = SettingsSection.SLOTS,
        val child: SettingsChild? = null,
    ) : Panel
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

    /** Меняет открытый список приложений. Если он уже закрыт, ничего не происходит. */
    fun updateApps(change: (Panel.Apps) -> Panel.Apps) =
        if (panel is Panel.Apps) copy(panel = change(panel)) else this

    fun toggleSettings() = cleared().copy(panel = if (panel is Panel.Settings) null else Panel.Settings())

    fun openSettings(section: SettingsSection) = cleared().copy(panel = Panel.Settings(section))

    fun openPicker(slot: SlotId) = openChild(SettingsSection.SLOTS, SettingsChild.AppPicker(slot))

    fun openCommandChecks() = openChild(SettingsSection.VEHICLE, SettingsChild.CommandChecks)

    fun openChild(section: SettingsSection, child: SettingsChild) =
        cleared().copy(panel = Panel.Settings(section, child))

    fun closeSheet() = copy(page = null, panel = null)

    fun toggleNetworks() = copy(networksOpen = !networksOpen, controls = null)

    fun closeNetworks() = copy(networksOpen = false)

    fun showControls(slot: SlotId) = copy(controls = slot, networksOpen = false)

    fun hideControls() = copy(controls = null)

    fun selectVehicleTab(tab: VehicleTab) = copy(vehicleTab = tab)

    /** Кнопка «Домой»: закрывает всё. Слот на весь экран сворачивает вызывающий код. */
    fun home() = cleared()

    /** «Назад» закрывает по одному. `null` — закрывать нечего, дальше очередь слота на весь экран. */
    fun back(): ShellNavigation? = when {
        networksOpen -> copy(networksOpen = false)
        panel is Panel.Apps && panel.menu != null -> copy(panel = panel.copy(menu = null))
        panel is Panel.Apps && panel.iconsFor != null -> copy(panel = panel.copy(iconsFor = null))
        panel is Panel.Apps && panel.adding -> copy(panel = panel.copy(adding = false))
        panel is Panel.Settings && panel.child != null -> copy(panel = panel.copy(child = null))
        isSheetOpen -> closeSheet()
        controls != null -> hideControls()
        else -> null
    }

    private fun cleared() = ShellNavigation(vehicleTab = vehicleTab)
}
