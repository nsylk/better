package dev.better.launcher.shell

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.test.click
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performImeAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.better.core.data.access.AccessItem
import dev.better.core.data.access.HomeState
import dev.better.core.data.media.MediaScene
import dev.better.core.data.settings.MenuItem
import dev.better.core.data.settings.MenuSide
import dev.better.core.data.settings.ShellTheme
import dev.better.core.data.settings.SlotWidget
import dev.better.core.pip.SlotFailure
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotState
import dev.better.core.pip.SlotRatio
import dev.better.core.shell.ShellState
import dev.better.core.vehicle.mock.VehicleScenario
import dev.better.core.vehicle.model.Drive
import dev.better.core.vehicle.model.Gear
import dev.better.core.vehicle.model.PowerState
import dev.better.core.vehicle.model.Reading
import dev.better.launcher.apps.icons.ImageSource
import dev.better.launcher.screens.CanvasApps
import dev.better.launcher.screens.Screens
import dev.better.launcher.screens.ShellFixture
import dev.better.launcher.screens.ThemeCode
import dev.better.launcher.screens.advanceBoth
import dev.better.launcher.screens.showShell
import dev.better.launcher.screens.withCanvasApps
import dev.better.launcher.screens.withManualBoots
import dev.better.launcher.screens.withRecovering
import dev.better.launcher.screens.withSlot
import dev.better.launcher.screens.withVehicle
import dev.better.launcher.settings.toggled
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.runBlocking
import java.time.Duration
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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
    fun `slots without a surface do not look like missing access in the setup`() {
        start(
            ShellFixture(ThemeCode.RD, settings = { it.copy(setupDone = false) }) {
                it.withCanvasApps().withSlot(SlotId.A) { app -> SlotState.Lost(app, SlotFailure.DISPLAY_FAILED) }
            },
        )
        compose.onNodeWithText("Доступ получен").assertExists()
        compose.onNodeWithText("Подключить").assertDoesNotExist()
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

    @Test
    fun `own picture is unavailable when nothing can pick it`() {
        val fixture = ShellFixture(ThemeCode.RD, settings = { it.copy(shortcuts = CanvasApps.shortcuts) }) { it.withCanvasApps() }
        val bare = object : LauncherEnvironment by LauncherEnvironment.Inert {
            override val imageSource: ImageSource? = null
        }
        shell = fixture
        compose.showShell(ThemeCode.RD, fixture, bare)
        settle()
        fixture.model.navigate { toggleApps().updateApps { it.copy(menu = AppsMenu.Shortcut("music")) } }
        settle()
        compose.onNodeWithText("Своя картинка").assertDoesNotExist()
        compose.onNodeWithText("Набор иконок").assertExists()
    }

    /** Полоса у 490 dp, палец проходит [dp] за [steps] событий и [ms] миллисекунд. */
    private fun dragDivider(dp: Int, steps: Int, ms: Long): SlotRatio {
        start()
        shell.model.navigate { showControls(SlotId.A) }
        settle()
        compose.onRoot().performTouchInput {
            down(Offset(490.dp.toPx(), 330.dp.toPx()))
        }
        repeat(steps) {
            compose.onRoot().performTouchInput { moveBy(Offset((dp.toFloat() / steps).dp.toPx(), 0f), delayMillis = 0) }
            compose.mainClock.advanceTimeBy(ms / steps)
        }
        compose.onRoot().performTouchInput { up() }
        settle()
        return shell.backend.slots.config.value.layout.ratio
    }

    @Test
    fun `divider snaps to the nearest ratio`() = assertEquals(SlotRatio.ONE_ONE, dragDivider(dp = 150, steps = 20, ms = 2_000))

    @Test
    fun `divider follows a finger seen only a few times`() = assertEquals(SlotRatio.ONE_ONE, dragDivider(dp = 150, steps = 2, ms = 200))

    @Test
    fun `finger resting on the divider keeps the controls`() = assertEquals(SlotRatio.TWO_ONE, dragDivider(dp = 420, steps = 2, ms = 12_000))

    @Test
    fun `home pressed while dragging is the same as lifting the finger`() {
        start()
        shell.model.navigate { showControls(SlotId.A) }
        settle()
        compose.onRoot().performTouchInput {
            down(Offset(490.dp.toPx(), 330.dp.toPx()))
            repeat(4) { moveBy(Offset(40.dp.toPx(), 0f)) }
        }
        settle()
        val handles = compose.onAllNodesWithContentDescription("Показать контролы")
        handles.assertCountEquals(0)
        shell.model.home()
        settle()
        // Ручки вернулись: слоты стоят на месте и ничем не закрыты.
        handles.assertCountEquals(2)
        assertEquals(SlotRatio.ONE_ONE, shell.backend.slots.config.value.layout.ratio)
    }

    @Test
    fun `networks capsule closes by itself and by a tap outside`() {
        start(ShellFixture(ThemeCode.RD, settings = { it.copy(menu = it.menu.toggled(MenuItem.PHONE, true)) }))
        val bluetooth = compose.onAllNodesWithContentDescription("Bluetooth включён")
        fun openNetworks() {
            compose.onNodeWithContentDescription("Сети").performClick()
            compose.advanceBoth(shell, steps = 1)
            bluetooth.assertCountEquals(1)
        }
        openNetworks()
        compose.advanceBoth(shell, steps = 4)
        bluetooth.assertCountEquals(0)
        openNetworks()
        compose.onRoot().performTouchInput { click(Offset(900.dp.toPx(), 300.dp.toPx())) }
        compose.advanceBoth(shell, steps = 1)
        bluetooth.assertCountEquals(0)
    }

    private fun closeChannel(
        isRecovering: Boolean,
        reason: ShellState.UnavailableReason = ShellState.UnavailableReason.PORT_CLOSED,
    ) {
        start(ShellFixture(ThemeCode.RD, scenario = VehicleScenario.NO_DATA) { it.withCanvasApps().withRecovering(isRecovering) })
        shell.backend.mock.shell!!.setState(ShellState.Unavailable(reason))
        shell.backend.mock.slots!!.failLaunchesWith(SlotFailure.SHELL_UNAVAILABLE)
        SlotId.entries.forEach(shell.backend.slots::restart)
        settle()
    }

    /** Вид сменится сам через минуту: палец, который уже тянется к кнопке, не должен промахнуться. */
    @Test
    fun `button of the slot stays in place when the spinner is over`() {
        closeChannel(isRecovering = true)
        compose.onNodeWithText("Доступ к окнам закрыт").assertDoesNotExist()
        // Вторая такая кнопка в малом слоте.
        compose.onAllNodesWithText("На весь экран").assertCountEquals(2)
        val before = compose.onNodeWithText("Подключить").getUnclippedBoundsInRoot()
        shell.advance(Duration.ofSeconds(61))
        settle()
        compose.onNodeWithText("Доступ к окнам закрыт").assertExists()
        assertEquals(before, compose.onNodeWithText("Подключить").getUnclippedBoundsInRoot())
    }

    @Test
    fun `slot of an unknown network has no reproach and the button in the same place`() {
        closeChannel(isRecovering = false, ShellState.UnavailableReason.NETWORK_NOT_ALLOWED)
        compose.onNodeWithText("Доступ к окнам закрыт").assertDoesNotExist()
        val before = compose.onNodeWithText("Подключить").getUnclippedBoundsInRoot()
        shell.backend.mock.shell!!.setState(ShellState.Unavailable(ShellState.UnavailableReason.AUTHORIZATION_DENIED))
        settle()
        compose.onNodeWithText("Доступ к окнам закрыт").assertExists()
        assertEquals(before, compose.onNodeWithText("Подключить").getUnclippedBoundsInRoot())
    }

    @Test
    fun `slot asks to confirm while the request of the system waits`() {
        closeChannel(isRecovering = false)
        shell.backend.mock.shell!!.setState(ShellState.NeedsAuthorization)
        settle()
        compose.onNodeWithText("Показать запрос снова").assertExists()
    }

    @Test
    fun `desktop has exactly one button to connect`() {
        closeChannel(isRecovering = false)
        compose.onAllNodesWithText("Подключить").assertCountEquals(1)
        shell.backend.slots.setRatio(SlotRatio.ONE_ONE)
        settle()
        compose.onAllNodesWithText("Подключить").assertCountEquals(1)
        shell.backend.slots.setRatio(SlotRatio.ONE_TWO)
        shell.showWidgets(SlotId.A, SlotWidget.STATIONS)
        settle()
        compose.onAllNodesWithText("Подключить").assertCountEquals(1)
    }

    /** Причина одна, кнопка одна. Без приложений в слотах её больше негде взять, на странице она есть всегда. */
    @Test
    fun `widget without car data leaves the button to the main slot`() {
        closeChannel(isRecovering = false)
        for (widget in listOf(SlotWidget.CHARGE, SlotWidget.VEHICLE)) for (slot in SlotId.entries) {
            shell.showWidgets(slot, widget)
            settle()
            compose.onNodeWithText("Нет данных от машины").assertExists()
            compose.onAllNodesWithText("Подключить").assertCountEquals(1)
        }
        shell.backend.slots.assign(SlotId.A, null)
        settle()
        compose.onNodeWithText("Нет данных от машины").assertExists()
        compose.onAllNodesWithText("Подключить").assertCountEquals(1)
    }

    @Test
    fun `slot connects by one tap`() {
        closeChannel(isRecovering = false)
        shell.backend.mock.slots!!.failLaunchesWith(null)
        compose.onNodeWithText("Доступ к окнам закрыт").assertExists()
        tapText("Подключить")
        assertTrue(shell.backend.shell.state.value is ShellState.Ready)
        assertFalse("открылись настройки", shell.model.navigation.value.isSheetOpen)
    }

    @Test
    fun `access shows that the launcher connects by itself and keeps the button`() {
        start(ShellFixture(ThemeCode.RD) { it.withCanvasApps().withRecovering(true) })
        shell.backend.mock.shell!!.setState(ShellState.Unavailable(ShellState.UnavailableReason.PORT_CLOSED))
        shell.model.navigate { openSettings(SettingsSection.ACCESS) }
        settle()
        compose.onNodeWithText("подключается").assertExists()
        compose.onAllNodesWithText("Подключить").assertCountEquals(1)
    }

    private fun accessAfter(manualBoots: Int) {
        start(ShellFixture(ThemeCode.RD) { it.withCanvasApps().withManualBoots(manualBoots) })
        shell.model.navigate { openSettings(SettingsSection.ACCESS) }
        settle()
    }

    /** Один раз мог быть случайностью. */
    @Test
    fun `access does not promise a press every time after a single one`() {
        accessAfter(manualBoots = 1)
        compose.onNodeWithText("подключена").assertExists()
    }

    @Test
    fun `access says that debugging lasts until a reboot`() {
        accessAfter(manualBoots = 2)
        compose.onNodeWithText("подключена до перезагрузки").assertExists()
        // Доступ закрылся: отметка уступает место кнопке.
        shell.backend.mock.shell!!.setState(ShellState.Unavailable(ShellState.UnavailableReason.PORT_CLOSED))
        settle()
        compose.onNodeWithText("подключена до перезагрузки").assertDoesNotExist()
        compose.onAllNodesWithText("Подключить").assertCountEquals(1)
    }

    @Test
    fun `closed debugging port offers one button, not one per consequence`() {
        start(ShellFixture(ThemeCode.RD, scenario = VehicleScenario.NO_DATA))
        shell.backend.mock.shell!!.setState(ShellState.Unavailable(ShellState.UnavailableReason.PORT_CLOSED))
        shell.model.navigate { openSettings(SettingsSection.ACCESS) }
        settle()
        compose.onAllNodesWithText("Подключить").assertCountEquals(1)
        compose.onNodeWithText("не работают").assertExists()
        compose.onNodeWithText("не поступают").assertExists()
    }

    private val car get() = shell.backend.settings.settings.value.vehicle.car
    private val capacity get() = car.specs!!.capacityKwh

    private fun tapValue(field: String) {
        compose.onNode(hasContentDescription("$field, ", substring = true) and hasContentDescription("изменить", substring = true))
            .performClick()
        settle()
    }

    private fun openCar(fixture: ShellFixture = ShellFixture(ThemeCode.RD) { it.withCanvasApps() }) {
        start(fixture)
        shell.model.navigate { openSettings(SettingsSection.VEHICLE) }
        settle()
    }

    private fun type(text: String, field: String = "Ёмкость") {
        compose.onNodeWithContentDescription(field).performTextReplacement(text)
        settle()
    }

    @Test
    fun `capacity is typed in and saved to hundredths`() {
        openCar()
        tapValue("Ёмкость")
        type("85.52")
        compose.onNodeWithText("85,52").assertExists()
        tap("Готово")
        assertEquals(85.52f, capacity)
        compose.onNodeWithContentDescription("Ёмкость, 85,52\u00A0кВт·ч, изменить").assertExists()
    }

    @Test
    fun `capacity out of range is explained and not saved`() {
        openCar()
        tapValue("Ёмкость")
        val before = capacity
        type("111")
        compose.onNodeWithText("от 40 до 110").assertExists()
        compose.onNodeWithContentDescription("Готово").assertIsNotEnabled()
        // «8» ещё станет «87»: подсказка появляется, только если нажать «Готово» раньше времени.
        type("8")
        compose.onNodeWithText("от 40 до 110").assertDoesNotExist()
        compose.onNodeWithContentDescription("Готово").assertIsNotEnabled()
        compose.onNodeWithContentDescription("Ёмкость").performImeAction()
        settle()
        compose.onNodeWithText("от 40 до 110").assertExists()
        // Пустое поле — владелец передумал: остаётся прежнее число.
        type("")
        compose.onNodeWithText("от 40 до 110").assertDoesNotExist()
        tap("Готово")
        assertEquals(before, capacity)
    }

    @Test
    fun `typing is closed once the car moves`() {
        var isMoving = false
        val moving = Reading.Value(Drive(Gear.D, 60f, PowerState.ON), Screens.clock.instant())
        openCar(
            ShellFixture(ThemeCode.RD) {
                it.withCanvasApps().withVehicle { state -> if (isMoving) state.copy(drive = moving) else state }
            },
        )
        tapValue("Ёмкость")
        val before = capacity
        type("90")
        isMoving = true
        runBlocking(Dispatchers.Unconfined) { shell.backend.mock.setScenario(VehicleScenario.LOW_BATTERY) }
        settle()
        compose.onNodeWithContentDescription("Ёмкость").assertDoesNotExist()
        for (value in compose.onAllNodes(hasContentDescription("изменить", substring = true)).fetchSemanticsNodes()) {
            assertTrue(SemanticsProperties.Disabled in value.config)
        }
        assertEquals(before, capacity)
    }

    @Test
    fun `edited field can be returned to the catalog and back`() {
        openCar()
        val back = "Быстрая зарядка, вернуть значение комплектации"
        compose.onNodeWithContentDescription(back).assertDoesNotExist()
        tapValue("Быстрая зарядка")
        type("120", "Быстрая зарядка")
        tap("Готово")
        tap(back)
        assertEquals(140f, car.specs!!.fastChargeKw)
        compose.onNodeWithContentDescription(back).assertDoesNotExist()

        tapText("Вернуть")
        assertEquals(120f, car.specs!!.fastChargeKw)
        compose.onNodeWithText("Правки сброшены").assertDoesNotExist()
    }

    @Test
    fun `choosing the same trim resets the edits and offers them back`() {
        openCar()
        tapValue("Паспортный запас")
        type("500", "Паспортный запас")
        tap("Готово")
        tapText("BYD Song Plus")
        compose.onAllNodesWithText("Flagship 605 км")[0].performClick()
        settle()
        assertFalse(car.hasEdits)
        // Выбор вернул в «Машину и данные».
        compose.onNodeWithText("Ёмкость").assertExists()
        tapText("Вернуть")
        assertEquals(500f, car.specs!!.ratedRangeKm)
    }

    @Test
    fun `choosing a trim without edits says nothing`() {
        openCar()
        tapText("BYD Song Plus")
        compose.onAllNodesWithText("Flagship 605 км")[0].performClick()
        settle()
        compose.onNodeWithText("Правки сброшены").assertDoesNotExist()
    }

    @Test
    fun `low pressure is typed in the chosen units`() {
        openCar()
        tapText("psi")
        tapValue("Минимум в шинах")
        // 30 psi — это те же 2,1 бар: правкой не считается.
        type("30", "Минимум в шинах")
        tap("Готово")
        assertFalse(car.hasEdits)
        tapValue("Минимум в шинах")
        type("39", "Минимум в шинах")
        compose.onNodeWithText("от 26 до 38").assertExists()
        // Другие единицы — другое число: начатый ввод закрывается.
        tapText("бар")
        compose.onNodeWithContentDescription("Минимум в шинах, 2,1\u00A0бар, изменить").assertExists()
    }

    @Test
    fun `home taken by the system is explained until it comes back`() {
        start()
        shell.model.navigate { openSettings(SettingsSection.ACCESS) }
        shell.backend.mock.access!!.setHome(HomeState.YIELDED)
        settle()
        compose.onNodeWithText("временно снят").assertExists()
        tapText("Назначить")
        compose.onNodeWithText("временно снят").assertDoesNotExist()
        compose.onNodeWithText("назначен").assertExists()
    }

    @Test
    fun `home charging time names the power it is counted for`() {
        openCar()
        tapValue("Зарядка дома")
        type("3,5", "Зарядка дома")
        tap("Готово")
        shell.model.navigate { togglePage(SidePage.CHARGE) }
        settle()
        compose.onNodeWithContentDescription("дома 3,5\u00A0кВт").assertExists()
    }

    // --- виджеты в слоте ---

    private val widgetSlot get() = shell.backend.slots.config.value.widgetSlot

    @Test
    fun `header of the picker turns widgets on and gives the application back`() {
        start()
        val app = shell.backend.slots.config.value[SlotId.B].app
        shell.model.navigate { openPicker(SlotId.B) }
        settle()
        tapText("Виджеты")
        assertEquals(SlotId.B, widgetSlot)
        compose.onNodeWithText("Играть после сна").assertIsDisplayed()
        tapText("Приложение")
        assertNull(widgetSlot)
        assertEquals(app, shell.backend.slots.config.value[SlotId.B].app)
        assertEquals(SettingsChild.AppPicker(SlotId.B), (shell.model.navigation.value.panel as Panel.Settings).child)
    }

    @Test
    fun `switch of music after sleep is there only while music may be seen`() {
        start()
        shell.showWidgets(SlotId.B, SlotWidget.CHARGE, listOf(SlotWidget.CHARGE, SlotWidget.WEATHER))
        shell.model.navigate { openPicker(SlotId.B) }
        settle()
        compose.onAllNodesWithText("Играть после сна").assertCountEquals(0)
        tapText("Музыка")
        tapText("Играть после сна")
        assertTrue(shell.backend.settings.settings.value.widgets.resumeMusic)
        tapText("Один")
        // Закреплён «Заряд»: музыки в слоте не видно.
        compose.onAllNodesWithText("Играть после сна").assertCountEquals(0)
        tapText("Музыка")
        assertEquals(SlotWidget.MUSIC, shell.backend.settings.settings.value.widgets.current)
        compose.onNodeWithText("Играть после сна").assertIsDisplayed()
    }

    @Test
    fun `set of widgets is locked while driving`() {
        val moving = Drive(Gear.D, speedKmh = 60f, PowerState.ON)
        start(
            ShellFixture(ThemeCode.RD) { source ->
                source.withCanvasApps().withVehicle { it.copy(drive = Reading.Value(moving, Screens.clock.instant())) }
            },
        )
        shell.showWidgets(SlotId.B, SlotWidget.MUSIC)
        shell.model.navigate { openPicker(SlotId.B) }
        settle()
        val before = shell.backend.settings.settings.value.widgets
        compose.onNodeWithText("Погода").performClick()
        settle()
        assertEquals(before, shell.backend.settings.settings.value.widgets)
    }

    @Test
    fun `touch of a widget keeps back away from the other application`() {
        start()
        shell.showWidgets(SlotId.B, SlotWidget.MUSIC)
        settle()
        tap("Пауза")
        assertEquals(SlotId.B, shell.backend.slots.lastTouched.value)
        assertFalse(shell.backend.slots.backInLastTouched())
    }

    @Test
    fun `mini player replaces the hidden music widget`() {
        start()
        shell.showWidgets(SlotId.B, SlotWidget.CHARGE)
        shell.backend.slots.expand(SlotId.A)
        settle()
        compose.onNodeWithText("Трек 1").assertIsDisplayed()
        shell.showWidgets(SlotId.B, SlotWidget.CHARGE, listOf(SlotWidget.CHARGE))
        settle()
        compose.onAllNodesWithText("Трек 1").assertCountEquals(0)
        compose.onNodeWithText("Вернуть два слота").assertIsDisplayed()
    }

    @Test
    fun `mini player keeps the first track while the second source starts or is silent`() {
        start()
        shell.showWidgets(SlotId.B, SlotWidget.MUSIC)
        shell.backend.slots.expand(SlotId.A)
        val player = shell.backend.mock.media!!
        player.show(MediaScene.SWITCHING)
        settle()
        compose.onNodeWithText("Трек 1").assertIsDisplayed()
        compose.onNodeWithContentDescription("Играть").assertIsDisplayed()
        player.show(MediaScene.RETURNED)
        settle()
        compose.onNodeWithText("Трек 1").assertIsDisplayed()
        compose.onNodeWithContentDescription("Пауза").assertIsDisplayed()
    }

    /** Мини-плеер отходит от страницы на её ширину, рядом с ней работает и возвращается на место. */
    private fun checkMiniPlayerBesidePage(side: MenuSide, expected: Dp) {
        start(ShellFixture(ThemeCode.RD, settings = { it.copy(appearance = it.appearance.copy(menuSide = side)) }))
        shell.backend.slots.expand(SlotId.A)
        settle()
        fun left() = compose.onNodeWithContentDescription("Вернуть два слота").getUnclippedBoundsInRoot().left
        val before = left()
        tap("Станции")
        assertEquals(expected.value, (left() - before).value, 1f)
        tap("Пауза")
        compose.onNodeWithContentDescription("Играть").assertIsDisplayed()
        assertEquals(SidePage.STATIONS, shell.model.navigation.value.page)
        tap("Закрыть")
        assertEquals(before.value, left().value, 1f)
    }

    @Test
    fun `mini player steps aside for a page`() = checkMiniPlayerBesidePage(MenuSide.LEFT, 384.dp)

    @Test
    fun `mini player steps aside to the left when the menu is on the right`() =
        checkMiniPlayerBesidePage(MenuSide.RIGHT, (-384).dp)

    @Test
    fun `unknown range is a dash in the menu and on the page`() {
        start(
            ShellFixture(ThemeCode.RD) { source ->
                source.withCanvasApps().withVehicle { state ->
                    val battery = state.battery as? Reading.Value ?: return@withVehicle state
                    state.copy(
                        battery = battery.copy(value = battery.value.copy(clusterRangeKm = null, hasRangeHistory = true)),
                        stats = Reading.Unavailable(Reading.Reason.NO_DATA),
                    )
                }
            },
        )
        compose.onAllNodesWithText("—").assertCountEquals(1)
        tap("Заряд")
        assertTrue(compose.onAllNodesWithText("—").fetchSemanticsNodes().size >= 2)
    }

    @Test
    fun `outdated range is told to the screen reader, outdated cluster number is hidden`() {
        start(
            ShellFixture(ThemeCode.RD) { source ->
                source.withCanvasApps().withVehicle { state ->
                    val battery = state.battery as? Reading.Value ?: return@withVehicle state
                    state.copy(battery = battery.copy(value = battery.value.copy(isEnergyOld = true, isClusterRangeOld = true)))
                }
            },
        )
        tap("Заряд")
        compose.onNodeWithContentDescription("Запас 258\u00A0км, данные устарели").assertIsDisplayed()
        compose.onAllNodesWithText("приборка", substring = true).assertCountEquals(0)
    }

    @Test
    fun `fresh range has no mark`() {
        start()
        tap("Заряд")
        compose.onAllNodesWithContentDescription("устарели", substring = true).assertCountEquals(0)
        compose.onNodeWithText("приборка", substring = true).assertIsDisplayed()
    }
}
