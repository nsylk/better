package dev.better.core.data

import android.net.wifi.WifiManager
import dev.better.core.data.connectivity.RadioState
import dev.better.core.data.connectivity.SystemConnectivityRepository.Companion.ASK_AGAIN_MS
import dev.better.core.data.connectivity.SystemConnectivityRepository.Companion.trustedAnswer
import dev.better.core.data.connectivity.SystemConnectivityRepository.Companion.wifiState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.async
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test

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
}
