package dev.better.core.vehicle

import dev.better.core.vehicle.command.CommandAvailability
import dev.better.core.vehicle.command.CommandResult
import dev.better.core.vehicle.command.RejectReason
import dev.better.core.vehicle.command.VehicleCommand
import dev.better.core.vehicle.command.VehicleCommandId
import dev.better.core.vehicle.mock.MockVehicleSource
import dev.better.core.vehicle.mock.MockVehicleStates
import dev.better.core.vehicle.mock.VehicleScenario
import dev.better.core.vehicle.model.ChargingStatus
import dev.better.core.vehicle.model.Gear
import dev.better.core.vehicle.model.Opening
import dev.better.core.vehicle.model.Reading
import dev.better.core.vehicle.model.VehicleAlert
import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.model.Wheel
import dev.better.core.vehicle.model.alerts
import dev.better.core.vehicle.model.freshOrNull
import dev.better.core.vehicle.model.valueOrNull
import dev.better.core.vehicle.source.DefaultVehicleDataRepository
import dev.better.core.vehicle.source.VehicleDataSource
import dev.better.core.vehicle.source.WriteResult
import dev.better.core.vehicle.source.WriteSettings
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class VehicleRepositoryTest {

    private val start = Instant.parse("2026-12-29T10:00:00Z")

    private inner class TestClock(private val scope: TestScope) : Clock() {
        override fun getZone(): ZoneId = ZoneOffset.UTC
        override fun withZone(zone: ZoneId): Clock = this
        override fun instant(): Instant = start.plusMillis(scope.currentTime)
    }

    private val scenario = MutableStateFlow(VehicleScenario.NORMAL)
    private val selected = MutableStateFlow(VehicleSource.MOCK)
    private val writes = MutableStateFlow(WriteSettings())
    private val allWorked = VehicleCommandId.entries.associateWith { CommandCheck.WORKED }

    private fun TestScope.repository(real: VehicleDataSource? = null): DefaultVehicleDataRepository {
        val clock = TestClock(this)
        return DefaultVehicleDataRepository(
            scope = backgroundScope,
            selectedSource = selected,
            persistSource = { selected.value = it },
            sources = buildMap {
                put(VehicleSource.MOCK, MockVehicleSource(scenario, clock, externalChangeEveryMs = 0))
                real?.let { put(VehicleSource.DILINK5, it) }
            },
            clock = clock,
            writeSettings = writes,
            persistCheck = { id, result -> writes.update { it.copy(checks = it.checks + (id to result)) } },
        )
    }

    private fun TestScope.watch(repository: VehicleDataRepository) {
        repository.state.launchIn(backgroundScope)
        runCurrent()
    }

    @Test
    fun `every scenario reaches the state`() = runTest {
        val repository = repository()
        watch(repository)
        assertEquals(62f, repository.state.value.battery.valueOrNull()?.socPercent)
        assertTrue(repository.state.value.alerts().isEmpty())

        scenario.value = VehicleScenario.CHARGING
        runCurrent()
        assertEquals(47f, repository.state.value.charging.valueOrNull()?.powerKw)

        scenario.value = VehicleScenario.LOW_BATTERY
        runCurrent()
        assertEquals(listOf(VehicleAlert.LowBattery(14f)), repository.state.value.alerts())

        scenario.value = VehicleScenario.DOOR_OPEN
        runCurrent()
        assertEquals(
            listOf(VehicleAlert.OpenDoors(setOf(Opening.FRONT_LEFT, Opening.TRUNK))),
            repository.state.value.alerts(),
        )

        scenario.value = VehicleScenario.LOW_TYRE
        runCurrent()
        assertEquals(
            listOf(VehicleAlert.LowTyrePressure(Wheel.REAR_RIGHT, 180)),
            repository.state.value.alerts(),
        )

        scenario.value = VehicleScenario.NO_DATA
        runCurrent()
        assertEquals(VehicleState.unavailable(Reading.Reason.NO_DATA), repository.state.value)

        scenario.value = VehicleScenario.STALE
        runCurrent()
        assertTrue((repository.state.value.battery as Reading.Value).isStale)
        assertNull(repository.state.value.battery.freshOrNull())
        assertTrue(repository.state.value.alerts().isEmpty())
    }

    @Test
    fun `readings go stale when the source falls silent`() = runTest {
        val clock = TestClock(this)
        val repository = repository(
            object : VehicleDataSource {
                override val readings: Flow<VehicleState> = flow {
                    emit(MockVehicleStates.of(VehicleScenario.NORMAL, clock.instant(), ZoneOffset.UTC))
                }

                override suspend fun write(command: VehicleCommand) = WriteResult.Sent
            },
        )
        repository.setSource(VehicleSource.DILINK5)
        watch(repository)

        advanceTimeBy(4_500)
        assertEquals(22f, repository.state.value.climate.freshOrNull()?.driverTempC)

        advanceTimeBy(2_000)
        assertNull(repository.state.value.climate.freshOrNull())
        assertEquals(22f, repository.state.value.climate.valueOrNull()?.driverTempC)
        // Заряд, зарядка и давление меняются медленно и устаревают позже.
        assertEquals(62f, repository.state.value.battery.freshOrNull()?.socPercent)
        assertEquals(ChargingStatus.UNPLUGGED, repository.state.value.charging.freshOrNull()?.status)
        assertEquals(240, repository.state.value.tyres.freshOrNull()?.get(Wheel.FRONT_LEFT)?.pressureKpa)

        advanceTimeBy(Duration.ofMinutes(3).toMillis())
        assertNull(repository.state.value.battery.freshOrNull())
        assertEquals(240, repository.state.value.tyres.freshOrNull()?.get(Wheel.FRONT_LEFT)?.pressureKpa)
    }

    @Test
    fun `missing source shows no access instead of old values`() = runTest {
        val repository = repository()
        watch(repository)

        repository.setSource(VehicleSource.DILINK5)
        runCurrent()

        assertEquals(VehicleSource.DILINK5, repository.source.value)
        assertEquals(VehicleState.unavailable(Reading.Reason.NO_ACCESS), repository.state.value)
    }

    @Test
    fun `command is confirmed by the vehicle state`() = runTest {
        val repository = repository()
        watch(repository)

        assertEquals(CommandResult.Confirmed, repository.send(VehicleCommand.SetSteeringHeat(true)))
        assertEquals(true, repository.state.value.climate.valueOrNull()?.steeringHeat)
    }

    @Test
    fun `ignored command is reported as not confirmed`() = runTest {
        writes.value = WriteSettings(enabled = true, checks = allWorked)
        val repository = repository(DeafSource(TestClock(this)))
        repository.setSource(VehicleSource.DILINK5)
        watch(repository)

        val before = currentTime
        assertEquals(CommandResult.NotConfirmed, repository.send(VehicleCommand.SetSteeringHeat(true)))
        assertEquals(DefaultVehicleDataRepository.CONFIRM_TIMEOUT_MS, currentTime - before)
        assertEquals(false, repository.state.value.climate.valueOrNull()?.steeringHeat)
    }

    @Test
    fun `real vehicle is read only by default`() = runTest {
        val source = DeafSource(TestClock(this))
        val repository = repository(source)
        repository.setSource(VehicleSource.DILINK5)
        watch(repository)

        val command = VehicleCommand.SetSteeringHeat(true)
        assertEquals(CommandResult.Rejected(RejectReason.WRITES_DISABLED), repository.send(command))
        assertEquals(
            CommandAvailability.WRITES_DISABLED,
            repository.commandAvailability.value[VehicleCommandId.STEERING_HEAT],
        )

        writes.value = WriteSettings(enabled = true)
        runCurrent()
        assertEquals(CommandResult.Rejected(RejectReason.NOT_VERIFIED), repository.send(command))
        assertEquals(0, source.writes)
    }

    @Test
    fun `trunk needs a parked car`() = runTest {
        writes.value = WriteSettings(enabled = true, checks = allWorked)
        val source = DeafSource(TestClock(this), gear = Gear.D)
        val repository = repository(source)
        repository.setSource(VehicleSource.DILINK5)
        watch(repository)

        assertEquals(
            CommandResult.Rejected(RejectReason.NOT_PARKED),
            repository.send(VehicleCommand.SetTrunk(open = true)),
        )
        assertEquals(0, source.writes)
    }

    @Test
    fun `owner checks a command before it opens`() = runTest {
        writes.value = WriteSettings(enabled = true)
        val source = DeafSource(TestClock(this))
        val repository = repository(source)
        repository.setSource(VehicleSource.DILINK5)
        watch(repository)
        val command = VehicleCommand.SetSunshade(open = true)

        assertEquals(CommandCheck.NOT_TESTED, repository.commandChecks.value[VehicleCommandId.SUNSHADE])
        assertEquals(CommandResult.NotConfirmed, repository.tryCommand(command))
        assertEquals(1, source.writes)
        // Сама проба ничего не разрешает.
        assertEquals(CommandResult.Rejected(RejectReason.NOT_VERIFIED), repository.send(command))

        repository.recordCheck(VehicleCommandId.SUNSHADE, CommandCheck.FAILED)
        runCurrent()
        assertEquals(CommandResult.Rejected(RejectReason.NOT_VERIFIED), repository.send(command))

        repository.recordCheck(VehicleCommandId.SUNSHADE, CommandCheck.WORKED)
        runCurrent()
        assertEquals(CommandAvailability.ALLOWED, repository.commandAvailability.value[VehicleCommandId.SUNSHADE])
        assertEquals(CommandResult.NotConfirmed, repository.send(command))
        assertEquals(2, source.writes)
    }

    @Test
    fun `trial needs writes enabled and a parked car`() = runTest {
        val source = DeafSource(TestClock(this), gear = Gear.D)
        val repository = repository(source)
        repository.setSource(VehicleSource.DILINK5)
        watch(repository)
        val command = VehicleCommand.SetSteeringHeat(true)

        assertEquals(CommandResult.Rejected(RejectReason.WRITES_DISABLED), repository.tryCommand(command))
        writes.value = WriteSettings(enabled = true)
        runCurrent()
        assertEquals(CommandResult.Rejected(RejectReason.NOT_PARKED), repository.tryCommand(command))
        assertEquals(0, source.writes)
    }

    @Test
    fun `check on mock never opens the real car`() = runTest {
        val repository = repository(DeafSource(TestClock(this)))
        watch(repository)
        repository.recordCheck(VehicleCommandId.TRUNK, CommandCheck.WORKED)
        runCurrent()
        assertEquals(CommandCheck.WORKED, repository.commandChecks.value[VehicleCommandId.TRUNK])

        repository.setSource(VehicleSource.DILINK5)
        runCurrent()
        assertEquals(CommandCheck.NOT_TESTED, repository.commandChecks.value[VehicleCommandId.TRUNK])
        assertTrue(writes.value.checks.isEmpty())
    }

    /** Принимает команды и ничего не меняет. */
    private class DeafSource(private val clock: Clock, private val gear: Gear = Gear.P) : VehicleDataSource {
        var writes = 0
            private set

        override val readings: Flow<VehicleState> = flow {
            while (true) {
                val state = MockVehicleStates.of(VehicleScenario.NORMAL, clock.instant(), ZoneOffset.UTC)
                val drive = state.drive as Reading.Value
                emit(state.copy(drive = drive.copy(value = drive.value.copy(gear = gear))))
                kotlinx.coroutines.delay(1_000)
            }
        }

        override suspend fun write(command: VehicleCommand): WriteResult {
            writes++
            return WriteResult.Sent
        }
    }
}
