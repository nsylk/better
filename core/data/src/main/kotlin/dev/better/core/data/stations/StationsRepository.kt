package dev.better.core.data.stations

import android.content.Intent
import dev.better.core.data.settings.FavoriteStation
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Instant
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/** Станции всех операторов, отсортированные по расстоянию. Обновляются раз в минуту, пока есть подписчик. */
interface StationsRepository {
    val state: StateFlow<StationsState>

    suspend fun refresh()

    fun navigationIntent(station: StationStatus): Intent?
}

data class StationsState(
    /** `null`, пока первая загрузка не завершилась. */
    val stations: List<StationItem>? = null,
    val updatedAt: Instant? = null,
    val isRefreshing: Boolean = false,
    /** Последнее обновление не удалось. [stations] при этом содержит прежние данные. */
    val hasError: Boolean = false,
) {
    /** Ближайшая свободная станция для страницы станций и кнопки маршрута на странице «Заряд». */
    val nearestFree: StationItem? get() = stations?.firstOrNull { it.status.hasFree }

    /** Точка на иконке меню. */
    val hasFree: Boolean get() = nearestFree != null
}

data class StationItem(val status: StationStatus, val distanceKm: Float?, val driveMinutes: Int?)

class DefaultStationsRepository(
    scope: CoroutineScope,
    private val providers: List<ChargerProviderAdapter>,
    private val favorites: Flow<List<FavoriteStation>>,
    private val position: Flow<GeoPoint?>,
    private val clock: Clock,
    private val refreshEveryMs: Long = 60_000,
) : StationsRepository {

    private data class Loaded(
        val stations: List<StationStatus>? = null,
        val updatedAt: Instant? = null,
        val isRefreshing: Boolean = false,
        val hasError: Boolean = false,
    )

    private val loaded = MutableStateFlow(Loaded())
    private val refreshing = Mutex()

    override val state: StateFlow<StationsState> = combine(
        loaded,
        favorites.distinctUntilChanged(),
        position.distinctUntilChanged(),
        polling().onStart { emit(Unit) },
    ) { data, names, here, _ -> data.toState(names, here) }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), StationsState())

    private fun polling(): Flow<Unit> = flow {
        while (true) {
            refresh()
            delay(refreshEveryMs)
        }
    }

    override suspend fun refresh() = refreshing.withLock {
        loaded.update { it.copy(isRefreshing = true) }
        val ids = favorites.first().map { it.stationId }
        val results = coroutineScope { providers.map { async { it.fetch(ids) } }.awaitAll() }
        val stations = results.mapNotNull { it.getOrNull() }.flatten()
        val hasError = results.any { it.isFailure }
        loaded.update { previous ->
            if (stations.isEmpty() && hasError) {
                previous.copy(isRefreshing = false, hasError = true)
            } else {
                Loaded(stations, clock.instant(), isRefreshing = false, hasError = hasError)
            }
        }
    }

    override fun navigationIntent(station: StationStatus): Intent? =
        providers.firstOrNull { it.operatorId == station.operator }?.navigationIntent(station)

    private fun Loaded.toState(names: List<FavoriteStation>, here: GeoPoint?): StationsState {
        val customNames = names.associate { it.stationId to it.customName }
        val items = stations?.map { station ->
            val named = station.copy(customName = customNames[station.id] ?: station.customName)
            val distance = if (here != null && station.position != null) distanceKm(here, station.position) else null
            StationItem(named, distance, distance?.let(::driveMinutes))
        }?.sortedBy { it.distanceKm ?: Float.MAX_VALUE }
        return StationsState(items, updatedAt, isRefreshing, hasError)
    }

    internal companion object {
        private const val EARTH_RADIUS_KM = 6371.0

        /** Дорога длиннее прямой. Коэффициент и скорость — грубая оценка для города. */
        private const val ROAD_FACTOR = 1.3
        private const val CITY_SPEED_KMH = 27.0

        fun distanceKm(a: GeoPoint, b: GeoPoint): Float {
            val dLat = Math.toRadians(b.latitude - a.latitude)
            val dLon = Math.toRadians(b.longitude - a.longitude)
            val h = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(a.latitude)) * cos(Math.toRadians(b.latitude)) * sin(dLon / 2).pow(2)
            return (2 * EARTH_RADIUS_KM * asin(sqrt(h)) * ROAD_FACTOR).toFloat()
        }

        fun driveMinutes(distanceKm: Float): Int = Math.round(distanceKm / CITY_SPEED_KMH * 60).toInt().coerceAtLeast(1)
    }
}
