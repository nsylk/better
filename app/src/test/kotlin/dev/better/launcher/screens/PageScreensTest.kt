package dev.better.launcher.screens

import androidx.compose.ui.test.junit4.createComposeRule
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.PressureUnit
import dev.better.core.data.settings.VehiclePageSettings
import dev.better.core.data.settings.VehicleTab
import dev.better.core.data.settings.Toggleable
import dev.better.core.data.weather.WeatherState
import dev.better.core.vehicle.command.VehicleCommandId
import dev.better.core.vehicle.mock.VehicleScenario
import dev.better.core.vehicle.model.Battery
import dev.better.core.vehicle.model.Charging
import dev.better.core.vehicle.model.ChargingStatus
import dev.better.core.vehicle.model.Doors
import dev.better.core.vehicle.model.Drive
import dev.better.core.vehicle.model.Gear
import dev.better.core.vehicle.model.PowerState
import dev.better.core.vehicle.model.Reading
import dev.better.core.vehicle.model.TrunkState
import dev.better.core.vehicle.model.WheelState
import dev.better.core.vehicle.model.Windows
import dev.better.launcher.pages.ActionTile
import dev.better.launcher.shell.ShellToast.Radio
import dev.better.launcher.shell.SidePage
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
class PageScreensTest(private val theme: ThemeCode) {

    @get:Rule
    val compose = createComposeRule()

    private val now = Screens.clock.instant()

    private fun shot(name: String, fixture: () -> ShellFixture, arrange: ShellFixture.() -> Unit) {
        assumeTrue(Screens.filter?.matches(name) == true)
        compose.shoot(name, theme, fixture(), arrange)
    }

    private fun page(name: String, page: SidePage, scenario: VehicleScenario = VehicleScenario.NORMAL) =
        shot(name, { ShellFixture(theme, scenario) }) { model.navigate { togglePage(page) } }

    private fun allTabs(settings: LauncherSettings) =
        settings.copy(vehiclePage = VehiclePageSettings(VehicleTab.entries.map { Toggleable(it, true) }))

    @Test
    fun charge() = page("Page-Charge", SidePage.CHARGE)

    @Test
    fun chargeAtTwoToOne() = shot("Page-Charge-21", { ShellFixture(theme) }) {
        backend.slots.swapSides()
        model.navigate { togglePage(SidePage.CHARGE) }
    }

    /** Дома от сети: до цели часы, а не минуты. */
    @Test
    fun chargingAtHome() = shot(
        "Page-Charging-Home",
        {
            ShellFixture(theme, VehicleScenario.CHARGING) { backend ->
                backend.withVehicle { state ->
                    val home = Charging(ChargingStatus.AC, powerKw = 7f, targetPercent = 80)
                    state.copy(charging = Reading.Value(home, now), powerKw = Reading.Value(-7f, now))
                }
            }
        },
    ) { model.navigate { togglePage(SidePage.CHARGE) } }

    /** Самая длинная строка совета. Артборда нет: на холсте «в субботу». */
    @Test
    fun chargeOnMonday() = shot(
        "Page-Charge-Monday",
        {
            ShellFixture(theme) { backend ->
                backend.withVehicle { state ->
                    val stats = (state.stats as? Reading.Value)?.value ?: return@withVehicle state
                    state.copy(stats = Reading.Value(stats.copy(week = stats.week.map { it.copy(distanceKm = 28f) }), now))
                }
            }
        },
    ) { model.navigate { togglePage(SidePage.CHARGE) } }

    private fun ShellFixture.showCharge() = model.navigate { togglePage(SidePage.CHARGE) }

    /** Обычные данные, в которых поменяли батарею. */
    private fun batteryShot(
        name: String,
        scenario: VehicleScenario,
        charge: (Charging) -> Charging = { it },
        change: (Battery) -> Battery,
    ) {
        assumeTrue(Screens.filter?.matches(name) == true)
        val fixture = ShellFixture(theme, scenario) { source ->
            source.withVehicle { state ->
                val battery = state.battery as? Reading.Value ?: return@withVehicle state
                val charging = state.charging as? Reading.Value
                state.copy(
                    battery = battery.copy(value = change(battery.value)),
                    charging = charging?.copy(value = charge(charging.value)) ?: state.charging,
                )
            }
        }
        compose.shoot(name, theme, fixture) { showCharge() }
    }

    @Test
    fun chargingLow() = batteryShot("Page-Charging-Low", VehicleScenario.CHARGING, { it.copy(minutesToTarget = 73) }) {
        it.copy(socPercent = 14f, energyKwh = 12.2f, clusterRangeKm = 84)
    }

    @Test
    fun chargingPast() = batteryShot(
        "Page-Charging-Past",
        VehicleScenario.CHARGING,
        { it.copy(status = ChargingStatus.AC, powerKw = 7f) },
    ) { it.copy(socPercent = 86f, energyKwh = 74.9f) }

