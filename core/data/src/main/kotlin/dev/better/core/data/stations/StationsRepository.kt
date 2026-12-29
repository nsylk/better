package dev.better.core.data.stations

import android.content.Intent
import dev.better.core.data.settings.FavoriteStation
import dev.better.core.vehicle.source.StalenessPolicy
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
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
import kotlinx.coroutines.flow.onCompletion
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.time.Clock
import java.time.Duration
import java.time.Instant
import kotlin.math.asin
import kotlin.math.cos
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Станции по расстоянию: избранные, а пока избранных нет — все, что отдают операторы.
 * Обновляются раз в минуту, пока есть подписчик.
 */
interface StationsRepository {
    val state: StateFlow<StationsState>

    suspend fun refresh()

    /** Все станции операторов для экрана выбора, по расстоянию. Без ручного ввода. */
    suspend fun catalog(): Result<List<StationItem>>

    suspend fun addFavorite(stationId: String)

    /** `null` или пустая строка возвращает имя оператора. */
    suspend fun renameFavorite(stationId: String, name: String?)

    suspend fun removeFavorite(stationId: String)

    fun navigationIntent(station: StationStatus): Intent?
}

data class StationsState(
    /** `null`, пока первая загрузка не завершилась. */
    val stations: List<StationItem>? = null,
    val updatedAt: Instant? = null,
    val isRefreshing: Boolean = false,
    /** Последнее обновление не удалось. [stations] при этом содержит прежние данные. */
    val hasError: Boolean = false,
    /** Данные старше допустимого. Порог в `StalenessPolicy.stations`. */
    val isStale: Boolean = false,
) {
    /** Ближайшая свободная станция для страницы станций и кнопки маршрута на странице «Заряд». */
    val nearestFree: StationItem? get() = stations?.firstOrNull { it.status.hasFree }

    /** Точка на иконке меню. */
    val hasFree: Boolean get() = nearestFree != null
}

data class StationItem(
    val status: StationStatus,
    val distanceKm: Float?,
    val driveMinutes: Int?,
    val isFavorite: Boolean = false,
)

