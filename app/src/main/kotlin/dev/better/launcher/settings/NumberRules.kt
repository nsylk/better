package dev.better.launcher.settings

import java.math.BigDecimal
import java.math.RoundingMode

/** Что набрано в поле. */
sealed interface NumberEntry {
    data object Empty : NumberEntry

    data object OutOfRange : NumberEntry

    data class Valid(val number: BigDecimal) : NumberEntry
}

/**
 * Число, которое владелец набирает сам.
 *
 * @param places сколько знаков можно набрать после запятой
 */
data class NumberRules(val from: BigDecimal, val to: BigDecimal, val places: Int) {

    constructor(range: IntRange, places: Int) : this(range.first.toBigDecimal(), range.last.toBigDecimal(), places)

    private val shape = Regex(
        "\\d{0,${to.toBigInteger().toString().length}}" + if (places > 0) "(,\\d{0,$places})?" else "",
    )

    /** Текст после нажатия клавиши, `null` — такой символ набрать нельзя. Точка и запятая равны. */
    fun typed(text: String): String? = text.replace('.', ',').takeIf(shape::matches)

    fun entry(text: String): NumberEntry {
        if (text.isBlank()) return NumberEntry.Empty
        val number = text.replace(',', '.').toBigDecimalOrNull() ?: return NumberEntry.OutOfRange
        return if (number in from..to) NumberEntry.Valid(number) else NumberEntry.OutOfRange
    }

    /** Без лишних нулей: `87,04`, `87,5`, `87`. */
    fun text(number: BigDecimal): String =
        number.setScale(places, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString().replace('.', ',')

    companion object {
        val Capacity = NumberRules(40..110, places = 2)
    }
}
