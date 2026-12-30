package dev.better.launcher.screens

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onRoot
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.dp
import dev.better.core.data.BackendServices
import dev.better.core.data.media.MediaProgress
import dev.better.core.data.media.MediaRepository
import dev.better.core.data.media.MediaScene
import dev.better.core.data.media.MediaState
import dev.better.core.data.settings.FavoriteStation
import dev.better.core.data.settings.SlotWidget
import dev.better.core.data.weather.WeatherError
import dev.better.core.data.weather.WeatherState
import dev.better.core.design.theme.BetterMotion
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotRatio
import dev.better.core.vehicle.mock.VehicleScenario
import dev.better.launcher.shell.SettingsSection
import kotlinx.coroutines.flow.MutableStateFlow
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
        shown: SlotWidget,
        slot: SlotId = SlotId.B,
        isPinned: Boolean = false,
        ratio: SlotRatio = SlotRatio.ONE_TWO,
        scenario: VehicleScenario = VehicleScenario.NORMAL,
        players: Int = 2,
        arrange: ShellFixture.() -> Unit = {},
    ) {
        assumeTrue(Screens.filter?.matches(name) == true)
        val fixture = fixture(slot, scenario, players)
        fixture.showWidgets(slot, shown, isPinned = isPinned)
        fixture.backend.slots.setRatio(ratio)
        compose.shoot(name, theme, fixture, arrange)
    }

    private fun fixture(slot: SlotId, scenario: VehicleScenario = VehicleScenario.NORMAL, players: Int = 2): ShellFixture {
        val fixture = ShellFixture(
            theme,
            scenario,
            settings = { settings -> settings.copy(favoriteStations = (1..6).map { FavoriteStation("mock-$it") }) },
        ) { it.withCanvasApps().withPlayers(players) }
        // Рядом с виджетами всегда карта, как на холсте.
        fixture.backend.slots.config.value[SlotId.A].app?.let { map -> fixture.backend.slots.assign(slot.other, map) }
        return fixture
    }

    /** Установлены только первые [count] музыкальных приложений. */
    private fun BackendServices.withPlayers(count: Int): BackendServices {
        val installed = MutableStateFlow(media.players.value.take(count))
        if (installed.value == media.players.value) return this
        val original = media
        return object : BackendServices by this {
            override val media = object : MediaRepository by original {
                override val players = installed
            }
        }
    }

    @Test
    fun charge() = shot("Widget-Charge", SlotWidget.CHARGE)

    @Test
    fun chargeHalf() = shot("Widget-Charge-11", SlotWidget.CHARGE, ratio = SlotRatio.ONE_ONE)

    @Test
    fun chargeWide() = shot("Widget-Charge-21", SlotWidget.CHARGE, SlotId.A)

    @Test
    fun stations() = shot("Widget-Stations", SlotWidget.STATIONS)

    @Test
    fun stationsWide() = shot("Widget-Stations-21", SlotWidget.STATIONS, SlotId.A)

    @Test
    fun weather() = shot("Widget-Weather", SlotWidget.WEATHER, isPinned = true)

    @Test
    fun weatherWide() = shot("Widget-Weather-21", SlotWidget.WEATHER, SlotId.A)

    @Test
    fun car() = shot("Widget-Car", SlotWidget.VEHICLE)

    @Test
    fun carWide() = shot("Widget-Car-21", SlotWidget.VEHICLE, SlotId.A)

    /** Артбордов нет, правило в 5.11: сообщение по центру всего виджета. */
    @Test
    fun chargeWideNoData() = shot("Widget-Charge-21-NoData", SlotWidget.CHARGE, SlotId.A, scenario = VehicleScenario.NO_DATA)

    @Test
    fun chargingWide() = shot("Widget-Charging-21", SlotWidget.CHARGE, SlotId.A, scenario = VehicleScenario.CHARGING)

    @Test
    fun weatherWideNoLocation() = shot("Widget-Weather-21-NoLocation", SlotWidget.WEATHER, SlotId.A) {
        backend.mock.weather!!.setState(WeatherState.Error(WeatherError.NO_LOCATION))
    }

    @Test
    fun controls() = shot("Widget-Controls", SlotWidget.MUSIC) { play(track()); model.navigate { showControls(SlotId.B) } }

    @Test
    fun music() = shot("Widget-Music", SlotWidget.MUSIC) { play(track()) }

    @Test
    fun musicHalf() = shot("Widget-Music-11", SlotWidget.MUSIC, ratio = SlotRatio.ONE_ONE) { play(track()) }

    @Test
    fun musicWide() = shot("Widget-Music-21", SlotWidget.MUSIC, SlotId.A) { play(track()) }

    /** Конец трека: метка внутри полосы. Артборда нет. */
    @Test
    fun musicEnd() = shot("Widget-Music-21-End", SlotWidget.MUSIC, SlotId.A) {
        play(track().let { it.copy(progress = it.progress!!.copy(positionMs = 238_000)) })
    }

    @Test
    fun musicPaused() = shot("Widget-Music-Paused", SlotWidget.MUSIC, players = 1) {
        play(track().copy(isPlaying = false, artwork = null))
    }

    @Test
    fun musicIdle() = shot("Widget-Music-Idle", SlotWidget.MUSIC) { music.show(MediaScene.IDLE) }

    @Test
    fun musicStarting() = shot("Widget-Music-Starting", SlotWidget.MUSIC) { music.show(MediaScene.STARTING) }

    @Test
    fun musicFailed() = shot("Widget-Music-Failed", SlotWidget.MUSIC) { music.show(MediaScene.FAILED) }

    @Test
    fun musicNoChannel() = shot("Widget-Music-NoChannel", SlotWidget.MUSIC) { music.show(MediaScene.NO_CHANNEL) }

    @Test
    fun musicNoAccess() = shot("Widget-Music-NoAccess", SlotWidget.MUSIC) { music.show(MediaScene.NO_ACCESS) }

    @Test
    fun musicNoApps() = shot("Widget-Music-NoApps", SlotWidget.MUSIC) { music.show(MediaScene.NO_PLAYERS) }

    @Test
    fun musicSwitching() = shot("Widget-Music-Switching", SlotWidget.MUSIC) {
        play(MediaState.Starting(SECOND, paused = track()))
    }

    @Test
    fun musicBack() = shot("Widget-Music-Back", SlotWidget.MUSIC) { play(MediaState.Failed(SECOND, returned = track())) }

    /** Выбор открыт касанием значка с «!» и через 4 с закрылся бы сам, поэтому кадр снимается сразу. */
    @Test
    fun musicFailedPlaying() {
        assumeTrue(Screens.filter?.matches("Widget-Music-Failed-Playing") == true)
        val fixture = fixture(SlotId.B)
        fixture.showWidgets(SlotId.B, SlotWidget.MUSIC)
        fixture.play(MediaState.Failed(SECOND, returned = track()))
        compose.showShell(theme, fixture)
        repeat(4) { compose.advanceBoth(fixture) }
        compose.onNodeWithContentDescription("Яндекс Музыка").performClick()
        compose.mainClock.advanceTimeBy(1_500)
        compose.save("Widget-Music-Failed-Playing", theme)
        fixture.close()
    }

    /** Палец ведёт виджет: видны оба, ручки нет. */
    @Test
    fun swipe() {
        assumeTrue(Screens.filter?.matches("Widget-Swipe") == true)
        val fixture = fixture(SlotId.B)
        fixture.showWidgets(SlotId.B, SlotWidget.MUSIC)
        fixture.play(track())
        compose.showShell(theme, fixture)
        compose.advanceBoth(fixture)
        // Первые 12 dp решают направление, виджет за ними не идёт.
        compose.onRoot().performTouchInput { down(Offset(400.dp.toPx(), 300.dp.toPx())) }
        repeat(18) {
            compose.onRoot().performTouchInput { moveBy(Offset(-10.dp.toPx(), 0f)) }
            compose.mainClock.advanceTimeByFrame()
        }
        compose.mainClock.advanceTimeBy(BetterMotion.STATE * 2L)
        compose.save("Widget-Swipe", theme)
        fixture.close()
    }

    @Test
    fun slotSettings() = shot("Settings-Slots-Widgets", SlotWidget.MUSIC) {
        model.navigate { openSettings(SettingsSection.SLOTS) }
    }

    @Test
    fun widgetSet() = shot("Settings-Widgets", SlotWidget.MUSIC) { model.navigate { openPicker(SlotId.B) } }

    @Test
    fun widgetSetPinned() = shot("Settings-Widgets-One", SlotWidget.MUSIC, isPinned = true) {
        model.navigate { openPicker(SlotId.B) }
    }

    private val ShellFixture.music get() = backend.mock.media!!

    private fun ShellFixture.play(state: MediaState) = music.setState(state)

    private fun track() = MediaState.Active(
        packageName = "com.google.android.apps.youtube.music",
        title = "Stairway to Heaven",
        artist = "Led Zepagain",
        artwork = CanvasCover.bitmap,
        isPlaying = true,
        canSkipNext = true,
        canSkipPrevious = true,
        progress = MediaProgress(84_000, 238_000, speed = 0f, atElapsedMs = 0),
        canSeek = true,
    )

    companion object {
        private const val SECOND = "ru.yandex.music"

        @JvmStatic
        @ParameterizedRobolectricTestRunner.Parameters(name = "{0}")
        fun themes() = ThemeCode.entries
    }
}
