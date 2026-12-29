package dev.better.core.data.stations

import kotlinx.coroutines.delay
import java.time.Clock

/** Шесть станций с макета. Занятость меняется раз в минуту и зависит только от времени. */
class MockChargerProvider(
    private val clock: Clock,
    private val latencyMs: Long = 400,
) : ChargerProviderAdapter {

    override val operatorId: String = "mock"

    /** Для проверки состояния «ошибка обновления». */
    @Volatile
    var failing: Boolean = false

    override suspend fun fetch(stationIds: List<String>): Result<List<StationStatus>> {
        delay(latencyMs)
        if (failing) return Result.failure(IllegalStateException("Mock: оператор не отвечает"))
        val minute = clock.instant().epochSecond / 60
        val all = STATIONS.mapIndexed { index, template -> template.at(minute + index) }
        return Result.success(if (stationIds.isEmpty()) all else all.filter { it.id in stationIds })
    }

    private fun Template.at(tick: Long): StationStatus = StationStatus(
        id = id,
        operator = operatorId,
        customName = null,
        connectors = List(total) { index ->
            Connector(
                type = type,
                powerKw = powerKw,
                status = when {
                    index < offline -> ConnectorStatus.OFFLINE
                    index < offline + freeAt(tick) -> ConnectorStatus.FREE
                    else -> ConnectorStatus.BUSY
                },
            )
        },
        lastUpdated = clock.instant(),
        position = position,
        name = name,
    )

    private class Template(
        val id: String,
        val name: String,
        val type: ConnectorType,
        val powerKw: Float,
        val total: Int,
        val position: GeoPoint,
        val offline: Int = 0,
        /** Число свободных мест по минутам. */
        private val free: List<Int>,
    ) {
        fun freeAt(tick: Long): Int = free[Math.floorMod(tick, free.size)]
    }

    companion object {
        /** Условная точка, от которой посчитаны расстояния макета. К владельцу отношения не имеет. */
        val ORIGIN = GeoPoint(0.0, 0.0)

        private fun north(km: Double) = GeoPoint(km / 1.3 / 111.195, 0.0)

        private val STATIONS = listOf(
            Template("mock-1", "Станция 1", ConnectorType.GBT_DC, 120f, 4, north(3.2), free = listOf(2, 1, 3)),
            Template("mock-2", "Станция 2", ConnectorType.CCS2, 150f, 2, north(5.8), free = listOf(1, 0, 1)),
            Template("mock-3", "Станция 3", ConnectorType.GBT_DC, 60f, 3, north(6.4), free = listOf(0, 1)),
            Template("mock-4", "Станция 4", ConnectorType.GBT_AC, 22f, 2, north(9.1), offline = 2, free = listOf(0)),
            Template("mock-5", "Станция 5", ConnectorType.GBT_DC, 60f, 2, north(11.0), free = listOf(1, 0)),
            Template("mock-6", "Станция 6", ConnectorType.CCS2, 120f, 4, north(14.0), free = listOf(3, 2, 4)),
        )
    }
}
