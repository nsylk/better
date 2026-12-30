package dev.better.launcher.settings

import dev.better.core.data.BackendServices
import dev.better.core.data.apps.AppCategory
import dev.better.core.data.apps.InstalledApp
import dev.better.core.data.settings.MenuItem
import dev.better.core.data.settings.MenuSettings
import dev.better.core.data.settings.SlotWidget
import dev.better.core.data.settings.Toggleable
import dev.better.core.data.settings.VehiclePageSettings
import dev.better.core.data.settings.VehicleTab
import dev.better.core.data.settings.WidgetSettings
import dev.better.core.shell.ComponentRef
import dev.better.core.vehicle.CommandCheck
import dev.better.core.vehicle.VehicleDataRepository
import dev.better.core.vehicle.command.CommandResult
import dev.better.core.vehicle.command.VehicleCommand
import dev.better.core.vehicle.command.VehicleCommandId
import dev.better.core.vehicle.command.WindowsPosition
import dev.better.core.vehicle.mock.MockVehicleStates
import dev.better.core.vehicle.mock.VehicleScenario
import dev.better.launcher.settings.CommandTrial.Step
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class SettingsLogicTest {

    private val now = Instant.parse("2026-12-29T09:41:00Z")

    // --- Меню ---

    @Test
    fun `last vehicle tab cannot be disabled`() {
        val tabs = VehiclePageSettings().tabs
        assertTrue(tabs.canToggle(VehicleTab.SUMMARY))
        val one = tabs.map { it.copy(enabled = it.item == VehicleTab.TRIP) }
        assertFalse(one.canToggle(VehicleTab.TRIP))
        assertTrue(one.canToggle(VehicleTab.SUMMARY))
        assertEquals(listOf(Toggleable(VehicleTab.TRIP, true)), one.filter { it.enabled })
    }

    @Test
    fun `dragged row lands on the nearest place below the pinned one`() {
        fun drop(from: Int, rows: Float) = dropIndex(from, rows * 100f, rowPx = 100f, count = 7, firstMovable = 1)
        assertEquals(3, drop(3, 0.4f))
        assertEquals(4, drop(3, 0.6f))
        assertEquals(1, drop(3, -5f))
        assertEquals(6, drop(3, 9f))
    }

    // --- Виджеты ---

    @Test
    fun `last widget cannot be disabled`() {
        val one = SlotWidget.entries.drop(1).fold(WidgetSettings()) { set, widget -> set.toggled(widget, on = false) }
        assertEquals(listOf(SlotWidget.MUSIC), one.enabledItems)
        assertFalse(one.canToggle(SlotWidget.MUSIC))
        assertEquals(one, one.toggled(SlotWidget.MUSIC, on = false))
        assertTrue(one.canToggle(SlotWidget.CHARGE))
    }

    @Test
    fun `moved widget keeps its switch`() {
        val set = WidgetSettings().toggled(SlotWidget.MUSIC, on = false).moved(0, 4)
        assertEquals(SlotWidget.entries.drop(1) + SlotWidget.MUSIC, set.items.map { it.item })
        assertFalse(set.items.last().enabled)
        assertEquals(set, set.moved(0, 5))
    }

    // --- Поиск ---

    private fun app(label: String, category: AppCategory = AppCategory.OTHER) =
        InstalledApp(ComponentRef("app.${label.hashCode().toUInt()}x".replace(".", ".a"), "a.Main"), label, category, 1)

    @Test
    fun `search ignores case and yo`() {
        val apps = listOf(app("Ёлка", AppCategory.VIDEO), app("Карты", AppCategory.MAPS))
        assertEquals(listOf("Ёлка"), apps.matching("елк").map { it.label })
        assertEquals(listOf("Карты"), apps.matching(" КАР ").map { it.label })
        assertEquals(listOf("Карты"), apps.matching("", AppCategory.MAPS).map { it.label })
        assertTrue(apps.matching("карты", AppCategory.VIDEO).isEmpty())
    }

    // --- Проверка команд ---

    @Test
    fun `trial flips the current state`() {
        val closed = MockVehicleStates.of(VehicleScenario.NORMAL, now, ZoneOffset.UTC)
        assertEquals(VehicleCommand.SetTrunk(open = true), trialCommand(VehicleCommandId.TRUNK, closed))
        assertEquals(VehicleCommand.SetWindows(WindowsPosition.VENT), trialCommand(VehicleCommandId.WINDOWS, closed))
        assertEquals(VehicleCommand.SetSeatHeat(0), trialCommand(VehicleCommandId.DRIVER_SEAT_HEAT, closed))
        val open = MockVehicleStates.of(VehicleScenario.DOOR_OPEN, now, ZoneOffset.UTC)
        assertEquals(VehicleCommand.SetTrunk(open = false), trialCommand(VehicleCommandId.TRUNK, open))
        assertTrue(CHECKED_COMMANDS.all { trialCommand(it, closed)?.id == it })
    }

    @Test
    fun `only the owner's answer records the result`() = runTest {
        val vehicle = BackendServices.mock(backgroundScope, Clock.fixed(now, ZoneOffset.UTC)).vehicle
        vehicle.state.launchIn(backgroundScope)
        advanceTimeBy(1_500)
        val trial = CommandTrial(vehicle, backgroundScope)

        trial.start(VehicleCommandId.SUNSHADE)
        trial.start(VehicleCommandId.TRUNK)
        assertEquals(Step.Sending(VehicleCommandId.SUNSHADE), trial.step.value)
        advanceTimeBy(3_000)
        assertEquals(Step.Asking(VehicleCommandId.SUNSHADE), trial.step.value)
        assertEquals(CommandCheck.NOT_TESTED, vehicle.commandChecks.value[VehicleCommandId.SUNSHADE])

        trial.answer(worked = false)
        runCurrent()
        assertEquals(Step.Idle, trial.step.value)
        assertEquals(CommandCheck.FAILED, vehicle.commandChecks.value[VehicleCommandId.SUNSHADE])
    }

    @Test
    fun `command that did not leave is marked as failed without a question`() = runTest {
        val source = BackendServices.mock(backgroundScope, Clock.fixed(now, ZoneOffset.UTC)).vehicle
        val checks = mutableMapOf<VehicleCommandId, CommandCheck>()
        val vehicle = object : VehicleDataRepository by source {
            override suspend fun tryCommand(command: VehicleCommand) = CommandResult.Failed("нет адреса")
            override suspend fun recordCheck(id: VehicleCommandId, result: CommandCheck) {
                checks[id] = result
            }
        }
        val trial = CommandTrial(vehicle, backgroundScope)
        trial.start(VehicleCommandId.WINDOWS)
        runCurrent()
        assertEquals(CommandTrial.Step.Idle, trial.step.value)
        assertEquals(mapOf(VehicleCommandId.WINDOWS to CommandCheck.FAILED), checks)
    }
}
