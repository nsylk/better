package dev.better.core.vehicle.dilink5

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class DecodeTest {

    private fun Signal.read(word: Int) = decode.decode(word, isMoved = false)
    private fun Signal.read(value: Float) = read(value.toRawBits())

    @Test
    fun `service words are never shown as values`() {
        val words = listOf(65535, 1048575, -10013, -10011)
        Signal.entries.forEach { signal ->
            words.forEach { assertNull("$signal $it", signal.read(it)) }
        }
        assertNull(Signal.SOC.read(-1.0f))
        assertNull(Signal.SOC.read(Float.NaN))
    }

    @Test
    fun `values outside physical limits are dropped`() {
        assertEquals(62.0, Signal.SOC.read(62f)!!, 0.0)
        assertNull(Signal.SOC.read(140f))
        assertNull(Signal.RANGE_KM.read(2046))
        assertNull(Signal.REMAIN_KWH.read(128f))
        // Испорченный старший байт датчика: 1537 вместо 257.
        assertNull(Signal.TYRE_FL.read(1537))
        assertEquals(0.0, Signal.TYRE_FL.read(0)!!, 0.0)
        // -40 означает мотор, которого в машине нет.
        assertNull(Signal.MOTOR_REAR_TEMP.read(-40))
    }

    @Test
    fun `offsets and scales`() {
        assertEquals(11.0, Signal.BATTERY_MAX_TEMP.read(51)!!, 0.0)
        assertEquals(3.274, Signal.CELL_MAX_VOLTS.read(3274)!!, 0.0001)
    }

    /**
     * Пары «слово — амперы» сняты с Song Plus EV 2025. Из тестов BYDMate, коммит 06ecc00,
     * файл hv-current-int-songplus-429.txt. Copyright AndyShaman, GPL-3.0-or-later.
     */
    @Test
    fun `battery current of Song Plus EV 2025`() {
        val samples = mapOf(5018 to 1.8, 5012 to 1.2, 5330 to 33.0, 5788 to 78.8, 4414 to -58.6, 4785 to -21.5)
        samples.forEach { (word, amps) -> assertEquals(amps, Signal.HV_AMPS_WHOLE.read(word)!!, 0.001) }
        assertNull(Signal.HV_AMPS_WHOLE.read(0))
    }
}
