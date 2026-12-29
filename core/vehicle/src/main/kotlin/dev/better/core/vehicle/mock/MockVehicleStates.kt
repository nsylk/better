package dev.better.core.vehicle.mock

import dev.better.core.vehicle.model.Battery
import dev.better.core.vehicle.model.Charging
import dev.better.core.vehicle.model.ChargingStatus
import dev.better.core.vehicle.model.Climate
import dev.better.core.vehicle.model.DayNight
import dev.better.core.vehicle.model.DayStats
import dev.better.core.vehicle.model.Doors
import dev.better.core.vehicle.model.Drive
import dev.better.core.vehicle.model.DrivingStats
import dev.better.core.vehicle.model.Gear
import dev.better.core.vehicle.model.PowerState
import dev.better.core.vehicle.model.Reading
import dev.better.core.vehicle.model.Technical
import dev.better.core.vehicle.model.TrunkState
import dev.better.core.vehicle.model.Tyres
import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.model.WheelState
import dev.better.core.vehicle.model.Windows
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

/** Неподвижные снимки состояния: для превью, снимков экрана в тестах и как основа [MockVehicleSource]. */
object MockVehicleStates {

    /** Числа совпадают с макетами на холсте. */
    fun of(
        scenario: VehicleScenario,
        now: Instant,
        zone: ZoneId = ZoneId.systemDefault(),
    ): VehicleState {
        val normal = normal(now, now.atZone(zone).toLocalDate())
        fun <T> at(value: T) = Reading.Value(value, now)
        return when (scenario) {
            VehicleScenario.NORMAL -> normal
            VehicleScenario.CHARGING -> normal.copy(
                charging = at(CHARGING),
                drive = at(Drive(Gear.P, 0f, PowerState.CHARGING)),
                powerKw = at(-47f),
                technical = at(TECHNICAL.copy(batteryMinTempC = 26, batteryMaxTempC = 29)),
            )
            VehicleScenario.LOW_BATTERY -> normal.copy(
                battery = at(Battery(socPercent = 14f, clusterRangeKm = 56, energyKwh = 10f)),
            )
            VehicleScenario.DOOR_OPEN -> normal.copy(
                doors = at(Doors(frontLeftOpen = true, trunk = TrunkState.OPEN, locked = false)),
            )
            VehicleScenario.LOW_TYRE -> normal.copy(
                tyres = at(TYRES.copy(rearRight = WheelState(pressureKpa = 180, temperatureC = 31))),
            )
            VehicleScenario.NO_DATA -> VehicleState.unavailable(Reading.Reason.NO_DATA)
            VehicleScenario.STALE -> normal(now - STALE_AGE, now.atZone(zone).toLocalDate()).allStale()
        }
    }

    private fun normal(at: Instant, today: LocalDate): VehicleState {
        fun <T> reading(value: T) = Reading.Value(value, at)
        val week = WEEK_KM.mapIndexed { index, km ->
            DayStats(today.minusDays((WEEK_KM.lastIndex - index).toLong()), km, km * CONSUMPTION / 100f)
        }
        return VehicleState(
            battery = reading(Battery(socPercent = 62f, clusterRangeKm = 248, energyKwh = 44.5f)),
            charging = reading(Charging(ChargingStatus.UNPLUGGED)),
            tyres = reading(TYRES),
            doors = reading(Doors(locked = true)),
            windows = reading(Windows(sunshade = 0)),
            climate = reading(
                Climate(
                    acOn = true,
                    recirculation = false,
                    frontDefrost = false,
                    rearDefrost = false,
                    driverTempC = 22f,
                    cabinTempC = 21f,
                    steeringHeat = false,
                    driverSeatHeat = 2,
                    passengerSeatHeat = 0,
                ),
            ),
            outsideTempC = reading(-4f),
            drive = reading(Drive(Gear.P, 0f, PowerState.ON)),
            stats = reading(
                DrivingStats(
                    today = week.last(),
                    todayDriveMinutes = 52,
                    last50KmConsumption = CONSUMPTION,
                    consumptionSeries = CONSUMPTION_SERIES,
                    week = week,
                ),
            ),
            powerKw = reading(0f),
            technical = reading(TECHNICAL),
            dayNight = reading(DayNight.NIGHT),
        )
    }

    private fun VehicleState.allStale(): VehicleState = copy(
        battery = battery.stale(),
        charging = charging.stale(),
        tyres = tyres.stale(),
        doors = doors.stale(),
        windows = windows.stale(),
        climate = climate.stale(),
        outsideTempC = outsideTempC.stale(),
        drive = drive.stale(),
        stats = stats.stale(),
        powerKw = powerKw.stale(),
        technical = technical.stale(),
        dayNight = dayNight.stale(),
    )

    private fun <T> Reading<T>.stale(): Reading<T> = if (this is Reading.Value) copy(isStale = true) else this

    private val STALE_AGE: Duration = Duration.ofMinutes(10)
    private const val CONSUMPTION = 20.9f
    private val WEEK_KM = listOf(42f, 51f, 18f, 64f, 9f, 44f, 38f)
    private val CONSUMPTION_SERIES = listOf(19f, 21f, 24f, 20f, 25f, 22f, 19f, 23f, 20f, 18f, 22f, 21f)
    private val CHARGING = Charging(
        status = ChargingStatus.DC,
        powerKw = 47f,
        targetPercent = 80,
        minutesToTarget = 18,
        addedKwh = 12.4f,
        powerSeriesKw = listOf(18f, 42f, 58f, 61f, 60f, 59f, 57f, 55f, 53f, 51f, 49f, 47f),
    )
    private val TYRES = Tyres(
        frontLeft = WheelState(240, 24),
        frontRight = WheelState(240, 24),
        rearLeft = WheelState(230, 23),
        rearRight = WheelState(230, 23),
    )
    private val TECHNICAL = Technical(
        odometerKm = 12_480,
        batteryHealthPercent = 98f,
        batteryMinTempC = 18,
        batteryMaxTempC = 21,
        cellMinVolts = 3.262f,
        cellMaxVolts = 3.274f,
        auxVolts = 13.8f,
        motorTempC = 24,
        inverterTempC = 27,
    )
}
