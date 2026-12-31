package dev.better.launcher.menu

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import dev.better.core.data.settings.MenuItem
import dev.better.core.design.component.Capsule
import dev.better.core.design.component.ChargeRing
import dev.better.core.design.component.GaugeTone
import dev.better.core.design.component.MenuBadge
import dev.better.core.design.component.MenuButton
import dev.better.core.design.component.Text
import dev.better.core.design.component.press
import dev.better.core.design.component.pressEffect
import dev.better.core.design.component.rememberInteraction
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.icon.Icon
import dev.better.core.design.theme.BetterTheme
import dev.better.core.design.theme.ThemeFamily
import dev.better.launcher.R
import dev.better.launcher.shell.ShellNavigation
import dev.better.launcher.shell.Panel
import dev.better.launcher.shell.ShellToast.Radio
import dev.better.launcher.shell.SidePage
import dev.better.launcher.ui.Assembly
import dev.better.launcher.ui.BuildStep
import dev.better.launcher.ui.Content
import dev.better.launcher.ui.Numbers
import dev.better.launcher.ui.Part
import dev.better.launcher.ui.clockText
import dev.better.launcher.ui.durationText
import dev.better.launcher.ui.kmText
import dev.better.launcher.ui.kwText
import dev.better.launcher.ui.percentText
import dev.better.launcher.ui.rememberAssembly
import dev.better.launcher.ui.shortDateText
import dev.better.launcher.ui.temperatureText
import dev.better.launcher.ui.weatherIcon

interface MenuActions {
    fun openPage(page: SidePage)
    fun openApps()
    fun openSettings()
    fun toggleRadio(radio: Radio)
    fun toggleNetworks()
    fun runSection(item: MenuItem)
}

object MenuMetrics {
    val Width = 72.dp

    /** Зона нажатия захватывает поле экрана с одной стороны и половину промежутка с другой. */
    val EdgeZone = 16.dp
    val SlotZone = 6.dp
    val ZoneWidth = EdgeZone + Width + SlotZone
    val ButtonZoneHeight = 60.dp
    val Gap = 12.dp
}

/**
 * Вертикальное меню. Ставится вплотную к краю экрана: поле входит в зону нажатия.
 *
 * Текст меню не растёт вместе с системным масштабом шрифта: ширина меню задана.
 */
@Composable
fun Menu(
    state: MenuState,
    layout: MenuLayout,
    navigation: ShellNavigation,
    actions: MenuActions,
    onRight: Boolean,
    modifier: Modifier = Modifier,
    /** Раздел, который сейчас на экране: на боковой странице или в слоте виджетов. */
    openPage: SidePage? = navigation.page,
) {
    val density = LocalDensity.current
    val zone = if (onRight) {
        PaddingValues(start = MenuMetrics.SlotZone, end = MenuMetrics.EdgeZone)
    } else {
        PaddingValues(start = MenuMetrics.EdgeZone, end = MenuMetrics.SlotZone)
    }
    val label = stringResource(R.string.menu)
    // Капсулы и часы стоят с первого кадра, остальное появляется в них разом.
    val assembly = rememberAssembly { BuildStep.MENU }
    CompositionLocalProvider(LocalDensity provides Density(density.density, fontScale = 1f)) {
        Column(
            modifier.width(MenuMetrics.ZoneWidth).fillMaxHeight().semantics { contentDescription = label },
            verticalArrangement = Arrangement.spacedBy(MenuMetrics.Gap),
        ) {
            StatusCapsule(state, layout, openPage, actions, zone, assembly)
            if (layout.sectionsFirst) Sections(state, layout, openPage, actions, zone, assembly)
            when (layout.networks) {
                MenuLayout.Networks.HIDDEN -> Unit
                MenuLayout.Networks.SEPARATE -> ButtonCapsule(zone, assembly, count = 2) { RadioButtons(state, actions, zone) }
                MenuLayout.Networks.COLLAPSED -> ButtonCapsule(zone, assembly, count = 1) {
                    MenuButton(
                        BetterIcon.NETWORKS,
                        stringResource(R.string.menu_networks),
                        actions::toggleNetworks,
                        Modifier.zoneSize(),
                        zone,
                        active = state.wifi == RadioUi.ON || state.bluetooth == RadioUi.ON,
                        opened = navigation.networksOpen,
                    )
                }
            }
            if (!layout.sectionsFirst) Sections(state, layout, openPage, actions, zone, assembly)
            Spacer(Modifier.weight(1f))
            ButtonCapsule(zone, assembly, count = 2) {
                MenuButton(
                    BetterIcon.APPS,
                    stringResource(R.string.menu_apps),
                    actions::openApps,
                    Modifier.zoneSize(),
                    zone,
                    opened = navigation.panel is Panel.Apps,
                )
                MenuButton(
                    BetterIcon.SETTINGS,
                    stringResource(R.string.menu_settings),
                    actions::openSettings,
                    Modifier.zoneSize(),
                    zone,
                    opened = navigation.panel is Panel.Settings,
                )
            }
        }
    }
}

