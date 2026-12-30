package dev.better.launcher.pages

import android.graphics.Bitmap
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.absoluteOffset
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.better.core.data.access.AccessItem
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.VehicleTab
import dev.better.core.data.stations.StationItem
import dev.better.core.design.component.IconButton
import dev.better.core.design.component.Sheet
import dev.better.core.design.component.SheetHeader
import dev.better.core.design.component.Spinner
import dev.better.core.design.icon.BetterIcon
import dev.better.core.design.theme.BetterMotion
import dev.better.core.design.theme.BetterTheme
import dev.better.launcher.R
import dev.better.launcher.shell.LocalLauncherEnvironment
import dev.better.launcher.shell.SettingsSection
import dev.better.launcher.shell.ShellMetrics
import dev.better.launcher.shell.ShellModel
import dev.better.launcher.shell.ShellToast
import dev.better.launcher.shell.SidePage
import dev.better.launcher.slots.blurred

/** Насколько размытый снимок шире листа: у самого края размытие видно хуже. */
private const val BACKDROP_BLEED = 40f

/**
 * Боковая страница на месте малого слота.
 *
 * @param under кадр слота, который страница закрывает
 * @param fromRight меню справа: страница выезжает справа
 */
@Composable
fun SidePageHost(
    model: ShellModel,
    page: SidePage?,
    settings: LauncherSettings,
    under: Bitmap?,
    heightDp: Float,
    x: Dp,
    fromRight: Boolean,
) {
    // Пока лист закрывается, он показывает последнюю страницу.
    var last by remember { mutableStateOf(page ?: SidePage.CHARGE) }
    if (page != null) last = page
    val close = { model.navigate { closeSheet() } }
    val shift = with(LocalDensity.current) { 24.dp.roundToPx() } * if (fromRight) 1 else -1

    val stations by model.stationsPage.collectAsStateWithLifecycle()

    AnimatedVisibility(
        page != null,
        Modifier.absoluteOffset(x = x).width(ShellMetrics.SheetWidth).fillMaxHeight(),
        enter = fadeIn(tween(BetterMotion.PAGE, easing = BetterMotion.EasingIn)) +
            slideInHorizontally(tween(BetterMotion.PAGE, easing = BetterMotion.EasingIn)) { shift },
        exit = fadeOut(tween(BetterMotion.PAGE_CLOSE, easing = BetterMotion.EasingOut)) +
            slideOutHorizontally(tween(BetterMotion.PAGE_CLOSE, easing = BetterMotion.EasingOut)) { shift },
    ) {
        val sigma = BetterTheme.effects.sheetBlur.value
        val backdrop = blurred(
            under.takeIf { sigma > 0f },
            ShellMetrics.SheetWidth.value + 2 * BACKDROP_BLEED,
            heightDp + 2 * BACKDROP_BLEED,
            marginDp = 0f,
            sigmaDp = sigma,
            saturation = 1.3f,
        )
        Sheet(
            title = stringResource(pageTitle(last, model)),
            modifier = Modifier.sheetTouches(model).swipeToClose(fromRight, close),
            backdrop = backdrop,
            backdropBleed = BACKDROP_BLEED.dp,
            hasShadow = false,
            gap = if (last == SidePage.VEHICLE || last == SidePage.STATIONS && stations.isOffline) 12.dp else 16.dp,
        ) {
            when (last) {
                SidePage.CHARGE -> Charge(model, close)
                SidePage.WEATHER -> Weather(model, settings, close)
                SidePage.STATIONS -> Stations(model, settings, close)
                SidePage.VEHICLE -> Vehicle(model, settings, close)
            }
        }
    }
}

/** Касание листа отодвигает его автоматическое закрытие во время движения. */
fun Modifier.sheetTouches(model: ShellModel): Modifier = pointerInput(model) {
    awaitPointerEventScope {
        while (true) {
            awaitPointerEvent(PointerEventPass.Initial)
            model.onSheetTouched()
        }
    }
}

