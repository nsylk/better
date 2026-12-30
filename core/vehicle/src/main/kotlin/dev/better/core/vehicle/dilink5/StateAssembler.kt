package dev.better.core.vehicle.dilink5

import dev.better.core.vehicle.model.Battery
import dev.better.core.vehicle.model.Charging
import dev.better.core.vehicle.model.ChargingStatus
import dev.better.core.vehicle.model.Climate
import dev.better.core.vehicle.model.DayNight
import dev.better.core.vehicle.model.Doors
import dev.better.core.vehicle.model.Drive
import dev.better.core.vehicle.model.DrivingStats
import dev.better.core.vehicle.model.Gear
import dev.better.core.vehicle.model.PowerState
import dev.better.core.vehicle.model.Reading
import dev.better.core.vehicle.model.Technical
import dev.better.core.vehicle.model.TrunkState
import dev.better.core.vehicle.model.Tyres
import dev.better.core.vehicle.model.VehicleSignal
import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.model.WheelState
import dev.better.core.vehicle.model.Windows
import dev.better.core.vehicle.source.StalenessPolicy
import java.time.Duration
import java.time.Instant

/** Превращает показания сигналов в [VehicleState]. Чистая функция от снимка и времени. */
internal class StateAssembler(private val snapshot: Snapshot, private val now: Instant) {

    val powerKw: Reading<Float> get() = group(listOf(Signal.HV_VOLTS)) {
        val amps = value(Signal.HV_AMPS) ?: value(Signal.HV_AMPS_WHOLE) ?: return@group null
        (value(Signal.HV_VOLTS)!! * amps / 1000).toFloat()
    }

    fun assemble(charging: ChargingLog?, stats: DrivingStats?, hasRangeHistory: Boolean = false): VehicleState {
        val chargingReading = charging(charging)
        return VehicleState(
            battery = group(listOf(Signal.SOC)) {
                // Числа не пропадают: без них запас посчитался бы иначе и мог бы вырасти. Возраст виден по проценту.
                Battery(
                    socPercent = value(Signal.SOC)!!.toFloat(),
                    clusterRangeKm = snapshot.samples[Signal.RANGE_KM]?.value?.toInt(),
                    energyKwh = snapshot.samples[Signal.REMAIN_KWH]?.value?.toFloat(),
                    isClusterRangeOld = isBehindCharge(Signal.RANGE_KM),
                    isEnergyOld = isBehindCharge(Signal.REMAIN_KWH),
                    hasRangeHistory = hasRangeHistory,
                )
            },
            charging = chargingReading,
            tyres = tyres(),
            doors = group(listOf(Signal.DOOR_FL, Signal.DOOR_FR, Signal.DOOR_RL, Signal.DOOR_RR)) {
                Doors(
                    frontLeftOpen = value(Signal.DOOR_FL) == 1.0,
                    frontRightOpen = value(Signal.DOOR_FR) == 1.0,
                    rearLeftOpen = value(Signal.DOOR_RL) == 1.0,
                    rearRightOpen = value(Signal.DOOR_RR) == 1.0,
                    trunk = when (whole(Signal.TRUNK)) {
                        null -> null
                        2 -> TrunkState.CLOSED
                        1 -> TrunkState.OPEN
                        else -> TrunkState.MOVING
                    },
                    hoodOpen = flag(Signal.HOOD, on = 1),
                    locked = flag(Signal.LOCK, on = 2),
                )
            },
            windows = group(listOf(Signal.WINDOW_FL, Signal.WINDOW_FR, Signal.WINDOW_RL, Signal.WINDOW_RR)) {
                Windows(
                    frontLeft = whole(Signal.WINDOW_FL)!!,
                    frontRight = whole(Signal.WINDOW_FR)!!,
                    rearLeft = whole(Signal.WINDOW_RL)!!,
                    rearRight = whole(Signal.WINDOW_RR)!!,
                )
            },
            climate = group(listOf(Signal.AC_ON)) {
                Climate(
                    acOn = flag(Signal.AC_ON, on = 1),
                    recirculation = flag(Signal.AC_CYCLE, on = 1),
                    frontDefrost = flag(Signal.AC_FRONT_DEFROST, on = 1),
                    rearDefrost = flag(Signal.AC_REAR_DEFROST, on = 1),
                    driverTempC = value(Signal.AC_TEMP)?.toFloat(),
                    cabinTempC = value(Signal.CABIN_TEMP)?.toFloat(),
                    steeringHeat = flag(Signal.STEERING_HEAT, on = 2),
                    driverSeatHeat = seatLevel(Signal.DRIVER_SEAT_HEAT),
                    passengerSeatHeat = seatLevel(Signal.PASSENGER_SEAT_HEAT),
                )
            },
            outsideTempC = group(listOf(Signal.OUTSIDE_TEMP)) { value(Signal.OUTSIDE_TEMP)!!.toFloat() },
            drive = drive(isCharging = (chargingReading as? Reading.Value)?.value?.isCharging == true),
            stats = stats?.let { newest(listOf(Signal.ODOMETER, Signal.TOTAL_KWH)) { it } } ?: missing(listOf(Signal.TOTAL_KWH)),
            powerKw = powerKw,
            technical = technical(),
            dayNight = group(listOf(Signal.DAY_NIGHT)) {
                if (value(Signal.DAY_NIGHT) == 1.0) DayNight.NIGHT else DayNight.DAY
            },
            unsupported = snapshot.absent.mapNotNullTo(mutableSetOf()) { it.reports } + NEVER_READ,
        )
    }

