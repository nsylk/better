package dev.better.launcher.pages

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentHeight
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import dev.better.core.data.stations.StationItem
import dev.better.core.design.component.Bars
import dev.better.core.design.component.Button
import dev.better.core.design.component.ButtonKind
import dev.better.core.design.component.Card
import dev.better.core.design.component.ChargeBar
import dev.better.core.design.component.GaugeTone
import dev.better.core.design.component.LocalContentColor
import dev.better.core.design.component.Spinner
import dev.better.core.design.component.Text
import dev.better.core.design.effect.softShadow
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.Accent
import dev.better.core.design.theme.BetterTheme
import dev.better.core.design.theme.MutedWhen
import dev.better.core.design.theme.ThemeFamily
import dev.better.launcher.R
import dev.better.launcher.slots.SlotMessage
import dev.better.launcher.slots.WideButton
import dev.better.launcher.ui.AwaitData
import dev.better.launcher.ui.Numbers
import dev.better.launcher.ui.Part
import dev.better.launcher.ui.durationText
import dev.better.launcher.ui.kmText
import dev.better.launcher.ui.kwText
import dev.better.launcher.ui.percentText

@Composable
fun ColumnScope.ChargePage(
    state: ChargePageState,
    isWide: Boolean,
    /** Маршрут до станции. `null` — станция без координат, кнопки нет. */
    route: (StationItem) -> (() -> Unit)?,
    onRefresh: () -> Unit,
    onConnect: () -> Unit,
    /** Владелец нажал «Подключить», попытка идёт. */
    isConnecting: Boolean = false,
    /** «Подключить» уже есть в соседнем слоте: причина одна, кнопка одна. */
    isConnectElsewhere: Boolean = false,
) {
    AwaitData((state as? ChargePageState.Missing)?.isLoading == true)
    when (state) {
        is ChargePageState.Missing -> {
            val connect = onConnect.takeIf { state.canConnect && !isConnectElsewhere }
            if (isWide) {
                WideCenter { NoVehicleMessage(state.isLoading, isConnecting, connect) }
            } else {
                MissingCharge(state, isConnecting, connect)
            }
        }

        is ChargePageState.Level -> ChargeLevel(state, isWide, route, onRefresh)
        is ChargePageState.Charging -> ChargingNow(state, isWide)
    }
}

@Composable
private fun ColumnScope.MissingCharge(state: ChargePageState.Missing, isConnecting: Boolean, onConnect: (() -> Unit)?) {
    PageBody(
        lift = HERO_LIFT,
        bottom = {
            if (onConnect != null) {
                Button(
                    stringResource(R.string.action_connect),
                    onConnect,
                    Modifier.fillMaxWidth(),
                    BetterIcon.RESTART,
                    pending = isConnecting,
                )
            }
        },
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            NumberWithUnit(
                stringResource(R.string.no_value),
                stringResource(R.string.unit_km),
                style = BetterTheme.type.display,
                unitStyle = BetterTheme.type.title,
                color = BetterTheme.colors.mute,
            )
            if (state.isLoading) Spinner()
        }
        if (!state.isLoading) NoVehicleData()
    }
}

/** Иконка и фраза «Нет данных от машины». */
@Composable
fun NoVehicleData(modifier: Modifier = Modifier) {
    Row(modifier, Arrangement.spacedBy(10.dp), Alignment.CenterVertically) {
        Icon(BetterIcon.NO_DATA, size = 28.dp, tint = BetterTheme.colors.warnInk)
        Text(stringResource(R.string.no_vehicle_data), style = BetterTheme.type.action)
    }
}

/** То же для широкого виджета: по центру, как состояние слота. */
@Composable
fun NoVehicleMessage(isLoading: Boolean, isConnecting: Boolean, onConnect: (() -> Unit)?) {
    if (isLoading) return Spinner()
    SlotMessage(
        BetterIcon.NO_DATA,
        stringResource(R.string.no_vehicle_data),
        buttons = onConnect?.let { { WideButton(R.string.action_connect, BetterIcon.RESTART, pending = isConnecting, onClick = it) } },
    )
}

