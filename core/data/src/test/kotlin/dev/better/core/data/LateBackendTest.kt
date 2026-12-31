package dev.better.core.data

import android.graphics.SurfaceTexture
import android.view.Surface
import dev.better.core.data.access.AccessItem
import dev.better.core.data.connectivity.RadioState
import dev.better.core.data.media.MediaState
import dev.better.core.data.settings.InMemorySettingsRepository
import dev.better.core.data.settings.LauncherSettings
import dev.better.core.data.startup.Late
import dev.better.core.data.startup.LateBackend
import dev.better.core.data.startup.StartGate
import dev.better.core.data.stations.MockChargerProvider
import dev.better.core.data.weather.WeatherState
import dev.better.core.pip.SlotConfig
import dev.better.core.pip.SlotController
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotState
import dev.better.core.pip.SlotsConfig
import dev.better.core.shell.ComponentRef
import dev.better.core.shell.ShellState
import dev.better.core.vehicle.model.VehicleState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.launch
import kotlinx.coroutines.plus
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

/** Первый кадр не ждёт служб, а после него ничего не потеряно и не мигает. */
@OptIn(ExperimentalCoroutinesApi::class)
class LateBackendTest {

    private val clock = Clock.fixed(Instant.parse("2026-12-29T10:00:00Z"), ZoneOffset.UTC)
    private val maps = ComponentRef("ru.dublgis.dgismobile", "ru.dublgis.dgismobile.GrymMobileActivity")
    private val music = ComponentRef("ru.yandex.music", "ru.yandex.music.main.MainScreenActivity")
    private val saved = SlotsConfig(a = SlotConfig(maps), b = SlotConfig(music), widgetSlot = SlotId.B, seeded = true)

    private var built = 0

    private fun TestScope.backend(
        slots: SlotsConfig = saved,
        change: (BackendServices) -> BackendServices = { it },
    ): LateBackend {
        val settings = InMemorySettingsRepository(LauncherSettings(setupDone = true))
        val gate = StartGate(StandardTestDispatcher(testScheduler))
        return LateBackend(
            scope = backgroundScope,
            background = StandardTestDispatcher(testScheduler),
            gate = gate,
            settings = settings,
            slots = slots,
            earlyMock = MockControls(null, null, MockChargerProvider(clock), null, null, null, settings),
            build = {
                built++
                change(BackendServices.mock(backgroundScope + gate, clock, settings.settings.value, slots))
            },
        )
    }

    @Test
    fun `nothing is built until the first frame`() = runTest {
        val backend = backend()
        runCurrent()
        assertEquals(0, built)
        assertTrue(backend.settings.isLoaded.value)
        assertEquals(saved, backend.slots.config.value)
        assertEquals(VehicleState(), backend.vehicle.state.value)
        assertEquals(WeatherState.Loading, backend.weather.state.value)
        assertEquals(MediaState.Loading, backend.media.state.value)
        assertEquals(RadioState.UNKNOWN, backend.connectivity.wifi.value)
        assertEquals(ShellState.Connecting, backend.shell.state.value)
        assertNull(backend.apps.apps.value)

        backend.onFirstFrame()
        backend.onFirstFrame()
        backend.weather.state.launchIn(backgroundScope)
        advanceTimeBy(5_000)
        assertEquals(1, built)
        assertTrue(backend.weather.state.value is WeatherState.Content)
        assertEquals(RadioState.ON, backend.connectivity.wifi.value)
        assertTrue(backend.shell.state.value is ShellState.Ready)
        assertTrue(backend.apps.apps.value.orEmpty().isNotEmpty())
    }

    @Test
    fun `services built after the window are there at the very first frame`() = runTest {
        val backend = backend()
        runCurrent()
        backend.onWindowShown()
        backend.onWindowShown()
        advanceTimeBy(5_000)
        assertEquals(1, built)
        // Экран ещё не готов их принять.
        assertNull(backend.apps.apps.value)
        assertEquals(ShellState.Connecting, backend.shell.state.value)
        var isRefreshed = false
        backgroundScope.launch { backend.stations.refresh(); isRefreshed = true }
        runCurrent()
        assertFalse(isRefreshed)

        backend.onFirstFrame()
        // Без единого шага корутин: следующий кадр уже видит данные.
        assertTrue(backend.shell.state.value is ShellState.Ready)
        assertTrue(backend.apps.apps.value.orEmpty().isNotEmpty())
        assertTrue(backend.slots.states.value[SlotId.A] is SlotState.Running)
        advanceTimeBy(1_000)
        assertTrue(isRefreshed)
        assertEquals(1, built)
    }

    @Test
    fun `slots look the same before and after the services`() = runTest {
        val backend = backend()
        val seen = mutableListOf<Map<SlotId, SlotState>>()
        backend.slots.states.onEach { seen += it }.launchIn(backgroundScope)
        runCurrent()
        assertEquals(mapOf(SlotId.A to SlotState.Starting(maps), SlotId.B to SlotState.Widgets), seen.single())

        backend.onFirstFrame()
        advanceTimeBy(5_000)
        assertTrue(seen.last()[SlotId.A] is SlotState.Running)
        assertTrue("$seen", seen.none { it[SlotId.A] == SlotState.Empty || it[SlotId.B] != SlotState.Widgets })
        assertEquals(seen.distinct(), seen)
    }