    @Test
    fun chargingFull() = batteryShot(
        "Page-Charging-Full",
        VehicleScenario.CHARGING,
        { it.copy(status = ChargingStatus.AC, powerKw = 1f) },
    ) { it.copy(socPercent = 100f, energyKwh = 87f) }

    /** Молния с числом не входит, число входит. Артборда нет. */
    @Test
    fun chargingHalf() = batteryShot("Page-Charging-48", VehicleScenario.CHARGING) { it.copy(socPercent = 48f) }

    @Test
    fun rangeStale() = batteryShot("State-Range-Stale", VehicleScenario.NORMAL) {
        it.copy(isEnergyOld = true, isClusterRangeOld = true)
    }

    @Test
    fun charging() = page("Page-Charging", SidePage.CHARGE, VehicleScenario.CHARGING)

    @Test
    fun chargeLow() = page("Page-Charge-Low", SidePage.CHARGE, VehicleScenario.LOW_BATTERY)

    @Test
    fun chargeStale() = page("State-Charge-Stale", SidePage.CHARGE, VehicleScenario.STALE)

    @Test
    fun stations() = page("Page-Stations", SidePage.STATIONS)

    @Test
    fun stationsOffline() = shot("State-Stations-Offline", { ShellFixture(theme) }) {
        model.toggleRadio(Radio.WIFI)
        backend.mock.chargers.failing = true
        advance(Duration.ofSeconds(2))
        model.refreshStations()
        model.navigate { togglePage(SidePage.STATIONS) }
    }

    @Test
    fun weather() = page("Page-Weather", SidePage.WEATHER)

    @Test
    fun weatherOffline() = shot("State-Weather-Offline", { ShellFixture(theme) }) {
        val fresh = backend.weather.state.value as WeatherState.Content
        backend.mock.weather!!.setState(fresh.copy(isStale = true, updatedAt = now - Duration.ofMinutes(91)))
        model.navigate { togglePage(SidePage.WEATHER) }
    }

    @Test
    fun car() = page("Page-Car", SidePage.VEHICLE)

    @Test
    fun carOpen() = shot(
        "Page-Car-Open",
        {
            ShellFixture(theme) { backend ->
                backend.withVehicle { state ->
                    val tyres = (state.tyres as? Reading.Value)?.value ?: return@withVehicle state
                    state.copy(
                        doors = Reading.Value(Doors(rearLeftOpen = true, trunk = TrunkState.OPEN), now),
                        windows = Reading.Value(Windows(frontRight = 60, sunshade = 0), now),
                        tyres = Reading.Value(tyres.copy(frontRight = WheelState(190, 14)), now),
                    )
                }
            }
        },
    ) { model.navigate { togglePage(SidePage.VEHICLE) } }

    @Test
    fun carInKilopascals() = shot(
        "Page-Car-Kpa",
        { ShellFixture(theme, settings = { it.copy(vehicle = it.vehicle.copy(pressureUnit = PressureUnit.KPA)) }) },
    ) { model.navigate { togglePage(SidePage.VEHICLE) } }

    @Test
    fun carNoData() = page("State-Car-NoData", SidePage.VEHICLE, VehicleScenario.NO_DATA)

    @Test
    fun carTrip() = shot("Page-Car-Trip", { ShellFixture(theme) }) {
        model.navigate { togglePage(SidePage.VEHICLE).selectVehicleTab(VehicleTab.TRIP) }
    }

    @Test
    fun carActions() = shot(
        "Page-Car-Actions",
        { ShellFixture(theme, settings = ::allTabs) { it.withHangingCommand(VehicleCommandId.WINDOWS) } },
    ) {
        model.toggle(ActionTile(VehicleCommandId.STEERING_HEAT, isOn = false, isLocked = false))
        model.toggle(ActionTile(VehicleCommandId.WINDOWS, isOn = false, isLocked = false))
        model.navigate { togglePage(SidePage.VEHICLE).selectVehicleTab(VehicleTab.ACTIONS) }
    }

    @Test
    fun carActionsMoving() = shot(
        "Page-Car-Actions-Moving",
        {
            ShellFixture(theme, settings = ::allTabs) { backend ->
                backend.withVehicle { it.copy(drive = Reading.Value(Drive(Gear.D, 42f, PowerState.ON), now)) }
            }
        },
    ) { model.navigate { togglePage(SidePage.VEHICLE).selectVehicleTab(VehicleTab.ACTIONS) } }

    @Test
    fun carTechnical() = shot("Page-Car-Tech", { ShellFixture(theme, settings = ::allTabs) }) {
        model.navigate { togglePage(SidePage.VEHICLE).selectVehicleTab(VehicleTab.TECHNICAL) }
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes() = ThemeCode.entries
    }
}
