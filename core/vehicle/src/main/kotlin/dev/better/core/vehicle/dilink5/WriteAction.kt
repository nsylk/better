// Имена, устройства и коды значений перенесены из BYDMate
// (https://github.com/AndyShaman/BYDMate, коммит 06ecc00, файлы WriteAllowlist.kt, WriteFidSymbols.kt,
// CommandTranslator.kt, AdaptiveSeatChannel.kt, competitor-actions.json).
// Copyright AndyShaman. Лицензия GPL-3.0-or-later, см. LICENSE в корне.
package dev.better.core.vehicle.dilink5

import dev.better.core.vehicle.command.Seat
import dev.better.core.vehicle.command.VehicleCommand
import dev.better.core.vehicle.command.WindowsPosition

/**
 * Полный список записей, которые помощник вообще способен отправить в машину.
 *
 * Лаунчер передаёт помощнику номер действия и значение, но не адрес. Адрес помощник берёт
 * из прошивки этой машины по имени: константа другой модели могла бы попасть в чужой блок.
 * Нет имени в прошивке — нет записи. Света, передачи, зарядки, замков и питания здесь нет.
 */
internal enum class WriteAction(val symbol: String, val device: Int, private val allowed: Set<Int>) {
    WINDOW_FL("Bodywork.BODYWORK_LF_WINDOW_TARGET_POSITION_SET", 1001, WINDOW_VALUES),
    WINDOW_FR("Bodywork.BODYWORK_RF_WINDOW_TARGET_POSITION_SET", 1001, WINDOW_VALUES),
    WINDOW_RL("Bodywork.BODYWORK_LR_WINDOW_TARGET_POSITION_SET", 1001, WINDOW_VALUES),
    WINDOW_RR("Bodywork.BODYWORK_RR_WINDOW_TARGET_POSITION_SET", 1001, WINDOW_VALUES),

    /** Старый канал окон: 2 закрыть, 5 проветривание. Есть на прошивках без процентов. */
    WINDOW_FL_CTRL("Bodywork.BODYWORK_LF_WINDOW_CTRL_SET", 1001, setOf(2, 5)),
    WINDOW_FR_CTRL("Bodywork.BODYWORK_RF_WINDOW_CTRL_SET", 1001, setOf(2, 5)),
    WINDOW_RL_CTRL("Bodywork.BODYWORK_LR_WINDOW_CTRL_SET", 1001, setOf(2, 5)),
    WINDOW_RR_CTRL("Bodywork.BODYWORK_RR_WINDOW_CTRL_SET", 1001, setOf(2, 5)),

    /** 1 открыть, 2 закрыть. */
    SUNSHADE("Bodywork.BODYWORK_SUNSHADE_PANEL_CTL_SET", 1001, setOf(1, 2)),

    /** 1 открыть, 3 закрыть. */
    TRUNK("Setting.SET_VOICE_CTRL_BACK_DOOR_SET", 1001, setOf(1, 3)),

    /** 2 включить, 1 выключить. */
    STEERING_HEAT("Setting.SET_STEERING_WHEEL_HEAT_STATE_SET", 1023, setOf(1, 2)),

    /** 1 включить, 2 выключить. */
    DRIVER_SEAT_SWITCH("Ac.AC_MAIN_DRIVE_SEAT_HEATING_STATUS_SET", 1000, setOf(1, 2)),
    DRIVER_SEAT_LEVEL("Ac.AC_MAIN_DRIVE_SEAT_HEATING_LEVEL_SET", 1000, setOf(1, 2)),
    PASSENGER_SEAT_SWITCH("Ac.AC_PASSENGER_SEAT_HEATING_STATUS_SET", 1000, setOf(1, 2)),
    PASSENGER_SEAT_LEVEL("Ac.AC_PASSENGER_SEAT_HEATING_LEVEL_SET", 1000, setOf(1, 2)),

    /** Запасной канал сидений, на Song Plus рабочий: 1 выключить, 2 и 3 — уровни. */
    DRIVER_SEAT_SPARE("Setting.SET_DRIVER_SEAT_HEATING_STATE_SET", 1001, setOf(1, 2, 3)),
    PASSENGER_SEAT_SPARE("Setting.SET_PASSENGER_SEAT_HEATING_STATE_SET", 1001, setOf(1, 2, 3)),

