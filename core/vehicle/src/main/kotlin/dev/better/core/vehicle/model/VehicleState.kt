package dev.better.core.vehicle.model

import java.time.LocalDate

/** Всё, что оболочка знает о машине. Группы читаются и устаревают независимо друг от друга. */
data class VehicleState(
    val battery: Reading<Battery> = LOADING,
    val charging: Reading<Charging> = LOADING,
    val tyres: Reading<Tyres> = LOADING,
    val doors: Reading<Doors> = LOADING,
    val windows: Reading<Windows> = LOADING,
    val climate: Reading<Climate> = LOADING,
    val outsideTempC: Reading<Float> = LOADING,
    val drive: Reading<Drive> = LOADING,
    val stats: Reading<DrivingStats> = LOADING,
    /** Мгновенная мощность батареи, кВт. Плюс — разряд, минус — рекуперация и зарядка. */
    val powerKw: Reading<Float> = LOADING,
    val technical: Reading<Technical> = LOADING,
    val dayNight: Reading<DayNight> = LOADING,
    /** Показания, которых у этой машины нет. Интерфейс скрывает их, а не рисует прочерк. */
    val unsupported: Set<VehicleSignal> = emptySet(),
) {
    /** Для полей с `null` внутри группы: `false` — скрыть блок, `true` — значения сейчас нет, прочерк. */
    fun supports(signal: VehicleSignal): Boolean = signal !in unsupported

    companion object {
        private val LOADING = Reading.Unavailable(Reading.Reason.LOADING)

        /** Состояние, в котором все группы недоступны по одной причине. */
        fun unavailable(reason: Reading.Reason): VehicleState {
            val r = Reading.Unavailable(reason)
            return VehicleState(r, r, r, r, r, r, r, r, r, r, r, r)
        }
    }
}

/** Показания, которые есть не на каждой машине. Группа целиком сообщает о том же через `NOT_SUPPORTED`. */
enum class VehicleSignal {
    BATTERY_ENERGY,
    CHARGING_POWER,
    CHARGING_TIME,
    TYRE_TEMPERATURE,
    TRUNK,
    HOOD,
    LOCKS,
    SUNSHADE,
    CABIN_TEMPERATURE,
    REAR_DEFROST,
    STEERING_HEAT,
    DRIVER_SEAT_HEAT,
    PASSENGER_SEAT_HEAT,
    SPEED,
    GEAR,
    ODOMETER,
    BATTERY_HEALTH,
    BATTERY_TEMPERATURE,
    CELL_VOLTAGE,
    AUX_VOLTAGE,
    MOTOR_TEMPERATURE,
    INVERTER_TEMPERATURE,
}

data class Battery(
    val socPercent: Float,
    /** Запас хода по данным приборки. Расчётный запас считает `ChargeCalculator`. Последний известный. */
    val clusterRangeKm: Int?,
    /** Энергия в батарее, если машина её отдаёт. Иначе расчёт идёт от ёмкости и процента. Последняя известная. */
    val energyKwh: Float?,
    /** Процент ещё приходит, а приборка о запасе уже молчит. */
    val isClusterRangeOld: Boolean = false,
    /** Процент ещё приходит, а энергии машина больше не отдаёт. */
    val isEnergyOld: Boolean = false,
    /** Расход или число приборки уже были, хотя бы до перезапуска: паспортный запас больше не годится. */
    val hasRangeHistory: Boolean = false,
)

data class Charging(
    val status: ChargingStatus,
    val powerKw: Float? = null,
    val targetPercent: Int? = null,
    /** Время до цели по данным машины. Если его нет, считайте `ChargeCalculator.minutesToTarget`. */
    val minutesToTarget: Int? = null,
    /** Добавлено с начала этой зарядки. */
    val addedKwh: Float? = null,
    /** Мощность за время зарядки, от старых точек к новым, не больше двенадцати. Для графика. */
    val powerSeriesKw: List<Float> = emptyList(),
) {
    val isCharging: Boolean get() = status == ChargingStatus.AC || status == ChargingStatus.DC
}

enum class ChargingStatus {
    UNPLUGGED,

    /** Кабель подключён, ток не идёт: ожидание расписания или зарядка завершена. */
    PLUGGED_IDLE,
    AC,
    DC,
}

enum class Wheel { FRONT_LEFT, FRONT_RIGHT, REAR_LEFT, REAR_RIGHT }

/** Давление в кПа, перевод в бары делает интерфейс: 100 кПа = 1 бар. */
data class WheelState(val pressureKpa: Int?, val temperatureC: Int? = null)

