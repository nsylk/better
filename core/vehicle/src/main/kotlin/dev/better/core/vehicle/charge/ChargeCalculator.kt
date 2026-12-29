package dev.better.core.vehicle.charge

import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.model.freshOrNull
import dev.better.core.vehicle.model.valueOrNull
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/** Параметры машины. Значения взяты для Song Plus EV 71,8 кВт·ч и требуют сверки с комплектацией. */
data class BatteryProfile(
    val usableCapacityKwh: Float = 71.8f,
    val maxDcKw: Float = 115f,
    val maxAcKw: Float = 7f,
)

/** Зарядная станция для оценки времени. */
data class ChargerProfile(val powerKw: Float, val isDc: Boolean) {
    companion object {
        val FAST = ChargerProfile(powerKw = 120f, isDc = true)
        val HOME = ChargerProfile(powerKw = 7f, isDc = false)
    }
}

/** Вывод словами на странице «Заряд». */
sealed interface ChargeAdvice {
    /** Данных мало или пробег меньше 5 км в день: вывод не показывается. */
    data object None : ChargeAdvice

    /** Заряд уже на пороге или ниже, либо до порога меньше одного среднего дня. */
    data object Today : ChargeAdvice

    /** Последний день, когда средний пробег ещё укладывается в остаток до порога. */
    data class OnDay(val date: LocalDate, val daysLeft: Int) : ChargeAdvice
}

/** Готовые числа для страницы «Заряд» и кольца в меню. `null` означает «посчитать нельзя». */
data class ChargeSummary(
    val socPercent: Float,
    val energyKwh: Float,
    val estimatedRangeKm: Int?,
    val clusterRangeKm: Int?,
    val thresholdPercent: Int,
    val kmToThreshold: Int?,
    val consumptionKwhPer100Km: Float?,
    val advice: ChargeAdvice,
    val minutesTo80Fast: Int?,
    val minutesTo100Home: Int?,
    val isBelowThreshold: Boolean,
    /** Числа посчитаны по устаревшим данным. */
    val isStale: Boolean,
)

/** Расчёты раздела 4.1 спецификации. Чистые функции, без часов и системы. */
object ChargeCalculator {

    const val DEFAULT_THRESHOLD_PERCENT = 20

    /** При меньшем среднем пробеге день зарядки не предсказывается. */
    const val MIN_DAILY_KM = 5f

    /** Дальше месяца прогноз по семи дням смысла не имеет. */
    private const val MAX_DAYS = 30

    /** Доля мощности быстрой зарядки по участкам заряда: до 50 %, до 80 %, до 100 %. */
    private val DC_CURVE = listOf(50f to 1.0f, 80f to 0.6f, 100f to 0.25f)
    private val AC_CURVE = listOf(100f to 1.0f)

    fun energyKwh(socPercent: Float, usableCapacityKwh: Float): Float =
        socPercent.coerceIn(0f, 100f) / 100f * usableCapacityKwh

    /** Энергия в батарее, делённая на средний расход за последние 50 км. */
    fun estimatedRangeKm(energyKwh: Float, consumptionKwhPer100Km: Float?): Float? {
        if (consumptionKwhPer100Km == null || consumptionKwhPer100Km <= 0f || energyKwh < 0f) return null
        return energyKwh / consumptionKwhPer100Km * 100f
    }

    /** Километры, которые можно проехать до порога. Ниже порога — ноль. */
    fun kmToThreshold(estimatedRangeKm: Float, socPercent: Float, thresholdPercent: Int): Float {
        if (socPercent <= thresholdPercent || socPercent <= 0f) return 0f
        return estimatedRangeKm * (socPercent - thresholdPercent) / socPercent
    }

    /** Полных дней до порога. `null`, если средний пробег меньше [MIN_DAILY_KM]. */
    fun daysToThreshold(kmToThreshold: Float, averageDailyKm: Float?): Int? {
        if (averageDailyKm == null || averageDailyKm < MIN_DAILY_KM) return null
        return floor(kmToThreshold / averageDailyKm).toInt().coerceAtLeast(0)
    }

    fun advice(kmToThreshold: Float?, averageDailyKm: Float?, today: LocalDate): ChargeAdvice {
        if (kmToThreshold == null) return ChargeAdvice.None
        if (kmToThreshold <= 0f) return ChargeAdvice.Today
        val days = daysToThreshold(kmToThreshold, averageDailyKm) ?: return ChargeAdvice.None
        return when {
            days == 0 -> ChargeAdvice.Today
            days > MAX_DAYS -> ChargeAdvice.None
            else -> ChargeAdvice.OnDay(today.plusDays(days.toLong()), days)
        }
    }

    /**
     * Минуты от [socPercent] до [targetPercent]. Мощность ограничена машиной и снижается
     * к концу быстрой зарядки. Прогрев батареи и потери не учитываются, это оценка.
     */
    fun minutesToTarget(
        socPercent: Float,
        targetPercent: Int,
        charger: ChargerProfile,
        battery: BatteryProfile = BatteryProfile(),
    ): Int? {
        if (targetPercent !in 1..100) return null
        if (socPercent >= targetPercent) return 0
        val powerKw = min(charger.powerKw, if (charger.isDc) battery.maxDcKw else battery.maxAcKw)
        if (powerKw <= 0f || battery.usableCapacityKwh <= 0f) return null

        var hours = 0f
        var from = socPercent.coerceAtLeast(0f)
        for ((segmentEnd, share) in if (charger.isDc) DC_CURVE else AC_CURVE) {
            val to = min(segmentEnd, targetPercent.toFloat())
            if (to <= from) continue
            hours += energyKwh(to - from, battery.usableCapacityKwh) / (powerKw * share)
            from = to
        }
        return ceil(hours * 60f).toInt()
    }

    /** `null`, если процент заряда неизвестен: страница показывает «нет данных». */
    fun summary(
        state: VehicleState,
        today: LocalDate,
        thresholdPercent: Int = DEFAULT_THRESHOLD_PERCENT,
        battery: BatteryProfile = BatteryProfile(),
        fast: ChargerProfile = ChargerProfile.FAST,
        home: ChargerProfile = ChargerProfile.HOME,
    ): ChargeSummary? {
        val reading = state.battery.valueOrNull() ?: return null
        val stats = state.stats.valueOrNull()
        val energy = reading.energyKwh ?: energyKwh(reading.socPercent, battery.usableCapacityKwh)
        val range = estimatedRangeKm(energy, stats?.last50KmConsumption)
        val toThreshold = range?.let { kmToThreshold(it, reading.socPercent, thresholdPercent) }
        val isBelow = reading.socPercent <= thresholdPercent
        return ChargeSummary(
            socPercent = reading.socPercent,
            energyKwh = energy,
            estimatedRangeKm = range?.roundToInt(),
            clusterRangeKm = reading.clusterRangeKm,
            thresholdPercent = thresholdPercent,
            // Вниз: до порога лучше обещать меньше.
            kmToThreshold = toThreshold?.let { floor(it).toInt() },
            consumptionKwhPer100Km = stats?.last50KmConsumption,
            advice = if (isBelow) ChargeAdvice.Today else advice(toThreshold, stats?.averageDailyKm, today),
            minutesTo80Fast = minutesToTarget(reading.socPercent, 80, fast, battery),
            minutesTo100Home = minutesToTarget(reading.socPercent, 100, home, battery),
            isBelowThreshold = isBelow,
            isStale = state.battery.freshOrNull() == null,
        )
    }
}
