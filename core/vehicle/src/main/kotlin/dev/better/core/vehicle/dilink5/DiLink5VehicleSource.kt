package dev.better.core.vehicle.dilink5

import dev.better.core.shell.ShellCommandExecutor
import dev.better.core.vehicle.command.VehicleCommand
import dev.better.core.vehicle.model.Reading
import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.source.VehicleDataSource
import dev.better.core.vehicle.source.WriteResult
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** Данные машины на DiLink 5.0. На автомобиле не проверено. */
class DiLink5VehicleSource internal constructor(
    private val link: CarLink,
    private val log: DrivingLogStore,
    private val clock: Clock,
) : VehicleDataSource {

    constructor(shell: ShellCommandExecutor, log: DrivingLogStore, clock: Clock) : this(HelperCarLink(shell), log, clock)

    override val readings: Flow<VehicleState> = flow {
        var driving = log.load()
        var savedAt = Instant.MIN
        var previous: Instant? = null

        SignalPoller(link, clock).results().collect { result ->
            if (result is PollResult.Failed) {
                emit(VehicleState.unavailable(result.reason.toReading()))
                return@collect
            }
            val snapshot = (result as PollResult.Data).snapshot
            val now = clock.instant()
            val assembler = StateAssembler(snapshot, now)

            charging = nextCharging(charging, assembler, snapshot, now)
            val updated = record(driving, snapshot, previous, now)
                .let { if (Signal.RANGE_KM in snapshot.samples) it.copy(hasClusterRange = true) else it }
            previous = now
            if (updated != driving && Duration.between(savedAt, now) >= SAVE_EVERY) {
                log.save(updated)
                savedAt = now
            }
            driving = updated
            emit(assembler.assemble(charging, driving.stats(now.atZone(clock.zone).toLocalDate()), driving.hasRangeHistory))
        }
    }

    private fun nextCharging(
        current: ChargingLog?,
        assembler: StateAssembler,
        snapshot: Snapshot,
        now: Instant,
    ): ChargingLog? {
        if (!assembler.isCharging()) return null
        val log = current ?: ChargingLog.start(now, snapshot.samples[Signal.REMAIN_KWH]?.value)
        val power = (assembler.powerKw as? Reading.Value)?.value ?: return log
        return log.record(now, (-power).toDouble().coerceAtLeast(0.0))
    }

    private fun record(log: DrivingLog, snapshot: Snapshot, previous: Instant?, now: Instant): DrivingLog {
        val km = snapshot.samples[Signal.ODOMETER] ?: return log
        val kwh = snapshot.samples[Signal.TOTAL_KWH] ?: return log
        val speed = snapshot.samples[Signal.SPEED]?.value ?: 0.0
        // Большой промежуток — это сон или выключенный экран, а не поездка.
        val elapsed = previous?.let { Duration.between(it, now) }?.takeIf { it < SAVE_EVERY } ?: Duration.ZERO
        if (speed > MOVING_KMH) drivingMs += elapsed.toMillis()
        // Счётчики читаются реже скорости: одно и то же показание дважды не записывается.
        if (km.at == countedAt) return log
        countedAt = km.at
        val seconds = drivingMs / 1000
        drivingMs %= 1000
        return log.record(km.value, kwh.value, now.atZone(clock.zone).toLocalDate(), seconds)
    }

    /** Живёт дольше одного чтения: пока идёт зарядка, лаунчер могут скрыть и показать снова. */
    private var charging: ChargingLog? = null

    /** Время в движении, ещё не попавшее в журнал. */
    private var drivingMs = 0L
    private var countedAt: Instant? = null

    override suspend fun write(command: VehicleCommand): WriteResult {
        for (steps in WritePlans.of(command)) {
            when (run(steps)) {
                WriteAnswer.ACCEPTED -> return WriteResult.Sent
                // У прошивки нет этих адресов: пробуем запасной канал.
                WriteAnswer.NO_ADDRESS -> continue
                WriteAnswer.REFUSED -> return WriteResult.Failed("Машина отклонила команду")
                WriteAnswer.NO_CHANNEL -> return WriteResult.Failed("Нет связи с машиной")
            }
        }
        return WriteResult.Failed("Команды нет в прошивке этой машины")
    }

    private suspend fun run(steps: List<WriteStep>): WriteAnswer {
        steps.forEach { step ->
            delay(step.pauseBeforeMs)
            val answer = link.write(step.action, step.value)
            if (answer != WriteAnswer.ACCEPTED) return answer
        }
        return WriteAnswer.ACCEPTED
    }

    private fun PollResult.Reason.toReading() = when (this) {
        PollResult.Reason.NO_CHANNEL -> Reading.Reason.NO_ACCESS
        PollResult.Reason.NO_SERVICE -> Reading.Reason.NO_DATA
    }

    private companion object {
        val SAVE_EVERY: Duration = Duration.ofSeconds(30)
        const val MOVING_KMH = 1.0
    }
}