private fun Modifier.swipeToClose(toRight: Boolean, onClose: () -> Unit): Modifier = pointerInput(toRight) {
    var travelled = 0f
    detectHorizontalDragGestures(
        onDragStart = { travelled = 0f },
        onDragEnd = { if ((if (toRight) travelled else -travelled) > SWIPE.toPx()) onClose() },
    ) { change, amount ->
        change.consume()
        travelled += amount
    }
}

private val SWIPE = 72.dp

@Composable
private fun pageTitle(page: SidePage, model: ShellModel): Int = when (page) {
    SidePage.CHARGE -> {
        val state by model.chargePage.collectAsStateWithLifecycle()
        if (state is ChargePageState.Charging) R.string.charging_title else R.string.charge_title
    }

    SidePage.WEATHER -> R.string.weather_title
    SidePage.STATIONS -> R.string.stations_title
    SidePage.VEHICLE -> R.string.vehicle_title
}

/** Маршрут до станции или `null`, если оператор не отдал координаты. */
@Composable
private fun rememberRoute(model: ShellModel): (StationItem) -> (() -> Unit)? {
    val environment = LocalLauncherEnvironment.current
    return remember(model, environment) {
        { station ->
            model.backend.stations.navigationIntent(station.status)?.let { intent -> { environment.open(intent) } }
        }
    }
}

@Composable
private fun ColumnScope.Charge(model: ShellModel, close: () -> Unit) {
    val state by model.chargePage.collectAsStateWithLifecycle()
    SheetHeader(
        stringResource(if (state is ChargePageState.Charging) R.string.charging_title else R.string.charge_title),
        stringResource(R.string.action_close),
        close,
    )
    ChargePage(
        state,
        route = rememberRoute(model),
        onRefresh = model::reconnect,
        onConnect = { model.navigate { openSettings(SettingsSection.ACCESS) } },
    )
}

@Composable
private fun ColumnScope.Weather(
    model: ShellModel,
    settings: LauncherSettings,
    close: () -> Unit,
) {
    val state by model.backend.weather.state.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    SheetHeader(stringResource(R.string.weather_title), stringResource(R.string.action_close), close)
    WeatherPage(
        state,
        today,
        model.zone,
        settings.appearance.use24HourClock,
        onRetry = model::refreshWeather,
        onAllowLocation = { model.grant(AccessItem.LOCATION) },
    )
}

@Composable
private fun ColumnScope.Stations(
    model: ShellModel,
    settings: LauncherSettings,
    close: () -> Unit,
) {
    val state by model.stationsPage.collectAsStateWithLifecycle()
    SheetHeader(
        stringResource(R.string.stations_title),
        stringResource(R.string.action_close),
        close,
        actions = {
            if (state.isRefreshing && !state.isLoading) {
                Spinner(size = 56.dp, strokeWidth = 3.dp)
            } else if (!state.isLoading && !state.canEnableWifi) {
                IconButton(BetterIcon.RESTART, stringResource(R.string.action_refresh), model::refreshStations)
            }
        },
    )
    StationsPage(
        state,
        model.zone,
        settings.appearance.use24HourClock,
        route = rememberRoute(model),
        onEnableWifi = { model.setRadio(ShellToast.Radio.WIFI, enabled = true) },
    )
}

@Composable
private fun ColumnScope.Vehicle(
    model: ShellModel,
    settings: LauncherSettings,
    close: () -> Unit,
) {
    val state by model.vehiclePage.collectAsStateWithLifecycle()
    val inFlight by model.commandsInFlight.collectAsStateWithLifecycle()
    val current by rememberUpdatedState(model)
    SheetHeader(stringResource(R.string.vehicle_title), stringResource(R.string.action_close), close)
    VehiclePage(
        state,
        settings.vehicle.pressureUnit,
        inFlight,
        remember {
            object : VehiclePageActions {
                override fun selectTab(tab: VehicleTab) = current.navigate { selectVehicleTab(tab) }
                override fun connect() = current.navigate { openSettings(SettingsSection.ACCESS) }
                override fun openCommandChecks() = current.navigate { openCommandChecks() }
                override fun toggle(tile: ActionTile) = current.toggle(tile)
                override fun setSeatHeat(level: Int) = current.setSeatHeat(level)
            }
        },
    )
}
