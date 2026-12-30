package dev.better.core.vehicle.dilink5

import dev.better.core.vehicle.model.Charging
import dev.better.core.vehicle.model.ChargingStatus
import dev.better.core.vehicle.model.Reading
import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.model.valueOrNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** Зарядка не прерывается от одной задержки ответа, но и не держится, когда она явно закончилась. */
@OptIn(ExperimentalCoroutinesApi::class)
class ChargingHoldTest {

    private val now = Instant.parse("2026-12-30T10:00:00Z")

    /** Домашняя зарядка 7 кВт на стоянке. */
    private val charging = mapOf(
        Signal.GEAR to 1.0,
        Signal.SPEED to 0.0,
        Signal.CHARGE_GUN to 2.0,
        Signal.BMS_STATE to 1.0,
        Signal.HV_VOLTS to 500.0,
        Signal.HV_AMPS to -14.0,
    )

    private fun charging(ageSeconds: Long, vararg fresh: Pair<Signal, Double>): Reading<Charging> {
        val samples = charging.mapValues { Sample(it.value, now.minusSeconds(ageSeconds)) } +
            fresh.associate { (signal, value) -> signal to Sample(value, now) }
        return StateAssembler(Snapshot(samples, emptySet()), now).assemble(charging = null, stats = null).charging
    }

    private fun status(ageSeconds: Long, vararg fresh: Pair<Signal, Double>) = charging(ageSeconds, *fresh).valueOrNull()?.status

    @Test
    fun `late answer does not end the charge`() {
        listOf(0L, 6L, 60L, 119L).forEach { age ->
            assertEquals("возраст $age с", ChargingStatus.AC, status(age))
            assertEquals(7f, charging(age).valueOrNull()!!.powerKw!!, 0.01f)
        }
        // Возраст виден репозиторию, он и решает, что показание устарело.
        assertEquals(now.minusSeconds(60), (charging(60) as Reading.Value).at)
        assertEquals(ChargingStatus.UNPLUGGED, status(121))
    }

    @Test
    fun `moving car is not charging whatever the old signals say`() {
        // Передача замолчала, рекуперация даёт тот же знак мощности.
        assertEquals(ChargingStatus.PLUGGED_IDLE, status(30, Signal.SPEED to 12.0))
        assertEquals(ChargingStatus.PLUGGED_IDLE, status(30, Signal.GEAR to 4.0))
    }

    @Test
    fun `pulled out cable ends the charge at once`() {
        assertEquals(ChargingStatus.UNPLUGGED, status(30, Signal.CHARGE_GUN to 1.0))
        // Кабель «не виден», но зарядка идёт прямо сейчас: так бывает на Song Plus.
        assertEquals(
            ChargingStatus.AC,
            status(30, Signal.CHARGE_GUN to 1.0, Signal.GEAR to 1.0, Signal.BMS_STATE to 1.0),
        )
    }

    @Test
    fun `finished charge is seen at once`() {
        assertEquals(
            ChargingStatus.PLUGGED_IDLE,
            status(30, Signal.BMS_STATE to 2.0, Signal.HV_AMPS to 0.0),
        )
    }

    @Test
    fun `session counter survives a slow car`() = runTest {
        val recording = checkNotNull(javaClass.getResource("/dilink5/parked-and-charging.rec")).readText()
        val replay = ReplayCarLink(recording) { currentTime / 1000 }
        var pauseMs = 0L
        val slow = object : CarLink by replay {
            override suspend fun read(addresses: List<SignalAddress>): CarLink.Reply {
                val reply = replay.read(addresses)
                delay(pauseMs)
                return reply
            }
        }
        val clock = object : Clock() {
            override fun getZone(): ZoneId = ZoneOffset.UTC
            override fun withZone(zone: ZoneId) = this
            override fun instant(): Instant = now.plusMillis(currentTime)
        }
        val log = object : DrivingLogStore {
            override suspend fun load() = DrivingLog()
            override suspend fun save(log: DrivingLog) = Unit
        }
        val seen = mutableListOf<VehicleState>()
        DiLink5VehicleSource(slow, log, clock).readings.onEach { seen += it }.launchIn(backgroundScope)
        advanceTimeBy(150_000)
        val before = seen.last().charging.valueOrNull()!!
        assertEquals(ChargingStatus.DC, before.status)

        pauseMs = 8_000
        seen.clear()
        advanceTimeBy(25_000)
        val statuses = seen.map { it.charging.valueOrNull()?.status }
        assertTrue(statuses.isNotEmpty())
        assertEquals(setOf(ChargingStatus.DC), statuses.toSet())
        assertTrue(seen.last().charging.valueOrNull()!!.powerSeriesKw.size >= before.powerSeriesKw.size)
    }
}
