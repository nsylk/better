package dev.better.core.data.settings

import dev.better.core.vehicle.car.CarField
import java.math.BigDecimal
import java.math.RoundingMode

/**
 * Как характеристика показывается и вводится. Границы и число знаков заданы только здесь.
 * Хранятся кВт·ч, кВт, км и кПа; у давления показанная единица может быть другой.
 */
data class CarFieldFormat(
    val min: Float,
    val max: Float,
    val decimals: Int,
    private val perUnit: Float = 1f,
) {
    operator fun contains(shown: Float): Boolean = shown.isFinite() && shown in min..max

    /** Округлено до [decimals]. */
    fun toShown(stored: Float): Float = (stored / perUnit).rounded(decimals)

    /** Без хвоста после умножения: 2,3 бар это ровно 230 кПа. */
    internal fun toStored(shown: Float): Float =
        if (perUnit == 1f) shown.rounded(decimals) else (shown.rounded(decimals) * perUnit).rounded(STORED_DECIMALS)

    private companion object {
        const val STORED_DECIMALS = 2
    }
}

/** [unit] важна только для давления. */
fun CarField.format(unit: PressureUnit): CarFieldFormat = when (this) {
    CarField.CAPACITY -> CarFieldFormat(40f, 110f, decimals = 2)
    CarField.FAST_CHARGE -> CarFieldFormat(30f, 300f, decimals = 0)
    CarField.HOME_CHARGE -> CarFieldFormat(1f, 22f, decimals = 1)
    CarField.RATED_RANGE -> CarFieldFormat(200f, 1000f, decimals = 0)
    CarField.LOW_PRESSURE -> when (unit) {
        PressureUnit.BAR -> CarFieldFormat(1.8f, 2.6f, decimals = 1, perUnit = 100f)
        PressureUnit.KPA -> CarFieldFormat(180f, 260f, decimals = 0)
        PressureUnit.PSI -> CarFieldFormat(26f, 38f, decimals = 0, perUnit = KPA_PER_PSI)
    }
}

/** Хранимое число видно в границах хотя бы одной единицы: 26 psi это 1,79 бар, и это допустимо. */
internal fun CarField.accepts(stored: Float): Boolean =
    PressureUnit.entries.any { unit -> format(unit).let { it.toShown(stored) in it } }

private fun Float.rounded(decimals: Int): Float =
    if (isFinite()) BigDecimal(toString()).setScale(decimals, RoundingMode.HALF_UP).toFloat() else this

private const val KPA_PER_PSI = 6.894757f
