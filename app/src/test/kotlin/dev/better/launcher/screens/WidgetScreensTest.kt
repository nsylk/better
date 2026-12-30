package dev.better.launcher.screens

import androidx.compose.ui.test.junit4.createComposeRule
import dev.better.core.data.settings.FavoriteStation
import dev.better.core.data.weather.WeatherError
import dev.better.core.data.weather.WeatherState
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotRatio
import dev.better.core.vehicle.mock.VehicleScenario
import dev.better.launcher.widgets.SlotWidgets
import dev.better.launcher.widgets.Widget
import org.junit.Assume.assumeTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.ParameterizedRobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

/** Слот с виджетами при всех ширинах. */
@RunWith(ParameterizedRobolectricTestRunner::class)
@GraphicsMode(GraphicsMode.Mode.NATIVE)
@Config(sdk = [33], qualifiers = "w1280dp-h720dp-land-hdpi")
class WidgetScreensTest(private val theme: ThemeCode) {

    @get:Rule
    val compose = createComposeRule()

    /** На холсте узкий виджет стоит у меню, широкий — за картой. */
    private fun shot(
        name: String,
        shown: Widget,
        slot: SlotId = SlotId.B,
        isPinned: Boolean = false,
        ratio: SlotRatio = SlotRatio.ONE_TWO,
        scenario: VehicleScenario = VehicleScenario.NORMAL,
        arrange: ShellFixture.() -> Unit = {},
    ) {
        assumeTrue(Screens.filter?.matches(name) == true)
        val fixture = ShellFixture(
            theme,
            scenario,
            settings = { settings -> settings.copy(favoriteStations = (1..6).map { FavoriteStation("mock-$it") }) },
        ) { it.withCanvasApps() }
        // Рядом с виджетами всегда карта, как на холсте.
        fixture.backend.slots.config.value[SlotId.A].app?.let { map -> fixture.backend.slots.assign(slot.other, map) }
        fixture.model.setWidgets(SlotWidgets(slot, Widget.entries, shown, isPinned))
        fixture.backend.slots.setRatio(ratio)
        compose.shoot(name, theme, fixture, arrange)
    }

    @Test
    fun charge() = shot("Widget-Charge", Widget.CHARGE)

    @Test
    fun chargeHalf() = shot("Widget-Charge-11", Widget.CHARGE, ratio = SlotRatio.ONE_ONE)

    @Test
    fun chargeWide() = shot("Widget-Charge-21", Widget.CHARGE, SlotId.A)

    @Test
    fun stations() = shot("Widget-Stations", Widget.STATIONS)

    @Test
    fun stationsWide() = shot("Widget-Stations-21", Widget.STATIONS, SlotId.A)

    @Test
    fun weather() = shot("Widget-Weather", Widget.WEATHER, isPinned = true)

    @Test
    fun weatherWide() = shot("Widget-Weather-21", Widget.WEATHER, SlotId.A)

    @Test
    fun car() = shot("Widget-Car", Widget.VEHICLE)

    @Test
    fun carWide() = shot("Widget-Car-21", Widget.VEHICLE, SlotId.A)

    /** Артбордов нет, правило в 5.11: сообщение по центру всего виджета. */
    @Test
    fun chargeWideNoData() = shot("Widget-Charge-21-NoData", Widget.CHARGE, SlotId.A, scenario = VehicleScenario.NO_DATA)

    @Test
    fun chargingWide() = shot("Widget-Charging-21", Widget.CHARGE, SlotId.A, scenario = VehicleScenario.CHARGING)

    @Test
    fun weatherWideNoLocation() = shot("Widget-Weather-21-NoLocation", Widget.WEATHER, SlotId.A) {
        backend.mock.weather!!.setState(WeatherState.Error(WeatherError.NO_LOCATION))
    }

    @Test
    fun controls() = shot("Widget-Controls", Widget.CHARGE) { model.navigate { showControls(SlotId.B) } }

    companion object {
        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes() = ThemeCode.entries
    }
}
