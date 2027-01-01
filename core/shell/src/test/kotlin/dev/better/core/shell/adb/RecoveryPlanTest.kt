package dev.better.core.shell.adb

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class RecoveryPlanTest {

    private var now = 0L
    private val plan = RecoveryPlan { now }

    private fun isDue(network: Long? = 1, isAllowed: Boolean = false) = plan.isDue(network, isAllowed)

    @Test
    fun `first try waits only for wifi`() {
        assertFalse(isDue(network = null))
        assertTrue(isDue())
    }

    @Test
    fun `failed tries get rarer`() {
        val tries = mutableListOf<Long>()
        while (now < 3_600_000) {
            if (isDue()) {
                tries += now / 60_000
                plan.onFailed(1)
            }
            now += 60_000
        }
        assertEquals(listOf(0L, 1, 3, 8, 18, 28, 38, 48, 58), tries)
    }

    @Test
    fun `new network is a reason to try but not for a blinking one`() {
        plan.onFailed(1)
        now += 5_000
        assertFalse(isDue(network = 2))
        now += RecoveryPlan.SETTLE_MS
        assertTrue(isDue(network = 2))
        assertFalse("та же сеть ждёт своего срока", isDue(network = 1))
    }

    @Test
    fun `owner is asked once and the answer may come late`() {
        plan.onAsked(2)
        now += 3_600_000
        assertTrue(plan.isAskedIn(2))
        assertFalse(isDue(network = 2))
        assertTrue("разрешено позже", isDue(network = 2, isAllowed = true))
        assertTrue("другая сеть, там могли разрешить давно", isDue(network = 3))
        // Не вышло и с разрешением: дальше по обычному расписанию.
        plan.onFailed(2)
        assertFalse(isDue(network = 2, isAllowed = true))
        assertFalse(plan.isAskedIn(2))
    }

    @Test
    fun `working channel forgets old failures`() {
        plan.onFailed(1)
        plan.reset()
        assertTrue(isDue())
    }
}
