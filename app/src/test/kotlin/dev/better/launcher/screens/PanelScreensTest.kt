package dev.better.launcher.screens

import androidx.compose.ui.test.junit4.createComposeRule
import dev.better.core.data.access.AccessItem
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.pip.SlotId
import dev.better.core.shell.ShellState
import dev.better.core.vehicle.CommandCheck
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
        open: ShellNavigation.() -> ShellNavigation,
    ) {
        assumeTrue(Screens.filter?.matches(name) == true)
        val fixture = ShellFixture(theme, settings = settings) { it.withCanvasApps() }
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

    @Test
    fun data() = section("Settings-Data", SettingsSection.VEHICLE) { settings ->
        settings.copy(
            vehicle = settings.vehicle.copy(writesEnabled = true),
        )
    }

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

    /** Причина одна, и кнопка «Подключить» одна. */
    @Test
    fun accessOff() = shot(
        "Settings-Access-Off",
        arrange = {
            runBlocking(Dispatchers.Unconfined) {
                backend.access.grant(AccessItem.LOCATION)
                backend.mock.setScenario(VehicleScenario.NO_DATA)
            }
            backend.mock.shell!!.setState(ShellState.Unavailable(ShellState.UnavailableReason.PORT_CLOSED))
        },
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
