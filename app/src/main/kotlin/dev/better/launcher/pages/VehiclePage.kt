package dev.better.launcher.pages

import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.AbsoluteAlignment
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import dev.better.core.data.settings.PressureUnit
import dev.better.core.data.settings.VehicleTab
import dev.better.core.design.component.Bars
import dev.better.core.design.component.Button
import dev.better.core.design.component.Card
import dev.better.core.design.component.ChargeBar
import dev.better.core.design.component.GaugeTone
import dev.better.core.design.component.Segmented
import dev.better.core.design.component.Spinner
import dev.better.core.design.component.Text
import dev.better.core.design.component.press
import dev.better.core.design.component.pressEffect
import dev.better.core.design.component.rememberInteraction
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterMotion
import dev.better.core.design.theme.BetterTheme
import dev.better.core.design.theme.MutedWhen
import dev.better.core.vehicle.command.VehicleCommandId
import dev.better.core.vehicle.model.Wheel
import dev.better.launcher.R
import dev.better.launcher.pages.VehiclePageState.Content
import dev.better.launcher.shell.commandName
import dev.better.launcher.ui.AwaitData
import dev.better.launcher.ui.Numbers
import dev.better.launcher.ui.Part
import dev.better.launcher.ui.durationText
import dev.better.launcher.ui.kmText
import dev.better.launcher.ui.temperatureText
import dev.better.launcher.ui.weekdayText
import dev.better.launcher.widgets.keepsSwipe
import kotlin.math.roundToInt

interface VehiclePageActions {
    fun selectTab(tab: VehicleTab)
    fun connect()
    fun openCommandChecks()
    fun toggle(tile: ActionTile)
    fun setSeatHeat(level: Int)
}

@Composable
fun ColumnScope.VehiclePage(
    state: VehiclePageState,
    isWide: Boolean,
    pressureUnit: PressureUnit,
    commandsInFlight: Set<VehicleCommandId>,
    actions: VehiclePageActions,
    isConnecting: Boolean = false,
    /** «Подключить» уже есть в соседнем слоте: причина одна, кнопка одна. */
    isConnectElsewhere: Boolean = false,
) {
    AwaitData(((if (isWide) state.wide.summary else state.content) as? Content.NoData)?.isLoading == true)
    if (isWide) {
        WideVehicle(state.wide, pressureUnit, commandsInFlight, actions, isConnecting, isConnectElsewhere)
        return
    }
    if (state.tabs.size > 1) Part { Tabs(state.tabs, state.selected, actions::selectTab) }
    Crossfade(
        state.selected,
        Modifier.weight(1f).fillMaxWidth(),
        tween(BetterMotion.STATE),
        label = "tab",
    ) { tab ->
        Column(Modifier.fillMaxSize()) {
            // Во время смены вкладки уходящая рисует своё последнее содержимое, а не чужое.
            if (tab == state.selected) {
                TabContent(state.content, pressureUnit, commandsInFlight, actions, isConnecting, isConnectElsewhere)
            }
        }
    }
}

/** Силуэт слева, вкладки справа. Нет данных от машины — одно сообщение на весь виджет. */
@Composable
private fun ColumnScope.WideVehicle(
    state: VehiclePageState.Wide,
    pressureUnit: PressureUnit,
    commandsInFlight: Set<VehicleCommandId>,
    actions: VehiclePageActions,
    isConnecting: Boolean,
    isConnectElsewhere: Boolean,
) {
    if (state.summary is Content.NoData) {
        val connect = actions::connect.takeUnless { isConnectElsewhere }
        WideCenter { NoVehicleMessage(state.summary.isLoading, isConnecting, connect) }
        return
    }
    Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(24.dp, Alignment.CenterHorizontally)) {
        Column(Modifier.widthIn(max = 352.dp).weight(1f)) {
            TabContent(state.summary, pressureUnit, commandsInFlight, actions)
        }
        if (state.content != null && state.selected != null) {
            Column(Modifier.weight(1f), Arrangement.spacedBy(12.dp)) {
                if (state.tabs.size > 1) Part { Tabs(state.tabs, state.selected, actions::selectTab) }
                TabContent(state.content, pressureUnit, commandsInFlight, actions)
            }
        }
    }
}

