package dev.better.launcher.menu

import dev.better.core.data.connectivity.RadioState
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.vehicle.mock.MockVehicleStates
import dev.better.core.vehicle.mock.VehicleScenario
import dev.better.core.vehicle.model.Reading
import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.model.Windows
import dev.better.launcher.shell.chargeSummary
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset

class MenuStateTest {

    private val now = Instant.parse("2026-12-29T09:41:00Z")
    private val today = LocalDate.of(2026, 12, 29)

    private fun vehicle(scenario: VehicleScenario) = MockVehicleStates.of(scenario, now, ZoneOffset.UTC)

    private fun charge(state: VehicleState) = menuCharge(state, chargeSummary(LauncherSettings(), state, today), LauncherSettings().vehicle.car.specs)

    @Test
    fun `normal charge shows percent and estimated range`() {
        assertEquals(
            MenuCharge.Level(percent = 62, rangeKm = 258, isLow = false, isStale = false),
            charge(vehicle(VehicleScenario.NORMAL)),
        )
    }

    @Test
    fun `charging replaces the level with power and time`() {
        assertEquals(MenuCharge.Charging(62, 47, 20), charge(vehicle(VehicleScenario.CHARGING)))
    }

    @Test
    fun `low battery is marked on the ring but not on the vehicle button`() {
        val state = vehicle(VehicleScenario.LOW_BATTERY)
        assertTrue((charge(state) as MenuCharge.Level).isLow)
        assertFalse(state.needsAttention())
    }

    @Test
    fun `no data and loading look different`() {
        assertEquals(MenuCharge.NoData, charge(vehicle(VehicleScenario.NO_DATA)))
        assertEquals(MenuCharge.Loading, charge(VehicleState()))
    }

    @Test
    fun `stale level keeps the number`() {
        val level = charge(vehicle(VehicleScenario.STALE)) as MenuCharge.Level
        assertTrue(level.isStale)
        assertEquals(62, level.percent)
    }

    @Test
    fun `doors and tyres need attention, an open window does not`() {
        assertFalse(vehicle(VehicleScenario.NORMAL).needsAttention())
        assertTrue(vehicle(VehicleScenario.DOOR_OPEN).needsAttention())
        assertTrue(vehicle(VehicleScenario.LOW_TYRE).needsAttention())
        val window = vehicle(VehicleScenario.NORMAL).copy(windows = Reading.Value(Windows(rearLeft = 40), now))
        assertFalse(window.needsAttention())
    }

    @Test
    fun `radio is pending while a command is in flight or the system is turning`() {
        assertEquals(RadioUi.PENDING, radioUi(RadioState.OFF, commandInFlight = true))
        assertEquals(RadioUi.PENDING, radioUi(RadioState.TURNING, commandInFlight = false))
        assertEquals(RadioUi.ON, radioUi(RadioState.ON, commandInFlight = false))
        assertEquals(RadioUi.UNKNOWN, radioUi(RadioState.UNKNOWN, commandInFlight = false))
    }
}
