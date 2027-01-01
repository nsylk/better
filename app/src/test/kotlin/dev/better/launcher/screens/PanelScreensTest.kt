package dev.better.launcher.screens

import androidx.compose.ui.test.junit4.createComposeRule
import dev.better.core.data.access.AccessItem
import dev.better.core.data.access.HomeState
import dev.better.core.data.settings.CarSettings
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.PressureUnit
import dev.better.core.pip.SlotId
import dev.better.core.shell.ShellState
import dev.better.core.vehicle.CommandCheck
import dev.better.core.vehicle.car.CarCatalog
import dev.better.core.vehicle.car.CarField
import dev.better.core.vehicle.car.CarModel
import dev.better.core.vehicle.command.VehicleCommandId
import dev.better.core.vehicle.mock.VehicleScenario
import dev.better.launcher.shell.AppsMenu
import dev.better.launcher.shell.SettingsChild
import dev.better.launcher.shell.SettingsSection
import dev.better.launcher.shell.ShellNavigation
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode
import java.time.Duration

@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w1280dp-h720dp-land-hdpi")
class PanelScreensTest(private val theme: ThemeCode) {

    @get:Rule
    val compose = createComposeRule()

    private fun shot(
        name: String,
        settings: (LauncherSettings) -> LauncherSettings = { it },
        arrange: ShellFixture.() -> Unit = {},
        cars: List<CarModel> = CarCatalog.models,
        isRecovering: Boolean = false,
        manualBoots: Int = 0,
        open: ShellNavigation.() -> ShellNavigation,
    ) {
        assumeTrue(Screens.filter?.matches(name) == true)
        val fixture = ShellFixture(theme, settings = settings) {
            it.withCanvasApps().withRecovering(isRecovering).withManualBoots(manualBoots)
        }
        fixture.cars = cars
        compose.shoot(name, theme, fixture) {
            arrange()
            model.navigate(open)
        }
    }

    private fun section(name: String, section: SettingsSection, settings: (LauncherSettings) -> LauncherSettings = { it }) =
        shot(name, settings) { openSettings(section) }

    private fun withShortcuts(settings: LauncherSettings) = settings.copy(shortcuts = CanvasApps.shortcuts)

    @Test
    fun slots() = shot(
        "Settings-Slots",
        arrange = { backend.slots.configure(SlotId.B) { it.copy(scale = 0.9f) } },
    ) { openSettings(SettingsSection.SLOTS) }

    @Test
    fun picker() = shot("Settings-Picker") { openPicker(SlotId.B) }

    @Test
    fun menu() = section("Settings-Menu", SettingsSection.MENU)

    @Test
    fun appearance() = section("Settings-Look", SettingsSection.APPEARANCE)

    /** Как на холсте: управление включено, две команды из пяти проверены. */
    private fun data(
        name: String,
        car: CarSettings = CarSettings(),
        arrange: ShellFixture.() -> Unit = {},
        cars: List<CarModel> = CarCatalog.models,
        open: ShellNavigation.() -> ShellNavigation = { openSettings(SettingsSection.VEHICLE) },
    ) = shot(
        name,
        { it.copy(vehicle = it.vehicle.copy(writesEnabled = true, car = car)) },
        {
            runBlocking(Dispatchers.Unconfined) {
                backend.vehicle.recordCheck(VehicleCommandId.TRUNK, CommandCheck.WORKED)
                backend.vehicle.recordCheck(VehicleCommandId.WINDOWS, CommandCheck.WORKED)
            }
            arrange()
        },
        cars,
        open = open,
    )

    private val edited = listOf(CarField.CAPACITY to 85.5f, CarField.FAST_CHARGE to 120f, CarField.HOME_CHARGE to 3.5f)
        .fold(CarSettings()) { car, (field, value) -> car.edit(field, value, PressureUnit.BAR)!! }

    @Test
    fun data() = data("Settings-Data")

    @Test
    fun dataEdited() = data("Settings-Data-Edited", edited)

