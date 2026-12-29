package dev.better.core.vehicle.dilink5

import dev.better.core.vehicle.command.Seat
import dev.better.core.vehicle.command.VehicleCommand
import dev.better.core.vehicle.command.WindowsPosition
import dev.better.core.vehicle.model.ChargingStatus
import dev.better.core.vehicle.model.DayNight
import dev.better.core.vehicle.model.Gear
import dev.better.core.vehicle.model.Opening
import dev.better.core.vehicle.model.PowerState
import dev.better.core.vehicle.model.Reading
import dev.better.core.vehicle.model.TrunkState
import dev.better.core.vehicle.model.VehicleSignal
import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.model.Wheel
import dev.better.core.vehicle.model.valueOrNull
import dev.better.core.vehicle.source.WriteResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class DiLink5SourceTest {

    private val start = Instant.parse("2026-12-29T10:00:00Z")
    private val recording = checkNotNull(javaClass.getResource("/dilink5/parked-and-charging.rec")).readText()

    private class MemoryLog(var saved: DrivingLog = DrivingLog()) : DrivingLogStore {
        override suspend fun load() = saved
        override suspend fun save(log: DrivingLog) {
            saved = log
        }
    }

    private val log = MemoryLog()
    private lateinit var link: ReplayCarLink
    private var state = VehicleState()

    private fun TestScope.source(): DiLink5VehicleSource {
        val scope = this
        link = ReplayCarLink(recording) { scope.currentTime / 1000 }
        val clock = object : Clock() {
            override fun getZone(): ZoneId = ZoneOffset.UTC
            override fun withZone(zone: ZoneId) = this
            override fun instant(): Instant = start.plusMillis(scope.currentTime)
        }
        return DiLink5VehicleSource(link, log, clock)
    }

    private fun TestScope.play(): DiLink5VehicleSource =
        source().also { source -> source.readings.onEach { state = it }.launchIn(backgroundScope) }

    @Test
    fun `parked car`() = runTest {
        play()
        advanceTimeBy(500)
        val battery = state.battery.valueOrNull()!!
        assertEquals(62f, battery.socPercent)
        assertEquals(248, battery.clusterRangeKm)
        assertEquals(44.2f, battery.energyKwh!!, 0.01f)
        val drive = state.drive.valueOrNull()!!
        assertEquals(Gear.P, drive.gear)
        assertEquals(PowerState.ON, drive.power)
        assertTrue(drive.isParked)
        assertEquals(ChargingStatus.UNPLUGGED, state.charging.valueOrNull()?.status)
        assertEquals(0.588f, state.powerKw.valueOrNull()!!, 0.001f)
        assertEquals(DayNight.NIGHT, state.dayNight.valueOrNull())
        assertEquals(-4f, state.outsideTempC.valueOrNull())

        val doors = state.doors.valueOrNull()!!
        assertTrue(doors.allClosed)
        assertEquals(true, doors.locked)
        assertEquals(7, state.windows.valueOrNull()?.rearRight)

        val climate = state.climate.valueOrNull()!!
        assertEquals(false, climate.recirculation)
        assertEquals(2, climate.driverSeatHeat)
        assertNull(climate.steeringHeat)

        val technical = state.technical.valueOrNull()!!
        assertEquals(12480, technical.odometerKm)
        assertEquals(21, technical.batteryMaxTempC)
        assertEquals(12, technical.cellSpreadMillivolts)
        assertEquals(24, technical.motorTempC)
    }

    @Test
    fun `corrupted tyre word is a dash and not a pressure`() = runTest {
        play()
        advanceTimeBy(500)
        val tyres = state.tyres.valueOrNull()!!
        assertEquals(240, tyres[Wheel.FRONT_LEFT].pressureKpa)
        assertNull(tyres[Wheel.REAR_RIGHT].pressureKpa)
        assertNull(tyres[Wheel.REAR_LEFT].temperatureC)
    }

    @Test
    fun `door and trunk follow the car within a second`() = runTest {
        play()
        advanceTimeBy(61_500)
        assertEquals(setOf(Opening.FRONT_LEFT, Opening.TRUNK), state.doors.valueOrNull()?.open)
        assertEquals(TrunkState.MOVING, state.doors.valueOrNull()?.trunk)
        advanceTimeBy(10_000)
        assertEquals(TrunkState.OPEN, state.doors.valueOrNull()?.trunk)
    }

    @Test
    fun `charging session`() = runTest {
        play()
        advanceTimeBy(121_500)
        val begun = state.charging.valueOrNull()!!
        assertEquals(ChargingStatus.DC, begun.status)
        assertEquals(47.04f, begun.powerKw!!, 0.01f)
        assertEquals(PowerState.CHARGING, state.drive.valueOrNull()?.power)

        advanceTimeBy(70_000)
        val later = state.charging.valueOrNull()!!
        assertEquals(1.2f, later.addedKwh!!, 0.01f)
        assertTrue(later.powerSeriesKw.size in 6..12)
        assertEquals(47f, later.powerSeriesKw.last(), 0.1f)

        advanceTimeBy(60_000)
        assertEquals(ChargingStatus.UNPLUGGED, state.charging.valueOrNull()?.status)
        assertNull(state.charging.valueOrNull()?.addedKwh)
    }

    @Test
    fun `charging progress survives a hidden launcher`() = runTest {
        val source = source()
        val first = source.readings.onEach { state = it }.launchIn(backgroundScope)
        advanceTimeBy(150_500)
        val before = state.charging.valueOrNull()!!.powerSeriesKw.size
        first.cancel()
        advanceTimeBy(20_000)
        source.readings.onEach { state = it }.launchIn(backgroundScope)
        advanceTimeBy(1_500)
        assertTrue(before >= 3)
        assertEquals(before + 1, state.charging.valueOrNull()!!.powerSeriesKw.size)
    }

    @Test
    fun `signals the car does not have are named once it is awake`() = runTest {
        play()
        advanceTimeBy(500)
        // Сразу после включения молчание ещё ничего не значит.
        assertTrue(state.supports(VehicleSignal.PASSENGER_SEAT_HEAT))
        assertTrue(!state.supports(VehicleSignal.REAR_DEFROST))
        advanceTimeBy(10_000)
        assertTrue(!state.supports(VehicleSignal.PASSENGER_SEAT_HEAT))
        assertTrue(state.supports(VehicleSignal.DRIVER_SEAT_HEAT))
    }

    @Test
    fun `short break keeps values and a long one asks for access`() = runTest {
        play()
        advanceTimeBy(5_500)
        link.isConnected = false
        advanceTimeBy(8_000)
        assertEquals(62f, state.battery.valueOrNull()?.socPercent)
        advanceTimeBy(5_000)
        assertEquals(VehicleState.unavailable(Reading.Reason.NO_ACCESS), state)

        link.isConnected = true
        advanceTimeBy(6_000)
        assertEquals(62f, state.battery.valueOrNull()?.socPercent)
    }

    @Test
    fun `device without the car service says there is no data`() = runTest {
        val source = source()
        link.hasService = false
        source.readings.onEach { state = it }.launchIn(backgroundScope)
        advanceTimeBy(500)
        assertEquals(VehicleState.unavailable(Reading.Reason.NO_DATA), state)
    }

    @Test
    fun `windows are released after the move`() = runTest {
        val source = source()
        assertEquals(WriteResult.Sent, source.write(VehicleCommand.SetWindows(WindowsPosition.VENT)))
        assertEquals(List(4) { 10 } + List(4) { WINDOW_RESET }, link.written.map { it.second })
        assertEquals(2_400L, currentTime)
    }

    @Test
    fun `spare channel is used when the firmware lacks the main one`() = runTest {
        val source = source()
        link.writeAnswer = { action, _ ->
            if (action.symbol.startsWith("Ac.")) WriteAnswer.NO_ADDRESS else WriteAnswer.ACCEPTED
        }
        assertEquals(WriteResult.Sent, source.write(VehicleCommand.SetSeatHeat(2, Seat.PASSENGER)))
        assertEquals(listOf(WriteAction.PASSENGER_SEAT_SPARE to 3), link.written)

        link.writeAnswer = { _, _ -> WriteAnswer.NO_ADDRESS }
        assertTrue(source.write(VehicleCommand.SetTrunk(true)) is WriteResult.Failed)
        link.writeAnswer = { _, _ -> WriteAnswer.REFUSED }
        assertTrue(source.write(VehicleCommand.SetTrunk(true)) is WriteResult.Failed)
    }

    @Test
    fun `every command stays inside the helper allowlist`() {
        val commands = listOf(true, false).flatMap {
            listOf(
                VehicleCommand.SetTrunk(it), VehicleCommand.SetSunshade(it), VehicleCommand.SetSteeringHeat(it),
                VehicleCommand.SetRecirculation(it), VehicleCommand.SetFrontDefrost(it), VehicleCommand.SetRearDefrost(it),
            )
        } + WindowsPosition.entries.map(VehicleCommand::SetWindows) +
            Seat.entries.flatMap { seat -> (0..2).map { VehicleCommand.SetSeatHeat(it, seat) } }
        commands.forEach { command ->
            WritePlans.of(command).flatten().forEach { assertTrue("$command $it", it.action.allows(it.value)) }
        }
        // Среди записей нет замков, света, зарядки и передачи.
        assertEquals(setOf(1000, 1001, 1023), WriteAction.entries.map { it.device }.toSet())
        assertTrue(WriteAction.entries.none { "LOCK" in it.symbol || "FOUR_DOOR" in it.symbol })
        assertTrue(!WriteAction.TRUNK.allows(2) && !WriteAction.WINDOW_FL.allows(100))
    }
}
