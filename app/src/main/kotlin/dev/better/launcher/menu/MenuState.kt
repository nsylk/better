package dev.better.launcher.menu

import dev.better.core.data.connectivity.RadioState
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.stations.StationsState
import dev.better.core.data.weather.WeatherCondition
import dev.better.core.data.weather.WeatherState
import dev.better.core.vehicle.car.CarSpecs
import dev.better.core.vehicle.charge.ChargeSummary
import dev.better.core.vehicle.model.AlertThresholds
import dev.better.core.vehicle.model.Reading
import dev.better.core.vehicle.model.VehicleAlert
import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.model.alerts
import dev.better.core.vehicle.model.freshOrNull
import dev.better.launcher.pages.minutesToGoal
import java.time.LocalDate
import java.time.LocalTime
import kotlin.math.roundToInt

/** Всё, что показывает меню. Равные состояния не перерисовываются, поэтому времени показаний здесь нет. */
data class MenuState(
    val time: LocalTime,
    val date: LocalDate,
    val use24HourClock: Boolean,
    val weather: MenuWeather,
    val charge: MenuCharge,
    val wifi: RadioUi,
    val bluetooth: RadioUi,
    /** Дверь, багажник, капот, низкое давление или перегрев шины. */
    val vehicleNeedsAttention: Boolean,
    val hasVehicleData: Boolean,
    val hasFreeStation: Boolean,
    val stationsOffline: Boolean,
)

sealed interface MenuWeather {
    data object Loading : MenuWeather
    data object Unavailable : MenuWeather
    data class Now(
        val temperatureC: Int,
        val condition: WeatherCondition,
        val isDay: Boolean,
        val isStale: Boolean,
    ) : MenuWeather
}

sealed interface MenuCharge {
    data object Loading : MenuCharge
    data object NoData : MenuCharge

    data class Level(
        val percent: Int,
        val rangeKm: Int?,
        val isLow: Boolean,
        val isStale: Boolean,
        /** Процент свежий, а запас посчитан по старому числу. */
        val isRangeStale: Boolean = false,
    ) : MenuCharge

    /** Зарядка занимает место погоды: мощность и время важнее. */
    data class Charging(val percent: Int, val powerKw: Int?, val minutesToTarget: Int?) : MenuCharge
}

enum class RadioUi { ON, OFF, PENDING, UNKNOWN }

fun radioUi(state: RadioState, commandInFlight: Boolean): RadioUi = when {
    commandInFlight || state == RadioState.TURNING -> RadioUi.PENDING
    state == RadioState.ON -> RadioUi.ON
    state == RadioState.OFF -> RadioUi.OFF
    else -> RadioUi.UNKNOWN
}

fun menuCharge(vehicle: VehicleState, summary: ChargeSummary?, car: CarSpecs?): MenuCharge {
    if (summary == null) {
        val reason = (vehicle.battery as? Reading.Unavailable)?.reason
        return if (reason == Reading.Reason.LOADING) MenuCharge.Loading else MenuCharge.NoData
    }
    val percent = summary.socPercent.roundToInt()
    val charging = vehicle.charging.freshOrNull()?.takeIf { it.isCharging }
    if (charging != null && !summary.isStale) {
        return MenuCharge.Charging(percent, charging.powerKw?.roundToInt(), charging.minutesToGoal(summary, car))
    }
    return MenuCharge.Level(
        percent = percent,
        rangeKm = summary.rangeKm,
        isLow = summary.isBelowThreshold,
        isStale = summary.isStale,
        isRangeStale = summary.isRangeStale,
    )
}

fun menuWeather(state: WeatherState): MenuWeather = when (state) {
    WeatherState.Loading -> MenuWeather.Loading
    is WeatherState.Error -> MenuWeather.Unavailable
    is WeatherState.Content -> MenuWeather.Now(
        temperatureC = state.weather.temperatureC.roundToInt(),
        condition = state.weather.condition,
        isDay = state.weather.isDay,
        isStale = state.isStale,
    )
}

/** Низкий заряд показывает кольцо, поэтому знак «!» на кнопке машины он не включает. */
fun VehicleState.needsAttention(thresholds: AlertThresholds = AlertThresholds()): Boolean =
    alerts(thresholds).any { it !is VehicleAlert.LowBattery }

@Suppress("LongParameterList")
fun menuState(
    settings: LauncherSettings,
    vehicle: VehicleState,
    summary: ChargeSummary?,
    weather: WeatherState,
    stations: StationsState,
    wifi: RadioUi,
    bluetooth: RadioUi,
    time: LocalTime,
    date: LocalDate,
) = MenuState(
    time = time,
    date = date,
    use24HourClock = settings.appearance.use24HourClock,
    weather = menuWeather(weather),
    charge = menuCharge(vehicle, summary, settings.vehicle.car.specs),
    wifi = wifi,
    bluetooth = bluetooth,
    vehicleNeedsAttention = vehicle.needsAttention(settings.vehicle.alertThresholds),
    hasVehicleData = vehicle.doors is Reading.Value || vehicle.tyres is Reading.Value || vehicle.battery is Reading.Value,
    hasFreeStation = stations.hasFree && !stations.hasError,
    stationsOffline = stations.hasError,
)
