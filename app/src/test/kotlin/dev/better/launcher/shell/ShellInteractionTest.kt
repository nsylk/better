package dev.better.launcher.shell

import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import dev.better.core.data.access.AccessItem
import dev.better.core.data.settings.ShellTheme
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotRatio
import dev.better.core.shell.ShellState
import dev.better.core.vehicle.model.Drive
import dev.better.core.vehicle.model.Gear
import dev.better.core.vehicle.model.PowerState
import dev.better.core.vehicle.model.Reading
import dev.better.launcher.screens.CanvasApps
import dev.better.launcher.screens.Screens
import dev.better.launcher.screens.ShellFixture
import dev.better.launcher.screens.ThemeCode
import dev.better.launcher.screens.advanceBoth
import dev.better.launcher.screens.showShell
import dev.better.launcher.screens.withCanvasApps
import dev.better.launcher.screens.withVehicle
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Нажатия на настоящем экране: что открывается, что закрывается и что при этом меняется. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w1280dp-h720dp-land-hdpi")
class ShellInteractionTest {

    @get:Rule
    val compose = createComposeRule()

    private lateinit var shell: ShellFixture

    private fun start(fixture: ShellFixture = ShellFixture(ThemeCode.RD) { it.withCanvasApps() }) {
        shell = fixture
        compose.showShell(ThemeCode.RD, fixture)
        settle()
    }

    private fun settle() = compose.advanceBoth(shell)

    private fun tap(description: String) {
        compose.onNodeWithContentDescription(description).performClick()
        settle()
    }

    private fun tapText(text: String) {
        compose.onNodeWithText(text).performClick()
        settle()
    }

    @After
    fun tearDown() = shell.close()

    @Test
    fun `charge ring opens the page and closes it`() {
        start()
        tap("Заряд")
        compose.onNodeWithText("До 80\u00A0%").assertIsDisplayed()
        tap("Заряд")
        compose.onAllNodesWithText("До 80\u00A0%").assertCountEquals(0)
    }

    @Test
    fun `another menu button replaces the page, close button closes it`() {
        start()
        tap("Погода")
        tap("Станции")
        assertEquals(SidePage.STATIONS, shell.model.navigation.value.page)
        compose.onNodeWithText("Станция 1").assertIsDisplayed()
        tap("Закрыть")
        assertNull(shell.model.navigation.value.page)
    }

    @Test
    fun `wifi button really switches wifi`() {
        start()
        tap("Wi-Fi включён")
        compose.onNodeWithContentDescription("Wi-Fi выключен").assertIsDisplayed()
    }

    @Test
    fun `slot handle shows controls and the ratio changes the layout`() {
        start()
        compose.onAllNodesWithContentDescription("Показать контролы")[0].performClick()
        settle()
        compose.onNodeWithText("1:1").performClick()
        settle()
        assertEquals(SlotRatio.ONE_ONE, shell.backend.slots.config.value.layout.ratio)
    }

    @Test
    fun `controls hide by themselves after four seconds`() {
        start()
        shell.model.navigate { showControls(SlotId.A) }
        compose.mainClock.advanceTimeBy(500)
        compose.onNodeWithContentDescription("Перезапустить").assertIsDisplayed()
        settle()
        settle()
        assertNull(shell.model.navigation.value.controls)
    }

    @Test
    fun `picking an app assigns it to the slot`() {
        start()
        tap("Настройки")
        tapText("YouTube Music")
        tapText("Telegram")
        assertEquals("org.telegram.messenger", shell.backend.slots.config.value[SlotId.B].app?.packageName)
        // После выбора остаётся раздел «Слоты».
        assertEquals(Panel.Settings(), shell.model.navigation.value.panel)
    }

    @Test
    fun `whole settings row toggles the switch`() {
        start()
        shell.model.navigate { openSettings(SettingsSection.APPEARANCE) }
        settle()
        tapText("HyperOS")
        compose.onAllNodesWithText("Свечение").assertCountEquals(0)
        tapText("Светлая")
        assertEquals(true, shell.model.theme.value.isLight)
    }

    @Test
    fun `long press on a shortcut opens its menu and remove can be undone`() {
        start(ShellFixture(ThemeCode.RD, settings = { it.copy(shortcuts = CanvasApps.shortcuts) }) { it.withCanvasApps() })
        tap("Приложения")
        compose.onNodeWithText("Музыка").performTouchInput { longClick(durationMillis = 700) }
        settle()
        tapText("Убрать ярлык")
        assertEquals(CanvasApps.shortcuts.size - 1, shell.backend.settings.settings.value.shortcuts.size)
        shell.model.toast.value!!.onAction()
        settle()
        assertEquals(CanvasApps.shortcuts, shell.backend.settings.settings.value.shortcuts)
    }

    @Test
    fun `add button turns the list into a picker`() {
        start()
        tap("Приложения")
        tap("Добавить ярлык")
        tapText("Telegram")
        assertEquals(
            listOf("org.telegram.messenger"),
            shell.backend.settings.settings.value.shortcuts.map { it.component.packageName },
        )
        assertEquals(Panel.Apps(), shell.model.navigation.value.panel)
    }

    @Test
    fun `typing is unavailable while driving`() {
        val moving = Reading.Value(Drive(Gear.D, 60f, PowerState.ON), Screens.clock.instant())
        start(ShellFixture(ThemeCode.RD) { it.withCanvasApps().withVehicle { state -> state.copy(drive = moving) } })
        tap("Приложения")
        compose.onAllNodesWithContentDescription("Поиск").assertCountEquals(0)
    }

    @Test
    fun `stepper stops at the end of the range`() {
        start(ShellFixture(ThemeCode.RD, settings = { it.copy(vehicle = it.vehicle.copy(chargeThresholdPercent = 50)) }))
        shell.model.navigate { openSettings(SettingsSection.VEHICLE) }
        settle()
        compose.onAllNodesWithContentDescription("Больше")[0].assertIsNotEnabled()
    }

    @Test
    fun `first start leads from debugging to the desktop`() {
        start(
            ShellFixture(ThemeCode.RD, settings = { it.copy(setupDone = false) }) {
                it.mock.shell!!.setState(ShellState.Unavailable(ShellState.UnavailableReason.PORT_CLOSED))
                it.withCanvasApps()
            },
        )
        compose.onNodeWithText("Включите отладку по USB").assertExists()
        // Рабочего стола под мастером нет.
        compose.onNodeWithContentDescription("Настройки").assertDoesNotExist()

        tapText("Проверить")
        compose.onNodeWithText("Доступ получен").assertExists()
        tapText("Разрешить")
        assertEquals(true, shell.backend.access.state.value[AccessItem.LOCATION])

        tapText("Дальше")
        tapText("HyperOS")
        assertEquals(ShellTheme.HYPEROS, shell.backend.settings.settings.value.appearance.theme)
        tapText("Начать")
        assertTrue(shell.backend.settings.settings.value.setupDone)
        compose.onNodeWithContentDescription("Настройки").assertExists()
    }

    @Test
    fun `closed port opens the instructions from the access section`() {
        start()
        shell.backend.mock.shell!!.setState(ShellState.Unavailable(ShellState.UnavailableReason.PORT_CLOSED))
        shell.model.navigate { openSettings(SettingsSection.ACCESS) }
        settle()
        shell.model.setup.open()
        settle()
        compose.onNodeWithText("Включите отладку по USB").assertExists()
        tapText("Позже")
        assertEquals(SettingsSection.ACCESS, (shell.model.navigation.value.panel as Panel.Settings).section)
        compose.onNodeWithText("Включите отладку по USB").assertDoesNotExist()
    }
}