@Composable
private fun ColumnScope.TabContent(
    content: Content,
    pressureUnit: PressureUnit,
    commandsInFlight: Set<VehicleCommandId>,
    actions: VehiclePageActions,
    isConnecting: Boolean = false,
    isConnectElsewhere: Boolean = false,
) {
    when (content) {
        is Content.NoData -> NoData(content.isLoading, isConnecting, actions::connect.takeUnless { isConnectElsewhere })
        is Content.Summary -> Summary(content.summary, pressureUnit)
        is Content.Trip -> Trip(content)
        is Content.Actions -> Actions(content, commandsInFlight, actions)
        is Content.Technical -> Technical(content.tech)
    }
}

/** Две вкладки подписаны обе, у трёх и четырёх подписана открытая. */
@Composable
private fun Tabs(tabs: List<VehicleTab>, selected: VehicleTab, onSelect: (VehicleTab) -> Unit) {
    val colors = BetterTheme.colors
    val shape = RoundedCornerShape(BetterTheme.radii.segment)
    Row(Modifier.keepsSwipe().fillMaxWidth(), Arrangement.spacedBy(if (tabs.size == 2) 8.dp else 6.dp)) {
        tabs.forEach { tab ->
            val isSelected = tab == selected
            val isLabeled = isSelected || tabs.size == 2
            val name = stringResource(tabName(tab))
            Row(
                (if (isLabeled) Modifier.weight(1f) else Modifier.width(56.dp))
                    .selectable(
                        selected = isSelected,
                        interactionSource = null,
                        indication = null,
                        role = Role.Tab,
                        onClick = { onSelect(tab) },
                    )
                    .semantics { contentDescription = name }
                    .background(if (isSelected) colors.selected else colors.control, shape)
                    .height(56.dp),
                Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                Alignment.CenterVertically,
            ) {
                val tint = if (isSelected) colors.onSelected else colors.ink
                Icon(tabIcon(tab), size = 26.dp, tint = tint)
                if (isLabeled) Text(name, style = BetterTheme.type.strong, color = tint)
            }
        }
    }
}

fun tabName(tab: VehicleTab): Int = when (tab) {
    VehicleTab.SUMMARY -> R.string.vehicle_tab_summary
    VehicleTab.TRIP -> R.string.vehicle_tab_trip
    VehicleTab.ACTIONS -> R.string.vehicle_tab_actions
    VehicleTab.TECHNICAL -> R.string.vehicle_tab_technical
}

fun tabIcon(tab: VehicleTab): BetterIcon = when (tab) {
    VehicleTab.SUMMARY -> BetterIcon.CAR_TOP
    VehicleTab.TRIP -> BetterIcon.TRIP
    VehicleTab.ACTIONS -> BetterIcon.HAND
    VehicleTab.TECHNICAL -> BetterIcon.CHIP
}

@Composable
private fun ColumnScope.NoData(isLoading: Boolean, isConnecting: Boolean, onConnect: (() -> Unit)?) {
    PageBody(gap = 12.dp) {
        CarSilhouette(CarPicture(), 300f / OUTLINE_HEIGHT, Modifier.padding(top = 8.dp).fillMaxWidth().height(320.dp).alpha(0.45f))
        if (isLoading) {
            Row(Modifier.fillMaxWidth(), Arrangement.Center) { Spinner() }
        } else {
            NoVehicleData(Modifier.align(Alignment.CenterHorizontally).height(32.dp))
            if (onConnect != null) {
                Button(
                    stringResource(R.string.action_connect),
                    onConnect,
                    Modifier.fillMaxWidth(),
                    BetterIcon.RESTART,
                    pending = isConnecting,
                )
            }
        }
    }
}

private val PAGE_WIDTH = 344.dp
private const val OUTLINE_HEIGHT = 384f
private const val SUMMARY_UNIT = 406f / OUTLINE_HEIGHT

