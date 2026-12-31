package dev.better.core.vehicle.dilink5

import dev.better.core.vehicle.car.CarCatalog
import dev.better.core.vehicle.charge.ChargeCalculator
import dev.better.core.vehicle.charge.ChargeSummary
import dev.better.core.vehicle.charge.RangeSource
import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.source.StalenessPolicy
import dev.better.core.vehicle.source.withStaleness
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** Запас хода не должен расти оттого, что пропали данные (D36). */
@OptIn(ExperimentalCoroutinesApi::class)
class RangeHoldTest {

    private val start = Instant.parse("2026-12-30T10:00:00Z")

    /** Паспортный запас при 14 % — 84 км, приборка обещает 58. */
    private val car = CarCatalog.models.first().trims.first().specs

    private class MemoryLog(var saved: DrivingLog = DrivingLog()) : DrivingLogStore {
        override suspend fun load() = saved
        override suspend fun save(log: DrivingLog) {
            saved = log
        }
    }

    private val log = MemoryLog()
    private var state = VehicleState()

    private fun TestScope.play(recording: String) {
        val scope = this
        val clock = object : Clock() {
            override fun getZone(): ZoneId = ZoneOffset.UTC
            override fun withZone(zone: ZoneId) = this
            override fun instant(): Instant = start.plusMillis(scope.currentTime)
        }
        DiLink5VehicleSource(ReplayCarLink(recording) { scope.currentTime / 1000 }, log, clock)
            .readings.onEach { state = it }.launchIn(backgroundScope)
    }

    private fun TestScope.summary(): ChargeSummary {
        val now = start.plusMillis(currentTime)
        val shown = state.withStaleness(now, StalenessPolicy.DEFAULT)
        return ChargeCalculator.summary(shown, now.atZone(ZoneOffset.UTC).toLocalDate(), car = car)!!
    }

    private val parked = """
        @0
        SOC 14.0f
        RANGE_KM 58
    """

    @Test
    fun `silent car keeps the cluster range`() = runTest {
        play(parked + "\n@30\nSOC -\nRANGE_KM -")
        advanceTimeBy(5_000)
        assertEquals(58 to RangeSource.CLUSTER, summary().run { rangeKm to rangeSource })
        for (second in listOf(60, 100, 170, 400, 3_600)) {
            advanceTimeBy(second * 1_000L - currentTime)
            val summary = summary()
            assertEquals("на $second-й секунде", 58, summary.rangeKm)
            assertEquals(RangeSource.CLUSTER, summary.rangeSource)
            assertEquals("на $second-й секунде", second > 150, summary.isStale)
        }
    }

    @Test
    fun `consumption range does not switch to capacity when the energy goes silent`() = runTest {
        // Батарея отдаёт меньше, чем ёмкость × процент: 9 кВт·ч против 12,2.
        log.saved = driven()
        play("@0\nSOC 14.0f\nREMAIN_KWH 9.0f\nRANGE_KM 58\nODOMETER 10600\nTOTAL_KWH 212.0f\n@30\nSOC -\nREMAIN_KWH -\nRANGE_KM -\nODOMETER -\nTOTAL_KWH -")
        advanceTimeBy(5_000)
        val before = summary()
        assertEquals(RangeSource.CONSUMPTION, before.rangeSource)
        advanceTimeBy(600_000)
        val after = summary()
        assertEquals(before.rangeKm, after.rangeKm)
        assertEquals(before.energyKwh, after.energyKwh)
        assertTrue(after.isStale)
    }

    @Test
    fun `range counted from the fresh charge is not marked`() = runTest {
        log.saved = driven()
        play("@0\nSOC 14.0f\nREMAIN_KWH 9.0f\nODOMETER 10600\nTOTAL_KWH 212.0f\n@30\nREMAIN_KWH -\n@400\nSOC 5.0f")
        advanceTimeBy(300_000)
        assertEquals(45, summary().rangeKm)
        assertTrue(summary().isRangeStale)
        assertTrue(summary().isEnergyStale)
        // 5 % от 87,04 кВт·ч меньше застывших 9: это обычный расчёт, старого числа в нём нет.
        advanceTimeBy(150_000)
        assertEquals(21 to RangeSource.CONSUMPTION, summary().run { rangeKm to rangeSource })
        assertFalse(summary().isRangeStale)
        assertFalse(summary().isEnergyStale)
    }

    @Test
    fun `empty battery has no range whatever the cluster said before`() = runTest {
        play(parked + "\n@30\nRANGE_KM -\n@400\nSOC 0.0f")
        advanceTimeBy(450_000)
        assertEquals(0, summary().rangeKm)
    }

    @Test
    fun `rounded percent does not take the mark away`() = runTest {
        // 62 % от 87,04 — это 53,96, а машина отдала 54,0. Число то же, старое.
        log.saved = driven()
        play("@0\nSOC 62.0f\nREMAIN_KWH 54.0f\nODOMETER 10600\nTOTAL_KWH 212.0f\n@30\nREMAIN_KWH -")
        advanceTimeBy(300_000)
        assertEquals(54f, summary().energyKwh!!, 0f)
        assertTrue(summary().isRangeStale)
    }

    @Test
    fun `range that went silent alone is marked and falls with the charge`() = runTest {
        play(parked + "\n@30\nRANGE_KM -\n@400\nSOC 5.0f")
        advanceTimeBy(60_000)
        assertFalse(summary().isRangeStale)
        advanceTimeBy(240_000)
        assertEquals(58, summary().rangeKm)
        assertTrue(summary().isRangeStale)
        assertFalse(summary().isStale)
        // Заряд упал, а приборка молчит: прежние 58 км уже обман. Паспорт служит только потолком.
        advanceTimeBy(150_000)
        assertEquals(30 to RangeSource.CLUSTER, summary().run { rangeKm to rangeSource })
    }

    @Test
    fun `rated range is only for a car that never told its own`() = runTest {
        play("@0\nSOC 14.0f")
        advanceTimeBy(5_000)
        assertEquals(84 to RangeSource.RATED, summary().run { rangeKm to rangeSource })
    }

    @Test
    fun `after a restart a silent cluster is a dash, not the rated range`() = runTest {
        play(parked)
        advanceTimeBy(5_000)
        assertTrue(log.saved.hasClusterRange)

        state = VehicleState()
        play("@0\nSOC 14.0f")
        advanceTimeBy(5_000)
        assertNull(summary().rangeKm)
        assertNull(summary().rangeSource)
        assertEquals(14f, summary().socPercent, 0f)
    }

    @Test
    fun `history survives new days and a new counter`() {
        val today = java.time.LocalDate.of(2026, 12, 30)
        val seen = driven().copy(hasClusterRange = true)
        assertTrue(seen.record(1_100.0, 220.0, today, 0).hasClusterRange)
        assertTrue(seen.record(10.0, 1.0, today, 0).record(10.0, 1.0, today, 0).hasClusterRange)
    }

    /** 60 км с расходом 20 кВт·ч на 100 км. */
    private fun driven(): DrivingLog = (0..60).fold(DrivingLog()) { log, km ->
        log.record(1_000.0 + km, 200.0 + km * 0.2, java.time.LocalDate.of(2026, 12, 30), 0)
    }
}