    @Test
    fun `first launch still gets default apps`() = runTest {
        val backend = backend(slots = SlotsConfig())
        assertEquals(SlotState.Empty, backend.slots.states.value[SlotId.A])
        backend.onFirstFrame()
        advanceTimeBy(5_000)
        assertTrue(backend.slots.states.value.values.all { it is SlotState.Running })
        assertTrue(backend.slots.config.value.seeded)
    }

    @Test
    fun `without a screen services start by themselves`() = runTest {
        backend()
        advanceTimeBy(LateBackend.WITHOUT_SCREEN_MS - 1)
        assertEquals(0, built)
        advanceTimeBy(1_000)
        assertEquals(1, built)
    }

    @Test
    fun `actions made before the services are not lost`() = runTest {
        val backend = backend()
        backend.slots.swapSides()
        backend.slots.showApp(SlotId.B)
        var isWifiOff: Boolean? = null
        backgroundScope.launch { isWifiOff = backend.connectivity.setWifi(false) }
        advanceTimeBy(1_000)
        assertNull(isWifiOff)

        backend.onFirstFrame()
        advanceTimeBy(10_000)
        assertEquals(saved.layout.swapped(), backend.slots.config.value.layout)
        assertEquals(music, (backend.slots.states.value[SlotId.B] as SlotState.Running).app)
        assertEquals(true, isWifiOff)
        assertEquals(RadioState.OFF, backend.connectivity.wifi.value)
    }

    @Test
    fun `only the last surface of a slot reaches the services`() = runTest {
        val attached = mutableListOf<Pair<SlotId, Surface>>()
        val backend = backend { real ->
            object : BackendServices by real {
                override val slots = object : SlotController by real.slots {
                    override fun attachSurface(slot: SlotId, surface: Surface, widthPx: Int, heightPx: Int, densityDpi: Int) {
                        attached += slot to surface
                    }
                }
            }
        }
        val (old, new, closed) = List(3) { Surface(SurfaceTexture(0)) }
        backend.slots.attachSurface(SlotId.A, old, 100, 100, 160)
        backend.slots.attachSurface(SlotId.A, new, 200, 100, 160)
        // Прежний экран уходит позже, чем новый подключил свою поверхность.
        backend.slots.detachSurface(SlotId.A, old)
        backend.slots.attachSurface(SlotId.B, closed, 100, 100, 160)
        backend.slots.detachSurface(SlotId.B, closed)

        backend.onFirstFrame()
        advanceTimeBy(1_000)
        assertEquals(1, attached.size)
        assertEquals(SlotId.A, attached.single().first)
        assertTrue(new === attached.single().second)
    }

    @Test
    fun `access that is already granted is not granted again`() = runTest {
        val granted = mutableListOf<AccessItem>()
        val backend = backend { real ->
            object : BackendServices by real {
                override val access = object : dev.better.core.data.access.AccessRepository by real.access {
                    override suspend fun grant(item: AccessItem): Boolean = granted.add(item)
                }
            }
        }
        val answers = mutableListOf<Boolean>()
        // Экран спрашивает сразу и не знает, что доступ есть.
        backgroundScope.launch { answers += backend.access.grant(AccessItem.MEDIA) }
        backgroundScope.launch { answers += backend.access.grant(AccessItem.LOCATION) }
        backend.onFirstFrame()
        advanceTimeBy(1_000)
        assertEquals(listOf(true, true), answers)
        assertEquals(listOf(AccessItem.LOCATION), granted)
        // Владелец просит сам: команда уходит всегда.
        backgroundScope.launch { backend.access.grant(AccessItem.MEDIA) }
        runCurrent()
        assertEquals(listOf(AccessItem.LOCATION, AccessItem.MEDIA), granted)
    }

    @Test
    fun `gate holds the work and keeps its order`() = runTest {
        val gate = StartGate(StandardTestDispatcher(testScheduler))
        val done = mutableListOf<Int>()
        val gated = CoroutineScope(backgroundScope.coroutineContext + gate)
        gated.launch { done += 1 }
        gated.launch { done += 2 }
        advanceTimeBy(1_000)
        assertTrue(done.isEmpty())
        gate.open()
        gated.launch { done += 3 }
        runCurrent()
        assertEquals(listOf(1, 2, 3), done)
    }

    @Test
    fun `late state keeps no subscription of its own`() = runTest {
        val real = MutableStateFlow(1)
        val late = Late<MutableStateFlow<Int>>()
        val state = late.state(1) { it }
        val seen = mutableListOf<Int>()
        val reader = state.onEach { seen += it }.launchIn(backgroundScope)
        runCurrent()
        late.complete(real)
        runCurrent()
        // Готовность с тем же значением повтором не видна.
        assertEquals(listOf(1), seen)
        assertEquals(1, real.subscriptionCount.value)
        real.value = 2
        assertEquals(2, state.value)
        runCurrent()
        assertEquals(listOf(1, 2), seen)
        reader.cancel()
        runCurrent()
        assertEquals(0, real.subscriptionCount.value)
        assertFalse(reader.isActive)
    }
}
