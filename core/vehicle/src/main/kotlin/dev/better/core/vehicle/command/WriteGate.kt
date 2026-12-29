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

    /** Запрещена независимо от настроек. */
    FORBIDDEN,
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
        /** Mock ничего не пишет в машину, поэтому все незапрещённые команды открыты. */
        val MOCK = WritePolicy(writesEnabled = true, verified = VehicleCommandId.entries.toSet())
    }
}

object WriteGate {

    /**
     * Раздел 7.2 спецификации запрещает запись в замки, раздел 4.1 показывает их плиткой на вкладке «Действия».
     * До решения менеджера действует запрет.
     */
    val FORBIDDEN: Set<VehicleCommandId> = setOf(VehicleCommandId.LOCKS)

    fun availability(id: VehicleCommandId, policy: WritePolicy): CommandAvailability = when {
        id in FORBIDDEN -> CommandAvailability.FORBIDDEN
        !policy.writesEnabled -> CommandAvailability.WRITES_DISABLED
        id !in policy.verified -> CommandAvailability.NOT_VERIFIED
        else -> CommandAvailability.ALLOWED
    }

    /** `null` означает, что команду можно отправлять. */
    fun check(command: VehicleCommand, state: VehicleState, policy: WritePolicy): RejectReason? =
        when (availability(command.id, policy)) {
            CommandAvailability.FORBIDDEN -> RejectReason.FORBIDDEN
            CommandAvailability.WRITES_DISABLED -> RejectReason.WRITES_DISABLED
            CommandAvailability.NOT_VERIFIED -> RejectReason.NOT_VERIFIED
            CommandAvailability.ALLOWED ->
                if (command.id.requiresParked && state.drive.freshOrNull()?.isParked != true) {
                    RejectReason.NOT_PARKED
                } else {
                    null
                }
        }
}