@Composable
private fun ColumnScope.ChargeLevel(
    state: ChargePageState.Level,
    isWide: Boolean,
    route: (StationItem) -> (() -> Unit)?,
    onRefresh: () -> Unit,
) {
    val station = state.nearestFree
    val onRoute = station?.let(route)
    // Возраст стоит у шапки, а число под ним поднято так же, как без него.
    val lift = if (state.ageMinutes == null) HERO_LIFT else 0.dp
    val age: @Composable () -> Unit = {
        state.ageMinutes?.let { DataAge(it, Modifier.height(24.dp - HERO_LIFT).wrapContentHeight(Alignment.Top, unbounded = true)) }
    }
    if (isWide) {
        WideBody(
            lift = lift,
            left = {
                age()
                MutedWhen(state.isStale) { RangeAndAdvice(state) }
                if (state.isStale) RefreshButton(onRefresh) else station?.let { FeaturedStation(it, onRoute) }
            },
            right = {
                MutedWhen(state.isStale) {
                    if (state.consumption != null) {
                        Part {
                            Card(Modifier.fillMaxWidth()) { Consumption(state.consumption, state.consumptionSeries, 172.dp, gap = 16.dp) }
                        }
                    }
                    Part { ChargingTimes(state) }
                    TileRow {
                        state.kmToThreshold?.let {
                            StatTile(stringResource(R.string.until_threshold)) {
                                NumberWithUnit(Numbers.whole(it), stringResource(R.string.unit_km), color = valueColor(state.isEnergyStale))
                            }
                        }
                        state.energyKwh?.let {
                            StatTile(stringResource(R.string.energy)) {
                                NumberWithUnit(Numbers.decimal(it), stringResource(R.string.unit_kwh), color = valueColor(state.isEnergyStale))
                            }
                        }
                    }
                }
            },
        )
        return
    }
    PageBody(
        lift = lift,
        bottom = {
            if (state.isStale) {
                RefreshButton(onRefresh)
            } else if (onRoute != null) {
                Button(
                    stringResource(R.string.route),
                    onRoute,
                    Modifier.fillMaxWidth(),
                    BetterIcon.ROUTE,
                    trailing = station.distanceKm?.let { kmText(it) },
                )
            }
        },
    ) {
        age()
        MutedWhen(state.isStale) {
            RangeAndAdvice(state)
            if (state.consumption != null) Part { Consumption(state.consumption, state.consumptionSeries, 52.dp, gap = 8.dp) }
            Part { ChargingTimes(state) }
        }
    }
}

@Composable
private fun RefreshButton(onClick: () -> Unit) = Button(
    stringResource(R.string.action_refresh),
    onClick,
    Modifier.fillMaxWidth(),
    BetterIcon.RESTART,
    ButtonKind.SECONDARY,
)

@Composable
private fun RangeAndAdvice(state: ChargePageState.Level) {
    Part { RangeAndPercent(state) }
    Part {
        ChargeBar(
            percent = state.percent.toFloat(),
            description = stringResource(R.string.charge_bar_threshold, state.percent, state.thresholdPercent),
            thresholdPercent = state.thresholdPercent,
            tone = when {
                state.isStale -> GaugeTone.STALE
                state.isLow -> GaugeTone.WARN
                else -> GaugeTone.NORMAL
            },
        )
        state.advice.day()?.let { AdviceCard(it, state.isLow) }
    }
}

@Composable
private fun Consumption(average: Float, series: List<Float>, height: Dp, gap: Dp) {
    Column(verticalArrangement = Arrangement.spacedBy(gap)) {
        LabeledValue(stringResource(R.string.consumption), stringResource(R.string.format_consumption, Numbers.decimal(average)))
        if (series.isNotEmpty()) Bars(series, series.lastIndex, height = height)
    }
}

