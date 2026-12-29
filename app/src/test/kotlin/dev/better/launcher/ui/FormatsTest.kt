package dev.better.launcher.ui

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalTime

class FormatsTest {

    @Test
    fun `numbers follow russian rules`() {
        assertEquals("−4", Numbers.whole(-4))
        assertEquals("1240", Numbers.whole(1240))
        assertEquals("18\u00A0240", Numbers.whole(18_240))
        assertEquals("1\u00A0234\u00A0567", Numbers.whole(1_234_567))
        assertEquals("20,9", Numbers.decimal(20.9f))
        assertEquals("0,0", Numbers.decimal(-0.04f))
        assertEquals("120", Numbers.short(120f))
        assertEquals("3,2", Numbers.short(3.2f))
    }

    @Test
    fun `clock in both formats`() {
        assertEquals("09:41", clockText(LocalTime.of(9, 41), use24Hour = true))
        assertEquals("9:41", clockText(LocalTime.of(9, 41), use24Hour = false))
        assertEquals("12:05", clockText(LocalTime.of(0, 5), use24Hour = false))
        assertEquals("1:05", clockText(LocalTime.of(13, 5), use24Hour = false))
    }
}
