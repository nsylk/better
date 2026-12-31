package dev.better.launcher.screens

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.width
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasAnyAncestor
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.ComposeContentTestRule
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.width
import dev.better.core.data.media.MediaScene
import dev.better.core.data.settings.CarSettings
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.MenuItem
import dev.better.core.data.settings.PressureUnit
import dev.better.core.data.settings.SlotWidget
import dev.better.core.data.settings.Toggleable
import dev.better.core.data.settings.VehiclePageSettings
import dev.better.core.data.settings.VehicleTab
import dev.better.core.design.component.Text
import dev.better.core.design.theme.BetterTheme
import dev.better.core.design.theme.ThemeFamily
import dev.better.core.design.theme.ThemeSpec
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotRatio
import dev.better.core.vehicle.car.CarField
import dev.better.core.vehicle.mock.VehicleScenario
import dev.better.core.vehicle.model.Battery
import dev.better.core.vehicle.model.Charging
import dev.better.core.vehicle.model.ChargingStatus
import dev.better.core.vehicle.model.Reading
import dev.better.core.vehicle.model.VehicleState
import dev.better.launcher.settings.toggled
import dev.better.launcher.shell.SettingsChild
import dev.better.launcher.shell.SettingsSection
import dev.better.launcher.shell.ShellNavigation
import dev.better.launcher.shell.SidePage
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Тексты, которые на экране закончились многоточием. */
fun ComposeContentTestRule.cutTexts(): List<String> =
    onAllNodes(SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
        .fetchSemanticsNodes()
        .mapNotNull { node ->
            val result = mutableListOf<TextLayoutResult>()
            node.config.getOrNull(SemanticsActions.GetTextLayoutResult)?.action?.invoke(result)
            result.singleOrNull()
                ?.takeIf { layout -> (0 until layout.lineCount).any(layout::isLineEllipsized) }
                ?.layoutInput?.text?.text
        }

/** Подписи и числа интерфейса не режутся даже при самых длинных значениях. Имена приложений и станций не в счёт. */
@RunWith(RobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w1280dp-h720dp-land-hdpi")
class NothingCutTest {

    @get:Rule
    val compose = createComposeRule()

    private val now = Screens.clock.instant()
    private var shell: ShellFixture? = null

    @After
    fun tearDown() {
        shell?.close()
    }

    private val screens: Map<String, ShellNavigation.() -> ShellNavigation> = buildMap {
        put("рабочий стол") { this }
        for (page in SidePage.entries) put("страница $page") { togglePage(page) }
        for (tab in VehicleTab.entries) put("вкладка $tab") { togglePage(SidePage.VEHICLE).copy(vehicleTab = tab) }
        for (section in SettingsSection.entries) put("настройки $section") { openSettings(section) }
        put("автомобиль") { openChild(SettingsSection.VEHICLE, SettingsChild.Cars) }
        put("проверка команд") { openChild(SettingsSection.VEHICLE, SettingsChild.CommandChecks) }
    }

    private fun check(
        fontScale: Float,
        scenario: VehicleScenario = VehicleScenario.NORMAL,
        settings: (LauncherSettings) -> LauncherSettings = { it },
        vehicle: (VehicleState) -> VehicleState = { it },
    ) {
        RuntimeEnvironment.setFontScale(fontScale)
        val allTabs = VehiclePageSettings(VehicleTab.entries.map { Toggleable(it, true) })
        val fixture = ShellFixture(
            ThemeCode.RD,
            scenario,
            settings = { settings(it.copy(vehiclePage = allTabs, menu = it.menu.toggled(MenuItem.PHONE, true))) },
        ) { it.withCanvasApps().withVehicle(vehicle) }
        shell = fixture
        compose.showShell(ThemeCode.RD, fixture)
        compose.advanceBoth(fixture)
        val cut = screens.mapValues { (_, open) ->
            fixture.model.navigate { home().open() }
            compose.advanceBoth(fixture, steps = 2)
            compose.cutTexts()
        }.filterValues { it.isNotEmpty() }
        assertEquals("Обрезано при шрифте $fontScale", emptyMap<String, List<String>>(), cut + cutInWidgets(fixture))
    }

    /** Те же разделы в слоте: узком, в половину и в две колонки. */
    private fun cutInWidgets(fixture: ShellFixture): Map<String, List<String>> {
        fixture.model.navigate { home() }
        return buildMap {
            for (ratio in SlotRatio.entries) {
                fixture.backend.slots.setRatio(ratio)
                for (widget in SlotWidget.entries) {
                    fixture.showWidgets(SlotId.B, widget)
                    compose.advanceBoth(fixture, steps = 2)
                    compose.cutTexts().ifEmpty { null }?.let { put("виджет $widget $ratio", it) }
                }
                fixture.showWidgets(SlotId.B, SlotWidget.MUSIC)
                for (scene in MediaScene.entries) {
                    fixture.backend.mock.media!!.show(scene)
                    compose.advanceBoth(fixture, steps = 2)
                    compose.cutTexts().ifEmpty { null }?.let { put("музыка $scene $ratio", it) }
                }
                fixture.backend.mock.media!!.show(MediaScene.PLAYING)
            }
            for (isPinned in listOf(false, true)) {
                fixture.showWidgets(SlotId.B, SlotWidget.MUSIC, isPinned = isPinned)
                val panels: Map<String, ShellNavigation.() -> ShellNavigation> =
                    mapOf("слоты" to { openSettings(SettingsSection.SLOTS) }, "набор" to { openPicker(SlotId.B) })
                for ((name, open) in panels) {
                    fixture.model.navigate { home().open() }
                    compose.advanceBoth(fixture, steps = 2)
                    compose.cutTexts().ifEmpty { null }?.let { put("$name, один=$isPinned", it) }
                }
            }
        }
    }

    private fun longest(settings: LauncherSettings): LauncherSettings {
        val unit = PressureUnit.KPA
        val car = listOf(
            CarField.CAPACITY to 109.99f,
            CarField.FAST_CHARGE to 300f,
            CarField.HOME_CHARGE to 21.5f,
            CarField.RATED_RANGE to 1000f,
            CarField.LOW_PRESSURE to 260f,
        ).fold(CarSettings()) { car, (field, value) -> car.edit(field, value, unit)!! }
        return settings.copy(vehicle = settings.vehicle.copy(car = car, pressureUnit = unit, writesEnabled = true))
    }

    private fun charging(status: ChargingStatus, powerKw: Float, minutes: Int): (VehicleState) -> VehicleState = {
        it.copy(charging = Reading.Value(Charging(status, powerKw, targetPercent = 80, minutesToTarget = minutes), now))
    }

    private val fullBattery: (VehicleState) -> VehicleState = {
        it.copy(battery = Reading.Value(Battery(socPercent = 100f, clusterRangeKm = 1240, energyKwh = 259f), now))
    }

    /** Без этого пустой список обрезанных ничего бы не значил. */
    @Test
    fun `cut text is noticed`() {
        compose.setContent {
            BetterTheme(ThemeSpec(ThemeFamily.RIVIAN, isLight = false)) {
                Column(Modifier.width(100.dp)) {
                    Text("Паспортный запас")
                    Text("Меню")
                }
            }
        }
        assertEquals(listOf("Паспортный запас"), compose.cutTexts())
    }

    @Test
    fun `usual values`() = check(1f)

    @Test
    fun `usual values with a large system font`() = check(1.3f)

    @Test
    fun `longest values`() = check(1f, settings = ::longest, vehicle = fullBattery)

    @Test
    fun `fast charging`() =
        check(1f, VehicleScenario.CHARGING, ::longest, charging(ChargingStatus.DC, powerKw = 140f, minutes = 45))

    @Test
    fun `charging at home`() =
        check(1f, VehicleScenario.CHARGING, ::longest, charging(ChargingStatus.AC, powerKw = 7f, minutes = 642))

    @Test
    fun `charging at home with a large system font`() =
        check(1.3f, VehicleScenario.CHARGING, vehicle = charging(ChargingStatus.AC, powerKw = 7f, minutes = 135))

    @Test
    fun `no data`() = check(1f, VehicleScenario.NO_DATA)

    /** Процент в батарее: на странице и в слоте любой ширины. */
    private fun checkChargingPercent(fontScale: Float) {
        RuntimeEnvironment.setFontScale(fontScale)
        var percent = 5f
        val fixture = ShellFixture(ThemeCode.RL, VehicleScenario.CHARGING) { source ->
            source.withCanvasApps().withVehicle { state ->
                val battery = state.battery as? Reading.Value ?: return@withVehicle state
                state.copy(battery = battery.copy(value = battery.value.copy(socPercent = percent)))
            }
        }
        shell = fixture
        fixture.showWidgets(SlotId.B, SlotWidget.CHARGE)
        compose.showShell(ThemeCode.RL, fixture)
        val cut = buildMap {
            for (next in listOf(5f, 14f, 48f, 55f, 57f, 62f, 99f, 100f)) {
                percent = next
                // Данные приходят на экран, только когда источник прислал другое.
                runBlocking { fixture.backend.mock.setScenario(VehicleScenario.NORMAL) }
                compose.advanceBoth(fixture, steps = 2)
                runBlocking { fixture.backend.mock.setScenario(VehicleScenario.CHARGING) }
                for (ratio in SlotRatio.entries) {
                    fixture.backend.slots.setRatio(ratio)
                    compose.advanceBoth(fixture, steps = 2)
                    compose.onAllNodesWithText("${next.toInt()}\u00A0%")[0].assertIsDisplayed()
                    compose.cutTexts().ifEmpty { null }?.let { put("$next % $ratio", it) }
                }
            }
        }
        assertEquals("шрифт $fontScale", emptyMap<String, List<String>>(), cut)
    }

    @Test
    fun `charging percent is whole at any level`() = checkChargingPercent(fontScale = 1f)

    @Test
    fun `charging percent is whole with a large system font`() = checkChargingPercent(fontScale = 1.3f)

    /** Цель машины ниже 80 %: число рядом с заливкой не попадает на метку и не уходит за край. */
    @Test
    fun `number beside the fill avoids the mark`() {
        var percent = 0f
        var target = 0
        val fixture = ShellFixture(ThemeCode.RL, VehicleScenario.CHARGING) { source ->
            source.withCanvasApps().withVehicle { state ->
                val battery = state.battery as? Reading.Value ?: return@withVehicle state
                val charging = state.charging as? Reading.Value ?: return@withVehicle state
                state.copy(
                    battery = battery.copy(value = battery.value.copy(socPercent = percent)),
                    charging = charging.copy(value = charging.value.copy(targetPercent = target)),
                )
            }
        }
        shell = fixture
        fixture.model.navigate { togglePage(SidePage.CHARGE) }
        compose.showShell(ThemeCode.RL, fixture)
        for ((soc, goal) in listOf(5f to 50, 14f to 50, 20f to 50, 30f to 50, 38f to 50, 30f to 70, 38f to 70, 38f to 60)) {
            percent = soc
            target = goal
            runBlocking { fixture.backend.mock.setScenario(VehicleScenario.NORMAL) }
            compose.advanceBoth(fixture, steps = 2)
            runBlocking { fixture.backend.mock.setScenario(VehicleScenario.CHARGING) }
            compose.advanceBoth(fixture, steps = 2)
            val cell = compose.onNodeWithContentDescription("цель $goal", substring = true)
            val bounds = cell.getUnclippedBoundsInRoot()
            val number = compose.onNode(
                hasText("${soc.toInt()}\u00A0%") and hasAnyAncestor(hasContentDescription("цель $goal", substring = true)),
                useUnmergedTree = true,
            ).getUnclippedBoundsInRoot()
            val mark = bounds.left + bounds.width * (goal / 100f)
            assertTrue("$soc до $goal: число $number, метка $mark", number.right <= mark - 2.dp || number.left >= mark + 2.dp)
            assertTrue("$soc до $goal: число $number, край ${bounds.right}", number.right <= bounds.right)
        }
    }
}
