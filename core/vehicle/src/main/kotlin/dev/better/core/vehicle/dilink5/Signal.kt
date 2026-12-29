// Адреса, кодировки и наблюдения о прошивках перенесены из BYDMate
// (https://github.com/AndyShaman/BYDMate, коммит 06ecc00, файлы FidMap.kt, FieldGuards.kt).
// Copyright AndyShaman. Лицензия GPL-3.0-or-later, см. LICENSE в корне.

package dev.better.core.vehicle.dilink5

import dev.better.core.vehicle.model.VehicleSignal

/** Как часто читать сигнал. */
internal enum class Tier(val periodMs: Long) {
    /** То, по чему принимают решение сейчас: порог свежести 5 с. */
    FAST(1_000),
    MEDIUM(10_000),
    SLOW(60_000),
}

/** Адрес сигнала в `autoservice`. [transact] различает целые и вещественные ответы. */
internal data class SignalAddress(val device: Int, val fid: Int, val transact: Int)

/**
 * Сигнал машины. Главное здесь имя [symbol]: число адреса SDK вычисляет для каждой платформы заново.
 * [constant] — адрес Leopard 3 (DiLink 5.0). Он используется, только если каталога прошивки нет совсем.
 */
internal enum class Signal(
    val symbol: String,
    val device: Int,
    val constant: Int?,
    val decode: Decode,
    val tier: Tier,
    /** Запасной источник: тот же сигнал на другом устройстве. */
    val fallback: Fallback? = null,
    /** О каком показании сообщить «не поддерживается», если сигнала нет. */
    val reports: VehicleSignal? = null,
) {
    SOC("Statistic.STATISTIC_ELEC_PERCENTAGE", 1014, 1246777400, Decode.Real(0.0..100.0), Tier.MEDIUM),
    RANGE_KM("Statistic.STATISTIC_ELEC_DRIVING_RANGE", 1014, 1246765118, Decode.Whole(0..1500, absent = 2046), Tier.MEDIUM),

    /** 128.0 — заглушка прошивки, а не остаток. */
    REMAIN_KWH(
        "Power.POWER_BATTERY_REMAIN_ELECTRICITY", 1005, 882901008,
        Decode.Real(0.0..200.0, absent = 128.0), Tier.MEDIUM, reports = VehicleSignal.BATTERY_ENERGY,
    ),
    SPEED("Speed.SPEED_AUTO_SPEED", 1013, -1807745016, Decode.Real(0.0..300.0), Tier.FAST, reports = VehicleSignal.SPEED),

    /** 1 P, 2 R, 3 N, 4 D. */
    GEAR("Gearbox.GEARBOX_AUTO_MODE_TYPE", 1011, 555745336, Decode.Whole(1..4), Tier.FAST, reports = VehicleSignal.GEAR),

    /** 0 выключена, 1 питание, 2 готова к движению. */
    POWER_STATE("Setting.SET_VEHICLE_STATE", 1023, 315621408, Decode.Whole(0..2), Tier.FAST),

    /** На адресе Leopard 3 десятые доли километра, на Song Plus целые километры. */
    ODOMETER(
        "Statistic.STATISTIC_TOTAL_MILEAGE", 1014, 1246765072,
        Decode.Scaled(0.1, movedScale = 1.0, range = 0.0..2_000_000.0), Tier.MEDIUM, reports = VehicleSignal.ODOMETER,
    ),
    TOTAL_KWH("Statistic.STATISTIC_TOTAL_ELEC_CONSUMPTION", 1014, 1032871984, Decode.Real(0.0..1_000_000.0), Tier.MEDIUM),
    AUX_VOLTS(
        "Ota.OTA_BATTERY_POWER_VOLTAGE", 1001, 1128267816,
        Decode.Real(1.0..60.0), Tier.SLOW, reports = VehicleSignal.AUX_VOLTAGE,
    ),
    CELL_MAX_VOLTS(
        "Statistic.STATISTIC_HIGHEST_BATTERY_VOLTAGE", 1014, 1147142192,
        Decode.Scaled(0.001, range = 0.5..5.0), Tier.SLOW, reports = VehicleSignal.CELL_VOLTAGE,
    ),
    CELL_MIN_VOLTS("Statistic.STATISTIC_LOWEST_BATTERY_VOLTAGE", 1014, 1147142160, Decode.Scaled(0.001, range = 0.5..5.0), Tier.SLOW),
    BATTERY_MAX_TEMP(
        "Statistic.STATISTIC_HIGHEST_BATTERY_TEMP", 1014, 1148190752,
        Decode.Whole(-50..80, offset = -40), Tier.SLOW, reports = VehicleSignal.BATTERY_TEMPERATURE,
    ),
    BATTERY_MIN_TEMP("Statistic.STATISTIC_LOWEST_BATTERY_TEMP", 1014, 1148190736, Decode.Whole(-50..80, offset = -40), Tier.SLOW),
    BATTERY_HEALTH(
        "Statistic.STATISTIC_BATTERY_HEALTHY_INDEX", 1014, 1145045032,
        Decode.Whole(1..100), Tier.SLOW, reports = VehicleSignal.BATTERY_HEALTH,
    ),

    /** 1 нет кабеля, 2 AC, 3 DC, 4 оба, 5 отдача энергии. */
    CHARGE_GUN("Charging.CHARGING_GUN_CONNECT_STATE", 1009, 876609586, Decode.Whole(1..5), Tier.FAST),

    /** 1 идёт зарядка, 2 завершена, 13 пауза. */
    BMS_STATE("Charging.CHARGING_BATTERRY_DEVICE_STATE", 1009, 876609560, Decode.Whole(0..255), Tier.FAST),
    HV_VOLTS("Charging.CHARGING_CHARGE_BATTERY_VOLT", 1009, 1145045000, Decode.Whole(1..1000), Tier.FAST),

    /** Минус — зарядка. */
    HV_AMPS("Charging.CHARGING_CHARGE_CURRENT", 1009, 1145045016, Decode.Real(-1000.0..1000.0), Tier.FAST),

    /** Song Plus EV 2025 отвечает на вещественный запрос заглушкой, а на целый — током со смещением. */
    HV_AMPS_WHOLE("Charging.CHARGING_CHARGE_CURRENT", 1009, 1145045016, Decode.OffsetCurrent, Tier.FAST),
    SESSION_KWH("Charging.CHARGING_CAPACITY", 1009, 666894360, Decode.Real(0.0..200.0), Tier.MEDIUM),

    AC_ON("Ac.AC_POWER_STATE", 1000, 1077936144, Decode.Whole(0..1), Tier.FAST),
    AC_TEMP("Ac.AC_TEMP_MAIN", 1000, 1077936168, Decode.Whole(10..40), Tier.FAST),

    /** 1 внутренний контур, 0 внешний. */
    AC_CYCLE("Ac.AC_CYCLE_MODE", 1000, 1077936148, Decode.Whole(0..1), Tier.FAST),
    AC_FRONT_DEFROST("Ac.AC_DEFROST_FRONT_STATE", 1000, 1077936150, Decode.Whole(0..1), Tier.FAST),

    /** В BYDMate чтения этого сигнала нет, имя взято из других проектов. Адрес берётся только из каталога. */
    AC_REAR_DEFROST("Ac.AC_DEFROST_REAR_STATE", 1000, null, Decode.Whole(0..1), Tier.FAST, reports = VehicleSignal.REAR_DEFROST),
    CABIN_TEMP("Ac.AC_TEMP_INSIDE", 1000, 1031798832, Decode.Whole(-50..80), Tier.FAST, reports = VehicleSignal.CABIN_TEMPERATURE),
    OUTSIDE_TEMP("Ac.AC_TEMP_OUT", 1000, 1077936184, Decode.Whole(-50..80), Tier.MEDIUM),
    DRIVER_SEAT_HEAT(
        "Ac.AC_MAIN_DRIVE_SEAT_HEATING_LEVEL", 1000, 702545948,
        Decode.Whole(0..5), Tier.FAST, reports = VehicleSignal.DRIVER_SEAT_HEAT,
    ),
    PASSENGER_SEAT_HEAT(
        "Ac.AC_PASSENGER_SEAT_HEATING_LEVEL", 1000, 711983132,
        Decode.Whole(0..5), Tier.FAST, reports = VehicleSignal.PASSENGER_SEAT_HEAT,
    ),

    /** 2 включён, 1 выключен, 0 функции нет. */
    STEERING_HEAT(
        "Setting.SET_STEERING_WHEEL_HEAT_STATE", 1023, 1116733454,
        Decode.Whole(1..2), Tier.FAST, reports = VehicleSignal.STEERING_HEAT,
    ),

    DOOR_FL("Bodywork.BODYWORK_LEFT_HAND_FRONT_DOOR", 1001, 692060168, Decode.Whole(0..1), Tier.FAST),
    DOOR_FR("Bodywork.BODYWORK_RIGHT_HAND_FRONT_DOOR", 1001, 692060170, Decode.Whole(0..1), Tier.FAST),
    DOOR_RL("Bodywork.BODYWORK_LEFT_HAND_REAR_DOOR", 1001, 692060172, Decode.Whole(0..1), Tier.FAST),
    DOOR_RR("Bodywork.BODYWORK_RIGHT_HAND_REAR_DOOR", 1001, 692060174, Decode.Whole(0..1), Tier.FAST),
    HOOD("Bodywork.BODYWORK_HOOD", 1001, 692060188, Decode.Whole(0..1), Tier.FAST, reports = VehicleSignal.HOOD),

    /** 2 закрыт, 1 открыт, остальное — в движении. */
    TRUNK(
        "Bodywork.BODYWORK_BACKDOOR_CURRENT_POSITION", 1001, 1074790416,
        Decode.Whole(1..10), Tier.FAST, reports = VehicleSignal.TRUNK,
    ),

    /** 1 открыт, 2 закрыт. */
    LOCK("Ota.OTA_LF_DOOR_LOCK", 1032, 1081081864, Decode.Whole(1..2), Tier.FAST, reports = VehicleSignal.LOCKS),

    WINDOW_FL("Bodywork.BODYWORK_WINDOW_LEFT_FRONT_PERCENT", 1001, 947912728, Decode.Whole(0..100), Tier.FAST),
    WINDOW_FR("Bodywork.BODYWORK_WINDOW_RIGHT_FRONT_PERCENT", 1001, 1267728400, Decode.Whole(0..100), Tier.FAST),
    WINDOW_RL("Bodywork.BODYWORK_WINDOW_LEFT_REAR_PERCENT", 1001, 947912736, Decode.Whole(0..100), Tier.FAST),
    WINDOW_RR("Bodywork.BODYWORK_WINDOW_RIGHT_REAR_PERCENT", 1001, 947912752, Decode.Whole(0..100), Tier.FAST),

    TYRE_FL("Tyre.TYRE_PRESSURE_VALUE_LEFT_FRONT", 1016, -1728052956, Decode.Whole(0..600), Tier.SLOW, Fallback.tyre("LF")),
    TYRE_FR("Tyre.TYRE_PRESSURE_VALUE_RIGHT_FRONT", 1016, -1728052952, Decode.Whole(0..600), Tier.SLOW, Fallback.tyre("RF")),
    TYRE_RL("Tyre.TYRE_PRESSURE_VALUE_LEFT_REAR", 1016, -1728052948, Decode.Whole(0..600), Tier.SLOW, Fallback.tyre("LB")),
    TYRE_RR("Tyre.TYRE_PRESSURE_VALUE_RIGHT_REAR", 1016, -1728052944, Decode.Whole(0..600), Tier.SLOW, Fallback.tyre("RB")),
    TYRE_TEMP_FL(
        "Instrument.INSTRUMENT_2IN1_LF_TYRE_TEMPERATURE", 1007, 1246797848,
        Decode.Whole(-50..150), Tier.SLOW, reports = VehicleSignal.TYRE_TEMPERATURE,
    ),
    TYRE_TEMP_FR("Instrument.INSTRUMENT_2IN1_RF_TYRE_TEMPERATURE", 1007, 1246797860, Decode.Whole(-50..150), Tier.SLOW),
    TYRE_TEMP_RL("Instrument.INSTRUMENT_2IN1_LB_TYRE_TEMPERATURE", 1007, 1246797872, Decode.Whole(-50..150), Tier.SLOW),
    TYRE_TEMP_RR("Instrument.INSTRUMENT_2IN1_RB_TYRE_TEMPERATURE", 1007, 1246797884, Decode.Whole(-50..150), Tier.SLOW),

    /** -40 прошивка отдаёт за мотор, которого в машине нет, поэтому нижняя граница -39. */
    MOTOR_FRONT_TEMP(
        "Gb.GB_FRONT_MOTOR_TEMP", 1039, 1154482192,
        Decode.Whole(-39..150), Tier.SLOW, reports = VehicleSignal.MOTOR_TEMPERATURE,
    ),
    MOTOR_REAR_TEMP("Gb.GB_TREAR_MOTOR_TEMP", 1039, 1155530768, Decode.Whole(-39..150), Tier.SLOW),
    INVERTER_FRONT_TEMP(
        "Gb.GB_FRONT_MOTOR_IPM_TEMP", 1039, 1154482184,
        Decode.Whole(-39..150), Tier.SLOW, reports = VehicleSignal.INVERTER_TEMPERATURE,
    ),
    INVERTER_REAR_TEMP("Gb.GB_REAR_MOTOR_IPM_TEMP", 1039, 1155530760, Decode.Whole(-39..150), Tier.SLOW),

    /** 1 ночь, 2 день. */
    DAY_NIGHT("Light.LIGHT_DAY_NIGHT_MODE_STATUS", 1004, 0x3A700042, Decode.Whole(1..2), Tier.MEDIUM),
    ;

    /**
     * [decode] строже основного: приборка отдаёт давление то в кПа, то в единицах экрана,
     * поэтому значение вне 100–600 не принимается.
     */
    class Fallback(val symbol: String, val decode: Decode) {
        companion object {
            fun tyre(wheel: String) =
                Fallback("Instrument.INSTRUMENT_2IN1_${wheel}_TYRE_PRESSURE", Decode.Whole(100..600))
        }
    }
}
