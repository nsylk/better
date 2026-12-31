package dev.better.launcher.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import dev.better.core.data.stations.ConnectorStatus
import dev.better.core.data.stations.ConnectorType
import dev.better.core.data.stations.StationItem
import dev.better.core.data.stations.StationStatus
import dev.better.core.design.component.Button
import dev.better.core.design.component.Card
import dev.better.core.design.component.Chip
import dev.better.core.design.component.Spinner
import dev.better.core.design.component.Text
import dev.better.core.design.component.bottomLine
import dev.better.core.design.component.press
import dev.better.core.design.component.pressEffect
import dev.better.core.design.component.rememberInteraction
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
import dev.better.launcher.ui.durationText
import dev.better.launcher.ui.kmText
import dev.better.launcher.ui.kwText
import java.time.Instant
import java.time.ZoneId
import kotlin.math.roundToInt

@Composable
fun ColumnScope.StationsPage(
    state: StationsPageState,
    isWide: Boolean,
    zone: ZoneId,
    use24Hour: Boolean,
    route: (StationItem) -> (() -> Unit)?,
    onEnableWifi: () -> Unit,
) {
    AwaitData(state.isLoading)
    val gap = if (state.isOffline) 12.dp else 16.dp
    val top: @Composable () -> Unit = {
        when {
            state.isLoading -> Row(Modifier.fillMaxWidth(), Arrangement.Center) { Spinner() }
            state.isOffline -> OfflineCard(state.outdatedSince, zone, use24Hour, onEnableWifi.takeIf { state.canEnableWifi })
            state.isEmpty -> Text(stringResource(R.string.stations_empty), style = BetterTheme.type.action)
        }
        state.featured?.let { Part { FeaturedStation(it, route(it)) } }
    }
    val list: @Composable (List<StationItem>) -> Unit = { stations ->
        MutedWhen(state.isOffline) {
            Column {
                stations.forEachIndexed { index, station ->
                    Part { StationRow(station, last = index == stations.lastIndex, onClick = route(station)) }
                }
            }
        }
    }
    val hasNothing = state.featured == null && state.others.isEmpty()
    if (isWide && hasNothing) {
        WideCenter { NoStations(state, onEnableWifi) }
    } else if (isWide) {
        WideBody(gap, left = { top() }, right = { list(state.others.take(WIDE_ROWS)) })
    } else {
        PageBody(gap) {
            top()
            list(state.others)
        }
    }
}

/** Широкий виджет без единой станции. «Обновить» остаётся в шапке. */
@Composable
private fun NoStations(state: StationsPageState, onEnableWifi: () -> Unit) = when {
    state.isLoading -> Spinner()
    state.isOffline -> SlotMessage(
        BetterIcon.NO_DATA,
        stringResource(R.string.no_network),
        buttons = if (state.canEnableWifi) {
            { WideButton(R.string.enable_wifi, BetterIcon.WIFI, onClick = onEnableWifi) }
        } else {
            null
        },
    )

    else -> SlotMessage(BetterIcon.STATION, stringResource(R.string.stations_empty), tint = BetterTheme.colors.ink)
}

/** В широком виджете столько строк помещается без прокрутки. */
private const val WIDE_ROWS = 5

@Composable
private fun OfflineCard(since: Instant?, zone: ZoneId, use24Hour: Boolean, onEnableWifi: (() -> Unit)?) {
    Card(Modifier.fillMaxWidth(), gap = 16.dp) {
        Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(BetterIcon.NO_DATA, size = 28.dp, tint = BetterTheme.colors.warnInk)
            Column {
                Text(stringResource(R.string.no_network), style = BetterTheme.type.action)
                since?.let {
                    Text(
                        stringResource(R.string.data_as_of, clockText(it.atZone(zone).toLocalTime(), use24Hour)),
                        style = BetterTheme.type.caption,
                        color = BetterTheme.colors.mute,
                    )
                }
            }
        }
        onEnableWifi?.let {
            Button(stringResource(R.string.enable_wifi), it, Modifier.fillMaxWidth(), BetterIcon.WIFI)
        }
    }
}