    /** Самые длинные значения при самых длинных подписях: не должно резаться ничего. Артборда нет. */
    @Test
    fun dataLongest() = data(
        "Settings-Data-Longest",
        CarSettings()
            .edit(CarField.CAPACITY, 109.99f, PressureUnit.KPA)!!
            .edit(CarField.HOME_CHARGE, 21.5f, PressureUnit.KPA)!!
            .edit(CarField.RATED_RANGE, 1000f, PressureUnit.KPA)!!
            .edit(CarField.LOW_PRESSURE, 260f, PressureUnit.KPA)!!,
        { model.updateSettings { it.copy(vehicle = it.vehicle.copy(pressureUnit = PressureUnit.KPA)) } },
    )

    @Test
    fun dataReset() = data("Settings-Data-Reset", edited, { model.chooseCar(edited.trimId!!) })

    @Test
    fun car() = data("Settings-Car") { openChild(SettingsSection.VEHICLE, SettingsChild.Cars) }

    @Test
    fun carList() = data("Settings-Car-List", cars = CanvasCars.models) { openChild(SettingsSection.VEHICLE, SettingsChild.Cars) }

    @Test
    fun stations() = shot("Settings-Stations") { openChild(SettingsSection.VEHICLE, SettingsChild.Stations) }

    @Test
    fun commandChecks() = shot(
        "Settings-Verify",
        { it.copy(vehicle = it.vehicle.copy(writesEnabled = true)) },
        arrange = {
            runBlocking(Dispatchers.Unconfined) {
                backend.vehicle.recordCheck(VehicleCommandId.TRUNK, CommandCheck.WORKED)
                backend.vehicle.recordCheck(VehicleCommandId.WINDOWS, CommandCheck.WORKED)
                backend.vehicle.recordCheck(VehicleCommandId.STEERING_HEAT, CommandCheck.FAILED)
            }
            model.commandTrial.start(VehicleCommandId.SUNSHADE)
            advance(Duration.ofSeconds(3))
        },
    ) { openCommandChecks() }

    @Test
    fun access() = shot("Settings-Access") { openSettings(SettingsSection.ACCESS) }

    /** Доступ держится до перезагрузки, и это видно только здесь. */
    @Test
    fun accessUntilReboot() = shot("Settings-Access-Until", manualBoots = 2) { openSettings(SettingsSection.ACCESS) }

    /** Кнопку «Домой» на время забрала система. */
    @Test
    fun accessYielded() = shot(
        "Settings-Access-Yielded",
        arrange = {
            runBlocking(Dispatchers.Unconfined) { backend.access.grant(AccessItem.LOCATION) }
            backend.mock.access!!.setHome(HomeState.YIELDED)
        },
    ) { openSettings(SettingsSection.ACCESS) }

    /** Причина одна, и кнопка «Подключить» одна. */
    @Test
    fun accessOff() = accessClosed("Settings-Access-Off", isRecovering = false)

    /** Лаунчер подключается сам. */
    @Test
    fun accessConnecting() = accessClosed("Settings-Access-Connecting", isRecovering = true)

    private fun accessClosed(name: String, isRecovering: Boolean) = shot(
        name,
        arrange = {
            runBlocking(Dispatchers.Unconfined) {
                backend.access.grant(AccessItem.LOCATION)
                backend.mock.setScenario(VehicleScenario.NO_DATA)
            }
            backend.mock.shell!!.setState(ShellState.Unavailable(ShellState.UnavailableReason.PORT_CLOSED))
        },
        isRecovering = isRecovering,
    ) { openSettings(SettingsSection.ACCESS) }

    @Test
    fun apps() = shot("Apps-List", ::withShortcuts) { toggleApps() }

    @Test
    fun shortcutMenu() = shot("Apps-Shortcut", ::withShortcuts) {
        toggleApps().updateApps { it.copy(menu = AppsMenu.Shortcut("music")) }
    }

    @Test
    fun iconPack() = shot("Apps-Icon-Pack", ::withShortcuts) { toggleApps().updateApps { it.copy(iconsFor = "music") } }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes() = ThemeCode.entries
    }
}
