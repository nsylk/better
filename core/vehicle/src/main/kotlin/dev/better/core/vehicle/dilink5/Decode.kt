// Адреса, кодировки и наблюдения о прошивках перенесены из BYDMate
// (https://github.com/AndyShaman/BYDMate, коммит 06ecc00, файлы ParamDecoder.kt, SentinelDecoder.kt, HvCurrent.kt).
// Copyright AndyShaman. Лицензия GPL-3.0-or-later, см. LICENSE в корне.

package dev.better.core.vehicle.dilink5

/**
 * Перевод ответа `autoservice` в число. Служебные слова и значения вне физических границ дают `null`:
 * лучше прочерк, чем выдуманное число.
 */
internal sealed interface Decode {

    /** Код вызова `autoservice`: 5 — целое, 7 — вещественное. */
    val transact: Int

    /** [isMoved] — адрес взят из каталога и отличается от известного. */
    fun decode(word: Int, isMoved: Boolean): Double?

    data class Whole(val range: IntRange, val offset: Int = 0, val absent: Int? = null) : Decode {
        override val transact get() = INT
        override fun decode(word: Int, isMoved: Boolean): Double? =
            word.takeUnless { it in SENTINELS || it == absent }
                ?.let { it + offset }?.takeIf { it in range }?.toDouble()
    }

    data class Scaled(
        val scale: Double,
        /** Множитель для адреса из каталога, если он другой. */
        val movedScale: Double = scale,
        val range: ClosedFloatingPointRange<Double>,
    ) : Decode {
        override val transact get() = INT
        override fun decode(word: Int, isMoved: Boolean): Double? =
            word.takeUnless { it in SENTINELS }
                ?.let { it * (if (isMoved) movedScale else scale) }?.takeIf { it in range }
    }

    data class Real(val range: ClosedFloatingPointRange<Double>, val absent: Double? = null) : Decode {
        override val transact get() = FLOAT
        override fun decode(word: Int, isMoved: Boolean): Double? {
            // Вместо числа с плавающей точкой может прийти служебное целое слово.
            if (word in SENTINELS) return null
            val value = Float.fromBits(word)
            if (!value.isFinite() || value == NOT_INITIALIZED) return null
            return value.toDouble().takeIf { it in range && it != absent }
        }
    }

    /** Ток батареи целым словом: `(слово − 5000) / 10` ампер. */
    data object OffsetCurrent : Decode {
        private const val ZERO = 5000
        private const val LIMIT_AMPS = 1000.0
        override val transact get() = INT
        override fun decode(word: Int, isMoved: Boolean): Double? {
            if (word == 0 || word in SENTINELS) return null
            return ((word - ZERO) / 10.0).takeIf { it in -LIMIT_AMPS..LIMIT_AMPS }
        }
    }

    companion object {
        const val INT = 5
        const val FLOAT = 7

        /** Связи с блоком нет. На машине, где функции нет вовсе, приходит то же слово. */
        const val LINK_ERROR = 0x0000FFFF
        private const val NOT_READY = 0x000FFFFF
        private const val WRONG_TYPE = -10013
        private const val WRONG_DIRECTION = -10011
        private const val NOT_INITIALIZED = -1.0f
        val SENTINELS = setOf(LINK_ERROR, NOT_READY, WRONG_TYPE, WRONG_DIRECTION)
    }
}
