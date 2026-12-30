package dev.better.core.vehicle.dilink5

import dev.better.core.vehicle.model.DayStats
import dev.better.core.vehicle.model.DrivingStats
import kotlinx.serialization.Serializable
import java.time.Instant
import java.time.LocalDate
import kotlin.math.abs

/**
 * Суточные итоги и расход за последние километры. Считается из счётчиков машины: пробега
 * и потраченной энергии. Отдельные поездки не записываются, решение от 29.12.2026.
 */
@Serializable
data class DrivingLog(
    val days: List<Day> = emptyList(),
    /** Точки «пробег, счётчик энергии» не чаще одной на километр. */
    val track: List<Point> = emptyList(),
    /** Показание, которое не вяжется с историей. Одиночный сбой чтения не должен её стирать. */
    val suspect: Point? = null,
    /** Приборка хоть раз отдала запас хода. Помнится между запусками, см. `Battery.hasRangeHistory`. */
    val hasClusterRange: Boolean = false,
) {
    /** [date] в виде ISO. Пробег в километрах, энергия в кВт·ч, оба — показания счётчиков. */
    @Serializable
    data class Day(
        val date: String,
        val startKm: Double,
        val endKm: Double,
        val startKwh: Double,
        val endKwh: Double,
        val driveSeconds: Long = 0,
    )

    @Serializable
    data class Point(val km: Double, val kwh: Double)

    /** Новое показание счётчиков. [drivingSeconds] — сколько машина ехала с прошлого вызова. */
    fun record(km: Double, kwh: Double, date: LocalDate, drivingSeconds: Long): DrivingLog {
        val last = days.lastOrNull()
        // Счётчик назад не идёт и на тысячи километров не прыгает. Если новое показание
        // подтвердилось вторым чтением, значит сменился масштаб или блок: история начинается заново.
        if (last != null && (km < last.endKm || kwh < last.endKwh || km - last.endKm > MAX_JUMP_KM)) {
            val isConfirmed = suspect != null && abs(km - suspect.km) <= SAME_KM && kwh >= suspect.kwh
            val empty = DrivingLog(hasClusterRange = hasClusterRange)
            return if (isConfirmed) empty.record(km, kwh, date, 0) else copy(suspect = Point(km, kwh))
        }

        val iso = date.toString()
        val updated = when {
            last?.date == iso ->
                days.dropLast(1) + last.copy(endKm = km, endKwh = kwh, driveSeconds = last.driveSeconds + drivingSeconds)
            // Километры, проеханные без лаунчера, достаются новому дню.
            else -> days + Day(iso, last?.endKm ?: km, km, last?.endKwh ?: kwh, kwh, drivingSeconds)
        }
        return copy(days = updated.takeLast(KEPT_DAYS), track = extendTrack(km, kwh), suspect = null)
    }

    private fun extendTrack(km: Double, kwh: Double): List<Point> {
        val last = track.lastOrNull()
        if (last != null && km - last.km < POINT_EVERY_KM) return track
        val extended = track + Point(km, kwh)
        // Одна точка раньше границы нужна, чтобы отрезок покрывал все 50 км.
        val firstInside = extended.indexOfFirst { it.km >= km - TRACK_KM }
        return extended.drop((firstInside - 1).coerceAtLeast(0))
    }

    fun stats(today: LocalDate): DrivingStats {
        val byDate = days.associateBy { it.date }
        val first = days.firstOrNull()?.let { LocalDate.parse(it.date) } ?: today
        val week = (WEEK - 1 downTo 0).map { today.minusDays(it.toLong()) }.filter { !it.isBefore(first) }.map { date ->
            val day = byDate[date.toString()]
            DayStats(
                date = date,
                distanceKm = day?.let { (it.endKm - it.startKm).toFloat() } ?: 0f,
                energyKwh = day?.let { (it.endKwh - it.startKwh).toFloat() } ?: 0f,
            )
        }
        return DrivingStats(
            today = week.lastOrNull() ?: DayStats(today, 0f, 0f),
            todayDriveMinutes = byDate[today.toString()]?.let { (it.driveSeconds / 60).toInt() } ?: 0,
            last50KmConsumption = averageConsumption(),
            consumptionSeries = series(),
            week = week,
        )
    }

    private fun window(): Pair<Double, Double>? {
        val end = track.lastOrNull()?.km ?: return null
        val start = maxOf(track.first().km, end - TRACK_KM)
        return (start to end).takeIf { end - start >= MIN_TRACK_KM }
    }

    /** Запас хода уже считался не по паспорту. */
    val hasRangeHistory: Boolean get() = hasClusterRange || averageConsumption() != null

    private fun averageConsumption(): Float? {
        val (start, end) = window() ?: return null
        return ((energyAt(end) - energyAt(start)) / (end - start) * 100).toFloat()
    }

    private fun series(): List<Float> {
        val (start, end) = window() ?: return emptyList()
        val step = (end - start) / BARS
        return List(BARS) { bar ->
            val from = start + bar * step
            ((energyAt(from + step) - energyAt(from)) / step * 100).toFloat()
        }
    }

    /** Показание счётчика энергии на километре [km], между точками — по прямой. */
    private fun energyAt(km: Double): Double {
        val next = track.indexOfFirst { it.km >= km }
        if (next <= 0) return if (next == 0) track.first().kwh else track.last().kwh
        val a = track[next - 1]
        val b = track[next]
        return a.kwh + (b.kwh - a.kwh) * (km - a.km) / (b.km - a.km)
    }

    companion object {
        private const val KEPT_DAYS = 8
        private const val WEEK = 7
        private const val TRACK_KM = 50.0
        private const val MIN_TRACK_KM = 10.0
        private const val POINT_EVERY_KM = 1.0
        private const val MAX_JUMP_KM = 2_000.0
        private const val SAME_KM = 5.0
        private const val BARS = 12
    }
}

