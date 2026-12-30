package dev.better.core.data.weather

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit

interface WeatherRepository {
    val state: StateFlow<WeatherState>

    /** Обновление по тапу. По расписанию репозиторий обновляется сам, пока экран виден. */
    suspend fun refresh()
}

sealed interface WeatherState {
    data object Loading : WeatherState

    /** [isStale] означает, что показан кеш старше срока, а обновить не удалось. */
    data class Content(val weather: Weather, val updatedAt: Instant, val isStale: Boolean) : WeatherState

    data class Error(val reason: WeatherError) : WeatherState
}

enum class WeatherError { NO_NETWORK, NO_LOCATION, SERVICE }

data class Weather(
    val temperatureC: Float,
    val feelsLikeC: Float,
    val condition: WeatherCondition,
    val isDay: Boolean,
    val windMs: Float,
    /** Четыре точки вперёд с шагом три часа. */
    val hours: List<WeatherHour>,
    /** Сегодня и три следующих дня. */
    val days: List<WeatherDay>,
)

/** [time] — местное время точки прогноза. */
data class WeatherHour(
    val time: LocalDateTime,
    val temperatureC: Float,
    val condition: WeatherCondition,
    val isDay: Boolean,
)

data class WeatherDay(val date: LocalDate, val minC: Float, val maxC: Float, val condition: WeatherCondition)

enum class WeatherCondition { CLEAR, PARTLY_CLOUDY, CLOUDY, FOG, DRIZZLE, RAIN, SLEET, SNOW, THUNDERSTORM }

class MockWeatherRepository(private val clock: Clock) : WeatherRepository {
    private val _state = MutableStateFlow<WeatherState>(content())
    override val state: StateFlow<WeatherState> = _state.asStateFlow()

    override suspend fun refresh() {
        _state.value = content()
    }

    fun setState(state: WeatherState) {
        _state.value = state
    }

    private fun content(): WeatherState.Content {
        val today = LocalDate.now(clock)
        return WeatherState.Content(
            weather = Weather(
                temperatureC = -4f,
                feelsLikeC = -9f,
                condition = WeatherCondition.SNOW,
                isDay = true,
                windMs = 3f,
                hours = listOf(-5f, -6f, -7f, -8f).mapIndexed { index, temperature ->
                    val time = LocalDateTime.now(clock).truncatedTo(ChronoUnit.HOURS).plusHours(3L * (index + 1))
                    WeatherHour(
                        time = time,
                        temperatureC = temperature,
                        condition = if (index < 2) WeatherCondition.SNOW else WeatherCondition.CLOUDY,
                        isDay = time.hour in 9..16,
                    )
                },
                // Числа совпадают с макетами на холсте.
                days = listOf(
                    WeatherDay(today, -7f, -3f, WeatherCondition.SNOW),
                    WeatherDay(today.plusDays(1), -9f, -3f, WeatherCondition.PARTLY_CLOUDY),
                    WeatherDay(today.plusDays(2), -12f, -6f, WeatherCondition.CLEAR),
                    WeatherDay(today.plusDays(3), -7f, -1f, WeatherCondition.SNOW),
                    WeatherDay(today.plusDays(4), -5f, 0f, WeatherCondition.CLOUDY),
                    WeatherDay(today.plusDays(5), -1f, 2f, WeatherCondition.RAIN),
                    WeatherDay(today.plusDays(6), -3f, 1f, WeatherCondition.CLOUDY),
                ),
            ),
            updatedAt = clock.instant(),
            isStale = false,
        )
    }
}
