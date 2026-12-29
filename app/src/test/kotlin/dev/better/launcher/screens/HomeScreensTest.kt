package dev.better.launcher.screens

import androidx.compose.ui.test.junit4.createComposeRule
import dev.better.core.data.settings.MenuSide
import dev.better.core.pip.OpenMode
import dev.better.core.pip.SlotFailure
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotRatio
import dev.better.core.pip.SlotState
import dev.better.core.shell.ShellState
import dev.better.launcher.shell.ShellToast.Radio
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
class HomeScreensTest(private val theme: ThemeCode) {

    @get:Rule
    val compose = createComposeRule()

    private fun shot(name: String, fixture: () -> ShellFixture, arrange: ShellFixture.() -> Unit = {}) {
        assumeTrue(Screens.filter?.matches(name) == true)
        compose.shoot(name, theme, fixture(), arrange)
    }

    @Test
    fun main() = shot("Home-Main", { ShellFixture(theme) })

    @Test
    fun menuOnRight() = shot(
        "Home-Right",
        { ShellFixture(theme, settings = { it.copy(appearance = it.appearance.copy(menuSide = MenuSide.RIGHT)) }) },
    )

    @Test
    fun controls() = shot("Home-Controls", { ShellFixture(theme) }) { model.navigate { showControls(SlotId.B) } }

    @Test
    fun ratioEqual() = shot("Home-Ratio-11", { ShellFixture(theme) }) {
        backend.slots.setRatio(SlotRatio.ONE_ONE)
        model.navigate { showControls(SlotId.B) }
    }

    @Test
    fun ratioSwapped() = shot("Home-Ratio-21", { ShellFixture(theme) }) {
        backend.slots.swapSides()
        model.navigate { showControls(SlotId.B) }
    }

    @Test
    fun mapFull() = shot("Home-Map-Full", { ShellFixture(theme) }) { backend.slots.expand(SlotId.A) }

    @Test
    fun toast() = shot("Home-Toast", { ShellFixture(theme) }) {
        model.toggleRadio(Radio.WIFI)
        advance(Duration.ofSeconds(2))
        backend.mock.shell!!.setState(ShellState.Unavailable(ShellState.UnavailableReason.PORT_CLOSED))
        model.toggleRadio(Radio.WIFI)
    }

    @Test
    fun slotEmpty() = shot("State-Slot-Empty", { ShellFixture(theme) }) { backend.slots.assign(SlotId.B, null) }

    @Test
    fun slotStarting() = shot("State-Slot-Starting", { ShellFixture(theme) { it.withSlot(SlotId.A) { app -> SlotState.Starting(app) } } })

    @Test
    fun slotClosed() = shot(
        "State-Slot-Crash",
        { ShellFixture(theme) { it.withSlot(SlotId.B) { app -> SlotState.Lost(app, SlotFailure.TASK_GONE) } } },
    )

    @Test
    fun slotNoWindow() = shot(
        "State-Slot-NoWindow",
        { ShellFixture(theme) { it.withSlot(SlotId.A) { app -> SlotState.Lost(app, SlotFailure.LAUNCH_FAILED) } } },
    )

    @Test
    fun slotNoAccess() = shot("State-Slot-NoAccess", { ShellFixture(theme) }) {
        backend.mock.slots!!.failLaunchesWith(SlotFailure.SHELL_UNAVAILABLE)
        SlotId.entries.forEach(backend.slots::restart)
        advance(Duration.ofSeconds(3))
    }

    @Test
    fun slotNotStarted() = shot(
        "State-Slot-NotStarted",
        { ShellFixture(theme) { it.withSlot(SlotId.B) { app -> SlotState.Lost(app, SlotFailure.NOT_STARTED) } } },
    )

    @Test
    fun slotFallback() = shot(
        "State-Slot-Fallback",
        { ShellFixture(theme) { it.withSlot(SlotId.A) { app -> SlotState.Fallback(app, OpenMode.DILINK_SPLIT) } } },
    )

    @Test
    fun menuVariants() {
        assumeTrue(Screens.filter?.matches("Home-Menu") == true)
        compose.shoot("Home-Menu", theme) { MenuVariants(theme) }
    }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes() = ThemeCode.entries
    }
}
