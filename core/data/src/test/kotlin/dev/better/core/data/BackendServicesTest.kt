package dev.better.core.data

import android.content.pm.ApplicationInfo
import dev.better.core.data.apps.AppCategories
import dev.better.core.data.apps.AppCategory
import dev.better.core.data.connectivity.RadioState
import dev.better.core.data.weather.WeatherState
import dev.better.core.pip.SlotId
import dev.better.core.pip.SlotState
import dev.better.core.pip.appOrNull
import dev.better.core.shell.ShellState
import dev.better.core.vehicle.mock.VehicleScenario
import dev.better.core.vehicle.model.valueOrNull
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

@OptIn(ExperimentalCoroutinesApi::class)
class BackendServicesTest {

    private val clock = Clock.fixed(Instant.parse("2026-12-29T10:00:00Z"), ZoneOffset.UTC)

    private fun TestScope.backend() = BackendServices.mock(backgroundScope, clock)

    @Test
    fun `mock backend starts with both slots running`() = runTest {
        val backend = backend()
        advanceTimeBy(5_000)
        val states = backend.slots.states.value
        assertEquals("ru.dublgis.dgismobile", states[SlotId.A]?.appOrNull?.packageName)
        assertEquals("com.google.android.apps.youtube.music", states[SlotId.B]?.appOrNull?.packageName)
        assertTrue(states.values.all { it is SlotState.Running && it.display == null })
        assertTrue(backend.weather.state.value is WeatherState.Content)
    }

    @Test
    fun `scenario switch reaches the vehicle state`() = runTest {
        val backend = backend()
        backend.vehicle.state.launchIn(backgroundScope)
        runCurrent()
        assertEquals(62f, backend.vehicle.state.value.battery.valueOrNull()?.socPercent)

        backend.mock!!.setScenario(VehicleScenario.LOW_BATTERY)
        runCurrent()
        assertEquals(14f, backend.vehicle.state.value.battery.valueOrNull()?.socPercent)
    }

    @Test
    fun `wifi is confirmed by the system state`() = runTest {
        val backend = backend()
        val result = backgroundScope.launch { assertTrue(backend.connectivity.setWifi(false)) }
        advanceTimeBy(400)
        assertEquals(RadioState.TURNING, backend.connectivity.wifi.value)
        advanceTimeBy(1_000)
        assertEquals(RadioState.OFF, backend.connectivity.wifi.value)
        assertTrue(result.isCompleted)
    }

    @Test
    fun `without the shell channel the toggle returns at once`() = runTest {
        val backend = backend()
        backend.mock!!.shell.setState(ShellState.Unavailable(ShellState.UnavailableReason.PORT_CLOSED))
        val before = currentTime
        assertFalse(backend.connectivity.setBluetooth(false))
        assertTrue(currentTime - before < 1_000)
        assertEquals(RadioState.ON, backend.connectivity.bluetooth.value)
    }

    @Test
    fun `known packages win over the system category`() {
        val undefined = ApplicationInfo.CATEGORY_UNDEFINED
        assertEquals(AppCategory.MAPS, AppCategories.of("ru.dublgis.dgismobile", undefined, isSystem = false))
        assertEquals(AppCategory.VIDEO, AppCategories.of("com.x.y", ApplicationInfo.CATEGORY_VIDEO, isSystem = true))
        assertEquals(AppCategory.SYSTEM, AppCategories.of("com.x.y", undefined, isSystem = true))
        assertEquals(AppCategory.OTHER, AppCategories.of("com.x.y", undefined, isSystem = false))
    }
}
