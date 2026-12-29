package dev.better.core.vehicle.dilink5

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.time.Instant
import java.time.LocalDate

class LogsTest {

    private val tuesday = LocalDate.of(2026, 12, 29)

    /** Едет [km] километров с расходом [per100], отмечаясь каждый километр. */
    private fun DrivingLog.drive(km: Int, per100: Double, date: LocalDate, fromKm: Double, fromKwh: Double): DrivingLog =
        (1..km).fold(this) { log, step -> log.record(fromKm + step, fromKwh + step * per100 / 100, date, 60) }

    @Test
    fun `day totals come from the counters`() {
        val log = DrivingLog().record(1000.0, 200.0, tuesday, 0).drive(38, 20.0, tuesday, 1000.0, 200.0)
        val stats = log.stats(tuesday)
        assertEquals(38f, stats.today.distanceKm, 0.01f)
        assertEquals(7.6f, stats.today.energyKwh!!, 0.01f)
        assertEquals(20f, stats.today.consumption!!, 0.1f)
        assertEquals(38, stats.todayDriveMinutes)
    }

    @Test
    fun `week has empty days but not days before the installation`() {
        var log = DrivingLog().record(1000.0, 200.0, tuesday.minusDays(3), 0)
        log = log.drive(30, 20.0, tuesday.minusDays(3), 1000.0, 200.0)
        log = log.drive(10, 20.0, tuesday, 1030.0, 206.0)
        val stats = log.stats(tuesday)
        assertEquals(listOf(30f, 0f, 0f, 10f), stats.week.map { it.distanceKm })
        assertEquals(10f, stats.averageDailyKm!!, 0.01f)
        assertEquals(tuesday, stats.week.last().date)
    }

    @Test
    fun `old days are forgotten`() {
        val log = (0..20L).fold(DrivingLog()) { log, day ->
            log.record(1000.0 + day * 10, 200.0 + day, tuesday.minusDays(20 - day), 0)
        }
        assertEquals(8, log.days.size)
        assertEquals(7, log.stats(tuesday).week.size)
    }

    @Test
    fun `consumption covers the last fifty kilometres only`() {
        var log = DrivingLog().record(0.0, 0.0, tuesday, 0)
        assertNull(log.stats(tuesday).last50KmConsumption)
        log = log.drive(9, 20.0, tuesday, 0.0, 0.0)
        assertNull(log.stats(tuesday).last50KmConsumption)
        log = log.drive(91, 40.0, tuesday, 9.0, 1.8).drive(50, 18.0, tuesday, 100.0, 38.2)
        val stats = log.stats(tuesday)
        assertEquals(18f, stats.last50KmConsumption!!, 0.1f)
        assertEquals(12, stats.consumptionSeries.size)
        assertTrue(stats.consumptionSeries.all { it in 17.5f..18.5f })
        assertTrue(log.track.size < 60)
    }

    @Test
    fun `single bad reading does not erase the history but a confirmed one does`() {
        val log = DrivingLog().record(1000.0, 200.0, tuesday, 0).drive(20, 20.0, tuesday, 1000.0, 200.0)
        val glitch = log.record(100.0, 200.0, tuesday, 0)
        assertEquals(20f, glitch.stats(tuesday).today.distanceKm, 0.01f)
        val recovered = glitch.record(1021.0, 204.2, tuesday, 0)
        assertEquals(21f, recovered.stats(tuesday).today.distanceKm, 0.01f)
        assertNull(recovered.suspect)

        val replaced = log.record(90_000.0, 900.0, tuesday, 0).record(90_001.0, 900.2, tuesday, 0)
        assertEquals(0f, replaced.stats(tuesday).today.distanceKm, 0.01f)
        assertEquals(90_001.0, replaced.days.single().endKm, 0.01)
    }

    @Test
    fun `log survives storage`() {
        val log = DrivingLog().record(1000.0, 200.0, tuesday, 0).drive(12, 20.0, tuesday, 1000.0, 200.0)
        val json = Json.encodeToString(DrivingLog.serializer(), log)
        assertEquals(log, Json.decodeFromString(DrivingLog.serializer(), json))
    }

    @Test
    fun `added energy prefers the most exact source`() {
        val start = Instant.EPOCH
        val log = (0..360 step 10).fold(ChargingLog.start(start, remainKwh = 40.0)) { log, second ->
            log.record(start.plusSeconds(second.toLong()), powerKw = 50.0)
        }
        assertEquals(5f, log.addedKwh(null, null), 0.01f)
        assertEquals(4.8f, log.addedKwh(null, remainKwh = 44.8), 0.01f)
        assertEquals(5.2f, log.addedKwh(sessionKwh = 5.2, remainKwh = 44.8), 0.01f)
        assertTrue(log.series().size <= 12)
        assertTrue(log.series().all { it == 50f })
    }

    @Test
    fun `wire keeps requests and refuses what is not allowed`() {
        fun <T> pass(write: (DataOutputStream) -> Unit, read: (DataInputStream) -> T): T {
            val bytes = ByteArrayOutputStream().also { write(DataOutputStream(it)) }
            return read(DataInputStream(ByteArrayInputStream(bytes.toByteArray())))
        }

        val addresses = listOf(SignalAddress(1014, -5, 7), SignalAddress(1001, Int.MAX_VALUE, 5))
        assertEquals(addresses, pass({ VehicleWire.writeRead(it, addresses) }) { it.readByte(); VehicleWire.readRead(it) })
        val words = listOf(1, null, -10013)
        assertEquals(words, pass({ VehicleWire.writeReadReply(it, words) }, VehicleWire::readReadReply))
        assertNull(pass({ VehicleWire.writeReadReply(it, null) }, VehicleWire::readReadReply))
        assertEquals(mapOf("a.B" to 7), pass({ VehicleWire.writeLookupReply(it, mapOf("a.B" to 7)) }, VehicleWire::readLookupReply))

        fun write(action: WriteAction, value: Int) =
            pass({ VehicleWire.writeWrite(it, action, value) }) { it.readByte(); VehicleWire.readWrite(it) }
        assertEquals(WriteAction.TRUNK to 1, write(WriteAction.TRUNK, 1))
        assertNull(write(WriteAction.TRUNK, 9))
        assertNull(pass({ it.writeByte(200); it.writeInt(1) }, VehicleWire::readWrite))

        // Чтение не может превратиться в запись: другие коды вызова отвергаются.
        val forged = SignalAddress(1001, 1, transact = 6)
        try {
            pass({ VehicleWire.writeRead(it, listOf(forged)) }) { it.readByte(); VehicleWire.readRead(it) }
            throw AssertionError("код 6 принят как чтение")
        } catch (_: IOException) {
        }
    }
}
