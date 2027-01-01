package dev.better.core.data

import android.net.wifi.WifiManager
import dev.better.core.data.connectivity.MockConnectivityRepository
import dev.better.core.data.connectivity.MockRadios
import dev.better.core.data.connectivity.RadioState
import dev.better.core.data.connectivity.SystemConnectivityRepository.Companion.ASK_AGAIN_MS
import dev.better.core.data.connectivity.SystemConnectivityRepository.Companion.LONGEST_TURN_MS
import dev.better.core.data.connectivity.SystemConnectivityRepository.Companion.settled
import dev.better.core.data.connectivity.SystemConnectivityRepository.Companion.trustedAnswer
import dev.better.core.data.connectivity.SystemConnectivityRepository.Companion.wifiState
import dev.better.core.shell.mock.MockShellBackend
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.MutableStateFlow
import dev.better.core.data.connectivity.ShellConnectivityRepository

/** D41: сразу после включения машины система не успевает ответить и выдаёт отказ за «выключен». */
@OptIn(ExperimentalCoroutinesApi::class)
class ConnectivityTest {

    @Test
    fun `quick answer is believed`() = runTest {
        var asked = 0
        val answer = trustedAnswer({ currentTime }) { asked++; WifiManager.WIFI_STATE_DISABLED }
        assertEquals(RadioState.OFF, wifiState(answer))
        assertEquals(1, asked)
    }

    @Test
    fun `answer after a long silence is asked again`() = runTest {
        var spentMs = 0L
        var asked = 0
        val answer = backgroundScope.async {
            trustedAnswer({ currentTime + spentMs }) {
                asked++
                // Первые два раза система молчит свои четыре секунды.
                if (asked <= 2) spentMs += 4_000
                if (asked <= 2) WifiManager.WIFI_STATE_DISABLED else WifiManager.WIFI_STATE_ENABLED
            }
        }
        runCurrent()
        assertFalse(answer.isCompleted)
        assertEquals(RadioState.ON, wifiState(answer.await()))
        assertEquals(3, asked)
        assertEquals(2 * ASK_AGAIN_MS, currentTime)
    }

    @Test
    fun `no state is not a switched off radio`() {
        assertEquals(RadioState.UNKNOWN, wifiState(null))
    }

    /** Что увидит экран: состояние и когда оно пришло. */
    private fun TestScope.seen(events: Flow<RadioState>, ask: () -> RadioState): List<Pair<Long, RadioState>> {
        val seen = mutableListOf<Pair<Long, RadioState>>()
        events.settled { ask() }.onEach { seen += currentTime to it }.launchIn(backgroundScope)
        return seen
    }

    @Test
    fun `transition that the system forgot to finish does not last forever`() = runTest {
        var asked = 0
        val seen = seen(flowOf(RadioState.ON, RadioState.TURNING)) {
            if (++asked < 3) RadioState.TURNING else RadioState.OFF
        }
        advanceTimeBy(10 * LONGEST_TURN_MS)
        assertEquals(3 * LONGEST_TURN_MS to RadioState.OFF, seen.last())
        assertEquals("после ответа вопросов больше нет", 3, asked)
    }

    @Test
    fun `usual transition is never asked about`() = runTest {
        val seen = seen(
            flow {
                emit(RadioState.TURNING)
                delay(3_000)
                emit(RadioState.ON)
                awaitCancellation()
            },
        ) { error("Не ожидалось") }
        advanceTimeBy(10 * LONGEST_TURN_MS)
        assertEquals(listOf(0L to RadioState.TURNING, 3_000L to RadioState.ON), seen)
    }

    /** Канал, в котором команда идёт [runsMs], а система отвечает через [answersMs] после неё. */
    private fun repository(runsMs: Long, answersMs: Long): MockConnectivityRepository {
        val radios = MockRadios()
        return MockConnectivityRepository(MockShellBackend(latencyMs = runsMs, onExecuted = { delay(answersMs); radios.onCommand(it) }), radios)
    }

    @Test
    fun `slow command is not cut in the middle`() = runTest {
        val repository = repository(runsMs = 7_000, answersMs = 0)
        assertTrue(repository.setBluetooth(false))
        assertEquals(RadioState.OFF, repository.bluetooth.value)
    }

    @Test
    fun `system that never confirms is a failure in five seconds after the command`() = runTest {
        val radios = MockRadios()
        val repository = MockConnectivityRepository(MockShellBackend(latencyMs = 2_000), radios)
        assertFalse(repository.setBluetooth(false))
        assertEquals(7_000, currentTime)
    }

    /** Система, которая [turnsMs] переключает радио, и чем это кончилось. */
    private fun TestScope.slowRadio(turnsMs: Long, ends: RadioState): ShellConnectivityRepository {
        val radio = MutableStateFlow(RadioState.OFF)
        val shell = MockShellBackend(latencyMs = 1_000, onExecuted = {
            backgroundScope.launch {
                radio.value = RadioState.TURNING
                delay(turnsMs)
                radio.value = ends
            }
        })
        return object : ShellConnectivityRepository(shell) {
            override val wifi = radio
            override val bluetooth = radio
        }
    }

    @Test
    fun `radio that is still turning is not called a failure`() = runTest {
        assertTrue(slowRadio(turnsMs = 15_000, ends = RadioState.ON).setBluetooth(true))
        assertEquals(16_000, currentTime)
    }

    @Test
    fun `radio that gave up or got stuck is a failure`() = runTest {
        assertFalse(slowRadio(turnsMs = 9_000, ends = RadioState.OFF).setBluetooth(true))
        assertEquals("сразу, как система сдалась", 10_000, currentTime)
        assertFalse(slowRadio(turnsMs = 600_000, ends = RadioState.ON).setBluetooth(true))
        assertEquals(10_000L + 26_000, currentTime)
    }
}