    private fun isBehindCharge(signal: Signal): Boolean {
        val sample = snapshot.samples[signal] ?: return false
        return Duration.between(sample.at, snapshot.samples.getValue(Signal.SOC).at) > StalenessPolicy.DEFAULT.battery
    }

    /** Стоянка нужна, чтобы отличить зарядку от рекуперации. Без передачи смотрим на скорость. */
    private val isStandingStill: Boolean
        get() {
            // Свежая скорость главнее старой передачи: машина уже поехала.
            if ((value(Signal.SPEED) ?: 0.0) > 0.0) return false
            return held(Signal.GEAR)?.let { it == GEAR_P } ?: (held(Signal.SPEED) == 0.0)
        }

    /** Задержка ответа зарядку не заканчивает: иначе терялись бы счётчик и график, см. [held]. */
    fun isCharging(): Boolean {
        if (!isStandingStill) return false
        val power = chargingPowerKw
        return held(Signal.BMS_STATE)?.toInt() == BMS_CHARGING || (power != null && -power < CHARGING_POWER_KW)
    }

    private val chargingPowerKw: Float?
        get() {
            val volts = held(Signal.HV_VOLTS) ?: return null
            // Два чтения одного тока. Важнее свежее, при равных точное.
            val amps = listOf(Signal.HV_AMPS, Signal.HV_AMPS_WHOLE).filter { held(it) != null }
                .maxByOrNull { snapshot.samples.getValue(it).at }?.let(::held) ?: return null
            return (-volts * amps / 1000).toFloat()
        }

    private fun charging(log: ChargingLog?): Reading<Charging> {
        val gun = held(Signal.CHARGE_GUN)?.toInt()
        val power = chargingPowerKw
        return newest(listOf(Signal.CHARGE_GUN, Signal.BMS_STATE)) {
            if (isCharging()) {
                Charging(
                    status = when {
                        gun == GUN_AC -> ChargingStatus.AC
                        gun == GUN_DC || gun == GUN_AC_DC -> ChargingStatus.DC
                        // Song Plus во время зарядки может не отдавать состояние кабеля. Бортовое зарядное слабее 12 кВт.
                        (power ?: 0f) > AC_LIMIT_KW -> ChargingStatus.DC
                        else -> ChargingStatus.AC
                    },
                    powerKw = power?.coerceAtLeast(0f),
                    addedKwh = log?.addedKwh(value(Signal.SESSION_KWH), value(Signal.REMAIN_KWH)),
                    powerSeriesKw = log?.series().orEmpty(),
                )
            } else {
                Charging(if (gun != null && gun > GUN_NONE) ChargingStatus.PLUGGED_IDLE else ChargingStatus.UNPLUGGED)
            }
        }
    }

    private fun tyres(): Reading<Tyres> {
        val pressures = listOf(Signal.TYRE_FL, Signal.TYRE_FR, Signal.TYRE_RL, Signal.TYRE_RR)
        // Самое старое из имеющихся: колесо, которое замолчало, не должно прятаться за свежими.
        return oldest(pressures) {
            Tyres(
                frontLeft = wheel(Signal.TYRE_FL, Signal.TYRE_TEMP_FL),
                frontRight = wheel(Signal.TYRE_FR, Signal.TYRE_TEMP_FR),
                rearLeft = wheel(Signal.TYRE_RL, Signal.TYRE_TEMP_RL),
                rearRight = wheel(Signal.TYRE_RR, Signal.TYRE_TEMP_RR),
            )
        }
    }

    private fun wheel(pressure: Signal, temperature: Signal) =
        WheelState(snapshot.samples[pressure]?.value?.toInt(), snapshot.samples[temperature]?.value?.toInt())

    private fun drive(isCharging: Boolean): Reading<Drive> =
        oldest(listOf(Signal.POWER_STATE, Signal.GEAR, Signal.SPEED)) {
            Drive(
                gear = whole(Signal.GEAR)?.let { Gear.entries[it - 1] },
                speedKmh = value(Signal.SPEED)?.toFloat(),
                power = when {
                    isCharging -> PowerState.CHARGING
                    else -> when (whole(Signal.POWER_STATE)) {
                        0 -> PowerState.OFF
                        1 -> PowerState.ACCESSORY
                        2 -> PowerState.ON
                        else -> PowerState.UNKNOWN
                    }
                },
            )
        }

