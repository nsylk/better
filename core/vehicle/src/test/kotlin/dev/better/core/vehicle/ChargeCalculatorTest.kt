package dev.better.core.vehicle

import dev.better.core.vehicle.car.CarCatalog
import dev.better.core.vehicle.car.CarSpecs
import dev.better.core.vehicle.charge.ChargeAdvice
import dev.better.core.vehicle.charge.ChargeCalculator
import dev.better.core.vehicle.charge.ChargerProfile
import dev.better.core.vehicle.charge.RangeSource
import dev.better.core.vehicle.mock.MockVehicleStates
import dev.better.core.vehicle.mock.VehicleScenario
import dev.better.core.vehicle.model.Reading
import dev.better.core.vehicle.model.VehicleState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset

class ChargeCalculatorTest {

    /** Вторник, как на макете. */
    private val today = LocalDate.of(2026, 12, 29)
    private val now = today.atTime(10, 0).toInstant(ZoneOffset.UTC)

    private val car = CarCatalog.onlyTrim!!.specs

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

    private fun minutes(from: Float, to: Int, powerKw: Float, isDc: Boolean = true, car: CarSpecs = this.car) =
        ChargeCalculator.minutesToTarget(from, to, ChargerProfile(powerKw, isDc), car)

    @Test
    fun `taper cuts the peak of the car, not the station`() {
        val small = car.copy(capacityKwh = 60f, fastChargeKw = 100f)
        // 30 → 50 % на пике машины: 12 кВт·ч при 100 кВт.
        assertEquals(8, minutes(30f, 50, 180f, car = small))
        // 50 → 80 % при доле 0,6: 18 кВт·ч при 60 кВт.
        assertEquals(18, minutes(50f, 80, 180f, car = small))
        // Станция слабее доли пика: её мощность не режется.
        assertEquals(22, minutes(50f, 80, 50f, car = small))
    }

    /** Эталон из `docs/TEST-REPORT.md`, раздел 5. */
    @Test
    fun `charging time matches the reference table`() {
        assertEquals(12, minutes(62f, 80, 120f))
        assertEquals(35, minutes(14f, 80, 120f))
        // Каталог даёт 28 минут.
        assertEquals(28, minutes(30f, 80, 120f))
        assertEquals(50, minutes(62f, 100, 47f))
    }

    @Test
    fun `home charging follows the power set by the owner`() {
        fun home(soc: Float, powerKw: Float) = ChargeCalculator.summary(
            state(VehicleScenario.NORMAL).let { normal ->
                val battery = normal.battery as Reading.Value
                normal.copy(battery = battery.copy(value = battery.value.copy(socPercent = soc)))
            },
            today,
            car = car.copy(homeChargeKw = powerKw),
        )!!.minutesTo100Home
        assertEquals(4 * 60 + 44, home(62f, 7f))
        assertEquals(10 * 60 + 42, home(14f, 7f))
        assertEquals(3 * 60 + 1, home(62f, 11f))
        assertEquals(9 * 60 + 28, home(62f, 3.5f))
    }

    @Test
    fun `charging time edge cases`() {
        assertEquals(0, minutes(85f, 80, 120f))
        assertNull(minutes(50f, 80, 0f))
        assertNull(minutes(50f, 120, 120f))
    }

    @Test
    fun `summary matches the design mock`() {
        val summary = ChargeCalculator.summary(state(VehicleScenario.NORMAL), today, car = car)!!

        assertEquals(258, summary.rangeKm)
        assertEquals(RangeSource.CONSUMPTION, summary.rangeSource)
        assertEquals(375, summary.clusterRangeKm)
        assertEquals(175, summary.kmToThreshold)
        // «Заряжаться в субботу».
        assertEquals(ChargeAdvice.OnDay(LocalDate.of(2027, 1, 2), 4), summary.advice)
        assertFalse(summary.isBelowThreshold)
        assertFalse(summary.isStale)
    }

    @Test
    fun `below threshold always advises today`() {
        val summary = ChargeCalculator.summary(state(VehicleScenario.LOW_BATTERY), today, car = car)!!
        assertTrue(summary.isBelowThreshold)
        assertEquals(0, summary.kmToThreshold)
        assertEquals(ChargeAdvice.Today, summary.advice)
    }

    private fun withoutStats(energyKwh: Float? = null, clusterRangeKm: Int? = null): VehicleState {
        val normal = state(VehicleScenario.NORMAL)
        val battery = normal.battery as Reading.Value
        return normal.copy(
            battery = battery.copy(value = battery.value.copy(energyKwh = energyKwh, clusterRangeKm = clusterRangeKm)),
            stats = Reading.Unavailable(Reading.Reason.NO_DATA),
        )
    }

    @Test
    fun `range falls back to the cluster and then to the rated one`() {
        val cluster = ChargeCalculator.summary(withoutStats(clusterRangeKm = 370), today, car = car)!!
        assertEquals(370 to RangeSource.CLUSTER, cluster.rangeKm to cluster.rangeSource)

        val rated = ChargeCalculator.summary(withoutStats(), today, car = car)!!
        assertEquals(375 to RangeSource.RATED, rated.rangeKm to rated.rangeSource)
        val edited = ChargeCalculator.summary(withoutStats(), today, car = car.copy(ratedRangeKm = 500f))!!
        assertEquals(310, edited.rangeKm)

        // Энергия посчитана от ёмкости. Прогноз по дням без расхода не строится.
        assertEquals(54f, rated.energyKwh!!, 0.1f)
        assertNull(rated.estimatedRangeKm)
        assertNull(rated.kmToThreshold)
        assertEquals(ChargeAdvice.None, rated.advice)
    }

    @Test
    fun `capacity changes the range only when the car does not report energy`() {
        val normal = state(VehicleScenario.NORMAL)
        val battery = normal.battery as Reading.Value
        val silent = normal.copy(battery = battery.copy(value = battery.value.copy(energyKwh = null)))
        val small = car.copy(capacityKwh = 71.8f)
        assertEquals(258, ChargeCalculator.summary(normal, today, car = small)!!.rangeKm)
        assertEquals(212, ChargeCalculator.summary(silent, today, car = small)!!.rangeKm)
    }

    @Test
    fun `without a chosen car only what the car reports is shown`() {
        val summary = ChargeCalculator.summary(state(VehicleScenario.NORMAL), today, car = null)!!
        assertEquals(258, summary.rangeKm)
        assertNull(summary.minutesTo80Fast)
        assertNull(summary.minutesTo100Home)

        val silent = ChargeCalculator.summary(withoutStats(), today, car = null)!!
        assertNull(silent.energyKwh)
        assertNull(silent.rangeKm)
        assertNull(silent.rangeSource)
    }

    @Test
    fun `no summary without charge level and stale flag is carried`() {
        assertNull(ChargeCalculator.summary(VehicleState(), today, car = car))
        assertTrue(ChargeCalculator.summary(state(VehicleScenario.STALE), today, car = car)!!.isStale)
    }
}