/** Ближайшая свободная станция. */
@Composable
internal fun FeaturedStation(station: StationItem, onRoute: (() -> Unit)?) {
    val status = station.status
    Card(Modifier.fillMaxWidth(), gap = 14.dp) {
        Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(status.displayName, style = BetterTheme.type.action, maxLines = 2)
                Values(listOfNotNull(station.distanceKm?.let { kmText(it) }, station.driveMinutes?.let { durationText(it) }))
            }
            Plugs(status, big = true)
        }
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Text(freeText(status), style = BetterTheme.type.value)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                // У станции бывают разные разъёмы: показывается самый мощный из свободных.
                val best = status.connectors.filter { it.status == ConnectorStatus.FREE }
                    .maxByOrNull { it.powerKw }
                best?.let {
                    Chip(connectorName(it.type))
                    Chip(kwText(it.powerKw))
                }
            }
        }
        onRoute?.let { Button(stringResource(R.string.route), it, Modifier.fillMaxWidth(), BetterIcon.ROUTE) }
    }
}

@Composable
private fun StationRow(station: StationItem, last: Boolean, onClick: (() -> Unit)?) {
    val status = station.status
    val interaction = rememberInteraction()
    Row(
        Modifier
            .press(interaction, { onClick?.invoke() }, enabled = onClick != null)
            .pressEffect(interaction, RoundedCornerShape(12.dp))
            .fillMaxWidth()
            .height(76.dp)
            .bottomLine(BetterTheme.colors.line, !last),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(status.displayName, style = BetterTheme.type.action)
            Values(
                listOfNotNull(
                    status.connectors.maxOfOrNull { it.powerKw }?.let { kwText(it) },
                    station.distanceKm?.let { kmText(it) },
                ),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(6.dp), horizontalAlignment = Alignment.End) {
            Plugs(status, big = false)
            if (status.isOffline) {
                Text(
                    stringResource(R.string.stations_offline),
                    style = BetterTheme.type.caption,
                    color = BetterTheme.colors.mute,
                )
            } else {
                Text(
                    freeText(status),
                    style = BetterTheme.type.action,
                    color = if (status.hasFree) BetterTheme.colors.ink else BetterTheme.colors.mute,
                )
            }
        }
    }
}

@Composable
private fun freeText(status: StationStatus) =
    stringResource(R.string.stations_free_of, status.freeCount, status.totalCount)

/** Места: свободные залиты, занятые серые, без связи только контур. Число всегда стоит рядом. */
@Composable
private fun Plugs(status: StationStatus, big: Boolean) {
    val colors = BetterTheme.colors
    val shape = RoundedCornerShape(if (big) 7.dp else 4.dp)
    val size = if (big) Modifier.size(22.dp, 34.dp) else Modifier.size(12.dp, 20.dp)
    Row(horizontalArrangement = Arrangement.spacedBy(if (big) 6.dp else 4.dp)) {
        val (free, total) = plugDots(status.freeCount, status.totalCount)
        repeat(total) { index ->
            Box(
                when {
                    status.isOffline -> size.border(2.dp, colors.line, shape)
                    index < free -> size.background(colors.ok, shape)
                    else -> size.background(colors.control, shape)
                },
            )
        }
    }
}

/**
 * Сколько значков залить и сколько нарисовать. Мест больше шести — шесть значков в той же доле: место есть,
 * значит, хотя бы один залит; занято хоть одно — залиты не все.
 */
internal fun plugDots(free: Int, total: Int): Pair<Int, Int> {
    if (total <= MAX_PLUGS) return free to total
    val share = (MAX_PLUGS * free / total.toFloat()).roundToInt()
    return when (free) {
        0 -> 0
        total -> MAX_PLUGS
        else -> share.coerceIn(1, MAX_PLUGS - 1)
    } to MAX_PLUGS
}

private const val MAX_PLUGS = 6

@Composable
fun connectorName(type: ConnectorType): String = stringResource(
    when (type) {
        ConnectorType.GBT_DC, ConnectorType.GBT_AC -> R.string.connector_gbt
        ConnectorType.CCS2 -> R.string.connector_ccs2
        ConnectorType.TYPE2 -> R.string.connector_type2
        ConnectorType.CHADEMO -> R.string.connector_chademo
    },
)
