package dev.better.core.data

import dev.better.core.data.stations.GeoPoint
import dev.better.core.data.weather.OpenMeteo
import dev.better.core.data.weather.OpenMeteoWeatherRepository
import dev.better.core.data.weather.WeatherCache
import dev.better.core.data.weather.WeatherCacheStore
import dev.better.core.data.weather.WeatherCondition
import dev.better.core.data.weather.WeatherError
import dev.better.core.data.weather.WeatherState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException
import java.time.Clock
import java.time.Duration
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class WeatherTest {

    private val start = Instant.parse("2026-12-29T10:20:00Z")
    private val place = GeoPoint(10.123456, 20.987654)

    /** Образец по документации Open-Meteo. Живой ответ сервиса в этой среде получить нельзя. */
    private val sample: String = buildString {
        val hours = (0 until 96).map { LocalDateTime.of(2026, 12, 29, 0, 0).plusHours(it.toLong()) }
        append("""{"latitude":10.1,"longitude":21.0,"utc_offset_seconds":0,"timezone":"GMT",""")
        append(""""current_units":{"time":"iso8601"},"current":{"time":"2026-12-29T10:15","interval":900,""")
        append(""""temperature_2m":-4.2,"apparent_temperature":-9.1,"weather_code":73,"is_day":1,"wind_speed_10m":3.4},""")
        append(""""hourly":{"time":[${hours.joinToString(",") { "\"$it\"" }}],""")
        append(""""temperature_2m":[${hours.indices.joinToString(",") { "-$it.0" }}],""")
        append(""""weather_code":[${hours.indices.joinToString(",") { if (it < 15) "71" else "3" }}],""")
        append(""""is_day":[${hours.joinToString(",") { if (it.hour in 9..16) "1" else "0" }}]},""")
        append(""""daily":{"time":["2026-12-29","2026-12-30","2026-12-31","2027-01-01"],"weather_code":[73,3,0,1],""")
        append(""""temperature_2m_max":[-3.0,-6.0,-8.0,-5.0],"temperature_2m_min":[-7.0,-11.0,-13.0,-10.0]}}""")
    }

    private class MemoryCache(var cache: WeatherCache? = null) : WeatherCacheStore {
        override suspend fun load() = cache
        override suspend fun save(cache: WeatherCache) {
            this.cache = cache
        }
    }

    private val position = MutableStateFlow<GeoPoint?>(place)
    private val cache = MemoryCache()
    private val requests = mutableListOf<String>()
    private var answer: () -> String = { sample }

    private fun TestScope.repository() = OpenMeteoWeatherRepository(
        scope = backgroundScope,
        position = position,
        store = cache,
        clock = object : Clock() {
            override fun getZone(): ZoneId = ZoneOffset.UTC
            override fun withZone(zone: ZoneId) = this
            override fun instant(): Instant = start.plusMillis(currentTime)
        },
        io = StandardTestDispatcher(testScheduler),
        download = {
            requests += it
            answer()
        },
    ).also { it.state.launchIn(backgroundScope) }

    private val OpenMeteoWeatherRepository.content get() = state.value as WeatherState.Content

    @Test
    fun `answer is parsed`() {
        val weather = OpenMeteo.parse(sample)
        assertEquals(-4.2f, weather.temperatureC)
        assertEquals(-9.1f, weather.feelsLikeC)
        assertEquals(3.4f, weather.windMs)
        assertEquals(WeatherCondition.SNOW, weather.condition)
        assertTrue(weather.isDay)
        assertEquals(listOf(13, 16, 19, 22), weather.hours.map { it.time.hour })
        assertEquals(listOf(-13f, -16f, -19f, -22f), weather.hours.map { it.temperatureC })
        assertEquals(listOf(true, true, false, false), weather.hours.map { it.isDay })
        assertEquals(WeatherCondition.CLOUDY, weather.hours.last().condition)
        assertEquals(4, weather.days.size)
        assertEquals(LocalDate.of(2027, 1, 1), weather.days.last().date)
    }

    @Test
    fun `exact place is not sent to the service`() {
        val url = OpenMeteo.url(place)
        assertTrue(url, "latitude=10.12&longitude=20.99&" in url)
    }

    @Test
    fun `forecast is refreshed every half an hour`() = runTest {
        val repository = repository()
        advanceTimeBy(1_000)
        assertEquals(-4.2f, repository.content.weather.temperatureC)
        assertEquals(1, requests.size)
        advanceTimeBy(Duration.ofMinutes(29).toMillis())
        assertEquals(1, requests.size)
        advanceTimeBy(Duration.ofMinutes(3).toMillis())
        assertEquals(2, requests.size)
    }

    @Test
    fun `short trip does not trigger a request but a long one does`() = runTest {
        repository()
        advanceTimeBy(1_000)
        position.value = place.copy(latitude = place.latitude + 0.05)
        advanceTimeBy(1_000)
        assertEquals(1, requests.size)
        position.value = place.copy(latitude = place.latitude + 0.12)
        advanceTimeBy(1_000)
        assertEquals(2, requests.size)
    }

    @Test
    fun `cache is shown at once and goes stale without network`() = runTest {
        cache.cache = WeatherCache(sample, start.minusSeconds(50 * 60).epochSecond, place.latitude, place.longitude)
        answer = { throw IOException("нет сети") }
        val repository = repository()
        advanceTimeBy(1_000)
        assertFalse(repository.content.isStale)
        advanceTimeBy(Duration.ofMinutes(12).toMillis())
        assertTrue(repository.content.isStale)

        answer = { sample }
        advanceTimeBy(Duration.ofMinutes(6).toMillis())
        assertFalse(repository.content.isStale)
        assertEquals(repository.content.updatedAt.epochSecond, cache.cache?.fetchedAtEpochSecond)
    }

    @Test
    fun `reasons are told apart`() = runTest {
        position.value = null
        val repository = repository()
        advanceTimeBy(1_000)
        assertEquals(WeatherState.Error(WeatherError.NO_LOCATION), repository.state.value)

        answer = { throw IOException("нет сети") }
        position.value = place
        advanceTimeBy(1_000)
        assertEquals(WeatherState.Error(WeatherError.NO_NETWORK), repository.state.value)

        // Сеть есть, сервис отказал.
        answer = { throw OpenMeteo.Refused(429) }
        repository.refresh()
        advanceTimeBy(1_000)
        assertEquals(WeatherState.Error(WeatherError.SERVICE), repository.state.value)

        answer = { """{"error":true}""" }
        repository.refresh()
        advanceTimeBy(1_000)
        assertEquals(WeatherState.Error(WeatherError.SERVICE), repository.state.value)

        answer = { sample }
        repository.refresh()
        advanceTimeBy(1_000)
        assertEquals(WeatherCondition.SNOW, repository.content.weather.condition)
    }

    @Test
    fun `damaged cache is ignored`() = runTest {
        cache.cache = WeatherCache("{", start.epochSecond, place.latitude, place.longitude)
        val repository = repository()
        advanceTimeBy(1_000)
        assertEquals(-4.2f, repository.content.weather.temperatureC)
    }
}
