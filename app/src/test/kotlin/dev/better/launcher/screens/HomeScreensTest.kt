package dev.better.launcher.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.better.core.data.settings.MenuItem
import dev.better.core.data.settings.MenuSide
import dev.better.core.data.settings.SlotWidget
import dev.better.core.pip.OpenMode
import dev.better.core.pip.SlotFailure
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotRatio
import dev.better.core.pip.SlotState
import dev.better.core.shell.ShellState
import dev.better.core.vehicle.mock.VehicleScenario
import dev.better.launcher.settings.toggled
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
class HomeScreensTest(private val theme: ThemeCode) {

    @get:Rule
    val compose = createComposeRule()

    private fun shot(name: String, fixture: () -> ShellFixture, arrange: ShellFixture.() -> Unit = {}) {
        assumeTrue(Screens.filter?.matches(name) == true)
        compose.shoot(name, theme, fixture(), arrange)
    }

    @Test
    fun main() = shot("Home-Main", { ShellFixture(theme) })

    /** Первый кадр холодного старта: капсулы меню с часами и пустые места слотов. */
    @Test
    fun start() {
        assumeTrue(Screens.filter?.matches("State-Start") == true)
        compose.shootFirstFrame("State-Start", theme, ShellFixture(theme))
    }

    @Test
    fun menuOnRight() = shot(
        "Home-Right",
        { ShellFixture(theme, settings = { it.copy(appearance = it.appearance.copy(menuSide = MenuSide.RIGHT)) }) },
    )

    @Test
    fun controls() = shot("Home-Controls", { ShellFixture(theme) }) { model.navigate { showControls(SlotId.B) } }

    /** Полоса под пальцем: контролы слота скрыты, на слотах завеса. */
    @Test
    fun drag() = shot("Home-Drag", { ShellFixture(theme) { it.withCanvasApps() } }) {
        model.navigate { showControls(SlotId.B) }
        compose.advanceBoth(this, steps = 1)
        compose.onRoot().performTouchInput {
            down(Offset(490.dp.toPx(), 330.dp.toPx()))
            // Первые 18 dp уходят на распознавание жеста, полоса останавливается у 594 dp, как на артборде.
            repeat(4) { moveBy(Offset(30.5.dp.toPx(), 0f)) }
        }
    }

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
    fun mapFullPage() = shot("Home-Map-Full-Page", { ShellFixture(theme) }) {
        backend.slots.expand(SlotId.A)
        model.navigate { togglePage(SidePage.STATIONS) }
    }

    @Test
    fun toast() = shot("Home-Toast", { ShellFixture(theme) }) {
        model.toggleRadio(Radio.WIFI)
        advance(Duration.ofSeconds(2))
        backend.mock.shell!!.setState(ShellState.Unavailable(ShellState.UnavailableReason.PORT_CLOSED))
        model.toggleRadio(Radio.WIFI)
    }

    /** Капсула «Сети» поверх страницы: сообщение стоит за ней. */
    @Test
    fun networks() = shot(
        "Home-Networks",
        { ShellFixture(theme, settings = { it.copy(menu = it.menu.toggled(MenuItem.PHONE, true)) }) },
    ) {
        model.toggleRadio(Radio.BLUETOOTH)
        advance(Duration.ofSeconds(2))
        backend.mock.shell!!.setState(ShellState.Unavailable(ShellState.UnavailableReason.PORT_CLOSED))
        model.navigate { togglePage(SidePage.STATIONS).toggleNetworks() }
        compose.advanceBoth(this, steps = 1)
        model.toggleRadio(Radio.BLUETOOTH)
    }

    @Test
    fun slotEmpty() = shot("State-Slot-Empty", { ShellFixture(theme) }) { backend.slots.assign(SlotId.B, null) }

    @Test
    fun slotStarting() = shot("State-Slot-Starting", { ShellFixture(theme) { it.withSlot(SlotId.A) { app -> SlotState.Starting(app) } } })

    @Test
    fun slotNotOpened() = shot(
        "State-Slot-NotOpened",
        { ShellFixture(theme) { it.withSlot(SlotId.B) { app -> SlotState.Lost(app, SlotFailure.DISPLAY_FAILED) } } },
    )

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
    fun slotNoAccess() = shot("State-Slot-NoAccess", { ShellFixture(theme) { it.withRecovering(false) } }) { closeChannel() }

    /** Данных машины без канала тоже нет, поэтому меню как без связи. */
    @Test
    fun slotConnecting() = shot(
        "State-Slot-Connecting",
        { ShellFixture(theme, scenario = VehicleScenario.NO_DATA) { it.withRecovering(true) } },
    ) { closeChannel() }

    /** Система спросит о подключении своим окном: первым нажимает владелец. */
    @Test
    fun slotNotAsked() = shot(
        "State-Slot-NotAsked",
        { ShellFixture(theme, scenario = VehicleScenario.NO_DATA) { it.withRecovering(false) } },
    ) { closeChannel(ShellState.UnavailableReason.NETWORK_NOT_ALLOWED) }

    /** Большой слот отдан виджетам: говорит малый, вид и места кнопок те же. */
    @Test
    fun slotSmallNotAsked() = smallNoAccess("State-Slot-Small-NotAsked", ShellState.UnavailableReason.NETWORK_NOT_ALLOWED)

    @Test
    fun slotSmallNoAccess() = smallNoAccess("State-Slot-Small-NoAccess", ShellState.UnavailableReason.PORT_CLOSED)

    /** Виджету без данных машины своя кнопка не нужна: она рядом, в главном слоте. */
    @Test
    fun slotSmallNoAccessCharge() =
        smallNoAccess("State-Slot-Small-NoAccess-Charge", ShellState.UnavailableReason.PORT_CLOSED, SlotWidget.CHARGE)

    private fun smallNoAccess(
        name: String,
        reason: ShellState.UnavailableReason,
        widget: SlotWidget = SlotWidget.STATIONS,
    ) = shot(
        name,
        {
            val scenario = if (widget == SlotWidget.STATIONS) VehicleScenario.NORMAL else VehicleScenario.NO_DATA
            ShellFixture(theme, scenario = scenario) { it.withRecovering(false) }
        },
    ) {
        showWidgets(SlotId.A, widget)
        closeChannel(reason)
    }

    private fun ShellFixture.closeChannel(reason: ShellState.UnavailableReason = ShellState.UnavailableReason.PORT_CLOSED) {
        backend.mock.shell!!.setState(ShellState.Unavailable(reason))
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