@Composable
private fun ColumnScope.Summary(summary: VehicleSummary, unit: PressureUnit) {
    PageBody(gap = 0.dp) {
        summary.ageMinutes?.let { DataAge(it) }
        MutedWhen(summary.isStale) {
            // Числа — часть рисунка: место между колесом и краем листа со шрифтом не растёт.
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
                CarWithNumbers(summary, unit)
            }
        }
    }
}

@Composable
private fun CarWithNumbers(summary: VehicleSummary, unit: PressureUnit) {
    // В широком слоте силуэт стоит по центру, а не растягивает числа к краям.
    Box(Modifier.padding(top = 6.dp).fillMaxWidth().wrapContentWidth().width(PAGE_WIDTH).height(434.dp)) {
        Part { CarSilhouette(summary.car, SUMMARY_UNIT, Modifier.fillMaxSize().alpha(if (summary.isStale) 0.45f else 1f)) }
        summary.cabinTempC?.let {
            Text(
                temperatureText(it),
                Modifier.align(Alignment.TopCenter).offset(y = (CarOutline.CABIN_TEXT * SUMMARY_UNIT - 22).dp),
                BetterTheme.type.number,
            )
        }
        Part { summary.wheels.forEach { (wheel, label) -> WheelText(wheel, label, unit) } }
    }
}

@Composable
private fun BoxScope.WheelText(wheel: Wheel, label: WheelLabel, unit: PressureUnit) {
    val colors = BetterTheme.colors
    val onLeft = wheel == Wheel.FRONT_LEFT || wheel == Wheel.REAR_LEFT
    val isFront = wheel == Wheel.FRONT_LEFT || wheel == Wheel.FRONT_RIGHT
    val axle = (if (isFront) CarOutline.AXLE_FRONT else CarOutline.AXLE_REAR) * SUMMARY_UNIT
    val side = if (onLeft) AbsoluteAlignment.TopLeft else AbsoluteAlignment.TopRight
    val name = stringResource(wheelName(wheel))
    Column(
        Modifier
            .align(side)
            .offset(y = (axle - 32).dp)
            .height(64.dp)
            .semantics(mergeDescendants = true) { contentDescription = name },
        Arrangement.Center,
        if (onLeft) AbsoluteAlignment.Left else AbsoluteAlignment.Right,
    ) {
        val color = if (label.isLow) colors.warnInk else colors.ink
        val style = BetterTheme.type.number.copy(letterSpacing = (-0.02).em)
        // «240 кПа» в одну строку заходит на колесо, поэтому единица уходит к температуре.
        val isWide = unit == PressureUnit.KPA
        if (label.pressureKpa == null) {
            Text(stringResource(R.string.no_value), style = style, color = colors.mute)
        } else if (isWide) {
            Text(pressureText(label.pressureKpa, unit), style = style, color = color)
        } else {
            NumberWithUnit(
                pressureText(label.pressureKpa, unit),
                stringResource(pressureUnitName(unit)),
                style = style,
                color = color,
                unitColor = color,
            )
        }
        Row(
            Modifier.height(26.dp),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val alert: @Composable () -> Unit = {
                if (label.isLow || label.isHot) Icon(BetterIcon.ALERT, size = 22.dp, tint = colors.warnInk)
            }
            if (onLeft) alert()
            if (isWide && label.pressureKpa != null) Text(stringResource(pressureUnitName(unit)), color = colors.mute)
            label.temperatureC?.let {
                Text(temperatureText(it), color = if (label.isHot) colors.warnInk else colors.mute)
            }
            if (!onLeft) alert()
        }
    }
}

private fun wheelName(wheel: Wheel): Int = when (wheel) {
    Wheel.FRONT_LEFT -> R.string.wheel_front_left
    Wheel.FRONT_RIGHT -> R.string.wheel_front_right
    Wheel.REAR_LEFT -> R.string.wheel_rear_left
    Wheel.REAR_RIGHT -> R.string.wheel_rear_right
}

fun pressureText(kpa: Int, unit: PressureUnit): String = pressureIn(unit, kpa).let {
    if (unit == PressureUnit.BAR) Numbers.decimal(it) else Numbers.whole(it.roundToInt())
}