    private fun technical(): Reading<Technical> = newest(TECHNICAL) {
        Technical(
            odometerKm = whole(Signal.ODOMETER),
            batteryHealthPercent = value(Signal.BATTERY_HEALTH)?.toFloat(),
            batteryMinTempC = whole(Signal.BATTERY_MIN_TEMP),
            batteryMaxTempC = whole(Signal.BATTERY_MAX_TEMP),
            cellMinVolts = value(Signal.CELL_MIN_VOLTS)?.toFloat(),
            cellMaxVolts = value(Signal.CELL_MAX_VOLTS)?.toFloat(),
            auxVolts = value(Signal.AUX_VOLTS)?.toFloat(),
            motorTempC = whole(Signal.MOTOR_FRONT_TEMP) ?: whole(Signal.MOTOR_REAR_TEMP),
            inverterTempC = whole(Signal.INVERTER_FRONT_TEMP) ?: whole(Signal.INVERTER_REAR_TEMP),
        )
    }

    /** Группа, в которой нужны все сигналы [required]. Возраст группы — возраст самого старого из них. */
    private fun <T> group(required: List<Signal>, build: () -> T?): Reading<T> {
        val samples = required.map { snapshot.samples[it] ?: return missing(required) }
        val value = build() ?: return Reading.Unavailable(Reading.Reason.NO_DATA)
        return Reading.Value(value, samples.minOf { it.at })
    }

    private fun <T> oldest(any: List<Signal>, build: () -> T): Reading<T> {
        val times = any.mapNotNull { snapshot.samples[it]?.at }
        return if (times.isEmpty()) missing(any) else Reading.Value(build(), times.min())
    }

    private fun <T> newest(any: List<Signal>, build: () -> T): Reading<T> {
        val times = any.mapNotNull { snapshot.samples[it]?.at }
        return if (times.isEmpty()) missing(any) else Reading.Value(build(), times.max())
    }

    private fun missing(signals: List<Signal>): Reading.Unavailable = Reading.Unavailable(
        if (signals.all { it in snapshot.absent }) Reading.Reason.NOT_SUPPORTED else Reading.Reason.NO_DATA,
    )

    /** Необязательное значение. Если сигнал замолчал, старое число не выдаётся за текущее. */
    private fun value(signal: Signal): Double? = snapshot.samples[signal]
        ?.takeIf { Duration.between(it.at, now).toMillis() <= signal.tier.periodMs * MISSED_READS }?.value
        ?: snapshot.samples[signal]?.value.takeIf { signal in KEEP_WHEN_SILENT }

    /**
     * Последнее известное значение для зарядки. Живёт столько же, сколько сама группа, `StalenessPolicy.battery`.
     * Свежее «кабеля нет» отменяет старые признаки: зарядка закончилась.
     */
    private fun held(signal: Signal): Double? =
        if (whole(Signal.CHARGE_GUN) == GUN_NONE) {
            value(signal)
        } else {
            snapshot.samples[signal]?.takeIf { Duration.between(it.at, now) <= CHARGING_HOLD }?.value
        }

    private fun whole(signal: Signal): Int? = value(signal)?.toInt()

    private fun flag(signal: Signal, on: Int): Boolean? = whole(signal)?.let { it == on }

    /** На Song Plus уровней два, на других моделях до пяти. Модель знает 0, 1 и 2. */
    private fun seatLevel(signal: Signal): Int? = whole(signal)?.coerceAtMost(2)

    private companion object {
        const val GEAR_P = 1.0
        const val GUN_NONE = 1
        const val GUN_AC = 2
        const val GUN_DC = 3
        const val GUN_AC_DC = 4
        const val BMS_CHARGING = 1
        const val CHARGING_POWER_KW = -0.5f
        const val AC_LIMIT_KW = 12f
        const val MISSED_READS = 5
        val CHARGING_HOLD: Duration = StalenessPolicy.DEFAULT.battery

        /**
         * Обязательные сигналы групп: их возраст виден по самой группе, поэтому число
         * остаётся на экране и отмечается устаревшим, а не пропадает.
         */
        val KEEP_WHEN_SILENT = setOf(
            Signal.SOC, Signal.HV_VOLTS, Signal.AC_ON, Signal.OUTSIDE_TEMP, Signal.DAY_NIGHT,
            Signal.DOOR_FL, Signal.DOOR_FR, Signal.DOOR_RL, Signal.DOOR_RR,
            Signal.WINDOW_FL, Signal.WINDOW_FR, Signal.WINDOW_RL, Signal.WINDOW_RR,
        )
        val TECHNICAL = listOf(
            Signal.ODOMETER, Signal.BATTERY_HEALTH, Signal.BATTERY_MIN_TEMP, Signal.CELL_MIN_VOLTS,
            Signal.AUX_VOLTS, Signal.MOTOR_FRONT_TEMP, Signal.INVERTER_FRONT_TEMP,
        )

        /** Имён этих сигналов в прошивке пока не знаем, читать их нечем. */
        val NEVER_READ = setOf(VehicleSignal.SUNSHADE, VehicleSignal.CHARGING_TIME)
    }
}