class DefaultStationsRepository(
    private val scope: CoroutineScope,
    private val providers: List<ChargerProviderAdapter>,
    private val favorites: Flow<List<FavoriteStation>>,
    private val updateFavorites: suspend ((List<FavoriteStation>) -> List<FavoriteStation>) -> Unit,
    private val position: Flow<GeoPoint?>,
    private val clock: Clock,
    private val refreshEveryMs: Long = 60_000,
    private val maxAge: Duration = StalenessPolicy.DEFAULT.stations,
) : StationsRepository {

    private data class Loaded(
        val stations: List<StationStatus>? = null,
        val updatedAt: Instant? = null,
        val isRefreshing: Boolean = false,
        val hasError: Boolean = false,
        /** Какие станции запрашивались. Пусто — все. */
        val requested: List<String> = emptyList(),
    )

    private var polling: Job? = null
    private val loaded = MutableStateFlow(Loaded())
    private val refreshing = Mutex()

    override val state: StateFlow<StationsState> = combine(
        loaded,
        favorites.distinctUntilChanged().onEach { refreshIfMissing(it) },
        position.distinctUntilChanged(),
        ageTicks(),
    ) { data, names, here, _ -> data.toState(names, here) }
        .onStart { polling = scope.launch { poll() } }
        .onCompletion { polling?.cancel() }
        .distinctUntilChanged()
        .stateIn(scope, SharingStarted.WhileSubscribed(5_000), StationsState())

    private suspend fun poll() {
        while (true) {
            refresh()
            delay(refreshEveryMs)
        }
    }

    /** Пересчёт возраста данных: без сети новых значений нет, а устареть они должны. */
    private fun ageTicks(): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(AGE_TICK_MS)
        }
    }

    /** Избранную станцию добавили, а в последнем ответе её не было. */
    private fun refreshIfMissing(names: List<FavoriteStation>) {
        val known = loaded.value.stations?.map { it.id } ?: return
        val expected = names.map { it.stationId }
        if (if (names.isEmpty()) loaded.value.requested.isNotEmpty() else !known.containsAll(expected)) {
            scope.launch { refresh() }
        }
    }

    override suspend fun catalog(): Result<List<StationItem>> {
        val results = coroutineScope { providers.map { async { it.fetch(emptyList()) } }.awaitAll() }
        val stations = results.mapNotNull { it.getOrNull() }.flatten()
        val failure = results.firstNotNullOfOrNull { it.exceptionOrNull() }
        if (stations.isEmpty() && failure != null) return Result.failure(failure)
        return Result.success(stations.toItems(favorites.first(), position.first()))
    }

    override suspend fun addFavorite(stationId: String) = updateFavorites { current ->
        if (current.any { it.stationId == stationId }) current else current + FavoriteStation(stationId)
    }

    override suspend fun renameFavorite(stationId: String, name: String?) = updateFavorites { current ->
        val clean = name?.trim()?.take(MAX_NAME_LENGTH)?.ifEmpty { null }
        current.map { if (it.stationId == stationId) it.copy(customName = clean) else it }
    }

    override suspend fun removeFavorite(stationId: String) = updateFavorites { current ->
        current.filterNot { it.stationId == stationId }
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
                Loaded(stations, clock.instant(), isRefreshing = false, hasError = hasError, requested = ids)
            }
        }
    }

    override fun navigationIntent(station: StationStatus): Intent? =
        providers.firstOrNull { it.operatorId == station.operator }?.navigationIntent(station)

    private fun Loaded.toState(names: List<FavoriteStation>, here: GeoPoint?): StationsState {
        val visible = if (names.isEmpty()) stations else stations?.filter { s -> names.any { it.stationId == s.id } }
        return StationsState(
            stations = visible?.toItems(names, here),
            updatedAt = updatedAt,
            isRefreshing = isRefreshing,
            hasError = hasError,
            isStale = updatedAt != null && Duration.between(updatedAt, clock.instant()) > maxAge,
        )
    }

    private fun List<StationStatus>.toItems(names: List<FavoriteStation>, here: GeoPoint?): List<StationItem> {
        val favorites = names.associateBy { it.stationId }
        return map { station ->
            val distance = if (here != null && station.position != null) distanceKm(here, station.position) else null
            StationItem(
                status = station.copy(customName = favorites[station.id]?.customName ?: station.customName),
                distanceKm = distance,
                driveMinutes = distance?.let(::driveMinutes),
                isFavorite = station.id in favorites,
            )
        }.sortedBy { it.distanceKm ?: Float.MAX_VALUE }
    }

    internal companion object {
        private const val AGE_TICK_MS = 15_000L
        private const val MAX_NAME_LENGTH = 40
        private const val EARTH_RADIUS_KM = 6371.0

        /** Дорога длиннее прямой. Коэффициент и скорость — грубая оценка для города. */
        private const val ROAD_FACTOR = 1.3f
        private const val CITY_SPEED_KMH = 27.0

        fun distanceKm(a: GeoPoint, b: GeoPoint): Float = straightKm(a, b) * ROAD_FACTOR

        /** Расстояние по прямой. */
        fun straightKm(a: GeoPoint, b: GeoPoint): Float {
            val dLat = Math.toRadians(b.latitude - a.latitude)
            val dLon = Math.toRadians(b.longitude - a.longitude)
            val h = sin(dLat / 2).pow(2) +
                cos(Math.toRadians(a.latitude)) * cos(Math.toRadians(b.latitude)) * sin(dLon / 2).pow(2)
            return (2 * EARTH_RADIUS_KM * asin(sqrt(h))).toFloat()
        }

        fun driveMinutes(distanceKm: Float): Int = Math.round(distanceKm / CITY_SPEED_KMH * 60).toInt().coerceAtLeast(1)
    }
}