/** Капсула с Wi-Fi и Bluetooth, которая раскрывается рядом с кнопкой «Сети». */
@Composable
fun NetworksPopover(state: MenuState, actions: MenuActions, modifier: Modifier = Modifier) {
    Capsule(modifier.width(MenuMetrics.Width), PaddingValues(vertical = 6.dp), gap = 0.dp, isFloating = true) {
        RadioButtons(state, actions, PaddingValues())
    }
}

@Composable
private fun Sections(
    state: MenuState,
    layout: MenuLayout,
    openPage: SidePage?,
    actions: MenuActions,
    zone: PaddingValues,
    assembly: Assembly,
) {
    if (layout.sections.isEmpty()) return
    ButtonCapsule(zone, assembly, layout.sections.size) { layout.sections.forEach { SectionButton(it, state, openPage, actions, zone) } }
}

private fun Modifier.zoneSize() = size(MenuMetrics.ZoneWidth, MenuMetrics.ButtonZoneHeight)

/** Зоны соседних кнопок стыкуются без щели, поэтому поле капсулы на 2 dp меньше видимого. */
@Composable
private fun ButtonCapsule(zone: PaddingValues, assembly: Assembly, count: Int, content: @Composable ColumnScope.() -> Unit) {
    Box {
        Capsule(Modifier.matchParentSize().padding(zone), PaddingValues()) {}
        Column(
            Modifier
                .padding(vertical = 6.dp)
                .size(MenuMetrics.ZoneWidth, MenuMetrics.ButtonZoneHeight * count)
                .then(assembly.modifier),
        ) {
            assembly.Content { Part { content() } }
        }
    }
}

/** Место строки в капсуле состояния: высота известна заранее. */
@Composable
private fun StatusPlace(height: Dp, assembly: Assembly, content: @Composable () -> Unit) {
    Box(Modifier.size(MenuMetrics.Width, height).then(assembly.modifier), Alignment.Center) {
        assembly.Content { Part(content = content) }
    }
}

@Composable
private fun RadioButtons(state: MenuState, actions: MenuActions, zone: PaddingValues) {
    val size = if (zone == PaddingValues()) Modifier.size(MenuMetrics.Width, MenuMetrics.ButtonZoneHeight) else Modifier.zoneSize()
    MenuButton(
        if (state.wifi == RadioUi.OFF) BetterIcon.WIFI_OFF else BetterIcon.WIFI,
        stringResource(if (state.wifi == RadioUi.OFF) R.string.wifi_off else R.string.wifi_on),
        { actions.toggleRadio(Radio.WIFI) },
        size,
        zone,
        active = state.wifi == RadioUi.ON,
        dimmed = state.wifi == RadioUi.OFF || state.wifi == RadioUi.UNKNOWN,
        pending = state.wifi == RadioUi.PENDING,
        enabled = state.wifi != RadioUi.UNKNOWN,
    )
    MenuButton(
        if (state.bluetooth == RadioUi.OFF) BetterIcon.BLUETOOTH_OFF else BetterIcon.BLUETOOTH,
        stringResource(if (state.bluetooth == RadioUi.OFF) R.string.bluetooth_off else R.string.bluetooth_on),
        { actions.toggleRadio(Radio.BLUETOOTH) },
        size,
        zone,
        active = state.bluetooth == RadioUi.ON,
        dimmed = state.bluetooth == RadioUi.OFF || state.bluetooth == RadioUi.UNKNOWN,
        pending = state.bluetooth == RadioUi.PENDING,
        enabled = state.bluetooth != RadioUi.UNKNOWN,
    )
}

@Composable
private fun SectionButton(
    item: MenuItem,
    state: MenuState,
    openPage: SidePage?,
    actions: MenuActions,
    zone: PaddingValues,
) {
    val page = when (item) {
        MenuItem.VEHICLE -> SidePage.VEHICLE
        MenuItem.STATIONS -> SidePage.STATIONS
        else -> null
    }
    MenuButton(
        icon = menuItemIcon(item),
        label = stringResource(menuItemLabel(item)),
        onClick = { if (page != null) actions.openPage(page) else actions.runSection(item) },
        modifier = Modifier.zoneSize(),
        zone = zone,
        opened = page != null && page == openPage,
        dimmed = when (item) {
            MenuItem.VEHICLE -> !state.hasVehicleData
            MenuItem.STATIONS -> state.stationsOffline
            else -> false
        },
        badge = when {
            item == MenuItem.VEHICLE && state.vehicleNeedsAttention -> MenuBadge.WARNING
            item == MenuItem.STATIONS && state.hasFreeStation -> MenuBadge.AVAILABLE
            else -> null
        },
    )
}

