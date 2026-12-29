package dev.better.core.vehicle.command

import dev.better.core.vehicle.model.TrunkState
import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.model.freshOrNull

enum class VehicleCommandId(
    /** Команда отклоняется, если машина не стоит на P или её состояние неизвестно. */
    val requiresParked: Boolean = false,
) {
    TRUNK(requiresParked = true),
    WINDOWS,
    SUNSHADE,
    STEERING_HEAT,
    DRIVER_SEAT_HEAT,
    PASSENGER_SEAT_HEAT,
    RECIRCULATION,
    FRONT_DEFROST,
    REAR_DEFROST,
}

enum class WindowsPosition(val percent: Int) { CLOSED(0), VENT(10) }

enum class Seat { DRIVER, PASSENGER }

/**
 * Все записи в машину, которые в принципе умеет оболочка. Разрешает их [WriteGate], а не этот список.
 *
 * Замков здесь нет намеренно, решение от 29.12.2026: их состояние только читается.
 */
sealed interface VehicleCommand {
    val id: VehicleCommandId

    /** Совпадает ли текущее состояние машины с тем, чего добивалась команда. */
    fun isReflectedIn(state: VehicleState): Boolean

    data class SetTrunk(val open: Boolean) : VehicleCommand {
        override val id get() = VehicleCommandId.TRUNK

        /** Привод работает дольше окна ожидания, поэтому началом движения команда уже подтверждена. */
        override fun isReflectedIn(state: VehicleState): Boolean {
            val trunk = state.doors.freshOrNull()?.trunk ?: return false
            return trunk == TrunkState.MOVING || trunk == (if (open) TrunkState.OPEN else TrunkState.CLOSED)
        }
    }

    data class SetWindows(val position: WindowsPosition) : VehicleCommand {
        override val id get() = VehicleCommandId.WINDOWS
        override fun isReflectedIn(state: VehicleState): Boolean {
            val windows = state.windows.freshOrNull() ?: return false
            return (position == WindowsPosition.CLOSED) == windows.allClosed
        }
    }

    data class SetSunshade(val open: Boolean) : VehicleCommand {
        override val id get() = VehicleCommandId.SUNSHADE
        override fun isReflectedIn(state: VehicleState): Boolean {
            val percent = state.windows.freshOrNull()?.sunshade ?: return false
            return open == (percent > 0)
        }
    }

    data class SetSteeringHeat(val on: Boolean) : VehicleCommand {
        override val id get() = VehicleCommandId.STEERING_HEAT
        override fun isReflectedIn(state: VehicleState) = state.climate.freshOrNull()?.steeringHeat == on
    }

    data class SetSeatHeat(val level: Int, val seat: Seat = Seat.DRIVER) : VehicleCommand {
        init {
            require(level in 0..2) { "Недопустимый уровень подогрева: $level" }
        }

        override val id
            get() = when (seat) {
                Seat.DRIVER -> VehicleCommandId.DRIVER_SEAT_HEAT
                Seat.PASSENGER -> VehicleCommandId.PASSENGER_SEAT_HEAT
            }

        override fun isReflectedIn(state: VehicleState): Boolean {
            val climate = state.climate.freshOrNull() ?: return false
            return level == if (seat == Seat.DRIVER) climate.driverSeatHeat else climate.passengerSeatHeat
        }
    }

    data class SetRecirculation(val on: Boolean) : VehicleCommand {
        override val id get() = VehicleCommandId.RECIRCULATION
        override fun isReflectedIn(state: VehicleState) = state.climate.freshOrNull()?.recirculation == on
    }

    data class SetFrontDefrost(val on: Boolean) : VehicleCommand {
        override val id get() = VehicleCommandId.FRONT_DEFROST
        override fun isReflectedIn(state: VehicleState) = state.climate.freshOrNull()?.frontDefrost == on
    }

    data class SetRearDefrost(val on: Boolean) : VehicleCommand {
        override val id get() = VehicleCommandId.REAR_DEFROST
        override fun isReflectedIn(state: VehicleState) = state.climate.freshOrNull()?.rearDefrost == on
    }
}

sealed interface CommandResult {
    /** Машина показала новое состояние. */
    data object Confirmed : CommandResult

    /** Команда ушла, но состояние за отведённое время не изменилось. Плитка возвращается к фактическому. */
    data object NotConfirmed : CommandResult

    /** Команда не отправлялась. */
    data class Rejected(val reason: RejectReason) : CommandResult

    data class Failed(val message: String) : CommandResult
}

enum class RejectReason { WRITES_DISABLED, NOT_VERIFIED, NOT_PARKED }