    /** 1 внутренний контур, 0 внешний. */
    RECIRCULATION("Ac.AC_CYCLE_MODE_SET", 1000, setOf(0, 1)),
    FRONT_DEFROST("Ac.AC_DEFROST_FRONT_STATE_SET", 1000, setOf(0, 1)),
    REAR_DEFROST("Ac.AC_DEFROST_REAR_STATE_SET", 1000, setOf(0, 1)),
    ;

    fun allows(value: Int): Boolean = value in allowed
}

/** «Нет запроса»: без сброса адрес держит последнюю цель и стекло снова едет к ней. */
internal const val WINDOW_RESET = 255
private val WINDOW_VALUES = WindowsPosition.entries.map { it.percent }.toSet() + WINDOW_RESET

internal data class WriteStep(val action: WriteAction, val value: Int, val pauseBeforeMs: Long = 0)

/** Как исполнить команду. Варианты пробуются по порядку, пока у прошивки не найдутся адреса. */
internal object WritePlans {

    /** Записи подряд без паузы Song L принимает все, а исполняет только часть. */
    private const val PAUSE_MS = 300L

    fun of(command: VehicleCommand): List<List<WriteStep>> = when (command) {
        is VehicleCommand.SetTrunk -> single(WriteAction.TRUNK, if (command.open) 1 else 3)
        is VehicleCommand.SetSunshade -> single(WriteAction.SUNSHADE, if (command.open) 1 else 2)
        is VehicleCommand.SetSteeringHeat -> single(WriteAction.STEERING_HEAT, if (command.on) 2 else 1)
        is VehicleCommand.SetRecirculation -> single(WriteAction.RECIRCULATION, if (command.on) 1 else 0)
        is VehicleCommand.SetFrontDefrost -> single(WriteAction.FRONT_DEFROST, if (command.on) 1 else 0)
        is VehicleCommand.SetRearDefrost -> single(WriteAction.REAR_DEFROST, if (command.on) 1 else 0)
        is VehicleCommand.SetWindows -> windows(command.position)
        is VehicleCommand.SetSeatHeat -> when (command.seat) {
            Seat.DRIVER -> seat(
                command.level,
                WriteAction.DRIVER_SEAT_SWITCH,
                WriteAction.DRIVER_SEAT_LEVEL,
                WriteAction.DRIVER_SEAT_SPARE,
            )
            Seat.PASSENGER -> seat(
                command.level,
                WriteAction.PASSENGER_SEAT_SWITCH,
                WriteAction.PASSENGER_SEAT_LEVEL,
                WriteAction.PASSENGER_SEAT_SPARE,
            )
        }
    }

    private fun single(action: WriteAction, value: Int) = listOf(listOf(WriteStep(action, value)))

    private fun windows(position: WindowsPosition): List<List<WriteStep>> {
        val percent = listOf(WriteAction.WINDOW_FL, WriteAction.WINDOW_FR, WriteAction.WINDOW_RL, WriteAction.WINDOW_RR)
        val control = listOf(
            WriteAction.WINDOW_FL_CTRL,
            WriteAction.WINDOW_FR_CTRL,
            WriteAction.WINDOW_RL_CTRL,
            WriteAction.WINDOW_RR_CTRL,
        )
        val code = if (position == WindowsPosition.CLOSED) 2 else 5
        return listOf(
            percent.map { WriteStep(it, position.percent, PAUSE_MS) } +
                percent.map { WriteStep(it, WINDOW_RESET, PAUSE_MS) },
            control.map { WriteStep(it, code, PAUSE_MS) },
        )
    }

    private fun seat(level: Int, switch: WriteAction, levels: WriteAction, spare: WriteAction) = listOf(
        if (level == 0) {
            listOf(WriteStep(switch, 2))
        } else {
            listOf(WriteStep(switch, 1), WriteStep(levels, level, PAUSE_MS))
        },
        listOf(WriteStep(spare, level + 1)),
    )
}
