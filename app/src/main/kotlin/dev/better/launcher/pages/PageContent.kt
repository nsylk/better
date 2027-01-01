package dev.better.launcher.pages

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.RowScope
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import dev.better.core.data.access.AccessItem
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.VehicleTab
import dev.better.core.data.stations.StationItem
import dev.better.core.design.component.IconButton
import dev.better.core.design.component.Spinner
import dev.better.core.design.icon.BetterIcon
import dev.better.launcher.R
import dev.better.launcher.shell.ChannelWait
import dev.better.launcher.shell.LocalLauncherEnvironment
import dev.better.launcher.shell.SettingsSection
import dev.better.launcher.shell.ShellModel
import dev.better.launcher.shell.ShellToast
import dev.better.launcher.shell.SidePage

/** Шапка раздела. У боковой страницы в ней крестик, у виджета точки. `actions` — кнопки самого раздела. */
typealias PageHeader = @Composable (title: String, actions: @Composable RowScope.() -> Unit) -> Unit

/**
 * Раздел целиком: данные, шапка и содержимое. Один и тот же на боковой странице и в слоте виджетов,
 * поэтому числа и состояния в них не расходятся.
 *
 * @param isWide места хватает на две колонки: слот 768 dp
 * @param isConnectElsewhere «Подключить» уже стоит в соседнем слоте, и второй такой кнопки не нужно
 */
@Composable
fun ColumnScope.PageContent(
    page: SidePage,
    model: ShellModel,
    settings: LauncherSettings,
    isWide: Boolean = false,
    isConnectElsewhere: Boolean = false,
    header: PageHeader,
) = when (page) {
    SidePage.CHARGE -> Charge(model, isWide, isConnectElsewhere, header)
    SidePage.WEATHER -> Weather(model, settings, isWide, header)
    SidePage.STATIONS -> Stations(model, settings, isWide, header)
    SidePage.VEHICLE -> Vehicle(model, settings, isWide, isConnectElsewhere, header)
}

/** Промежуток между шапкой и содержимым. */
@Composable
fun pageGap(page: SidePage, model: ShellModel): Dp {
    if (page != SidePage.STATIONS) return if (page == SidePage.VEHICLE) 12.dp else 16.dp
    val stations by model.stationsPage.collectAsStateWithLifecycle()
    return if (stations.isOffline) 12.dp else 16.dp
}

@Composable
fun pageTitle(page: SidePage, model: ShellModel): Int = when (page) {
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
private fun ColumnScope.Charge(model: ShellModel, isWide: Boolean, isConnectElsewhere: Boolean, header: PageHeader) {
    val state by model.chargePage.collectAsStateWithLifecycle()
    val wait by model.channelWait.collectAsStateWithLifecycle(model.channelWaitNow())
    header(stringResource(pageTitle(SidePage.CHARGE, model))) {}
    ChargePage(
        state,
        isWide,
        route = rememberRoute(model),
        onRefresh = model::reconnect,
        onConnect = model::connect,
        isConnecting = wait == ChannelWait.BY_TAP,
        isConnectElsewhere = isConnectElsewhere,
    )
}

@Composable
private fun ColumnScope.Weather(model: ShellModel, settings: LauncherSettings, isWide: Boolean, header: PageHeader) {
    val state by model.backend.weather.state.collectAsStateWithLifecycle()
    val today by model.today.collectAsStateWithLifecycle()
    header(stringResource(R.string.weather_title)) {}
    WeatherPage(
        state,
        isWide,
        today,
        model.zone,
        settings.appearance.use24HourClock,
        onRetry = model::refreshWeather,
        onAllowLocation = { model.grant(AccessItem.LOCATION) },
    )
}

@Composable
private fun ColumnScope.Stations(model: ShellModel, settings: LauncherSettings, isWide: Boolean, header: PageHeader) {
    val state by model.stationsPage.collectAsStateWithLifecycle()
    header(stringResource(R.string.stations_title)) {
        if (state.isRefreshing && !state.isLoading) {
            Spinner(size = 56.dp, strokeWidth = 3.dp)
        } else if (!state.isLoading && !state.canEnableWifi) {
            IconButton(BetterIcon.RESTART, stringResource(R.string.action_refresh), model::refreshStations)
        }
    }
    StationsPage(
        state,
        isWide,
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
    isWide: Boolean,
    isConnectElsewhere: Boolean,
    header: PageHeader,
) {
    val state by model.vehiclePage.collectAsStateWithLifecycle()
    val inFlight by model.commandsInFlight.collectAsStateWithLifecycle()
    val wait by model.channelWait.collectAsStateWithLifecycle(model.channelWaitNow())
    val current by rememberUpdatedState(model)
    header(stringResource(R.string.vehicle_title)) {}
    VehiclePage(
        state,
        isWide,
        settings.vehicle.pressureUnit,
        inFlight,
        remember {
            object : VehiclePageActions {
                override fun selectTab(tab: VehicleTab) = current.navigate { selectVehicleTab(tab) }
                override fun connect() = current.connect()
                override fun openCommandChecks() = current.navigate { openCommandChecks() }
                override fun toggle(tile: ActionTile) = current.toggle(tile)
                override fun setSeatHeat(level: Int) = current.setSeatHeat(level)
            }
        },
        isConnecting = wait == ChannelWait.BY_TAP,
        isConnectElsewhere = isConnectElsewhere,
    )
}