fun pressureUnitName(unit: PressureUnit): Int = when (unit) {
    PressureUnit.BAR -> R.string.unit_bar
    PressureUnit.KPA -> R.string.unit_kpa
    PressureUnit.PSI -> R.string.unit_psi
}

@Composable
private fun ColumnScope.Trip(trip: Content.Trip) {
    val dash = stringResource(R.string.no_value)
    val stats = trip.stats
    PageBody(gap = 12.dp) {
        MutedWhen(trip.isStale) {
            Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
                NumberWithUnit(
                    stats?.let { Numbers.whole(it.today.distanceKm.roundToInt()) } ?: dash,
                    stringResource(R.string.unit_km),
                    Modifier.alignByBaseline(),
                    style = BetterTheme.type.display,
                    unitStyle = BetterTheme.type.title,
                    unitColor = BetterTheme.colors.ink,
                    gap = 8.dp,
                    inline = false,
                )
                stats?.todayDriveMinutes?.let {
                    Text(durationText(it), Modifier.alignByBaseline(), BetterTheme.type.value)
                }
            }
            if (stats != null && stats.week.isNotEmpty()) {
                Card(Modifier.fillMaxWidth(), gap = 14.dp) {
                    LabeledValue(stringResource(R.string.trip_week), kmText(stats.weekDistanceKm.roundToInt()))
                    Bars(
                        stats.week.map { it.distanceKm },
                        stats.week.lastIndex,
                        height = 104.dp,
                        gap = 8.dp,
                        labels = stats.week.map { weekdayText(it.date) },
                    )
                }
            }
            Column {
                ListLine(
                    stringResource(R.string.consumption),
                    stats?.today?.consumption
                        ?.let { stringResource(R.string.format_consumption, Numbers.decimal(it)) } ?: dash,
                )
                ListLine(
                    stringResource(R.string.energy),
                    stats?.today?.energyKwh?.let { stringResource(R.string.format_kwh, Numbers.decimal(it)) } ?: dash,
                    last = !trip.showOdometer,
                )
                if (trip.showOdometer) {
                    ListLine(stringResource(R.string.trip_odometer), trip.odometerKm?.let { kmText(it) } ?: dash, last = true)
                }
            }
        }
    }
}

@Composable
private fun ColumnScope.Actions(
    content: Content.Actions,
    inFlight: Set<VehicleCommandId>,
    actions: VehiclePageActions,
) {
    PageBody(gap = 12.dp) {
        if (content.tiles.isEmpty() && !content.showSeat) {
            Text(stringResource(R.string.command_checks), style = BetterTheme.type.action)
            Button(stringResource(R.string.open), actions::openCommandChecks, Modifier.fillMaxWidth())
        }
        content.tiles.chunked(2).forEach { pair ->
            Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                pair.forEach { tile ->
                    ActionButton(tile, tile.command in inFlight, Modifier.weight(1f)) { actions.toggle(tile) }
                }
                if (pair.size == 1) Box(Modifier.weight(1f))
            }
        }
        if (content.showSeat) {
            Card(Modifier.fillMaxWidth(), gap = 14.dp) {
                Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(BetterIcon.SEAT_HEAT, size = 36.dp)
                        Text(stringResource(R.string.command_seat), style = BetterTheme.type.action)
                    }
                    if (VehicleCommandId.DRIVER_SEAT_HEAT in inFlight) Spinner(size = 32.dp)
                }
                Segmented(
                    options = listOf(0, 1, 2),
                    selected = content.seatLevel ?: -1,
                    onSelect = actions::setSeatHeat,
                    label = stringResource(R.string.command_seat),
                    modifier = Modifier.keepsSwipe().fillMaxWidth(),
                    height = 64.dp,
                    enabled = content.seatLevel != null,
                ) { it.toString() }
            }
        }
    }
}

