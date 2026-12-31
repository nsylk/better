package dev.better.core.vehicle.dilink5

import dev.better.core.vehicle.model.Reading
import dev.better.core.vehicle.model.VehicleState
import dev.better.core.vehicle.model.valueOrNull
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
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset

/** Служба машины поднимается позже лаунчера или перезапускается сама (D38). */
@OptIn(ExperimentalCoroutinesApi::class)
class ServiceLossTest {

    private val start = Instant.parse("2026-12-31T06:00:00Z")
    private lateinit var link: ReplayCarLink
    private var state = VehicleState()

    private fun TestScope.play(recording: String) {
        val scope = this
        val clock = object : Clock() {
            override fun getZone(): ZoneId = ZoneOffset.UTC
            override fun withZone(zone: ZoneId) = this
            override fun instant(): Instant = start.plusMillis(scope.currentTime)
        }
        val log = object : DrivingLogStore {
            override suspend fun load() = DrivingLog()
            override suspend fun save(log: DrivingLog) = Unit
        }
        link = ReplayCarLink(recording) { scope.currentTime / 1000 }
        DiLink5VehicleSource(link, log, clock).readings.onEach { state = it }.launchIn(backgroundScope)
    }

    private fun TestScope.battery() =
        state.withStaleness(start.plusMillis(currentTime), StalenessPolicy.DEFAULT).battery as Reading.Value

    @Test
    fun `data comes by itself when the service starts later than the launcher`() = runTest {
        play("@0\nSOC 62.0f\nRANGE_KM 248")
        link.hasService = false
        advanceTimeBy(60_000)
        assertEquals(Reading.Unavailable(Reading.Reason.NO_DATA), state.battery)
        link.hasService = true
        advanceTimeBy(6_000)
        assertEquals(62f, state.battery.valueOrNull()!!.socPercent, 0f)
    }

    @Test
    fun `short restart of the service is not seen on the screen`() = runTest {
        play("@0\nSOC 14.0f\nRANGE_KM 58\n@60\nSOC 13.0f\nRANGE_KM 54")
        advanceTimeBy(30_000)
        link.hasService = false
        advanceTimeBy(20_000)
        assertEquals(58, battery().value.clusterRangeKm)
        assertTrue(!battery().isStale)
        link.hasService = true
        advanceTimeBy(22_000)
        assertEquals(54, battery().value.clusterRangeKm)
    }

    @Test
    fun `service that is gone for long leaves the last values marked as old`() = runTest {
        play("@0\nSOC 14.0f\nRANGE_KM 58")
        advanceTimeBy(30_000)
        link.hasService = false
        advanceTimeBy(600_000)
        assertEquals(58, battery().value.clusterRangeKm)
        assertTrue(battery().isStale)
    }

    @Test
    fun `dead service is looked for again and a living one is not`() {
        class Service(var isAlive: Boolean = true)

        var running: Service? = null
        var lookups = 0
        val slot = ServiceSlot(find = { lookups++; running }, isUsable = { it.isAlive })
        assertNull(slot.current())
        assertNull(slot.current())
        assertEquals(2, lookups)

        val first = Service().also { running = it }
        repeat(5) { assertSame(first, slot.current()) }
        assertEquals(3, lookups)

        first.isAlive = false
        running = null
        assertNull(slot.current())
        val second = Service().also { running = it }
        repeat(5) { assertSame(second, slot.current()) }
        assertEquals(5, lookups)
    }
}
