package dev.better.core.data.weather

import dev.better.core.data.stations.DefaultStationsRepository.Companion.straightKm
import dev.better.core.data.stations.GeoPoint
import dev.better.core.vehicle.source.StalenessPolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import kotlinx.serialization.Serializable
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant

/** Последний ответ сервиса как есть. Хранится на диске: после сна погода видна сразу. */
@Serializable
data class WeatherCache(val body: String, val fetchedAtEpochSecond: Long, val latitude: Double, val longitude: Double) {
    internal val point: GeoPoint get() = GeoPoint(latitude, longitude)
    internal val fetchedAt: Instant get() = Instant.ofEpochSecond(fetchedAtEpochSecond)
}

interface WeatherCacheStore {
    suspend fun load(): WeatherCache?
    suspend fun save(cache: WeatherCache)
}

/**
 * Погода по месту машины. Запрос не чаще раза в 30 минут, раньше — при смещении больше 10 км
 * или по тапу. Без сети показывается прошлый ответ, через час он отмечается устаревшим.
 */
class OpenMeteoWeatherRepository(
    scope: CoroutineScope,
    /** `null`, пока место неизвестно. */
    private val position: Flow<GeoPoint?>,
    private val store: WeatherCacheStore,
    private val clock: Clock,
    private val io: CoroutineDispatcher,
    private val download: (String) -> String = OpenMeteo::download,
    private val staleAfter: Duration = StalenessPolicy.DEFAULT.weather,
) : WeatherRepository {

    private class Loaded(val weather: Weather, val fetchedAt: Instant, val point: GeoPoint)

    private val loaded = MutableStateFlow<Loaded?>(null)
    private val error = MutableStateFlow<WeatherError?>(null)
    private val loading = Mutex()

    override val state: StateFlow<WeatherState> = channelFlow {
        launch { restore(); keepFresh() }
        combine(loaded, error, ageTicks()) { data, failure, _ -> describe(data, failure) }
            .distinctUntilChanged()
            .collect(::send)
    }.stateIn(scope, SharingStarted.WhileSubscribed(5_000), WeatherState.Loading)

    override suspend fun refresh() {
        val here = withTimeoutOrNull(POSITION_WAIT_MS) { position.first { it != null } } ?: loaded.value?.point
        if (here == null) error.value = WeatherError.NO_LOCATION else fetch(here)
    }

    private suspend fun restore() {
        if (loaded.value != null) return
        val cache = store.load() ?: return
        // Формат ответа мог смениться вместе с версией приложения: такой кеш просто не нужен.
        val weather = runCatching { OpenMeteo.parse(cache.body) }.getOrNull() ?: return
        loaded.value = Loaded(weather, cache.fetchedAt, cache.point)
    }

    private suspend fun keepFresh() = position.collectLatest { here ->
        while (true) {
            val current = loaded.value
            val point = here ?: current?.point
            if (point == null) {
                error.value = WeatherError.NO_LOCATION
                return@collectLatest
            }
            val age = current?.let { Duration.between(it.fetchedAt, clock.instant()) }
            val isFresh = current != null && age != null && age < REFRESH_EVERY && !age.isNegative &&
                straightKm(current.point, point) <= MOVED_KM
            delay(if (isFresh || fetch(point)) CHECK_EVERY_MS else RETRY_MS)
        }
    }

    private suspend fun fetch(point: GeoPoint): Boolean = loading.withLock {
        try {
            val body = runInterruptible(io) { download(OpenMeteo.url(point)) }
            val now = clock.instant()
            loaded.value = Loaded(OpenMeteo.parse(body), now, point)
            error.value = null
            store.save(WeatherCache(body, now.epochSecond, point.latitude, point.longitude))
            true
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: OpenMeteo.Refused) {
            error.value = WeatherError.SERVICE
            false
        } catch (_: IOException) {
            error.value = WeatherError.NO_NETWORK
            false
        } catch (_: IllegalArgumentException) {
            // Сюда попадает и ошибка разбора ответа.
            error.value = WeatherError.SERVICE
            false
        }
    }

    private fun describe(data: Loaded?, failure: WeatherError?): WeatherState = when {
        data != null -> WeatherState.Content(
            weather = data.weather,
            updatedAt = data.fetchedAt,
            isStale = Duration.between(data.fetchedAt, clock.instant()) > staleAfter,
        )
        failure != null -> WeatherState.Error(failure)
        else -> WeatherState.Loading
    }

    private fun ageTicks(): Flow<Unit> = flow {
        while (true) {
            emit(Unit)
            delay(CHECK_EVERY_MS)
        }
    }

    private companion object {
        val REFRESH_EVERY: Duration = Duration.ofMinutes(30)
        const val MOVED_KM = 10f
        const val CHECK_EVERY_MS = 60_000L
        const val RETRY_MS = 5 * 60_000L
        const val POSITION_WAIT_MS = 3_000L
    }
}
