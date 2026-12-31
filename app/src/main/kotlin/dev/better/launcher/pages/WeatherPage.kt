package dev.better.launcher.pages

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.better.core.data.weather.Weather
import dev.better.core.data.weather.WeatherDay
import dev.better.core.data.weather.WeatherError
import dev.better.core.data.weather.WeatherHour
import dev.better.core.data.weather.WeatherState
import dev.better.core.design.component.Button
import dev.better.core.design.component.Card
import dev.better.core.design.component.Spinner
import dev.better.core.design.component.Text
import dev.better.core.design.component.bottomLine
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterTheme
import dev.better.core.design.theme.MutedWhen
import dev.better.launcher.R
import dev.better.launcher.slots.SlotMessage
import dev.better.launcher.slots.WideButton
import dev.better.launcher.ui.AwaitData
import dev.better.launcher.ui.Part
import dev.better.launcher.ui.clockText
import dev.better.launcher.ui.temperatureText
import dev.better.launcher.ui.weatherIcon
import dev.better.launcher.ui.weekdayText
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId

@Composable
fun ColumnScope.WeatherPage(
    state: WeatherState,
    isWide: Boolean,
    today: LocalDate,
    zone: ZoneId,
    use24Hour: Boolean,
    onRetry: () -> Unit,
    onAllowLocation: () -> Unit,
) {
    AwaitData(state == WeatherState.Loading)
    when (state) {
        WeatherState.Loading ->
            if (isWide) WideCenter { Spinner() } else PageBody { Row(Modifier.fillMaxWidth(), Arrangement.Center) { Spinner() } }

        is WeatherState.Error ->
            if (isWide) {
                WideCenter { WeatherMessage(state.reason, onRetry, onAllowLocation) }
            } else {
                WeatherProblem(state.reason, onRetry, onAllowLocation)
            }

        is WeatherState.Content -> {
            val now: @Composable () -> Unit = {
                if (state.isStale) StaleNote(state.updatedAt, zone, use24Hour)
                MutedWhen(state.isStale) { Today(state.weather, today) }
            }
            if (isWide) {
                WideBody(left = { now() }, right = { MutedWhen(state.isStale) { NextDays(state.weather, today, count = 6) } })
            } else {
                PageBody {
                    now()
                    MutedWhen(state.isStale) { NextDays(state.weather, today, count = 3) }
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.WeatherProblem(reason: WeatherError, onRetry: () -> Unit, onAllowLocation: () -> Unit) {
    val noLocation = reason == WeatherError.NO_LOCATION
    PageBody(
        bottom = {
            Button(
                stringResource(if (noLocation) R.string.allow else R.string.action_retry),
                if (noLocation) onAllowLocation else onRetry,
                Modifier.fillMaxWidth(),
                if (noLocation) BetterIcon.PLACE else BetterIcon.RESTART,
            )
        },
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(BetterIcon.NO_DATA, size = 28.dp, tint = BetterTheme.colors.warnInk)
            Text(stringResource(problemText(reason)), style = BetterTheme.type.action)
        }
    }
}

private fun problemText(reason: WeatherError): Int = when (reason) {
    WeatherError.NO_NETWORK -> R.string.no_network
    WeatherError.NO_LOCATION -> R.string.weather_no_location
    WeatherError.SERVICE -> R.string.weather_unavailable
}

/** То же для широкого виджета: по центру, как состояние слота. */
@Composable
private fun WeatherMessage(reason: WeatherError, onRetry: () -> Unit, onAllowLocation: () -> Unit) =
    SlotMessage(BetterIcon.NO_DATA, stringResource(problemText(reason))) {
        if (reason == WeatherError.NO_LOCATION) {
            WideButton(R.string.allow, BetterIcon.PLACE, onClick = onAllowLocation)
        } else {
            WideButton(R.string.action_retry, BetterIcon.RESTART, onClick = onRetry)
        }
    }

@Composable
private fun StaleNote(updatedAt: Instant, zone: ZoneId, use24Hour: Boolean) {
    val warn = BetterTheme.colors.warnInk
    // Строка стоит между шапкой и температурой и почти не сдвигает остальное.
    Row(
        Modifier.fillMaxWidth().height(10.dp).offset(y = 2.dp).requiredHeight(28.dp),
        Arrangement.spacedBy(10.dp),
        Alignment.CenterVertically,
    ) {
        Icon(BetterIcon.NO_DATA, tint = warn)
        Text(stringResource(R.string.no_network), style = BetterTheme.type.action, color = warn)
        Spacer(Modifier.weight(1f))
        Text(
            stringResource(R.string.as_of, clockText(updatedAt.atZone(zone).toLocalTime(), use24Hour)),
            color = BetterTheme.colors.mute,
        )
    }
}

@Composable
private fun Today(weather: Weather, today: LocalDate) {
    Part {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(temperatureText(weather.temperatureC), style = BetterTheme.type.display)
            Icon(weatherIcon(weather.condition, weather.isDay), size = 72.dp)
        }
    }
    Part {
        TileRow {
            StatTile(stringResource(R.string.weather_feels_like)) {
                Text(temperatureText(weather.feelsLikeC), style = BetterTheme.type.number)
            }
            weather.days.firstOrNull { it.date == today }?.let { day ->
                StatTile(stringResource(R.string.weather_today)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(14.dp)) {
                        Text(temperatureText(day.minC), style = BetterTheme.type.number, color = BetterTheme.colors.mute)
                        Text(temperatureText(day.maxC), style = BetterTheme.type.number)
                    }
                }
            }
        }
    }
    if (weather.hours.isNotEmpty()) Part {
        Card(Modifier.fillMaxWidth(), PaddingValues(horizontal = 8.dp, vertical = 16.dp)) {
            Row(Modifier.fillMaxWidth()) { weather.hours.take(4).forEach { Hour(it, Modifier.weight(1f)) } }
        }
    }
}

@Composable
private fun NextDays(weather: Weather, today: LocalDate, count: Int) {
    val next = weather.days.filter { it.date > today }.take(count)
    Column { next.forEachIndexed { index, day -> Part { Day(day, last = index == next.lastIndex) } } }
}

@Composable
private fun Hour(hour: WeatherHour, modifier: Modifier) {
    Column(modifier, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        Text(hour.time.hour.toString(), style = BetterTheme.type.caption, color = BetterTheme.colors.mute)
        Icon(weatherIcon(hour.condition, hour.isDay), size = 28.dp)
        Text(temperatureText(hour.temperatureC), style = BetterTheme.type.action)
    }
}

@Composable
private fun Day(day: WeatherDay, last: Boolean) {
    Row(
        Modifier.fillMaxWidth().height(56.dp).bottomLine(BetterTheme.colors.line, !last),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(weekdayText(day.date), Modifier.width(56.dp))
        Icon(weatherIcon(day.condition, isDay = true), size = 28.dp)
        Spacer(Modifier.weight(1f))
        // Столбцы растут вместе со шрифтом: обрезанное число читалось бы как другое.
        val scale = LocalDensity.current.fontScale
        Text(
            temperatureText(day.minC),
            Modifier.width(56.dp * scale),
            color = BetterTheme.colors.mute,
            align = TextAlign.End,
        )
        Text(temperatureText(day.maxC), Modifier.width(64.dp * scale), BetterTheme.type.action, align = TextAlign.End)
    }
}