/** Время считается для разной мощности: без значков «12 мин» и «3 ч 54» выглядят ошибкой. */
@Composable
private fun ChargingTimes(state: ChargePageState.Level) {
    // Без выбранной машины считать время не из чего.
    if (state.minutesTo80 == null && state.minutesTo100 == null) return
    // Пройденная цель не показывается: «До 80 %, 0 мин» ничего не говорит.
    if (state.percent >= 100) return
    TileRow {
        if (state.percent < 80) {
            DurationTile(
                stringResource(R.string.until_80),
                state.minutesTo80,
                BetterIcon.STATION,
                stringResource(R.string.charge_at_station),
            )
        }
        DurationTile(
            stringResource(R.string.until_100),
            state.minutesTo100,
            BetterIcon.HOME,
            state.homeChargeKw?.let { stringResource(R.string.charge_at_home, kwText(it)) },
        )
    }
}

/** Число посчитано по данным, которые машина перестала отдавать. */
@Composable
private fun valueColor(isStale: Boolean): Color = if (isStale) BetterTheme.colors.mute else LocalContentColor.current

@Composable
private fun RangeAndPercent(state: ChargePageState.Level) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.Bottom) {
        val color = valueColor(state.isRangeStale)
        val outdated = stringResource(R.string.range_outdated, state.rangeKm?.let { kmText(it) }.orEmpty())
        Row(
            if (state.isRangeStale) Modifier.clearAndSetSemantics { contentDescription = outdated } else Modifier,
            Arrangement.spacedBy(10.dp),
            Alignment.Bottom,
        ) {
            NumberWithUnit(
                state.rangeKm?.let(Numbers::whole) ?: stringResource(R.string.no_value),
                stringResource(R.string.unit_km),
                style = BetterTheme.type.display,
                unitStyle = BetterTheme.type.title,
                color = color,
                unitColor = color,
            )
            // Возраста у числа нет, поэтому часы без слов.
            if (state.isRangeStale) Icon(BetterIcon.CLOCK, Modifier.padding(bottom = 16.dp), 28.dp, color)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(percentText(state.percent), style = BetterTheme.type.value)
            state.clusterRangeKm?.let {
                Text(
                    stringResource(R.string.charge_cluster, it),
                    style = BetterTheme.type.caption,
                    color = BetterTheme.colors.mute,
                )
            }
        }
    }
}

@Composable
private fun RowScope.DurationTile(
    label: String,
    minutes: Int?,
    icon: BetterIcon? = null,
    about: String? = null,
    verticalPadding: Dp = 14.dp,
) = StatTile(label, icon, about, verticalPadding) {
    Text(minutes?.let { durationText(it) } ?: stringResource(R.string.no_value), style = BetterTheme.type.number)
}

/** Часы и возраст данных под заголовком. */
@Composable
fun DataAge(minutes: Int, modifier: Modifier = Modifier) {
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        val color = BetterTheme.colors.warnInk
        Icon(BetterIcon.CLOCK, size = 22.dp, tint = color)
        Text(
            if (minutes < 60) {
                stringResource(R.string.format_minutes_ago, minutes)
            } else {
                stringResource(R.string.format_hours_ago, minutes / 60)
            },
            style = BetterTheme.type.caption,
            color = color,
        )
    }
}

@Composable
internal fun AdviceCard(day: ChargeDay, isLow: Boolean) {
    Card(
        Modifier.fillMaxWidth().height(64.dp),
        // «Зарядить в понедельник» помещается впритык.
        PaddingValues(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            val colors = BetterTheme.colors
            Icon(BetterIcon.BOLT, size = 24.dp, tint = if (isLow) colors.warnInk else colors.accentInk)
            Text(chargeDayText(day), style = BetterTheme.type.action)
        }
    }
}

