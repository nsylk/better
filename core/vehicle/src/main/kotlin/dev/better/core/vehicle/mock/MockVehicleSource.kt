package dev.better.core.vehicle.mock

import dev.better.core.vehicle.command.Seat
import dev.better.core.vehicle.command.VehicleCommand
import dev.better.core.vehicle.command.WindowsPosition
import dev.better.core.vehicle.model.Climate
import dev.better.core.vehicle.model.Doors
import dev.better.core.vehicle.model.Reading
import dev.better.core.vehicle.model.TrunkState
import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.model.Windows
import dev.better.core.vehicle.source.VehicleDataSource
import dev.better.core.vehicle.source.WriteResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.update
import java.time.Clock

/**
 * Машина-заглушка. Раз в секунду отдаёт показания выбранного сценария, исполняет команды с задержкой
 * и сама меняет рециркуляцию, как это делают штатная шторка и голос.
 */
class MockVehicleSource(
    private val scenario: Flow<VehicleScenario>,
    private val clock: Clock,
    private val commandLatencyMs: Long = 600,
    /** 0 выключает внешние изменения. */
    private val externalChangeEveryMs: Long = 30_000,
) : VehicleDataSource {

    /** Изменения поверх сценария: команды и внешние действия. Сбрасываются при смене сценария. */
    private data class Overrides(
        val climate: (Climate) -> Climate = { it },
        val doors: (Doors) -> Doors = { it },
        val windows: (Windows) -> Windows = { it },
    )

    private val overrides = MutableStateFlow(Overrides())

    @OptIn(ExperimentalCoroutinesApi::class)
    override val readings: Flow<VehicleState> = scenario.flatMapLatest { selected ->
        overrides.value = Overrides()
        if (selected == VehicleScenario.STALE) {
            // Одно старое показание, дальше тишина: так выглядит оборванный канал.
            flow { emit(MockVehicleStates.of(selected, clock.instant(), clock.zone)) }
        } else {
            combine(ticks(), overrides) { _, changes ->
                MockVehicleStates.of(selected, clock.instant(), clock.zone).with(changes)
            }
        }
    }

    override suspend fun write(command: VehicleCommand): WriteResult {
        delay(commandLatencyMs)
        overrides.update { it.apply(command) }
        return WriteResult.Sent
    }

    private fun ticks(): Flow<Unit> = flow {
        var elapsed = 0L
        while (true) {
            emit(Unit)
            delay(TICK_MS)
            elapsed += TICK_MS
            if (externalChangeEveryMs > 0 && elapsed % externalChangeEveryMs == 0L) {
                overrides.update { it.toggleRecirculation() }
            }
        }
    }

    private fun Overrides.toggleRecirculation() = copy(
        climate = { source -> climate(source).let { it.copy(recirculation = it.recirculation != true) } },
    )

    private fun Overrides.apply(command: VehicleCommand): Overrides = when (command) {
        is VehicleCommand.SetTrunk -> copy(
            doors = { doors(it).copy(trunk = if (command.open) TrunkState.OPEN else TrunkState.CLOSED) },
        )
        is VehicleCommand.SetWindows -> copy(windows = { windows(it).moveTo(command.position) })
        is VehicleCommand.SetSunshade -> copy(
            windows = { windows(it).copy(sunshade = if (command.open) 100 else 0) },
        )
        is VehicleCommand.SetSteeringHeat -> copy(climate = { climate(it).copy(steeringHeat = command.on) })
        is VehicleCommand.SetSeatHeat -> copy(
            climate = {
                when (command.seat) {
                    Seat.DRIVER -> climate(it).copy(driverSeatHeat = command.level)
                    Seat.PASSENGER -> climate(it).copy(passengerSeatHeat = command.level)
                }
            },
        )
        is VehicleCommand.SetRecirculation -> copy(climate = { climate(it).copy(recirculation = command.on) })
        is VehicleCommand.SetFrontDefrost -> copy(climate = { climate(it).copy(frontDefrost = command.on) })
        is VehicleCommand.SetRearDefrost -> copy(climate = { climate(it).copy(rearDefrost = command.on) })
    }

    private fun Windows.moveTo(position: WindowsPosition) = copy(
        frontLeft = position.percent,
        frontRight = position.percent,
        rearLeft = position.percent,
        rearRight = position.percent,
    )

    private fun VehicleState.with(changes: Overrides) = copy(
        climate = climate.map(changes.climate),
        doors = doors.map(changes.doors),
        windows = windows.map(changes.windows),
    )

    private fun <T> Reading<T>.map(transform: (T) -> T): Reading<T> =
        if (this is Reading.Value) copy(value = transform(value)) else this

    private companion object {
        const val TICK_MS = 1_000L
    }
}
