package dev.better.launcher.screens

import androidx.compose.ui.test.junit4.createComposeRule
import dev.better.core.pip.SlotFailure
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotState
import dev.better.launcher.shell.SettingsSection
import dev.better.launcher.shell.ShellNavigation
import dev.better.launcher.shell.SidePage
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Крупный системный шрифт, масштаб 1,3: меню не растёт, листы прокручиваются, подписи кнопок не обрезаны. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w1280dp-h720dp-land-hdpi")
class FontScaleScreensTest {

    @get:Rule
    val compose = createComposeRule()

    private fun shot(
        artboard: String,
        fixture: () -> ShellFixture = { ShellFixture(ThemeCode.RD) { it.withCanvasApps() } },
        open: ShellNavigation.() -> ShellNavigation = { this },
    ) {
        val name = "Scale-130-$artboard"
        assumeTrue(Screens.filter?.matches(name) == true)
        RuntimeEnvironment.setFontScale(1.3f)
        compose.shoot(name, ThemeCode.RD, fixture()) { model.navigate(open) }
    }

    @Test
    fun charge() = shot("Page-Charge") { togglePage(SidePage.CHARGE) }

    @Test
    fun stations() = shot("Page-Stations") { togglePage(SidePage.STATIONS) }

    @Test
    fun weather() = shot("Page-Weather") { togglePage(SidePage.WEATHER) }

    @Test
    fun car() = shot("Page-Car") { togglePage(SidePage.VEHICLE) }

    @Test
    fun slotSettings() = shot("Settings-Slots") { openSettings(SettingsSection.SLOTS) }

    @Test
    fun appearance() = shot("Settings-Look") { openSettings(SettingsSection.APPEARANCE) }

    @Test
    fun data() = shot("Settings-Data") { openSettings(SettingsSection.VEHICLE) }

    @Test
    fun access() = shot("Settings-Access") { openSettings(SettingsSection.ACCESS) }

    @Test
    fun apps() = shot(
        "Apps-List",
        { ShellFixture(ThemeCode.RD, settings = { it.copy(shortcuts = CanvasApps.shortcuts) }) { it.withCanvasApps() } },
    ) { toggleApps() }

    @Test
    fun slotClosed() = shot(
        "State-Slot-NoWindow",
        {
            ShellFixture(ThemeCode.RD) {
                it.withSlot(SlotId.B) { app -> SlotState.Lost(app, SlotFailure.LAUNCH_FAILED) }
            }
        },
    )
}