data class Tyres(
    val frontLeft: WheelState,
    val frontRight: WheelState,
    val rearLeft: WheelState,
    val rearRight: WheelState,
) {
    operator fun get(wheel: Wheel): WheelState = when (wheel) {
        Wheel.FRONT_LEFT -> frontLeft
        Wheel.FRONT_RIGHT -> frontRight
        Wheel.REAR_LEFT -> rearLeft
        Wheel.REAR_RIGHT -> rearRight
    }
}

enum class Opening { FRONT_LEFT, FRONT_RIGHT, REAR_LEFT, REAR_RIGHT, TRUNK, HOOD }

enum class TrunkState { CLOSED, OPEN, MOVING }

data class Doors(
    val frontLeftOpen: Boolean = false,
    val frontRightOpen: Boolean = false,
    val rearLeftOpen: Boolean = false,
    val rearRightOpen: Boolean = false,
    /** `null`, если машина не отдаёт положение. Закрытым его тогда считать нельзя. */
    val trunk: TrunkState? = TrunkState.CLOSED,
    val hoodOpen: Boolean? = false,
    /** `null`, если машина не отдаёт состояние замков. */
    val locked: Boolean? = null,
) {
    /** Открытые проёмы. Багажник в движении считается открытым. */
    val open: Set<Opening>
        get() = buildSet {
            if (frontLeftOpen) add(Opening.FRONT_LEFT)
            if (frontRightOpen) add(Opening.FRONT_RIGHT)
            if (rearLeftOpen) add(Opening.REAR_LEFT)
            if (rearRightOpen) add(Opening.REAR_RIGHT)
            if (trunk != null && trunk != TrunkState.CLOSED) add(Opening.TRUNK)
            if (hoodOpen == true) add(Opening.HOOD)
        }

    val allClosed: Boolean get() = open.isEmpty()
}

/** Открытие в процентах: 0 закрыто, 100 открыто полностью. */
data class Windows(
    val frontLeft: Int = 0,
    val frontRight: Int = 0,
    val rearLeft: Int = 0,
    val rearRight: Int = 0,
    /** Шторка крыши. `null`, если её нет в комплектации. */
    val sunshade: Int? = null,
) {
    val allClosed: Boolean get() = maxOf(frontLeft, frontRight, rearLeft, rearRight) == 0
}

data class Climate(
    val acOn: Boolean?,
    val recirculation: Boolean?,
    val frontDefrost: Boolean?,
    val rearDefrost: Boolean?,
    val driverTempC: Float?,
    val cabinTempC: Float?,
    val steeringHeat: Boolean? = null,
    /** 0 выключен, 1 и 2 — уровни. На Song Plus уровней два. */
    val driverSeatHeat: Int? = null,
    val passengerSeatHeat: Int? = null,
)

data class Drive(val gear: Gear?, val speedKmh: Float?, val power: PowerState) {
    /** Стоит с уверенностью: передача P и нулевая скорость. Неизвестность стоянкой не считается. */
    val isParked: Boolean get() = gear == Gear.P && (speedKmh ?: 0f) < 0.5f
}

enum class Gear { P, R, N, D }

enum class PowerState { UNKNOWN, OFF, ACCESSORY, ON, CHARGING }

data class DrivingStats(
    val today: DayStats,
    val todayDriveMinutes: Int?,
    /** Средний расход за последние 50 км. `null`, пока набрано меньше 10 км. */
    val last50KmConsumption: Float?,
    /** Расход по отрезкам последних 50 км, от старых к новым. Для графика. */
    val consumptionSeries: List<Float> = emptyList(),
    /** Последние семь дней, от старых к новым. Последний элемент — сегодня. */
    val week: List<DayStats> = emptyList(),
) {
    val weekDistanceKm: Float get() = week.sumOf { it.distanceKm.toDouble() }.toFloat()

    val averageDailyKm: Float? get() = if (week.isEmpty()) null else weekDistanceKm / week.size
}

data class DayStats(val date: LocalDate, val distanceKm: Float, val energyKwh: Float?) {
    /** кВт·ч на 100 км. `null` на коротких поездках: число получается случайным. */
    val consumption: Float? get() = energyKwh?.takeIf { distanceKm >= 1f }?.let { it / distanceKm * 100f }
}

data class Technical(
    val odometerKm: Int? = null,
    val batteryHealthPercent: Float? = null,
    val batteryMinTempC: Int? = null,
    val batteryMaxTempC: Int? = null,
    val cellMinVolts: Float? = null,
    val cellMaxVolts: Float? = null,
    val auxVolts: Float? = null,
    val motorTempC: Int? = null,
    val inverterTempC: Int? = null,
) {
    val cellSpreadMillivolts: Int?
        get() = if (cellMinVolts != null && cellMaxVolts != null) {
            Math.round((cellMaxVolts - cellMinVolts) * 1000)
        } else {
            null
        }
}

enum class DayNight { DAY, NIGHT }
