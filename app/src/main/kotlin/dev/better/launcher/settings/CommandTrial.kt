package dev.better.launcher.settings

import dev.better.core.vehicle.CommandCheck
import dev.better.core.vehicle.VehicleDataRepository
import dev.better.core.vehicle.command.CommandResult
import dev.better.core.vehicle.command.VehicleCommand
import dev.better.core.vehicle.command.VehicleCommandId
import dev.better.core.vehicle.command.WindowsPosition
import dev.better.core.vehicle.model.TrunkState
import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.model.freshOrNull
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/** Команды, у которых есть плитка на вкладке «Действия». Остальные проверять незачем. */
val CHECKED_COMMANDS = listOf(
    VehicleCommandId.TRUNK,
    VehicleCommandId.WINDOWS,
    VehicleCommandId.SUNSHADE,
    VehicleCommandId.STEERING_HEAT,
    VehicleCommandId.DRIVER_SEAT_HEAT,
)

/** Проверка команд владельцем: одна за раз, ответ даёт человек, а не программа. */
class CommandTrial(private val vehicle: VehicleDataRepository, private val scope: CoroutineScope) {

    sealed interface Step {
        data object Idle : Step

        /** Команда отправлена, машина отвечает. */
        data class Sending(val id: VehicleCommandId) : Step

        /** «Сработало?» */
        data class Asking(val id: VehicleCommandId) : Step
    }

    private val _step = MutableStateFlow<Step>(Step.Idle)
    val step: StateFlow<Step> = _step.asStateFlow()

    fun start(id: VehicleCommandId) {
        if (_step.value != Step.Idle) return
        val command = trialCommand(id, vehicle.state.value) ?: return
        _step.value = Step.Sending(id)
        scope.launch {
            val result = try {
                vehicle.tryCommand(command)
            } catch (error: kotlinx.coroutines.CancellationException) {
                _step.value = Step.Idle
                throw error
            }
            // Команда не ушла — спрашивать не о чем. Отказ по условиям (не на стоянке) ничего не говорит о самой команде.
            _step.value = when (result) {
                CommandResult.Confirmed, CommandResult.NotConfirmed -> Step.Asking(id)
                is CommandResult.Rejected -> Step.Idle
                is CommandResult.Failed -> {
                    vehicle.recordCheck(id, CommandCheck.FAILED)
                    Step.Idle
                }
            }
        }
    }

    fun answer(worked: Boolean) {
        val id = (_step.value as? Step.Asking)?.id ?: return
        _step.value = Step.Idle
        scope.launch { vehicle.recordCheck(id, if (worked) CommandCheck.WORKED else CommandCheck.FAILED) }
    }
}

/** Проба меняет текущее состояние на противоположное, иначе снаружи ничего не видно. */
internal fun trialCommand(id: VehicleCommandId, state: VehicleState): VehicleCommand? = when (id) {
    VehicleCommandId.TRUNK -> VehicleCommand.SetTrunk(open = state.doors.freshOrNull()?.trunk != TrunkState.OPEN)
    VehicleCommandId.WINDOWS -> VehicleCommand.SetWindows(
        if (state.windows.freshOrNull()?.allClosed == false) WindowsPosition.CLOSED else WindowsPosition.VENT,
    )

    VehicleCommandId.SUNSHADE -> VehicleCommand.SetSunshade(open = (state.windows.freshOrNull()?.sunshade ?: 0) == 0)
    VehicleCommandId.STEERING_HEAT ->
        VehicleCommand.SetSteeringHeat(on = state.climate.freshOrNull()?.steeringHeat != true)

    VehicleCommandId.DRIVER_SEAT_HEAT ->
        VehicleCommand.SetSeatHeat(if ((state.climate.freshOrNull()?.driverSeatHeat ?: 0) > 0) 0 else 1)

    else -> null
}