/** Где лежит [DrivingLog] между запусками. Реализует слой данных. */
interface DrivingLogStore {
    suspend fun load(): DrivingLog
    suspend fun save(log: DrivingLog)
}

/** Ход текущей зарядки: сколько добавлено и какой была мощность. Живёт, пока идёт зарядка. */
internal data class ChargingLog(
    private val startedAt: Instant,
    private val startRemainKwh: Double?,
    private val points: List<Pair<Instant, Double>> = emptyList(),
    private val integralKwh: Double = 0.0,
) {
    fun record(now: Instant, powerKw: Double): ChargingLog {
        val last = points.lastOrNull()
        if (last != null && now.epochSecond - last.first.epochSecond < POINT_EVERY_S) return this
        val hours = last?.let { (now.toEpochMilli() - it.first.toEpochMilli()) / 3_600_000.0 } ?: 0.0
        val added = last?.let { (it.second + powerKw) / 2 * hours } ?: 0.0
        return copy(points = points + (now to powerKw), integralKwh = integralKwh + added)
    }

    /**
     * Источники по убыванию точности: счётчик зарядки машины, прирост остатка в батарее,
     * интеграл мощности с момента запуска лаунчера.
     */
    fun addedKwh(sessionKwh: Double?, remainKwh: Double?): Float = when {
        sessionKwh != null && sessionKwh > 0 -> sessionKwh
        remainKwh != null && startRemainKwh != null && remainKwh >= startRemainKwh -> remainKwh - startRemainKwh
        else -> integralKwh
    }.toFloat()

    fun series(): List<Float> {
        if (points.size <= BARS) return points.map { it.second.toFloat() }
        return points.chunked((points.size + BARS - 1) / BARS).map { chunk ->
            chunk.map { it.second }.average().toFloat()
        }
    }

    companion object {
        private const val POINT_EVERY_S = 10L
        private const val BARS = 12
        fun start(now: Instant, remainKwh: Double?) = ChargingLog(now, remainKwh)
    }
}