fun menuItemIcon(item: MenuItem): BetterIcon = when (item) {
    MenuItem.CLOCK -> BetterIcon.CLOCK
    MenuItem.WEATHER -> BetterIcon.SNOW
    MenuItem.CHARGE -> BetterIcon.BOLT
    MenuItem.CONNECTIVITY -> BetterIcon.NETWORKS
    MenuItem.VEHICLE -> BetterIcon.CAR
    MenuItem.STATIONS -> BetterIcon.STATION
    MenuItem.PHONE -> BetterIcon.PHONE
}

fun menuItemLabel(item: MenuItem): Int = when (item) {
    MenuItem.CLOCK -> R.string.menu
    MenuItem.WEATHER -> R.string.menu_weather
    MenuItem.CHARGE -> R.string.menu_charge
    MenuItem.CONNECTIVITY -> R.string.menu_networks
    MenuItem.VEHICLE -> R.string.menu_vehicle
    MenuItem.STATIONS -> R.string.menu_stations
    MenuItem.PHONE -> R.string.menu_phone
}

@Composable
private fun StatusCapsule(
    state: MenuState,
    layout: MenuLayout,
    openPage: SidePage?,
    actions: MenuActions,
    zone: PaddingValues,
    assembly: Assembly,
) {
    val colors = BetterTheme.colors
    Box {
        Capsule(Modifier.matchParentSize().padding(zone), PaddingValues()) {}
        Column(
            Modifier.padding(zone).width(MenuMetrics.Width).padding(vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(clockText(state.time, state.use24HourClock), style = BetterTheme.type.clock)
                Line(shortDateText(state.date), 20.sp, color = colors.mute)
            }
            val charge = state.charge
            val chargeButton: @Composable () -> Unit = {
                StatusPlace(78.dp, assembly) {
                    ChargeButton(charge, openPage == SidePage.CHARGE, zone) { actions.openPage(SidePage.CHARGE) }
                }
            }
            if (layout.showCharge && layout.chargeFirst) chargeButton()
            if (layout.showWeather) {
                StatusPlace(44.dp, assembly) {
                    if (charge is MenuCharge.Charging) {
                        Column(Modifier.height(44.dp), Arrangement.Center, Alignment.CenterHorizontally) {
                            // «140 кВт» занимает почти всю капсулу.
                            charge.powerKw?.let { Line(kwText(it.toFloat()), 22.sp, FontWeight.SemiBold, tracking = -0.02) }
                            // Дома это часы: «135 мин» шире капсулы.
                            charge.minutesToGoal?.let { Line(durationText(it), 22.sp, color = colors.mute) }
                        }
                    } else {
                        WeatherButton(state.weather, openPage == SidePage.WEATHER, zone) { actions.openPage(SidePage.WEATHER) }
                    }
                }
            }
            if (layout.showCharge && !layout.chargeFirst) chargeButton()
        }
    }
}

@Composable
private fun WeatherButton(weather: MenuWeather, opened: Boolean, zone: PaddingValues, onClick: () -> Unit) {
    val colors = BetterTheme.colors
    val shape = RoundedCornerShape(18.dp)
    val interaction = rememberInteraction()
    val label = stringResource(R.string.menu_weather)
    Box(
        Modifier
            .statusZone(zone, zoneHeight = 56.dp, visibleHeight = 44.dp)
            .press(interaction, onClick)
            .semantics { contentDescription = label }
            .padding(zone),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier
                .pressEffect(interaction, shape)
                .then(if (opened) Modifier.outerFrame(colors.selected) else Modifier)
                .size(58.dp, 44.dp),
            verticalArrangement = if (weather is MenuWeather.Now) Arrangement.Top else Arrangement.Center,
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            when (weather) {
                MenuWeather.Loading -> Unit
                MenuWeather.Unavailable -> Icon(BetterIcon.NO_DATA, tint = colors.mute)

                is MenuWeather.Now -> {
                    val tint = if (weather.isStale) colors.mute else colors.ink
                    Icon(weatherIcon(weather.condition, weather.isDay), tint = tint)
                    Line(temperatureText(weather.temperatureC), 20.sp, FontWeight.SemiBold, tint)
                }
            }
        }
    }
}

