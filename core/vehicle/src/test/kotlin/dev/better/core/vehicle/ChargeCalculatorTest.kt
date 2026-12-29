package dev.better.core.vehicle

import dev.better.core.vehicle.charge.BatteryProfile
import dev.better.core.vehicle.charge.ChargeAdvice
import dev.better.core.vehicle.charge.ChargeCalculator
import dev.better.core.vehicle.charge.ChargerProfile
import dev.better.core.vehicle.mock.MockVehicleStates
import dev.better.core.vehicle.mock.VehicleScenario
import dev.better.core.vehicle.model.Reading
import dev.better.core.vehicle.model.VehicleState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class ChargeCalculatorTest {

    /** Вторник, как на макете. */
    private val today = LocalDate.of(2026, 12, 29)
    private val now = today.atTime(10, 0).toInstant(ZoneOffset.UTC)

    private fun state(scenario: VehicleScenario) = MockVehicleStates.of(scenario, now, ZoneOffset.UTC)

    @Test
    fun `range is energy divided by consumption`() {
        assertEquals(211.5f, ChargeCalculator.estimatedRangeKm(44.2f, 20.9f)!!, 0.1f)
    }

    @Test
    fun `range is unknown without consumption`() {
        assertNull(ChargeCalculator.estimatedRangeKm(44.2f, null))
        assertNull(ChargeCalculator.estimatedRangeKm(44.2f, 0f))
        assertNull(ChargeCalculator.estimatedRangeKm(44.2f, -3f))
    }

    @Test
    fun `distance to threshold is proportional to charge above it`() {
        assertEquals(100f, ChargeCalculator.kmToThreshold(200f, 40f, 20), 0.01f)
        assertEquals(0f, ChargeCalculator.kmToThreshold(200f, 20f, 20), 0f)
        assertEquals(0f, ChargeCalculator.kmToThreshold(50f, 10f, 20), 0f)
        assertEquals(0f, ChargeCalculator.kmToThreshold(0f, 0f, 0), 0f)
    }

    @Test
    fun `days are counted in full and hidden for short daily distance`() {
        assertEquals(3, ChargeCalculator.daysToThreshold(143f, 38f))
        assertEquals(0, ChargeCalculator.daysToThreshold(30f, 38f))
        assertEquals(28, ChargeCalculator.daysToThreshold(143f, 5f))
        assertNull(ChargeCalculator.daysToThreshold(143f, 4.9f))
        assertNull(ChargeCalculator.daysToThreshold(143f, null))
    }

    @Test
    fun `advice names the day, today or nothing`() {
        assertEquals(ChargeAdvice.OnDay(today.plusDays(3), 3), ChargeCalculator.advice(143f, 38f, today))
        assertEquals(ChargeAdvice.Today, ChargeCalculator.advice(20f, 38f, today))
        assertEquals(ChargeAdvice.Today, ChargeCalculator.advice(0f, null, today))
        assertEquals(ChargeAdvice.None, ChargeCalculator.advice(143f, 3f, today))
        assertEquals(ChargeAdvice.None, ChargeCalculator.advice(null, 38f, today))
        assertEquals(ChargeAdvice.None, ChargeCalculator.advice(400f, 5f, today))
    }

    @Test
    fun `charging time respects vehicle limit and taper`() {
        val battery = BatteryProfile(usableCapacityKwh = 60f, maxDcKw = 100f, maxAcKw = 7f)
        // 30 → 50 % на полной мощности: 12 кВт·ч при 100 кВт.
        assertEquals(8, ChargeCalculator.minutesToTarget(30f, 50, ChargerProfile(180f, isDc = true), battery))
        // 50 → 80 % при доле 0,6: 18 кВт·ч при 60 кВт.
        assertEquals(18, ChargeCalculator.minutesToTarget(50f, 80, ChargerProfile(180f, isDc = true), battery))
        // Слабая станция ограничивает сама.
        assertEquals(15, ChargeCalculator.minutesToTarget(30f, 50, ChargerProfile(50f, isDc = true), battery))
        // Домашняя зарядка ограничена бортовым зарядным устройством.
        assertEquals(
            ChargeCalculator.minutesToTarget(50f, 100, ChargerProfile(7f, isDc = false), battery),
            ChargeCalculator.minutesToTarget(50f, 100, ChargerProfile(22f, isDc = false), battery),
        )
    }

    @Test
    fun `charging time edge cases`() {
        assertEquals(0, ChargeCalculator.minutesToTarget(85f, 80, ChargerProfile.FAST))
        assertNull(ChargeCalculator.minutesToTarget(50f, 80, ChargerProfile(0f, isDc = true)))
        assertNull(ChargeCalculator.minutesToTarget(50f, 120, ChargerProfile.FAST))
    }

    @Test
    fun `summary matches the design mock`() {
        val summary = ChargeCalculator.summary(state(VehicleScenario.NORMAL), today)!!

        assertEquals(212, summary.estimatedRangeKm)
        assertEquals(248, summary.clusterRangeKm)
        assertEquals(144, summary.kmToThreshold)
        // «Заряжаться в пятницу».
        assertEquals(ChargeAdvice.OnDay(LocalDate.of(2027, 1, 1), 3), summary.advice)
        assertFalse(summary.isBelowThreshold)
        assertFalse(summary.isStale)
    }

    @Test
    fun `below threshold always advises today`() {
        val summary = ChargeCalculator.summary(state(VehicleScenario.LOW_BATTERY), today)!!
        assertTrue(summary.isBelowThreshold)
        assertEquals(0, summary.kmToThreshold)
        assertEquals(ChargeAdvice.Today, summary.advice)
    }

    @Test
    fun `summary survives missing consumption and energy`() {
        val normal = state(VehicleScenario.NORMAL)
        val battery = (normal.battery as Reading.Value).let { it.copy(value = it.value.copy(energyKwh = null)) }
        val summary = ChargeCalculator.summary(
            normal.copy(battery = battery, stats = Reading.Unavailable(Reading.Reason.NO_DATA)),
            today,
        )
        assertNotNull(summary)
        assertEquals(44.5f, summary!!.energyKwh, 0.1f)
        assertNull(summary.estimatedRangeKm)
        assertNull(summary.kmToThreshold)
        assertEquals(ChargeAdvice.None, summary.advice)
    }

    @Test
    fun `no summary without charge level and stale flag is carried`() {
        assertNull(ChargeCalculator.summary(VehicleState(), today))
        assertTrue(ChargeCalculator.summary(state(VehicleScenario.STALE), today)!!.isStale)
    }
}