@Composable
private fun ActionButton(tile: ActionTile, pending: Boolean, modifier: Modifier, onClick: () -> Unit) {
    val colors = BetterTheme.colors
    val shape = RoundedCornerShape(BetterTheme.radii.card)
    val interaction = rememberInteraction()
    val tint: Color = when {
        tile.isLocked -> colors.mute
        tile.isOn -> colors.onSelected
        else -> colors.ink
    }
    Column(
        modifier
            .press(interaction, onClick, enabled = !tile.isLocked && !pending, role = Role.Switch)
            .semantics { toggleableState = ToggleableState(tile.isOn) }
            .pressEffect(interaction, shape)
            .background(if (tile.isOn && !tile.isLocked) colors.selected else colors.card, shape)
            .height(128.dp)
            .padding(16.dp),
        Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween, Alignment.CenterVertically) {
            Icon(commandIcon(tile.command), size = 36.dp, tint = tint)
            when {
                pending -> Spinner(size = 32.dp, color = if (tile.isOn) colors.onSelected else colors.accentInk)
                tile.isLocked -> Icon(BetterIcon.LOCK, tint = colors.mute)
            }
        }
        Text(commandName(tile.command), style = BetterTheme.type.action, color = tint)
    }
}

fun commandIcon(id: VehicleCommandId): BetterIcon = when (id) {
    VehicleCommandId.TRUNK -> BetterIcon.TRUNK
    VehicleCommandId.WINDOWS -> BetterIcon.CAR_WINDOW
    VehicleCommandId.SUNSHADE -> BetterIcon.SHADE
    VehicleCommandId.STEERING_HEAT -> BetterIcon.STEERING_HEAT
    VehicleCommandId.DRIVER_SEAT_HEAT, VehicleCommandId.PASSENGER_SEAT_HEAT -> BetterIcon.SEAT_HEAT
    VehicleCommandId.RECIRCULATION, VehicleCommandId.FRONT_DEFROST, VehicleCommandId.REAR_DEFROST -> BetterIcon.WIND
}

@Composable
private fun ColumnScope.Technical(tech: TechnicalSummary) {
    val dash = stringResource(R.string.no_value)
    PageBody(gap = 12.dp) {
        MutedWhen(tech.isStale) {
            Card(Modifier.fillMaxWidth(), PaddingValues(horizontal = 16.dp, vertical = 18.dp), gap = 14.dp) {
                LabeledValue(
                    stringResource(R.string.energy),
                    stringResource(
                        R.string.tech_energy_of,
                        tech.energyKwh?.let { Numbers.decimal(it) } ?: dash,
                        stringResource(R.string.format_kwh, tech.capacityKwh?.let(Numbers::short) ?: dash),
                    ),
                    style = BetterTheme.type.strong,
                )
                ChargeBar(
                    tech.percent ?: 0f,
                    stringResource(R.string.charge_title),
                    thresholdPercent = tech.thresholdPercent,
                    tone = if (tech.isStale) GaugeTone.STALE else GaugeTone.NORMAL,
                )
            }
            tech.items.chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth(), Arrangement.spacedBy(12.dp)) {
                    pair.forEach { TechTile(it, Modifier.weight(1f)) }
                    if (pair.size == 1) Box(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun TechTile(item: TechItem, modifier: Modifier) {
    val (label, unit) = when (item.kind) {
        TechItem.Kind.BATTERY_TEMP -> R.string.tech_battery to R.string.unit_celsius
        TechItem.Kind.HEALTH -> R.string.tech_health to R.string.unit_percent
        TechItem.Kind.CELLS -> R.string.tech_cells to R.string.unit_millivolts
        TechItem.Kind.AUX -> R.string.tech_aux to R.string.unit_volts
        TechItem.Kind.POWER -> R.string.power to R.string.unit_kw
        TechItem.Kind.MOTOR -> R.string.tech_motor to R.string.unit_celsius
    }
    Card(modifier.height(104.dp), gap = 6.dp, verticalAlignment = Alignment.CenterVertically) {
        Text(stringResource(label), style = BetterTheme.type.caption, color = BetterTheme.colors.mute)
        val text = item.value?.let {
            if (item.kind == TechItem.Kind.AUX) Numbers.decimal(it) else Numbers.whole(it.roundToInt())
        }
        NumberWithUnit(
            text ?: stringResource(R.string.no_value),
            stringResource(unit),
            style = BetterTheme.type.value,
        )
    }
}