@Composable
private fun chargeDayText(day: ChargeDay): String = when (day) {
    ChargeDay.Today -> stringResource(R.string.charge_today)
    ChargeDay.Tomorrow -> stringResource(R.string.charge_tomorrow)
    is ChargeDay.Weekday -> stringResource(
        R.string.charge_on_weekday,
        stringArrayResource(R.array.on_weekdays)[day.date.dayOfWeek.value - 1],
    )

    is ChargeDay.OnDate -> stringResource(
        R.string.charge_on_date,
        day.date.dayOfMonth,
        stringArrayResource(R.array.months_genitive)[day.date.monthValue - 1],
    )
}

@Composable
private fun ColumnScope.ChargingNow(state: ChargePageState.Charging, isWide: Boolean) {
    // Крупного числа сверху нет — поднимать к шапке нечего.
    val lift = if (state.goal == null) 0.dp else HERO_LIFT
    if (isWide) {
        // Содержимого мало: оно крупнее и стоит по центру высоты.
        WideBody(
            lift = lift / 2,
            isCentered = true,
            left = {
                state.goal?.let { Part { TimeToGoal(it) } }
                Part { BatteryCell(state.percent, state.goal, height = 176.dp) }
            },
            right = { Part { ChargingTiles(state, verticalPadding = 24.dp) } },
        )
    } else {
        PageBody(lift = lift) {
            state.goal?.let { Part { TimeToGoal(it) } }
            Part { BatteryCell(state.percent, state.goal, height = 120.dp) }
            Part { ChargingTiles(state, verticalPadding = 14.dp) }
        }
    }
}

@Composable
private fun TimeToGoal(goal: ChargeGoal) {
    // Высота общая для минут и часов: при переходе через час карточки не сдвигаются.
    Row(Modifier.heightIn(min = 68.dp), Arrangement.spacedBy(8.dp)) {
        val minutes = goal.minutes
        if (minutes != null && minutes >= 60) {
            // «1 ч 05» крупным кеглем не помещается рядом с целью.
            Text(durationText(minutes), Modifier.alignByBaseline(), BetterTheme.type.hero)
        } else {
            val number = minutes?.toString() ?: stringResource(R.string.no_value)
            Text(number, Modifier.alignByBaseline(), BetterTheme.type.display)
            Text(stringResource(R.string.unit_minutes), Modifier.alignByBaseline(), BetterTheme.type.title)
        }
        Text(
            stringResource(R.string.charging_until, goal.percent),
            Modifier.alignByBaseline(),
            color = BetterTheme.colors.mute,
        )
    }
}

@Composable
private fun ChargingTiles(state: ChargePageState.Charging, verticalPadding: Dp) {
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        val dash = stringResource(R.string.no_value)
        TileRow {
            if (state.powerKw != null) {
                StatTile(stringResource(R.string.power), verticalPadding = verticalPadding) {
                    NumberWithUnit(Numbers.short(state.powerKw), stringResource(R.string.unit_kw))
                }
            }
            StatTile(stringResource(R.string.range), verticalPadding = verticalPadding) {
                NumberWithUnit(
                    state.rangeKm?.let(Numbers::whole) ?: dash,
                    stringResource(R.string.unit_km),
                    color = valueColor(state.isRangeStale),
                )
            }
        }
        TileRow {
            StatTile(stringResource(R.string.energy), verticalPadding = verticalPadding) {
                NumberWithUnit(
                    state.energyKwh?.let { Numbers.decimal(it) } ?: dash,
                    stringResource(R.string.unit_kwh),
                    color = valueColor(state.isEnergyStale),
                )
            }
            if (state.minutesTo100 != null) {
                DurationTile(stringResource(R.string.until_100), state.minutesTo100, verticalPadding = verticalPadding)
            }
        }
    }
}

