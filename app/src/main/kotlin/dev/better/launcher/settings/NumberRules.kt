package dev.better.launcher.settings

import dev.better.core.data.settings.PressureUnit
import dev.better.core.data.settings.format
import dev.better.core.vehicle.car.CarField
import java.math.BigDecimal
import java.math.RoundingMode

/** Что набрано в поле. */
sealed interface NumberEntry {
    data object Empty : NumberEntry

    /** Вне границ, но следующие цифры могут это исправить: «8» на пути к «87». */
    data object Unfinished : NumberEntry

    /** Вне границ, и дописать уже нечего. */
    data object OutOfRange : NumberEntry

    data class Valid(val number: BigDecimal) : NumberEntry
}

/**
 * Число, которое владелец набирает сам.
 *
 * @param places сколько знаков можно набрать после запятой
 * @param keepsZeros «2,0», а не «2»: так пишут давление в барах
 */
data class NumberRules(
    val from: BigDecimal,
    val to: BigDecimal,
    val places: Int,
    val keepsZeros: Boolean = false,
) {
    private val digits = to.toBigInteger().toString().length

    private val shape = Regex("\\d{0,$digits}" + if (places > 0) "(,\\d{0,$places})?" else "")

    /** Текст после нажатия клавиши, `null` — такой символ набрать нельзя. Точка и запятая равны. */
    fun typed(text: String): String? = text.replace('.', ',').takeIf(shape::matches)

    fun entry(text: String): NumberEntry {
        if (text.isBlank()) return NumberEntry.Empty
        val number = text.replace(',', '.').toBigDecimalOrNull() ?: BigDecimal.ZERO
        return when {
            number in from..to -> NumberEntry.Valid(number)
            canStillFit(text, number) -> NumberEntry.Unfinished
            else -> NumberEntry.OutOfRange
        }
    }

    /** Попадёт ли в границы хоть одно число, которое начинается с [text]. */
    private fun canStillFit(text: String, number: BigDecimal): Boolean {
        val whole = text.substringBefore(',')
        val fraction = if (',' in text) text.substringAfter(',').length else null
        if (fraction != null) return overlaps(number, BigDecimal.ONE.movePointLeft(fraction))
        // Цифры после нуля числа не увеличивают: «05» никто не набирает.
        val more = if (whole.startsWith('0')) 0 else digits - whole.length
        return (0..more).any { overlaps(number.movePointRight(it), BigDecimal.ONE.movePointRight(it)) }
    }

    private fun overlaps(start: BigDecimal, length: BigDecimal): Boolean {
        val last = start + length - BigDecimal.ONE.movePointLeft(places)
        return start <= to && last >= from
    }

    /** Без лишних нулей: `87,04`, `87,5`, `87`. */
    fun text(number: BigDecimal): String {
        val rounded = number.setScale(places, RoundingMode.HALF_UP)
        return (if (keepsZeros) rounded else rounded.stripTrailingZeros()).toPlainString().replace('.', ',')
    }

    companion object {
        /** Границы и число знаков задаёт бэкенд. */
        fun of(field: CarField, unit: PressureUnit): NumberRules = field.format(unit).let { format ->
            NumberRules(
                format.min.exact(),
                format.max.exact(),
                format.decimals,
                keepsZeros = field == CarField.LOW_PRESSURE,
            )
        }
    }
}

/** Без хвоста двоичной дроби: 87,04, а не 87,0400009. */
fun Float.exact(): BigDecimal = toString().toBigDecimal()
