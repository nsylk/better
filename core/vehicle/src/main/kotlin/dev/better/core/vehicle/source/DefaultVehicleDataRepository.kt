package dev.better.core.vehicle.source

import dev.better.core.vehicle.CommandCheck
import dev.better.core.vehicle.VehicleDataRepository
import dev.better.core.vehicle.VehicleSource
import dev.better.core.vehicle.command.CommandAvailability
import dev.better.core.vehicle.command.CommandResult
import dev.better.core.vehicle.command.VehicleCommand
import dev.better.core.vehicle.command.VehicleCommandId
import dev.better.core.vehicle.command.WriteGate
import dev.better.core.vehicle.command.WritePolicy
import dev.better.core.vehicle.model.Reading
import dev.better.core.vehicle.model.VehicleState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.time.Clock

/** Настройки записи в машину. По умолчанию запись выключена, проверенных команд нет. */
data class WriteSettings(
    val enabled: Boolean = false,
    val checks: Map<VehicleCommandId, CommandCheck> = emptyMap(),
) {
    internal fun toPolicy() = WritePolicy(enabled, checks.filterValues { it == CommandCheck.WORKED }.keys)
}

/**
 * Переключает источники, отмечает устаревшие показания и проводит запись через [WriteGate].
 *
 * [selectedSource] и [persistSource] связывают репозиторий с настройками: выбор источника хранится там.
 */
class DefaultVehicleDataRepository(
    scope: CoroutineScope,
    selectedSource: Flow<VehicleSource>,
    private val persistSource: suspend (VehicleSource) -> Unit,
    private val sources: Map<VehicleSource, VehicleDataSource>,
    private val clock: Clock,
    private val writeSettings: Flow<WriteSettings>,
    private val persistCheck: suspend (VehicleCommandId, CommandCheck) -> Unit,
    private val staleness: StalenessPolicy = StalenessPolicy.DEFAULT,
    initialSource: VehicleSource = VehicleSource.MOCK,
) : VehicleDataRepository {

    override val source: StateFlow<VehicleSource> =
        selectedSource.stateIn(scope, SharingStarted.Eagerly, initialSource)

    /** Проверки на Mock живут до конца процесса и не попадают в настройки. */
    private val mockChecks = MutableStateFlow<Map<VehicleCommandId, CommandCheck>>(emptyMap())

    override val commandChecks: StateFlow<Map<VehicleCommandId, CommandCheck>> =
        combine(source, writeSettings, mockChecks) { source, saved, mock ->
            completed(if (source == VehicleSource.MOCK) mock else saved.checks)
        }.stateIn(scope, SharingStarted.Eagerly, NOTHING_TESTED)

    private val effectivePolicy: StateFlow<WritePolicy> = combine(source, writeSettings) { source, saved ->
        if (source == VehicleSource.MOCK) WritePolicy.MOCK else saved.toPolicy()
    }.stateIn(scope, SharingStarted.Eagerly, WritePolicy())

    override val commandAvailability: StateFlow<Map<VehicleCommandId, CommandAvailability>> =
        effectivePolicy.map(::availabilityFor)
            .stateIn(scope, SharingStarted.Eagerly, NOTHING_ALLOWED)

    @OptIn(ExperimentalCoroutinesApi::class)
    override val state: StateFlow<VehicleState> = source
        .flatMapLatest { selected -> observe(selected) }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(STOP_READING_AFTER_MS), VehicleState())

    private fun observe(selected: VehicleSource): Flow<VehicleState> = flow {
        // Значения прежнего источника не должны остаться на экране под чужим бейджем.
        emit(VehicleState())
        val active = sources[selected] ?: UnavailableVehicleSource(Reading.Reason.NO_ACCESS)
        val readings = active.readings.catch { emit(VehicleState.unavailable(Reading.Reason.NO_ACCESS)) }
        emitAll(combine(readings, ticker()) { state, _ -> state.withStaleness(clock.instant(), staleness) })
    }

    override suspend fun setSource(source: VehicleSource) = persistSource(source)

    override suspend fun send(command: VehicleCommand): CommandResult {
        WriteGate.check(command, currentState(), effectivePolicy.value)?.let { return CommandResult.Rejected(it) }
        return write(command)
    }

    override suspend fun tryCommand(command: VehicleCommand): CommandResult = trial.withLock {
        WriteGate.checkTrial(currentState(), effectivePolicy.value)?.let { return CommandResult.Rejected(it) }
        write(command)
    }

    override suspend fun recordCheck(id: VehicleCommandId, result: CommandCheck) {
        if (source.value == VehicleSource.MOCK) mockChecks.update { it + (id to result) } else persistCheck(id, result)
    }

    /** Подписка поднимает чтение, если экран в этот момент скрыт. */
    private suspend fun currentState(): VehicleState =
        withTimeoutOrNull(CONFIRM_TIMEOUT_MS) { state.first { it != VehicleState() } } ?: state.value

    private suspend fun write(command: VehicleCommand): CommandResult {
        val target = sources[source.value] ?: return CommandResult.Failed("Источник данных машины недоступен")
        when (val written = target.write(command)) {
            is WriteResult.Failed -> return CommandResult.Failed(written.message)
            WriteResult.Sent -> Unit
        }
        val confirmed = withTimeoutOrNull(CONFIRM_TIMEOUT_MS) { state.first(command::isReflectedIn) }
        return if (confirmed != null) CommandResult.Confirmed else CommandResult.NotConfirmed
    }

    private fun ticker(): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(TICK_MS)
        }
    }

    /** Одна проба за раз: иначе непонятно, на какую команду ответила машина. */
    private val trial = Mutex()

    companion object {
        /** Пока настройки записи не применены, ничего не разрешено и не проверено. */
        val NOTHING_ALLOWED: Map<VehicleCommandId, CommandAvailability> get() = availabilityFor(WritePolicy())
        val NOTHING_TESTED: Map<VehicleCommandId, CommandCheck> get() = completed(emptyMap())

        private fun completed(checks: Map<VehicleCommandId, CommandCheck>) =
            VehicleCommandId.entries.associateWith { checks[it] ?: CommandCheck.NOT_TESTED }

        private fun availabilityFor(policy: WritePolicy) =
            VehicleCommandId.entries.associateWith { WriteGate.availability(it, policy) }

        const val CONFIRM_TIMEOUT_MS = 2_500L
        private const val STOP_READING_AFTER_MS = 5_000L
        private const val TICK_MS = 1_000L
    }
}
