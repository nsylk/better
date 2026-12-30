package dev.better.launcher.settings

import org.junit.Assert.assertEquals
import dev.better.core.data.settings.PressureUnit
import dev.better.core.vehicle.car.CarField
import org.junit.Assert.assertNull
import org.junit.Test

class NumberRulesTest {
    private val capacity = NumberRules.of(CarField.CAPACITY, PressureUnit.BAR)
    private fun pressure(unit: PressureUnit) = NumberRules.of(CarField.LOW_PRESSURE, unit)

    private fun valid(text: String) = NumberEntry.Valid(text.toBigDecimal())

    @Test
    fun `comma and dot are the same`() {
        assertEquals("87,04", capacity.typed("87.04"))
        assertEquals("87,04", capacity.typed("87,04"))
        assertEquals(valid("87.04"), capacity.entry("87,04"))
        assertEquals(valid("71.8"), capacity.entry("71,8"))
    }

    @Test
    fun `only a number can be typed`() {
        for (text in listOf("abc", "87,045", "8,7,0", "-87", "87 ", "1100")) assertNull(text, capacity.typed(text))
        assertEquals("", capacity.typed(""))
        assertEquals("87,", capacity.typed("87,"))
        assertNull(NumberRules.of(CarField.FAST_CHARGE, PressureUnit.BAR).typed("140,"))
    }

    @Test
    fun `value out of range is not saved`() {
        for (text in listOf("0", "39", "39,99", "110,01", "111", ",", "2", "39,", "200")) {
            assertEquals(text, NumberEntry.OutOfRange, capacity.entry(text))
        }
        assertEquals(valid("40"), capacity.entry("40"))
        assertEquals(valid("110"), capacity.entry("110"))
        assertEquals(NumberEntry.Empty, capacity.entry(""))
    }

    @Test
    fun `hint waits while the number can still become right`() {
        // «8» на пути к «87», «1» и «11» на пути к «110», «10» — к «100».
        for (text in listOf("8", "1", "10", "11")) assertEquals(text, NumberEntry.Unfinished, capacity.entry(text))
        val home = NumberRules.of(CarField.HOME_CHARGE, PressureUnit.BAR)
        assertEquals(NumberEntry.OutOfRange, home.entry("0"))
        assertEquals(NumberEntry.OutOfRange, home.entry("23"))
        val bar = pressure(PressureUnit.BAR)
        assertEquals(NumberEntry.Unfinished, bar.entry("1"))
        assertEquals(NumberEntry.Unfinished, bar.entry("1,"))
        assertEquals(NumberEntry.OutOfRange, bar.entry("1,7"))
        assertEquals(NumberEntry.OutOfRange, bar.entry("3"))
        assertEquals(NumberEntry.Unfinished, NumberRules.of(CarField.RATED_RANGE, PressureUnit.BAR).entry("60"))
    }

    @Test
    fun `pressure is typed in the shown units`() {
        fun range(unit: PressureUnit) = pressure(unit).let { "${it.text(it.from)}–${it.text(it.to)}" }
        assertEquals(listOf("1,8–2,6", "180–260", "26–38"), PressureUnit.entries.map(::range))
        // У давления в барах всегда один знак, как у колёс.
        assertEquals("2,0", pressure(PressureUnit.BAR).text("2".toBigDecimal()))
        assertNull(pressure(PressureUnit.BAR).typed("2,15"))
    }

    @Test
    fun `extra zeros are not shown`() {
        assertEquals("87,04", capacity.text(87.04f.toString().toBigDecimal()))
        assertEquals("87,5", capacity.text("87.50".toBigDecimal()))
        assertEquals("87", capacity.text("87.00".toBigDecimal()))
        assertEquals("100", capacity.text("100".toBigDecimal()))
    }
}
