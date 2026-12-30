package dev.better.launcher.pages

import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.stations.StationItem
import dev.better.core.data.stations.StationsState
import dev.better.core.vehicle.car.CarSpecs
import dev.better.core.vehicle.charge.ChargeAdvice
import dev.better.core.vehicle.charge.ChargeCalculator
import dev.better.core.vehicle.charge.ChargeSummary
import dev.better.core.vehicle.charge.ChargerProfile
import dev.better.core.vehicle.charge.RangeSource
import dev.better.core.vehicle.model.Charging
import dev.better.core.vehicle.model.ChargingStatus
import dev.better.core.vehicle.model.Reading
import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.model.freshOrNull
import dev.better.core.vehicle.model.valueOrNull
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import kotlin.math.roundToInt

/** Страница «Заряд». Во время зарядки её место занимает [Charging]. */
sealed interface ChargePageState {

    /** Данных нет. [canConnect] — причина в доступе, и её можно устранить. */
    data class Missing(val isLoading: Boolean, val canConnect: Boolean) : ChargePageState

    data class Level(
        val percent: Int,
        val rangeKm: Int?,
        val clusterRangeKm: Int?,
        val thresholdPercent: Int,
        val isLow: Boolean,
        val advice: ChargeAdvice,
        val consumption: Float?,
        val consumptionSeries: List<Float>,
        val minutesTo80: Int?,
        val minutesTo100: Int?,
        /** Мощность, для которой посчитано [minutesTo100]: владелец меняет её в настройках. */
        val homeChargeKw: Float?,
        val kmToThreshold: Int?,
        val energyKwh: Float?,
        val nearestFree: StationItem?,
        /** Возраст данных в минутах, если они устарели. Меньше минуты не показывается. */
        val isStale: Boolean,
        val ageMinutes: Int?,
        /** Процент свежий, а запас посчитан по старому числу. Возраста у него нет. */
        val isRangeStale: Boolean = false,
        /** То же про энергию и километры до порога. */
        val isEnergyStale: Boolean = false,
    ) : ChargePageState

    data class Charging(
        val percent: Int,
        val targetPercent: Int,
        val minutesToTarget: Int?,
        val powerKw: Float?,
        val rangeKm: Int?,
        val energyKwh: Float?,
        val minutesTo100: Int?,
        val isRangeStale: Boolean = false,
        val isEnergyStale: Boolean = false,
    ) : ChargePageState
}

fun chargePageState(
    settings: LauncherSettings,
    vehicle: VehicleState,
    summary: ChargeSummary?,
    stations: StationsState,
    now: Instant,
): ChargePageState {
    if (summary == null) return vehicle.battery.missing()
    val battery = vehicle.battery.valueOrNull()
    // Устарело всё: об этом говорит вся страница, отдельная пометка у запаса не нужна.
    val isRangeStale = summary.isRangeStale && !summary.isStale
    val isEnergyStale = battery?.isEnergyOld == true && !summary.isStale
    val charging = vehicle.charging.freshOrNull()?.takeIf { it.isCharging }
    if (charging != null && !summary.isStale) {
        val car = settings.vehicle.car.specs
        val target = charging.targetPercent ?: DEFAULT_TARGET
        return ChargePageState.Charging(
            percent = summary.socPercent.roundToInt(),
            targetPercent = target,
            minutesToTarget = charging.minutesToGoal(summary, car),
            powerKw = charging.powerKw,
            rangeKm = summary.rangeKm,
            energyKwh = summary.energyKwh,
            minutesTo100 = charging.minutesTo(100, summary, car),
            isRangeStale = isRangeStale,
            isEnergyStale = isEnergyStale,
        )
    }
    val stats = vehicle.stats.valueOrNull()
    return ChargePageState.Level(
        percent = summary.socPercent.roundToInt(),
        rangeKm = summary.rangeKm,
        clusterRangeKm = summary.clusterRangeKm.takeIf {
            summary.rangeSource == RangeSource.CONSUMPTION && battery?.isClusterRangeOld != true
        },
        thresholdPercent = summary.thresholdPercent,
        isLow = summary.isBelowThreshold,
        // Совет по старым данным хуже, чем никакого.
        advice = if (summary.isStale) ChargeAdvice.None else summary.advice,
        consumption = summary.consumptionKwhPer100Km,
        consumptionSeries = stats?.consumptionSeries.orEmpty(),
        minutesTo80 = summary.minutesTo80Fast,
        minutesTo100 = summary.minutesTo100Home,
        homeChargeKw = settings.vehicle.car.specs?.homeChargeKw,
        kmToThreshold = summary.kmToThreshold,
        energyKwh = summary.energyKwh,
        nearestFree = stations.nearestFree.takeUnless { stations.hasError || stations.isStale },
        isStale = summary.isStale,
        ageMinutes = vehicle.battery.ageMinutes(now).takeIf { summary.isStale },
        isRangeStale = isRangeStale,
        isEnergyStale = isEnergyStale,
    )
}

private const val DEFAULT_TARGET = 80

/** Время до цели зарядки: от машины, а если она его не отдаёт — расчёт. Одно и то же на странице и в меню. */
fun Charging.minutesToGoal(summary: ChargeSummary, car: CarSpecs?): Int? =
    minutesToTarget ?: minutesTo(targetPercent ?: DEFAULT_TARGET, summary, car)

private fun Charging.minutesTo(percent: Int, summary: ChargeSummary, car: CarSpecs?): Int? {
    val charger = ChargerProfile(powerKw ?: return null, isDc = status == ChargingStatus.DC)
    return ChargeCalculator.minutesToTarget(summary.socPercent, percent, charger, car ?: return null)
}

private fun Reading<*>.missing(): ChargePageState.Missing {
    val reason = (this as? Reading.Unavailable)?.reason
    return ChargePageState.Missing(
        isLoading = reason == Reading.Reason.LOADING,
        canConnect = reason == Reading.Reason.NO_ACCESS || reason == Reading.Reason.NO_DATA,
    )
}

/** Возраст показания, `null` до первой минуты. */
fun Reading<*>.ageMinutes(now: Instant): Int? =
    (this as? Reading.Value)?.let { Duration.between(it.at, now).toMinutes().toInt() }?.takeIf { it >= 1 }

/** Как назвать день зарядки. */
sealed interface ChargeDay {
    data object Today : ChargeDay
    data object Tomorrow : ChargeDay
    data class Weekday(val date: LocalDate) : ChargeDay

    /** Дальше недели день недели уже неоднозначен. */
    data class OnDate(val date: LocalDate) : ChargeDay
}

fun ChargeAdvice.day(): ChargeDay? = when (this) {
    ChargeAdvice.None -> null
    ChargeAdvice.Today -> ChargeDay.Today
    is ChargeAdvice.OnDay -> when {
        daysLeft <= 0 -> ChargeDay.Today
        daysLeft == 1 -> ChargeDay.Tomorrow
        daysLeft < 7 -> ChargeDay.Weekday(date)
        else -> ChargeDay.OnDate(date)
    }
}
