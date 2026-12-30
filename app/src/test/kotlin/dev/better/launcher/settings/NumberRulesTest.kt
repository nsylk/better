package dev.better.launcher.settings

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class NumberRulesTest {
    private val capacity = NumberRules.Capacity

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
        assertNull(NumberRules(30..300, places = 0).typed("140,"))
    }

    @Test
    fun `value out of range is not saved`() {
        for (text in listOf("0", "39", "39,99", "110,01", "111", ",")) {
            assertEquals(text, NumberEntry.OutOfRange, capacity.entry(text))
        }
        assertEquals(valid("40"), capacity.entry("40"))
        assertEquals(valid("110"), capacity.entry("110"))
        assertEquals(NumberEntry.Empty, capacity.entry(""))
    }

    @Test
    fun `extra zeros are not shown`() {
        assertEquals("87,04", capacity.text(87.04f.toString().toBigDecimal()))
        assertEquals("87,5", capacity.text("87.50".toBigDecimal()))
        assertEquals("87", capacity.text("87.00".toBigDecimal()))
        assertEquals("100", capacity.text("100".toBigDecimal()))
    }
}