/**
 * Батарея с процентом и меткой цели. Заливка всегда равна проценту. Не входит в неё молния — остаётся число,
 * не входит число — стоит рядом с заливкой. Метка стоит на цели машины: 100 % отмечает сам край батареи.
 */
@Composable
private fun BatteryCell(percent: Int, goal: ChargeGoal?, height: Dp) {
    val colors = BetterTheme.colors
    val dark = colors.isLight && BetterTheme.family == ThemeFamily.RIVIAN
    val inset = if (dark) 6.dp else 0.dp
    val target = goal?.percent?.takeIf { it < 100 }
    val description = if (target == null) {
        stringResource(R.string.charging_percent, percent)
    } else {
        stringResource(R.string.charging_target, percent, target)
    }
    val marker = if (dark) Color.White else colors.ink
    val glow = if (colors.isLight) 0f else (0.4f * BetterTheme.effects.glow).coerceAtMost(1f)
    val number = percentText(percent)
    val style = BetterTheme.type.hero
    // Крупный системный шрифт число не увеличивает, а возвращает к обычному размеру, поэтому и мерить его так же.
    val density = LocalDensity.current
    val numberWidth = rememberTextMeasurer().measure(number, style, density = Density(density.density), softWrap = false).size.width
    BoxWithConstraints(
        Modifier
            .semantics { contentDescription = description }
            .fillMaxWidth()
            .height(height)
            .drawWithContent {
                drawContent()
                if (target == null) return@drawWithContent
                val x = size.width * target / 100f
                drawRoundRect(
                    marker,
                    Offset(x - 2.dp.toPx(), 16.dp.toPx()),
                    Size(4.dp.toPx(), size.height - 32.dp.toPx()),
                    CornerRadius(2.dp.toPx()),
                )
            }
            .background(if (dark) colors.gaugeTrack else colors.control, RoundedCornerShape(28.dp))
            .padding(inset),
    ) {
        val shape = RoundedCornerShape(28.dp - inset)
        val fill = (maxWidth * (percent / 100f)).coerceIn(CELL_MIN_FILL, maxWidth)
        val forNumber = CELL_PADDING * 2 + with(density) { numberWidth.toDp() }
        val hasNumber = fill >= forNumber
        val hasBolt = fill >= forNumber + BOLT_SIZE + 8.dp
        Row(
            Modifier
                .width(fill)
                .fillMaxHeight()
                .softShadow(shape, 26.dp, colors.accent.copy(alpha = glow))
                .background(colors.accent, shape)
                .padding(horizontal = if (hasNumber) CELL_PADDING else 0.dp),
            if (hasBolt) Arrangement.SpaceBetween else Arrangement.Center,
            Alignment.CenterVertically,
        ) {
            val on = if (BetterTheme.family == ThemeFamily.RIVIAN) Accent.OnFill else colors.onPrimary
            if (hasBolt) Icon(BetterIcon.BOLT, size = BOLT_SIZE, tint = on)
            if (hasNumber) Text(number, style = style, color = on)
        }
        if (!hasNumber) {
            val beside = fill + NUMBER_GAP
            val mark = target?.let { (maxWidth + inset * 2) * (it / 100f) - inset }
            val width = forNumber - CELL_PADDING * 2
            val start = when {
                mark == null || mark < beside - 8.dp || mark > beside + width + 8.dp -> beside
                // Метка попала бы на число: оно отходит за неё, а если там тесно, встаёт между заливкой и меткой.
                mark + NUMBER_GAP + width <= maxWidth - 8.dp -> mark + NUMBER_GAP
                else -> fill + ((mark - fill - width) / 2).coerceAtLeast(0.dp)
            }
            Text(number, Modifier.align(Alignment.CenterStart).padding(start = start), style, marker)
        }
    }
}

/** Скругление видно и при почти пустой батарее. */
private val CELL_MIN_FILL = 28.dp
private val CELL_PADDING = 20.dp
private val NUMBER_GAP = 16.dp
private val BOLT_SIZE = 40.dp
