package dev.better.core.data.weather

import dev.better.core.data.stations.GeoPoint
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.time.LocalDate
import java.time.LocalDateTime
import java.util.Locale

/** Прогноз Open-Meteo: без ключа, данные CC BY 4.0. */
internal object OpenMeteo {

    private const val TIMEOUT_MS = 10_000
    private const val HOUR_POINTS = 4
    private const val HOUR_STEP = 3L
    /** Сегодня и шесть следующих дней: столько показывает широкий виджет. */
    private const val DAYS = 7

    /** Сеть есть, но сервис не дал прогноза: лимит запросов или сбой у него. */
    class Refused(code: Int) : IOException("Open-Meteo ответил $code")

    private val JSON = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
    }

    /** Координаты округлены до сотых, это около километра: точное место машины сервису не нужно. */
    fun url(point: GeoPoint): String {
        val latitude = String.format(Locale.ROOT, "%.2f", point.latitude)
        val longitude = String.format(Locale.ROOT, "%.2f", point.longitude)
        return "https://api.open-meteo.com/v1/forecast?latitude=$latitude&longitude=$longitude" +
            "&current=temperature_2m,apparent_temperature,weather_code,is_day,wind_speed_10m" +
            "&hourly=temperature_2m,weather_code,is_day" +
            "&daily=weather_code,temperature_2m_max,temperature_2m_min" +
            "&forecast_days=$DAYS&wind_speed_unit=ms&timezone=auto"
    }

    fun download(url: String): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.connectTimeout = TIMEOUT_MS
            connection.readTimeout = TIMEOUT_MS
            if (connection.responseCode != HttpURLConnection.HTTP_OK) {
                throw Refused(connection.responseCode)
            }
            return connection.inputStream.bufferedReader().use { it.readText() }
        } finally {
            connection.disconnect()
        }
    }

    fun parse(body: String): Weather {
        val response = JSON.decodeFromString(Response.serializer(), body)
        val now = LocalDateTime.parse(response.current.time)
        return Weather(
            temperatureC = response.current.temperature,
            feelsLikeC = response.current.apparentTemperature,
            condition = condition(response.current.weatherCode),
            isDay = response.current.isDay == 1,
            windMs = response.current.windSpeed,
            hours = hours(response.hourly, now),
            days = response.daily.time.indices.map { index ->
                WeatherDay(
                    date = LocalDate.parse(response.daily.time[index]),
                    minC = response.daily.min[index],
                    maxC = response.daily.max[index],
                    condition = condition(response.daily.weatherCode[index]),
                )
            },
        )
    }

    /** Ближайшие точки через 3, 6, 9 и 12 часов от начала текущего часа. */
    private fun hours(hourly: Hourly, now: LocalDateTime): List<WeatherHour> {
        val byTime = hourly.time.withIndex().associate { (index, time) -> LocalDateTime.parse(time) to index }
        val hour = now.withMinute(0).withSecond(0).withNano(0)
        return (1..HOUR_POINTS).mapNotNull { step ->
            val time = hour.plusHours(HOUR_STEP * step)
            val index = byTime[time] ?: return@mapNotNull null
            WeatherHour(
                time = time,
                temperatureC = hourly.temperature[index],
                condition = condition(hourly.weatherCode[index]),
                isDay = hourly.isDay[index] == 1,
            )
        }
    }

    /** Коды WMO 4677 в том объёме, который отдаёт Open-Meteo. */
    fun condition(code: Int): WeatherCondition = when (code) {
        0 -> WeatherCondition.CLEAR
        1, 2 -> WeatherCondition.PARTLY_CLOUDY
        3 -> WeatherCondition.CLOUDY
        45, 48 -> WeatherCondition.FOG
        51, 53, 55 -> WeatherCondition.DRIZZLE
        56, 57, 66, 67 -> WeatherCondition.SLEET
        61, 63, 65, 80, 81, 82 -> WeatherCondition.RAIN
        71, 73, 75, 77, 85, 86 -> WeatherCondition.SNOW
        95, 96, 99 -> WeatherCondition.THUNDERSTORM
        else -> WeatherCondition.CLOUDY
    }

    @Serializable
    private class Response(val current: Current, val hourly: Hourly, val daily: Daily)

    @Serializable
    private class Current(
        val time: String,
        @SerialName("temperature_2m") val temperature: Float,
        @SerialName("apparent_temperature") val apparentTemperature: Float,
        @SerialName("weather_code") val weatherCode: Int,
        @SerialName("is_day") val isDay: Int,
        @SerialName("wind_speed_10m") val windSpeed: Float,
    )

    @Serializable
    private class Hourly(
        val time: List<String>,
        @SerialName("temperature_2m") val temperature: List<Float>,
        @SerialName("weather_code") val weatherCode: List<Int>,
        @SerialName("is_day") val isDay: List<Int>,
    )

    @Serializable
    private class Daily(
        val time: List<String>,
        @SerialName("weather_code") val weatherCode: List<Int>,
        @SerialName("temperature_2m_max") val max: List<Float>,
        @SerialName("temperature_2m_min") val min: List<Float>,
    )
}
