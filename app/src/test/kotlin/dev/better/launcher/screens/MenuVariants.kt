package dev.better.launcher.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.MenuItem
import dev.better.core.data.settings.MenuSettings
import dev.better.core.data.weather.WeatherCondition
import dev.better.core.design.component.Text
import dev.better.core.design.effect.ambientGlow
import dev.better.core.design.theme.BetterTheme
import dev.better.core.vehicle.model.VehicleState
import dev.better.launcher.menu.Menu
import dev.better.launcher.menu.MenuActions
import dev.better.launcher.menu.MenuCharge
import dev.better.launcher.menu.MenuLayout
import dev.better.launcher.menu.MenuState
import dev.better.launcher.menu.MenuWeather
import dev.better.launcher.menu.RadioUi
import dev.better.launcher.shell.ShellNavigation
import dev.better.launcher.shell.ShellToast
import dev.better.launcher.shell.SidePage
import dev.better.launcher.shell.themeSpec
import dev.better.core.data.settings.AppearanceSettings
import java.time.LocalDate
import java.time.LocalTime

private val BASE = MenuState(
    time = LocalTime.of(9, 41),
    date = LocalDate.of(2026, 12, 29),
    use24HourClock = true,
    weather = MenuWeather.Now(-4, WeatherCondition.SNOW, isDay = true, isStale = false),
    charge = MenuCharge.Level(62, 212, isLow = false, isStale = false),
    wifi = RadioUi.ON,
    bluetooth = RadioUi.ON,
    vehicleNeedsAttention = false,
    hasVehicleData = true,
    hasFreeStation = true,
    stationsOffline = false,
)

private class Variant(
    val name: String,
    val state: MenuState,
    val navigation: ShellNavigation = ShellNavigation(),
    val items: List<MenuItem> = MenuSettings().enabledItems,
)

private val VARIANTS = listOf(
    Variant("Обычное", BASE),
    Variant("Открыт раздел", BASE, ShellNavigation(page = SidePage.STATIONS)),
    Variant("Зарядка", BASE.copy(charge = MenuCharge.Charging(62, 47, 18))),
    Variant("Ниже порога", BASE.copy(charge = MenuCharge.Level(14, 48, isLow = true, isStale = false))),
    Variant("Внимание", BASE.copy(vehicleNeedsAttention = true)),
    Variant("Wi-Fi включается", BASE.copy(wifi = RadioUi.PENDING)),
    Variant(
        "Нет сети",
        BASE.copy(
            wifi = RadioUi.OFF,
            weather = MenuWeather.Now(-4, WeatherCondition.SNOW, isDay = true, isStale = true),
            hasFreeStation = false,
            stationsOffline = true,
        ),
    ),
    Variant("Нет данных", BASE.copy(charge = MenuCharge.NoData, hasVehicleData = false)),
    Variant("Три раздела", BASE, items = MenuSettings().enabledItems + MenuItem.DESTINATIONS),
)

private object NoActions : MenuActions {
    override fun openPage(page: SidePage) = Unit
    override fun openApps() = Unit
    override fun openSettings() = Unit
    override fun toggleRadio(radio: ShellToast.Radio) = Unit
    override fun toggleNetworks() = Unit
    override fun runSection(item: MenuItem) = Unit
}

/** Артборд `Home-Menu`: все варианты наполнения рядом. */
@Composable
fun MenuVariants(theme: ThemeCode) {
    val settings = LauncherSettings(appearance = AppearanceSettings(theme = theme.theme, variant = theme.variant))
    BetterTheme(themeSpec(settings, VehicleState(), systemDark = true)) {
        Box(Modifier.fillMaxSize().background(BetterTheme.colors.background).ambientGlow(BetterTheme.tokens, false)) {
            Row(Modifier.padding(16.dp, 16.dp, 16.dp).fillMaxSize(), Arrangement.SpaceBetween) {
                VARIANTS.forEach { variant ->
                    Column(
                        Modifier.width(128.dp),
                        Arrangement.spacedBy(12.dp),
                        Alignment.CenterHorizontally,
                    ) {
                        // Зона меню несимметрична, поэтому капсула сдвинута на 5 dp от центра столбца.
                        Menu(
                            variant.state,
                            MenuLayout.of(variant.items, 632),
                            variant.navigation,
                            NoActions,
                            onRight = false,
                            modifier = Modifier.height(632.dp).padding(end = 10.dp).width(94.dp),
                        )
                        Text(
                            variant.name,
                            style = BetterTheme.type.caption,
                            color = BetterTheme.colors.mute,
                            align = TextAlign.Center,
                            maxLines = 2,
                        )
                    }
                }
            }
        }
    }
}