@Composable
private fun ChargeButton(charge: MenuCharge, opened: Boolean, zone: PaddingValues, onClick: () -> Unit) {
    val colors = BetterTheme.colors
    val interaction = rememberInteraction()
    val label = stringResource(R.string.menu_charge)
    Box(
        Modifier
            .statusZone(zone, zoneHeight = 84.dp, visibleHeight = 78.dp)
            .press(interaction, onClick)
            .semantics { contentDescription = label }
            .padding(zone),
        contentAlignment = Alignment.Center,
    ) {
        Column(
            Modifier.pressEffect(interaction, RoundedCornerShape(27.dp)),
            verticalArrangement = Arrangement.spacedBy(4.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            ChargeRing(
                percent = when (charge) {
                    is MenuCharge.Level -> charge.percent.toFloat()
                    is MenuCharge.Charging -> charge.percent.toFloat()
                    else -> null
                },
                tone = when {
                    charge is MenuCharge.Level && charge.isStale -> GaugeTone.STALE
                    charge is MenuCharge.Level && charge.isLow -> GaugeTone.WARN
                    else -> GaugeTone.NORMAL
                },
                modifier = if (opened) Modifier.openedRing(colors.selected) else Modifier,
            ) {
                when (charge) {
                    MenuCharge.Loading -> Unit
                    MenuCharge.NoData -> Icon(BetterIcon.NO_DATA, size = 26.dp, tint = colors.mute)
                    is MenuCharge.Charging -> Icon(
                        BetterIcon.BOLT,
                        size = 26.dp,
                        tint = if (colors.isLight && BetterTheme.family == ThemeFamily.RIVIAN) colors.ink else colors.accentInk,
                    )

                    is MenuCharge.Level -> Text(
                        charge.percent.toString(),
                        style = BetterTheme.type.strong.copy(lineHeight = 24.sp),
                        color = charge.color(),
                    )
                }
            }
            Box(Modifier.height(20.dp)) {
                when (charge) {
                    is MenuCharge.Level -> {
                        val range = charge.rangeKm?.let { rangeText(it) } ?: stringResource(R.string.no_value)
                        val isKnown = charge.rangeKm != null && !charge.isRangeStale
                        Line(range, 20.sp, color = if (isKnown) charge.color() else BetterTheme.colors.mute)
                    }

                    is MenuCharge.Charging -> Line(percentText(charge.percent), 20.sp)
                    else -> Unit
                }
            }
        }
    }
}

@Composable
private fun MenuCharge.Level.color() = when {
    isStale -> BetterTheme.colors.mute
    isLow -> BetterTheme.colors.warnInk
    else -> BetterTheme.colors.ink
}

/** Мелкая строка меню: плотнее обычной подписи. */
@Composable
private fun Line(
    text: String,
    height: TextUnit,
    weight: FontWeight = FontWeight.Medium,
    color: Color = BetterTheme.colors.ink,
    tracking: Double = 0.0,
) = Text(
    text,
    Modifier,
    BetterTheme.type.caption.copy(lineHeight = height, fontWeight = weight, letterSpacing = tracking.em),
    color,
)

/** Четыре цифры с единицей в капсулу не помещаются, а километры здесь понятны и без неё. */
@Composable
private fun rangeText(km: Int): String = if (km < 1000) kmText(km) else Numbers.whole(km)

/** Рамка вокруг погоды: открыта её страница. Рисуется снаружи и не касается значка и числа. */
private fun Modifier.outerFrame(color: Color) = drawBehind {
    val line = 3.dp.toPx()
    drawRoundRect(
        color,
        Offset(-line / 2, -line / 2),
        Size(size.width + line, size.height + line),
        CornerRadius(19.5.dp.toPx()),
        Stroke(line),
    )
}

/** Второе кольцо снаружи: открыта страница «Заряд». */
private fun Modifier.openedRing(color: Color) = drawBehind {
    drawCircle(color, size.minDimension / 2 + 3.5.dp.toPx(), style = Stroke(3.dp.toPx()))
}

/**
 * Элемент занимает [visibleHeight] по высоте капсулы, а нажимается на [zoneHeight] и на всю ширину зоны меню.
 */
private fun Modifier.statusZone(zone: PaddingValues, zoneHeight: Dp, visibleHeight: Dp) = layout { measurable, _ ->
    val left = zone.calculateLeftPadding(layoutDirection).roundToPx()
    val right = zone.calculateRightPadding(layoutDirection).roundToPx()
    val width = MenuMetrics.Width.roundToPx()
    val height = visibleHeight.roundToPx()
    val placeable = measurable.measure(Constraints.fixed(width + left + right, zoneHeight.roundToPx()))
    layout(width, height) { placeable.place(-left, (height - placeable.height) / 2) }
}
