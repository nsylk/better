package dev.better.launcher.shell

import dev.better.core.data.BackendServices
import dev.better.core.data.connectivity.ConnectivityRepository
import dev.better.core.data.connectivity.RadioState
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.settings.SettingsRepository
import dev.better.core.data.settings.SlotWidget
import dev.better.core.data.settings.ThemeVariant
import dev.better.core.design.theme.BetterMotion
import dev.better.core.pip.SlotId
import dev.better.core.shell.ShellBackend
import dev.better.core.shell.ShellCommandExecutor
import dev.better.core.shell.ShellState
import dev.better.core.vehicle.VehicleDataRepository
import dev.better.core.vehicle.mock.VehicleScenario
import dev.better.core.vehicle.model.DayNight
import dev.better.core.vehicle.model.Drive
import dev.better.core.vehicle.model.Gear
import dev.better.core.vehicle.model.PowerState
import dev.better.core.vehicle.model.Reading
import dev.better.core.vehicle.model.VehicleState
import dev.better.launcher.menu.MenuCharge
import dev.better.launcher.menu.RadioUi
import dev.better.launcher.shell.ShellToast.Message
import dev.better.launcher.shell.ShellToast.Radio
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class ShellModelTest {

    private val clock = Clock.fixed(Instant.parse("2026-12-29T09:41:00Z"), ZoneOffset.UTC)

    private fun TestScope.model(
        settings: LauncherSettings = LauncherSettings(setupDone = true),
        decorate: (BackendServices) -> BackendServices = { it },
    ) = ShellModel(decorate(BackendServices.mock(backgroundScope, clock, settings)), backgroundScope, clock)

    @Test
    fun `menu follows the vehicle scenario`() = runTest {
        val model = model()
        model.menu.launchIn(backgroundScope)
        advanceTimeBy(2_000)
        assertTrue(model.menu.value.charge is MenuCharge.Level)
        assertTrue(model.menu.value.hasFreeStation)

        model.backend.mock.setScenario(VehicleScenario.CHARGING)
        advanceTimeBy(1_500)
        assertTrue(model.menu.value.charge is MenuCharge.Charging)
    }

    @Test
    fun `wifi toggle waits for the system and ignores repeated taps`() = runTest {
        val model = model()
        model.menu.launchIn(backgroundScope)
        runCurrent()
        assertEquals(RadioUi.ON, model.menu.value.wifi)

        model.toggleRadio(Radio.WIFI)
        model.toggleRadio(Radio.WIFI)
        runCurrent()
        assertEquals(RadioUi.PENDING, model.menu.value.wifi)

        advanceTimeBy(2_000)
        assertEquals(RadioUi.OFF, model.menu.value.wifi)
        assertEquals(1, model.backend.mock.shell!!.history.value.size)
        assertNull(model.toast.value)
    }

    @Test
    fun `failed command shows a toast with a working retry`() = runTest {
        val model = model()
        val shell = model.backend.mock.shell!!
        shell.setState(ShellState.Unavailable(ShellState.UnavailableReason.PORT_CLOSED))
        model.toggleRadio(Radio.BLUETOOTH)
        advanceTimeBy(1_000)
        val toast = model.toast.value
        assertEquals(Message.RadioFailed(Radio.BLUETOOTH, enabling = false), toast?.message)

        shell.reconnect()
        toast!!.onAction()
        assertNull(model.toast.value)
        advanceTimeBy(2_000)
        assertNull(model.toast.value)
        assertEquals(1, shell.history.value.size)
    }

    /** Bluetooth на старом Android молчит первые секунды: ответа не дождались, а он всё-таки включился. */
    @Test
    fun `failure message leaves once the radio is what the owner asked for`() = runTest {
        val radio = MutableStateFlow(RadioState.OFF)
        val model = model { backend ->
            object : BackendServices by backend {
                override val connectivity = object : ConnectivityRepository by backend.connectivity {
                    override val bluetooth = radio
                    override suspend fun setBluetooth(enabled: Boolean) = false
                }
            }
        }
        model.toggleRadio(Radio.BLUETOOTH)
        runCurrent()
        radio.value = RadioState.TURNING
        runCurrent()
        assertEquals(Message.RadioFailed(Radio.BLUETOOTH, enabling = true), model.toast.value?.message)
        radio.value = RadioState.ON
        runCurrent()
        assertNull(model.toast.value)
    }

    /** Без перемены сообщение держится положенный срок. */
    @Test
    fun `failure message of a radio that stays off leaves on time`() = runTest {
        val model = model { backend ->
            object : BackendServices by backend {
                override val connectivity = object : ConnectivityRepository by backend.connectivity {
                    override val wifi = MutableStateFlow(RadioState.OFF)
                    override suspend fun setWifi(enabled: Boolean) = false
                }
            }
        }
        model.toggleRadio(Radio.WIFI)
        advanceTimeBy(BetterMotion.TOAST - 100)
        assertNotNull(model.toast.value)
        advanceTimeBy(200)
        assertNull(model.toast.value)
    }

    /** Диск отвечает через полсекунды. */
    private class SlowSettings(private val source: SettingsRepository) : SettingsRepository by source {
        override suspend fun update(transform: (LauncherSettings) -> LauncherSettings) {
            delay(500)
            source.update(transform)
        }
    }

    @Test
    fun `carousel never goes back while the settings are being written`() = runTest {
        val model = model { source ->
            val slow = SlowSettings(source.settings)
            object : BackendServices by source {
                override val settings = slow
            }
        }
        assertNull(model.widgets.value)
        model.backend.slots.showWidgets(SlotId.B)
        val shown = mutableListOf<SlotWidget?>()
        model.widgets.onEach { shown += it?.shown }.launchIn(backgroundScope)
        runCurrent()
        model.onWidgetShown(SlotWidget.CHARGE)
        advanceTimeBy(550)
        model.onWidgetShown(SlotWidget.STATIONS)
        advanceTimeBy(5_000)
        assertEquals(listOf(SlotWidget.MUSIC, SlotWidget.CHARGE, SlotWidget.STATIONS), shown.filterNotNull())
        assertEquals(SlotWidget.STATIONS, model.backend.settings.settings.value.widgets.current)
    }

    @Test
    fun `toast disappears after six seconds`() = runTest {
        val model = model()
        model.showToast(Message.ShortcutRemoved) {}
        advanceTimeBy(5_900)
        assertNotNull(model.toast.value)
        advanceTimeBy(200)
        assertNull(model.toast.value)
    }

    @Test
    fun `theme keeps the last day or night when the car goes silent`() = runTest {
        val model = model()
        model.theme.launchIn(backgroundScope)
        model.onSystemThemeChanged(dark = false)
        runCurrent()
        // Сценарий NORMAL сообщает о ночи, и она важнее системного режима.
        assertFalse(model.theme.value.isLight)

        listOf(VehicleScenario.NO_DATA, VehicleScenario.STALE).forEach {
            model.backend.mock.setScenario(it)
            advanceTimeBy(1_500)
            assertFalse(model.theme.value.isLight)
        }

        model.backend.settings.update { it.copy(appearance = it.appearance.copy(variant = ThemeVariant.LIGHT)) }
        advanceTimeBy(100)
        assertTrue(model.theme.value.isLight)
    }

    @Test
    fun `system theme is used only until the car reports for the first time`() = runTest {
        fun start(memory: DayNightMemory): ShellModel {
            val silent = { backend: BackendServices ->
                object : BackendServices by backend {
                    override val vehicle: VehicleDataRepository = object : VehicleDataRepository by backend.vehicle {
                        override val state = MutableStateFlow(VehicleState())
                    }
                }
            }
            val backend = silent(BackendServices.mock(backgroundScope, clock, LauncherSettings(setupDone = true)))
            return ShellModel(backend, backgroundScope, clock, memory).also {
                it.theme.launchIn(backgroundScope)
                it.onSystemThemeChanged(dark = false)
            }
        }
        val first = start(DayNightMemory.InMemory())
        val restarted = start(DayNightMemory.InMemory(DayNight.NIGHT))
        runCurrent()
        assertTrue(first.theme.value.isLight)
        assertFalse(restarted.theme.value.isLight)
    }

    @Test
    fun `page closes by itself after 30 seconds only while driving`() = runTest {
        val vehicle = MutableStateFlow(speed(0f))
        val model = model { backend ->
            object : BackendServices by backend {
                override val vehicle: VehicleDataRepository = object : VehicleDataRepository by backend.vehicle {
                    override val state = vehicle
                }
            }
        }
        runCurrent()
        model.navigate { togglePage(SidePage.CHARGE) }
        advanceTimeBy(60_000)
        assertEquals(SidePage.CHARGE, model.navigation.value.page)

        vehicle.value = speed(40f)
        advanceTimeBy(20_000)
        model.onSheetTouched()
        advanceTimeBy(25_000)
        assertEquals(SidePage.CHARGE, model.navigation.value.page)
        advanceTimeBy(6_000)
        assertNull(model.navigation.value.page)
    }

    @Test
    fun `short bursts of speed are not driving`() = runTest {
        val vehicle = MutableStateFlow(speed(0f))
        val driving = mutableListOf<Boolean>()
        vehicle.isDriving().onEach { driving += it }.launchIn(backgroundScope)
        runCurrent()
        vehicle.value = speed(12f)
        advanceTimeBy(1_500)
        vehicle.value = speed(0f)
        advanceTimeBy(5_000)
        assertEquals(listOf(false), driving)
        vehicle.value = speed(12f)
        advanceTimeBy(2_100)
        assertEquals(listOf(false, true), driving)
    }

    private fun speed(kmh: Float) = VehicleState(
        drive = Reading.Value(Drive(Gear.D, kmh, PowerState.ON), clock.instant()),
    )

    @Test
    fun `setup is put off once the car moves`() = runTest {
        val vehicle = MutableStateFlow(speed(0f))
        val model = model(LauncherSettings()) { backend ->
            object : BackendServices by backend {
                override val vehicle: VehicleDataRepository = object : VehicleDataRepository by backend.vehicle {
                    override val state = vehicle
                }
            }
        }
        runCurrent()
        assertTrue(model.setup.isShown)
        vehicle.value = speed(30f)
        advanceTimeBy(2_100)
        assertFalse(model.setup.isShown)
        // Светофор: мастер не выскакивает.
        vehicle.value = speed(0f)
        advanceTimeBy(5_000)
        assertFalse(model.setup.isShown)
    }

    @Test
    fun `check answers no sooner than its spinner is noticed`() = runTest {
        val closed = ShellState.Unavailable(ShellState.UnavailableReason.PORT_CLOSED)
        val model = model(LauncherSettings()) { backend ->
            object : BackendServices by backend {
                override val shell = object : ShellCommandExecutor by backend.shell {
                    override val state = MutableStateFlow<ShellState>(closed)
                    override suspend fun reconnect() = closed
                }
            }
        }
        runCurrent()
        assertFalse(model.setup.state.value.foundOff)
        model.setup.onReturned()
        advanceTimeBy(590)
        assertTrue(model.setup.state.value.isChecking)
        assertFalse(model.setup.state.value.foundOff)
        advanceTimeBy(20)
        assertFalse(model.setup.state.value.isChecking)
        assertTrue(model.setup.state.value.foundOff)
    }

    @Test
    fun `connect shows instructions only if the port is still closed`() = runTest {
        val closed = ShellState.Unavailable(ShellState.UnavailableReason.PORT_CLOSED)
        var answer: ShellState = ShellState.Ready(ShellBackend.MOCK)
        val shell = MutableStateFlow<ShellState>(closed)
        val model = model { backend ->
            object : BackendServices by backend {
                override val shell = object : ShellCommandExecutor by backend.shell {
                    override val state = shell
                    override suspend fun reconnect(): ShellState {
                        state.value = ShellState.Connecting
                        delay(500)
                        state.value = answer
                        return answer
                    }
                }
            }
        }
        val shown = mutableListOf<Boolean>()
        model.setup.state.onEach { shown += model.setup.isShown }.launchIn(backgroundScope)
        runCurrent()
        // Порт успели открыть: рабочий стол не должен исчезнуть ни на кадр.
        model.connect()
        advanceTimeBy(1_000)
        assertFalse(true in shown)

        shell.value = closed
        answer = closed
        model.connect()
        advanceTimeBy(1_000)
        assertTrue(model.setup.isShown)

        // Порт открыли, пока висела инструкция: мастер закрывается сам.
        shell.value = ShellState.Ready(ShellBackend.MOCK)
        runCurrent()
        assertFalse(model.setup.isShown)
    }

    private val closed = ShellState.Unavailable(ShellState.UnavailableReason.PORT_CLOSED)
    private val ready = ShellState.Ready(ShellBackend.MOCK)

    /** Закрытый канал, который лаунчер возвращает сам. */
    private inner class Channel(val source: BackendServices) : ShellCommandExecutor by source.shell {
        override val state = MutableStateFlow<ShellState>(closed)
        override val isRecovering = MutableStateFlow(true)
        var answer: ShellState = closed
        var attempts = 0

        override suspend fun reconnect(): ShellState {
            attempts++
            state.value = ShellState.Connecting
            delay(5_000)
            // Итог попытки — её собственный: к этому времени уже могла начаться следующая, фоновая.
            state.value = if (answer == ready) ready else ShellState.Connecting
            return answer
        }
    }

    private lateinit var wait: StateFlow<ChannelWait>

    /** Экран спрашивает, только когда слоту есть что сказать, и начинать с прошлого ответа нельзя. */
    @Test
    fun `first answer is about now whoever asked before`() = runTest {
        lateinit var channel: Channel
        val model = model { backend ->
            channel = Channel(backend)
            object : BackendServices by backend {
                override val shell = channel
            }
        }
        channel.state.value = closed
        model.onBuilt()
        // Час никто не спрашивал: обещать, что канал вот-вот вернётся, нечестно.
        advanceTimeBy(3_600_000)
        assertEquals(ChannelWait.NONE, model.channelWaitNow())
        channel.state.value = ready
        runCurrent()
        channel.state.value = ShellState.Unavailable(ShellState.UnavailableReason.CONNECTION_LOST)
        runCurrent()
        assertEquals(ChannelWait.BY_ITSELF, model.channelWaitNow())
    }

    private fun TestScope.withChannel(check: TestScope.(ShellModel, Channel) -> Unit) {
        lateinit var channel: Channel
        val model = model { backend ->
            channel = Channel(backend)
            object : BackendServices by backend {
                override val shell = channel
            }
        }
        wait = model.channelWait.stateIn(backgroundScope, SharingStarted.Eagerly, model.channelWaitNow())
        runCurrent()
        check(model, channel)
    }

    @Test
    fun `self connecting is promised for a minute only`() = runTest {
        withChannel { model, channel ->
            assertEquals(ChannelWait.BY_ITSELF, wait.value)
            // Фоновые попытки вид не меняют.
            channel.state.value = ShellState.Connecting
            runCurrent()
            assertEquals(ChannelWait.BY_ITSELF, wait.value)
            channel.state.value = closed
            advanceTimeBy(59_000)
            assertEquals(ChannelWait.BY_ITSELF, wait.value)
            advanceTimeBy(2_000)
            assertEquals(ChannelWait.NONE, wait.value)
            channel.state.value = ShellState.Connecting
            runCurrent()
            assertEquals(ChannelWait.NONE, wait.value)
        }
    }

    @Test
    fun `minute starts again when the working channel is lost`() = runTest {
        withChannel { model, channel ->
            advanceTimeBy(61_000)
            channel.state.value = ready
            channel.isRecovering.value = false
            runCurrent()
            assertEquals(ChannelWait.NONE, wait.value)
            channel.state.value = ShellState.Unavailable(ShellState.UnavailableReason.CONNECTION_LOST)
            channel.isRecovering.value = true
            runCurrent()
            assertEquals(ChannelWait.BY_ITSELF, wait.value)
        }
    }

    @Test
    fun `nothing is promised when there is no way to connect`() = runTest {
        withChannel { model, channel ->
            channel.isRecovering.value = false
            runCurrent()
            assertEquals(ChannelWait.NONE, wait.value)
        }
    }

    @Test
    fun `second tap does not start a second attempt`() = runTest {
        withChannel { model, channel ->
            advanceTimeBy(61_000)
            repeat(3) { model.connect() }
            runCurrent()
            assertEquals(ChannelWait.BY_TAP, wait.value)
            advanceTimeBy(6_000)
            assertEquals(1, channel.attempts)
        }
    }

    @Test
    fun `failed tap opens the instructions whatever the next attempt does`() = runTest {
        withChannel { model, _ ->
            model.connect()
            advanceTimeBy(6_000)
            assertTrue(model.setup.isShown)
            // Владелец убедился сам: «подключается» больше не показывается.
            assertEquals(ChannelWait.NONE, wait.value)
        }
    }

    @Test
    fun `failed tap while driving leaves the desktop`() = runTest {
        val vehicle = MutableStateFlow(speed(60f))
        lateinit var channel: Channel
        val model = model { backend ->
            channel = Channel(backend)
            object : BackendServices by backend {
                override val shell = channel
                override val vehicle: VehicleDataRepository = object : VehicleDataRepository by backend.vehicle {
                    override val state = vehicle
                }
            }
        }
        wait = model.channelWait.stateIn(backgroundScope, SharingStarted.Eagerly, model.channelWaitNow())
        advanceTimeBy(3_000)
        model.connect()
        advanceTimeBy(6_000)
        assertFalse(model.setup.isShown)
        assertEquals(ChannelWait.NONE, wait.value)
    }

    private val notAsked = ShellState.Unavailable(ShellState.UnavailableReason.NETWORK_NOT_ALLOWED)

    @Test
    fun `unknown network waits for the tap as long as it takes`() = runTest {
        withChannel { model, channel ->
            channel.state.value = notAsked
            channel.isRecovering.value = false
            advanceTimeBy(600_000)
            assertEquals(ChannelWait.FOR_TAP, wait.value)
            // Машина вернулась в знакомую сеть.
            channel.state.value = ready
            runCurrent()
            assertEquals(ChannelWait.NONE, wait.value)
        }
    }

    /** Мастер лёг бы поверх окна системы. */
    @Test
    fun `request of the system is not covered by the instructions`() = runTest {
        withChannel { model, channel ->
            channel.state.value = notAsked
            channel.isRecovering.value = false
            channel.answer = ShellState.NeedsAuthorization
            model.connect()
            runCurrent()
            assertEquals(ChannelWait.BY_TAP, wait.value)
            advanceTimeBy(6_000)
            channel.state.value = ShellState.NeedsAuthorization
            runCurrent()
            assertEquals(ChannelWait.FOR_ANSWER, wait.value)
            assertFalse(model.setup.isShown)
            channel.state.value = ShellState.Unavailable(ShellState.UnavailableReason.AUTHORIZATION_DENIED)
            runCurrent()
            assertEquals(ChannelWait.NONE, wait.value)
        }
    }
}
