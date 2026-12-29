package dev.better.core.data.settings

import dev.better.core.shell.ComponentRef
import dev.better.core.vehicle.CommandCheck
import dev.better.core.vehicle.VehicleSource
import dev.better.core.vehicle.charge.BatteryProfile
import dev.better.core.vehicle.charge.ChargeCalculator
import dev.better.core.vehicle.command.VehicleCommandId
import dev.better.core.vehicle.mock.VehicleScenario
import dev.better.core.vehicle.model.AlertThresholds
import kotlinx.serialization.Serializable

/**
 * Все настройки оболочки, кроме слотов: их хранит и меняет `SlotController.config`.
 * Значения по умолчанию — это состояние сразу после установки.
 */
data class LauncherSettings(
    val appearance: AppearanceSettings = AppearanceSettings(),
    val menu: MenuSettings = MenuSettings(),
    val vehiclePage: VehiclePageSettings = VehiclePageSettings(),
    val vehicle: VehicleSettings = VehicleSettings(),
    val sources: SourceSettings = SourceSettings(),
    val insets: InsetsSettings = InsetsSettings(),
    val shortcuts: List<ShortcutItem> = emptyList(),
    val favoriteStations: List<FavoriteStation> = emptyList(),
    val appWidget: AppWidgetSettings? = null,
)

@Serializable
enum class ShellTheme { RIVIAN, HYPEROS }

@Serializable
enum class ThemeVariant {
    /** Вслед за машиной: `VehicleState.dayNight`, при его отсутствии — ночной режим системы. */
    AUTO,
    DARK,
    LIGHT,
}

/** Палитра акцентов из раздела 10. Цвета заданы в `:core:design`. */
@Serializable
enum class AccentColor { LIME, MINT, ICE, BLUE, VIOLET, LAVENDER, PINK, CORAL, AMBER, WHITE }

@Serializable
enum class MenuSide { LEFT, RIGHT }

@Serializable
data class AppearanceSettings(
    val theme: ShellTheme = ShellTheme.RIVIAN,
    val variant: ThemeVariant = ThemeVariant.AUTO,
    /** Действует только в теме Rivian. У HyperOS акцент фиксированный, но выбор сохраняется. */
    val accent: AccentColor = AccentColor.LIME,
    val menuSide: MenuSide = MenuSide.LEFT,
    val use24HourClock: Boolean = true,
    /** Сила свечения, 0–100. */
    val glowPercent: Int = 60,
    val backgroundBlur: Boolean = true,
    val slotHalo: Boolean = true,
)

@Serializable
enum class MenuItem(val enabledByDefault: Boolean, val canBeDisabled: Boolean = true) {
    CLOCK(enabledByDefault = true, canBeDisabled = false),
    WEATHER(enabledByDefault = true),
    CHARGE(enabledByDefault = true),
    CONNECTIVITY(enabledByDefault = true),
    VEHICLE(enabledByDefault = true),
    STATIONS(enabledByDefault = true),
    PHONE(enabledByDefault = false),
    CAMERAS(enabledByDefault = false),
    SCREEN_OFF(enabledByDefault = false),
}

@Serializable
enum class SideWidget { ANDROID_WIDGET }

/** Пункт упорядоченного списка с тумблером. */
@Serializable
data class Toggleable<T>(val item: T, val enabled: Boolean)

@Serializable
data class MenuSettings(
    val items: List<Toggleable<MenuItem>> = MenuItem.entries.map { Toggleable(it, it.enabledByDefault) },
    val widgets: List<Toggleable<SideWidget>> = SideWidget.entries.map { Toggleable(it, enabled = false) },
) {
    val enabledItems: List<MenuItem> get() = items.filter { it.enabled }.map { it.item }
}

@Serializable
enum class VehicleTab(val enabledByDefault: Boolean) {
    SUMMARY(enabledByDefault = true),
    TRIP(enabledByDefault = true),
    ACTIONS(enabledByDefault = false),
    TECHNICAL(enabledByDefault = false),
}

@Serializable
data class VehiclePageSettings(
    val tabs: List<Toggleable<VehicleTab>> = VehicleTab.entries.map { Toggleable(it, it.enabledByDefault) },
) {
    val enabledTabs: List<VehicleTab> get() = tabs.filter { it.enabled }.map { it.item }
}

@Serializable
enum class PressureUnit { BAR, KPA, PSI }

@Serializable
data class VehicleSettings(
    val chargeThresholdPercent: Int = ChargeCalculator.DEFAULT_THRESHOLD_PERCENT,
    val pressureUnit: PressureUnit = PressureUnit.BAR,
    /** Нижний предел давления, 180–260 кПа. */
    val lowPressureKpa: Int = AlertThresholds().lowPressureKpa,
    val usableCapacityKwh: Float = BatteryProfile().usableCapacityKwh,
    /** Общий выключатель записи в машину. Выключен, пока владелец не включит сам. */
    val writesEnabled: Boolean = false,
    /** Что владелец увидел при проверке команд. Меняется через `VehicleDataRepository.recordCheck`. */
    val commandChecks: Map<VehicleCommandId, CommandCheck> = emptyMap(),
) {
    /** Пороги для `VehicleState.alerts()`. */
    val alertThresholds: AlertThresholds
        get() = AlertThresholds(lowPressureKpa = lowPressureKpa, lowSocPercent = chargeThresholdPercent)

    /** Батарея для `ChargeCalculator`. */
    val batteryProfile: BatteryProfile get() = BatteryProfile(usableCapacityKwh = usableCapacityKwh)
}

@Serializable
enum class ShellMode { MOCK, LOCAL_ADB }

@Serializable
data class SourceSettings(
    val vehicle: VehicleSource = VehicleSource.MOCK,
    val shell: ShellMode = ShellMode.MOCK,
    val mockScenario: VehicleScenario = VehicleScenario.NORMAL,
    /**
     * Возвращать порт ADB, если прошивка закрыла его при перезагрузке. Лаунчер ненадолго включает
     * беспроводную отладку, для этого нужен Wi-Fi. Действует со следующего запуска.
     */
    val restoreAdbAfterReboot: Boolean = true,
)

/** Резервы под штатные полосы в dp, если они не скрываются или перекрывают оболочку. */
@Serializable
data class InsetsSettings(val topDp: Int = 0, val bottomDp: Int = 0)

@Serializable
data class ShortcutItem(
    val id: String,
    val component: ComponentRef,
    val customLabel: String? = null,
    val icon: IconSource = IconSource.SystemDefault,
    val isMonochromeTint: Boolean = false,
)

@Serializable
sealed interface IconSource {
    @Serializable
    data object SystemDefault : IconSource

    /** Файл внутри `filesDir/icons`. Адреса `content://` не хранятся. */
    @Serializable
    data class LocalFile(val path: String) : IconSource

    @Serializable
    data class IconPack(val packPkg: String, val drawableName: String) : IconSource
}

@Serializable
data class FavoriteStation(val stationId: String, val customName: String? = null)

@Serializable
data class AppWidgetSettings(val appWidgetId: Int, val provider: ComponentRef)
