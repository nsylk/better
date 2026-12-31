package dev.better.core.vehicle.charge

import dev.better.core.vehicle.car.CarSpecs
import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.model.freshOrNull
import dev.better.core.vehicle.model.valueOrNull
import java.time.LocalDate
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.min

/** Источник заряда для оценки времени. */
data class ChargerProfile(val powerKw: Float, val isDc: Boolean) {
    companion object {
        val FAST = ChargerProfile(powerKw = 120f, isDc = true)
    }
}

/** Как получен запас хода. Порядок совпадает с порядком попыток. */
enum class RangeSource {
    /** Энергия, делённая на средний расход за последние 50 км. */
    CONSUMPTION,

    /** Число с приборки: расхода ещё нет. */
    CLUSTER,

    /** Паспортный запас × процент заряда: ни расхода, ни приборки ещё не было ни разу. */
    RATED,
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
    /** `null`, если машина не отдаёт энергию, а ёмкость неизвестна. */
    val energyKwh: Float?,
    /** Запас для экрана. Откуда он взят, говорит [rangeSource]. */
    val rangeKm: Int?,
    val rangeSource: RangeSource?,
    /** Только расчёт по расходу. */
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
    /** Процент свежий, а запас держится на старом числе: машина перестала его отдавать. */
    val isRangeStale: Boolean = false,
    /** То же про [energyKwh]. */
    val isEnergyStale: Boolean = false,
)

/** Расчёты раздела 4.1 спецификации. Чистые функции, без часов и системы. */
object ChargeCalculator {

    const val DEFAULT_THRESHOLD_PERCENT = 20

    /** При меньшем среднем пробеге день зарядки не предсказывается. */
    const val MIN_DAILY_KM = 5f

    /** Дальше месяца прогноз по семи дням смысла не имеет. */
    private const val MAX_DAYS = 30

    private const val SOC_ROUNDING = 0.5f

    /** Доля пика машины по участкам заряда: до 50 %, до 80 %, до 100 %. */
    private val DC_CURVE = listOf(50f to 1.0f, 80f to 0.6f, 100f to 0.25f)

    fun energyKwh(socPercent: Float, capacityKwh: Float): Float =
        socPercent.coerceIn(0f, 100f) / 100f * capacityKwh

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
     * Минуты от [socPercent] до [targetPercent]. На быстрой станции машина берёт меньшее из двух:
     * мощность станции и свой пик, который снижается к концу. От сети переменного тока мощность
     * постоянна: это измеренное или заданное владельцем число. Прогрев и потери не учитываются.
     */
    fun minutesToTarget(
        socPercent: Float,
        targetPercent: Int,
        charger: ChargerProfile,
        car: CarSpecs,
    ): Int? {
        if (targetPercent !in 1..100) return null
        if (socPercent >= targetPercent) return 0
        if (charger.powerKw <= 0f || car.capacityKwh <= 0f || car.fastChargeKw <= 0f) return null

        var hours = 0f
        var from = socPercent.coerceAtLeast(0f)
        for ((segmentEnd, share) in DC_CURVE) {
            val to = min(segmentEnd, targetPercent.toFloat())
            if (to <= from) continue
            val powerKw = if (charger.isDc) min(charger.powerKw, car.fastChargeKw * share) else charger.powerKw
            hours += energyKwh(to - from, car.capacityKwh) / powerKw
            from = to
        }
        return ceil(hours * 60f).toInt()
    }

    /**
     * `null`, если процент заряда неизвестен: страница показывает «нет данных».
     * [car] `null`, пока владелец не выбрал автомобиль: времени зарядки тогда нет.
     *
     * Способ, которым считается запас, зависит от того, что машина отдавала хотя бы раз, а не от того,
     * что свежо сейчас. Запас не растёт оттого, что пропали данные: завышенный хуже прочерка.
     */
    fun summary(
        state: VehicleState,
        today: LocalDate,
        thresholdPercent: Int = DEFAULT_THRESHOLD_PERCENT,
        car: CarSpecs?,
        fast: ChargerProfile = ChargerProfile.FAST,
    ): ChargeSummary? {
        val reading = state.battery.valueOrNull() ?: return null
        val stats = state.stats.valueOrNull()
        val byCapacity = car?.let { energyKwh(reading.socPercent, it.capacityKwh) }
        val rated = car?.let { it.ratedRangeKm * reading.socPercent.coerceIn(0f, 100f) / 100f }
        // Заряд падает, а число застыло: расчёт от процента служит потолком, поднять его он не может.
        val soc = reading.socPercent
        val energy = reading.energyKwh?.takeUnless { reading.isEnergyOld && isAbove(it, byCapacity, soc) } ?: byCapacity
        val cluster = reading.clusterRangeKm?.toFloat()?.let { held ->
            if (reading.isClusterRangeOld && isAbove(held, rated, soc)) rated else held
        }
        val range = energy?.let { estimatedRangeKm(it, stats?.last50KmConsumption) }
        val shown = range?.let { RangeSource.CONSUMPTION to it }
            ?: cluster?.let { RangeSource.CLUSTER to it }
            ?: rated?.takeUnless { reading.hasRangeHistory }?.let { RangeSource.RATED to it }
        // Ёмкость × свежий процент — обычный расчёт, помечать нечего.
        val isEnergyHeld = reading.isEnergyOld && energy == reading.energyKwh
        val toThreshold = range?.let { kmToThreshold(it, reading.socPercent, thresholdPercent) }
        val isBelow = reading.socPercent <= thresholdPercent
        return ChargeSummary(
            socPercent = reading.socPercent,
            energyKwh = energy,
            // Километры округляются вниз: лучше обещать меньше.
            rangeKm = shown?.let { floor(it.second).toInt() },
            rangeSource = shown?.first,
            estimatedRangeKm = range?.let { floor(it).toInt() },
            clusterRangeKm = reading.clusterRangeKm,
            thresholdPercent = thresholdPercent,
            kmToThreshold = toThreshold?.let { floor(it).toInt() },
            consumptionKwhPer100Km = stats?.last50KmConsumption,
            advice = if (isBelow) ChargeAdvice.Today else advice(toThreshold, stats?.averageDailyKm, today),
            minutesTo80Fast = car?.let { minutesToTarget(reading.socPercent, 80, fast, it) },
            minutesTo100Home = car?.let {
                minutesToTarget(reading.socPercent, 100, ChargerProfile(it.homeChargeKw, isDc = false), it)
            },
            isBelowThreshold = isBelow,
            isStale = state.battery.freshOrNull() == null,
            isEnergyStale = isEnergyHeld,
            isRangeStale = when (shown?.first) {
                RangeSource.CONSUMPTION -> isEnergyHeld
                // Паспортный потолок мягче настоящей езды: это «не больше», а не ответ приборки.
                RangeSource.CLUSTER -> reading.isClusterRangeOld
                RangeSource.RATED, null -> false
            },
        )
    }

    /** Процент приходит округлённым, поэтому настоящий заряд может быть на полпроцента выше. */
    private fun isAbove(held: Float, fresh: Float?, socPercent: Float): Boolean = when {
        fresh == null -> false
        socPercent <= 0f -> held > 0f
        else -> held > fresh * (socPercent + SOC_ROUNDING) / socPercent
    }
}
