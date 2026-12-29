package dev.better.core.data.weather

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.time.Clock
import java.time.Instant
import java.time.LocalDate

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
    /** Сегодня и следующие дни. */
    val days: List<WeatherDay>,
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
                days = listOf(
                    WeatherDay(today, -7f, -3f, WeatherCondition.SNOW),
                    WeatherDay(today.plusDays(1), -11f, -6f, WeatherCondition.CLOUDY),
                    WeatherDay(today.plusDays(2), -13f, -8f, WeatherCondition.CLEAR),
                ),
            ),
            updatedAt = clock.instant(),
            isStale = false,
        )
    }
}
