package dev.better.core.vehicle.command

import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.model.freshOrNull

/** Доступность команды. Плитка на вкладке «Действия» показывается только для [ALLOWED]. */
enum class CommandAvailability {
    ALLOWED,

    /** Запись в машину выключена в настройках. Это значение по умолчанию. */
    WRITES_DISABLED,

    /** Команда ещё не проверена вручную на стоящем автомобиле. */
    NOT_VERIFIED,
}

/**
 * Правила записи. По умолчанию запрещено всё: нужны и общий выключатель,
 * и отметка о ручной проверке каждой команды.
 */
data class WritePolicy(
    val writesEnabled: Boolean = false,
    val verified: Set<VehicleCommandId> = emptySet(),
) {
    companion object {
        /** Mock ничего не пишет в машину, поэтому открыты все команды. */
        val MOCK = WritePolicy(writesEnabled = true, verified = VehicleCommandId.entries.toSet())
    }
}

object WriteGate {

    fun availability(id: VehicleCommandId, policy: WritePolicy): CommandAvailability = when {
        !policy.writesEnabled -> CommandAvailability.WRITES_DISABLED
        id !in policy.verified -> CommandAvailability.NOT_VERIFIED
        else -> CommandAvailability.ALLOWED
    }

    /** `null` означает, что команду можно отправлять. */
    fun check(command: VehicleCommand, state: VehicleState, policy: WritePolicy): RejectReason? =
        when (availability(command.id, policy)) {
            CommandAvailability.WRITES_DISABLED -> RejectReason.WRITES_DISABLED
            CommandAvailability.NOT_VERIFIED -> RejectReason.NOT_VERIFIED
            CommandAvailability.ALLOWED ->
                if (command.id.requiresParked && !isParked(state)) RejectReason.NOT_PARKED else null
        }

    /** Пробная отправка: отметка о проверке не нужна, зато стоянка обязательна для любой команды. */
    fun checkTrial(state: VehicleState, policy: WritePolicy): RejectReason? = when {
        !policy.writesEnabled -> RejectReason.WRITES_DISABLED
        !isParked(state) -> RejectReason.NOT_PARKED
        else -> null
    }

    private fun isParked(state: VehicleState): Boolean = state.drive.freshOrNull()?.isParked == true
}
