package dev.better.launcher.ui

import androidx.compose.runtime.Composable
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import dev.better.core.data.weather.WeatherCondition
import dev.better.core.design.icon.BetterIcon
import dev.better.launcher.R
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

/** Числа по правилам раздела 8 UI-спеки: десятичная запятая и настоящий минус. */
object Numbers {
    private const val MINUS = "−"
    private const val GROUP = "\u00A0"

    /** Тысячи отделяются пробелом с пяти знаков: `18 240`, но `1240`. */
    fun whole(value: Int): String {
        val digits = abs(value).toString()
        val grouped = if (digits.length < 5) digits else digits.reversed().chunked(3).joinToString(GROUP).reversed()
        return sign(value < 0) + grouped
    }

    fun decimal(value: Float, places: Int = 1): String {
        val text = String.format(Locale.ROOT, "%.${places}f", abs(value)).replace('.', ',')
        val isZero = text.all { it == '0' || it == ',' }
        return sign(value < 0 && !isZero) + text
    }

    /** Один знак после запятой, если он не ноль: `120`, `3,5`. */
    fun short(value: Float): String = decimal(value).removeSuffix(",0")

    private fun sign(negative: Boolean) = if (negative) MINUS else ""
}

@Composable
fun percentText(value: Int): String = stringResource(R.string.format_percent, value)

@Composable
fun temperatureText(celsius: Int): String = stringResource(R.string.format_temperature, Numbers.whole(celsius))

@Composable
fun temperatureText(celsius: Float): String = temperatureText(celsius.roundToInt())

@Composable
fun kmText(value: Int): String = stringResource(R.string.format_km, Numbers.whole(value))

@Composable
fun kmText(value: Float): String = stringResource(R.string.format_km, Numbers.short(value))

@Composable
fun kwText(value: Float): String = stringResource(R.string.format_kw, Numbers.short(value))

/** `9 мин`, `3 ч 50`. */
@Composable
fun durationText(minutes: Int): String =
    if (minutes < 60) {
        stringResource(R.string.format_minutes, minutes)
    } else {
        stringResource(R.string.format_hours_minutes, minutes / 60, minutes % 60)
    }

/** `вт 29`. */
@Composable
fun shortDateText(date: LocalDate): String = "${weekdayText(date)} ${date.dayOfMonth}"

@Composable
fun weekdayText(date: LocalDate): String = stringArrayResource(R.array.weekdays_short)[date.dayOfWeek.value - 1]

fun clockText(time: LocalTime, use24Hour: Boolean): String {
    val hour = if (use24Hour) time.hour else (time.hour + 11) % 12 + 1
    val pattern = if (use24Hour) "%02d:%02d" else "%d:%02d"
    return String.format(Locale.ROOT, pattern, hour, time.minute)
}

fun weatherIcon(condition: WeatherCondition, isDay: Boolean): BetterIcon = when (condition) {
    WeatherCondition.CLEAR -> if (isDay) BetterIcon.SUN else BetterIcon.MOON
    WeatherCondition.PARTLY_CLOUDY -> if (isDay) BetterIcon.CLOUD_SUN else BetterIcon.CLOUD
    WeatherCondition.CLOUDY -> BetterIcon.CLOUD
    WeatherCondition.FOG -> BetterIcon.FOG
    WeatherCondition.DRIZZLE, WeatherCondition.RAIN -> BetterIcon.RAIN
    WeatherCondition.SLEET, WeatherCondition.SNOW -> BetterIcon.SNOW
    WeatherCondition.THUNDERSTORM -> BetterIcon.STORM
}
