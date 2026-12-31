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
        /** `null` на 100 %: заряжаться дальше некуда. */
        val goal: ChargeGoal?,
        val powerKw: Float?,
        val rangeKm: Int?,
        val energyKwh: Float?,
        /** `null` и тогда, когда 100 % уже стоит целью. */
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
    // Устарело всё: об этом говорит вся страница, отдельная пометка у запаса не нужна.
    val isRangeStale = summary.isRangeStale && !summary.isStale
    val isEnergyStale = summary.isEnergyStale && !summary.isStale
    val charging = vehicle.charging.freshOrNull()?.takeIf { it.isCharging }
    if (charging != null && !summary.isStale) {
        val car = settings.vehicle.car.specs
        val goal = charging.goal(summary, car)
        return ChargePageState.Charging(
            percent = summary.socPercent.roundToInt(),
            goal = goal,
            powerKw = charging.powerKw,
            rangeKm = summary.rangeKm,
            energyKwh = summary.energyKwh,
            minutesTo100 = charging.minutesTo(100, summary, car).takeIf { goal != null && goal.percent < 100 },
            isRangeStale = isRangeStale,
            isEnergyStale = isEnergyStale,
        )
    }
    val stats = vehicle.stats.valueOrNull()
    return ChargePageState.Level(
        percent = summary.socPercent.roundToInt(),
        rangeKm = summary.rangeKm,
        clusterRangeKm = summary.clusterRangeKm.takeIf {
            summary.rangeSource == RangeSource.CONSUMPTION && vehicle.battery.valueOrNull()?.isClusterRangeOld != true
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

/** До какого процента идёт зарядка и сколько осталось. [minutes] `null`, если посчитать не из чего. */
data class ChargeGoal(val percent: Int, val minutes: Int?)

/**
 * Цель зарядки, одна и та же на странице, в виджете и в меню. Свою цель машина уже прошла — следующая 100 %,
 * и время до неё считаем сами: время от машины относится к её цели.
 */
fun Charging.goal(summary: ChargeSummary, car: CarSpecs?): ChargeGoal? {
    val percent = summary.socPercent.roundToInt()
    val own = targetPercent ?: DEFAULT_TARGET
    return when {
        percent >= 100 -> null
        percent < own -> ChargeGoal(own, minutesToTarget?.coerceAtLeast(1) ?: minutesTo(own, summary, car))
        else -> ChargeGoal(100, minutesTo(100, summary, car))
    }
}

/** Меньше минуты — это «1 мин»: «0 мин» выглядит так, будто всё закончилось. */
private fun Charging.minutesTo(percent: Int, summary: ChargeSummary, car: CarSpecs?): Int? {
    val charger = ChargerProfile(powerKw ?: return null, isDc = status == ChargingStatus.DC)
    return ChargeCalculator.minutesToTarget(summary.socPercent, percent, charger, car ?: return null)?.coerceAtLeast(1)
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
