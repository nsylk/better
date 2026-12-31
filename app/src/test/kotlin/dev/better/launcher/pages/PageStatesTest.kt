package dev.better.launcher.pages

import dev.better.core.data.connectivity.RadioState
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.PressureUnit
import dev.better.core.data.settings.Toggleable
import dev.better.core.data.settings.VehiclePageSettings
import dev.better.core.data.settings.VehicleTab
import dev.better.core.data.stations.Connector
import dev.better.core.data.stations.ConnectorStatus
import dev.better.core.data.stations.ConnectorType
import dev.better.core.data.stations.StationItem
import dev.better.core.data.stations.StationStatus
import dev.better.core.data.stations.StationsState
import dev.better.core.vehicle.car.CarField
import dev.better.core.vehicle.charge.ChargeAdvice
import dev.better.core.vehicle.command.CommandAvailability
import dev.better.core.vehicle.command.VehicleCommandId
import dev.better.core.vehicle.mock.MockVehicleStates
import dev.better.core.vehicle.mock.VehicleScenario
import dev.better.core.vehicle.model.Doors
import dev.better.core.vehicle.model.Drive
import dev.better.core.vehicle.model.Gear
import dev.better.core.vehicle.model.Opening
import dev.better.core.vehicle.model.PowerState
import dev.better.core.vehicle.model.Reading
import dev.better.core.vehicle.model.VehicleSignal
import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.model.Wheel
import dev.better.launcher.shell.chargeSummary
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageStatesTest {

    private val now = Instant.parse("2026-12-29T09:41:00Z")
    private val today = LocalDate.of(2026, 12, 29)
    private val settings = LauncherSettings()

    private fun vehicle(scenario: VehicleScenario) = MockVehicleStates.of(scenario, now, ZoneOffset.UTC)

    private fun charge(vehicle: VehicleState, stations: StationsState = StationsState()) =
        chargePageState(settings, vehicle, chargeSummary(settings, vehicle, today), stations, now)

    /** Машина перестала отдавать энергию на 62 %, процент продолжает идти. */
    private fun silentEnergy(percentNow: Float): VehicleState {
        val state = vehicle(VehicleScenario.NORMAL)
        val battery = state.battery as Reading.Value
        return state.copy(battery = battery.copy(value = battery.value.copy(socPercent = percentNow, isEnergyOld = true)))
    }

    @Test
    fun `old number is marked only while the screen really shows it`() {
        val held = charge(silentEnergy(percentNow = 62f)) as ChargePageState.Level
        assertTrue(held.isEnergyStale && held.isRangeStale)
        // Заряд упал: энергия и запас посчитаны уже от свежего процента, старого числа в них нет.
        val counted = charge(silentEnergy(percentNow = 50f)) as ChargePageState.Level
        assertFalse(counted.isEnergyStale || counted.isRangeStale)
    }

    private fun charging(percent: Float, target: Int? = 80, minutes: Int? = 20): ChargePageState.Charging {
        val state = vehicle(VehicleScenario.CHARGING)
        val battery = state.battery as Reading.Value
        val charging = state.charging as Reading.Value
        return charge(
            state.copy(
                battery = battery.copy(value = battery.value.copy(socPercent = percent)),
                charging = charging.copy(value = charging.value.copy(targetPercent = target, minutesToTarget = minutes)),
            ),
        ) as ChargePageState.Charging
    }

    @Test
    fun `passed goal gives way to a hundred percent`() {
        val state = charging(percent = 86f)
        assertEquals(100, state.goal?.percent)
        // Минуты машины относятся к её цели, которая уже позади.
        assertNotEquals(20, state.goal?.minutes)
        assertNull(state.minutesTo100)
        // 79,6 % на экране уже 80.
        assertEquals(100, charging(percent = 79.6f).goal?.percent)
    }

    @Test
    fun `hundred percent as the goal of the car keeps its minutes`() {
        val state = charging(percent = 62f, target = 100, minutes = 50)
        assertEquals(ChargeGoal(100, 50), state.goal)
        assertNull(state.minutesTo100)
    }

    @Test
    fun `full battery has no goal`() {
        assertNull(charging(percent = 100f).goal)
        assertNull(charging(percent = 99.7f).goal)
    }

    @Test
    fun `less than a minute is one minute`() {
        assertEquals(1, charging(percent = 79f, minutes = 0).goal?.minutes)
        assertTrue(charging(percent = 99f).goal!!.minutes!! >= 1)
    }

    private fun station(id: String, free: Int, total: Int = 2, offline: Boolean = false, km: Float = 1f) = StationItem(
        StationStatus(
            id = id,
            operator = "mock",
            customName = null,
            connectors = List(total) {
                val status = when {
                    offline -> ConnectorStatus.OFFLINE
                    it < free -> ConnectorStatus.FREE
                    else -> ConnectorStatus.BUSY
                }
                Connector(ConnectorType.GBT_DC, 60f, status)
            },
            lastUpdated = now,
        ),
        distanceKm = km,
        driveMinutes = 1,
    )

    // --- Заряд ---

    @Test
    fun `charging replaces the charge page`() {
        val state = charge(vehicle(VehicleScenario.CHARGING)) as ChargePageState.Charging
        assertEquals(ChargeGoal(80, 20), state.goal)
        assertTrue(state.minutesTo100!! > state.goal!!.minutes!!)
    }

    @Test
    fun `stale data keeps numbers but drops the advice and the route`() {
        val state = charge(vehicle(VehicleScenario.STALE)) as ChargePageState.Level
        assertTrue(state.isStale)
        assertEquals(10, state.ageMinutes)
        assertEquals(62, state.percent)
        assertEquals(ChargeAdvice.None, state.advice)
    }

    @Test
    fun `route is offered only to a station with fresh data`() {
        val items = listOf(station("busy", free = 0), station("free", free = 1))
        val fresh = charge(vehicle(VehicleScenario.NORMAL), StationsState(items)) as ChargePageState.Level
        assertEquals("free", fresh.nearestFree?.status?.id)
        val offline = StationsState(items, hasError = true)
        assertNull((charge(vehicle(VehicleScenario.NORMAL), offline) as ChargePageState.Level).nearestFree)
    }

    @Test
    fun `missing battery says whether it can be fixed`() {
        assertEquals(ChargePageState.Missing(isLoading = true, canConnect = false), charge(VehicleState()))
        val noAccess = VehicleState.unavailable(Reading.Reason.NO_ACCESS)
        assertEquals(ChargePageState.Missing(isLoading = false, canConnect = true), charge(noAccess))
    }

    @Test
    fun `charge day is named by distance in time`() {
        fun day(days: Int) = ChargeAdvice.OnDay(today.plusDays(days.toLong()), days).day()
        assertEquals(ChargeDay.Tomorrow, day(1))
        assertEquals(ChargeDay.Weekday(today.plusDays(3)), day(3))
        assertEquals(ChargeDay.OnDate(today.plusDays(14)), day(14))
        assertEquals(ChargeDay.Today, ChargeAdvice.Today.day())
        assertNull(ChargeAdvice.None.day())
    }

    // --- Станции ---

    @Test
    fun `stations are free first, then busy, then offline`() {
        val state = stationsPageState(
            StationsState(
                listOf(
                    station("offline", 0, offline = true, km = 1f),
                    station("busy", 0, km = 2f),
                    station("near", 1, km = 3f),
                    station("far", 2, km = 4f),
                ),
            ),
            RadioState.ON,
        )
        assertEquals("near", state.featured?.status?.id)
        assertEquals(listOf("far", "busy", "offline"), state.others.map { it.status.id })
    }

    @Test
    fun `offline list does not promise a free station`() {
        val items = listOf(station("free", 2))
        val state = stationsPageState(StationsState(items, updatedAt = now, hasError = true), RadioState.OFF)
        assertNull(state.featured)
        assertEquals(now, state.outdatedSince)
        assertTrue(state.canEnableWifi)
        assertFalse(stationsPageState(StationsState(items, hasError = true), RadioState.ON).canEnableWifi)
    }

    @Test
    fun `empty list differs from the first load`() {
        assertTrue(stationsPageState(StationsState(), RadioState.ON).isLoading)
        assertTrue(stationsPageState(StationsState(emptyList()), RadioState.ON).isEmpty)
    }

    // --- Машина ---

    private val allAllowed = VehicleCommandId.entries.associateWith { CommandAvailability.ALLOWED }

    private fun page(
        vehicle: VehicleState,
        tab: VehicleTab? = null,
        availability: Map<VehicleCommandId, CommandAvailability> = allAllowed,
        settings: LauncherSettings = allTabs,
    ) = vehiclePageState(settings, vehicle, availability, tab, now)

    private val allTabs =
        settings.copy(vehiclePage = VehiclePageSettings(VehicleTab.entries.map { Toggleable(it, true) }))

    @Test
    fun `disabled tab falls back to the first one`() {
        val state = page(vehicle(VehicleScenario.NORMAL), VehicleTab.ACTIONS, settings = settings)
        assertEquals(listOf(VehicleTab.SUMMARY, VehicleTab.TRIP), state.tabs)
        assertEquals(VehicleTab.SUMMARY, state.selected)
    }

    @Test
    fun `summary marks only deviations`() {
        fun summary(scenario: VehicleScenario) =
            (page(vehicle(scenario)).content as VehiclePageState.Content.Summary).summary
        assertEquals(CarPicture(), summary(VehicleScenario.NORMAL).car)
        val low = summary(VehicleScenario.LOW_TYRE)
        assertEquals(setOf(Wheel.REAR_RIGHT), low.car.warnedWheels)
        assertTrue(low.wheels.getValue(Wheel.REAR_RIGHT).isLow)
        assertEquals(2, summary(VehicleScenario.DOOR_OPEN).car.open.size)
    }

    @Test
    fun `low pressure limit comes from settings`() {
        val strict = allTabs.copy(vehicle = allTabs.vehicle.copy(
            car = allTabs.vehicle.car.edit(CarField.LOW_PRESSURE, 235f, PressureUnit.KPA)!!,
        ))
        val content = page(vehicle(VehicleScenario.NORMAL), settings = strict).content
        val wheels = (content as VehiclePageState.Content.Summary).summary.wheels
        assertEquals(setOf(Wheel.REAR_LEFT, Wheel.REAR_RIGHT), wheels.filterValues { it.isLow }.keys)
    }

    @Test
    fun `silent car shows one message instead of dashes`() {
        assertEquals(
            VehiclePageState.Content.NoData(isLoading = false),
            page(vehicle(VehicleScenario.NO_DATA)).content,
        )
        assertEquals(VehiclePageState.Content.NoData(isLoading = true), page(VehicleState()).content)
    }

    private fun actions(vehicle: VehicleState, availability: Map<VehicleCommandId, CommandAvailability> = allAllowed) =
        page(vehicle, VehicleTab.ACTIONS, availability).content as VehiclePageState.Content.Actions

    @Test
    fun `trunk is locked unless the car is certainly parked`() {
        val parked = vehicle(VehicleScenario.NORMAL)
        fun trunk(state: VehicleState) = actions(state).tiles.first { it.command == VehicleCommandId.TRUNK }
        assertFalse(trunk(parked).isLocked)
        val moving = parked.copy(drive = Reading.Value(Drive(Gear.D, 30f, PowerState.ON), now))
        assertTrue(trunk(moving).isLocked)
        assertTrue(trunk(parked.copy(drive = Reading.Unavailable(Reading.Reason.NO_DATA))).isLocked)
        assertFalse(actions(moving).tiles.first { it.command == VehicleCommandId.WINDOWS }.isLocked)
    }

    @Test
    fun `unknown trunk position is never shown as open`() {
        val parked = vehicle(VehicleScenario.NORMAL)
        val silent = parked.copy(doors = Reading.Value(Doors(trunk = null, hoodOpen = null), now))
        fun trunk(state: VehicleState) = actions(state).tiles.first { it.command == VehicleCommandId.TRUNK }
        assertEquals(ActionTile(VehicleCommandId.TRUNK, isOn = false, isLocked = true), trunk(silent))
        // Датчика нет совсем: открыть можно, положение не показывается.
        val without = silent.copy(unsupported = setOf(VehicleSignal.TRUNK, VehicleSignal.HOOD))
        assertEquals(ActionTile(VehicleCommandId.TRUNK, isOn = false, isLocked = false), trunk(without))
        val summary = page(without).content as VehiclePageState.Content.Summary
        assertEquals(emptySet<Opening>(), summary.summary.car.open)
    }

    @Test
    fun `unverified and unsupported commands are hidden`() {
        val normal = vehicle(VehicleScenario.NORMAL)
        val none = actions(normal, VehicleCommandId.entries.associateWith { CommandAvailability.NOT_VERIFIED })
        assertTrue(none.tiles.isEmpty())
        assertFalse(none.showSeat)
        val noShade = actions(normal.copy(unsupported = setOf(VehicleSignal.SUNSHADE)))
        assertFalse(noShade.tiles.any { it.command == VehicleCommandId.SUNSHADE })
    }

    @Test
    fun `technical tab hides missing sensors and keeps unknown values`() {
        val state = vehicle(VehicleScenario.NORMAL).copy(
            unsupported = setOf(VehicleSignal.MOTOR_TEMPERATURE),
            technical = Reading.Unavailable(Reading.Reason.NO_DATA),
        )
        val tech = (page(state, VehicleTab.TECHNICAL).content as VehiclePageState.Content.Technical).tech
        assertFalse(tech.items.any { it.kind == TechItem.Kind.MOTOR })
        assertNull(tech.items.first { it.kind == TechItem.Kind.HEALTH }.value)
    }

    @Test
    fun `pressure units`() {
        assertEquals("2,4", pressureText(240, PressureUnit.BAR))
        assertEquals("240", pressureText(240, PressureUnit.KPA))
        assertEquals("35", pressureText(240, PressureUnit.PSI))
    }

    @Test
    fun `plug dots keep the share of free places`() {
        assertEquals(2 to 4, plugDots(2, 4))
        assertEquals(6 to 6, plugDots(6, 6))
        assertEquals(3 to 6, plugDots(10, 24))
        // Место есть — хотя бы один залит. Занято хоть одно — залиты не все.
        assertEquals(1 to 6, plugDots(1, 24))
        assertEquals(5 to 6, plugDots(23, 24))
        assertEquals(6 to 6, plugDots(24, 24))
        assertEquals(0 to 6, plugDots(0, 24))
    }
}
