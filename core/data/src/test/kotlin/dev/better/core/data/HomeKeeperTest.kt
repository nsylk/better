package dev.better.core.data

import dev.better.core.data.access.HomeKeeper
import dev.better.core.data.access.HomeState
import dev.better.core.data.access.HomeStatus
import dev.better.core.data.access.state
import dev.better.core.shell.ShellBackend
import dev.better.core.shell.ShellState
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceTimeBy
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HomeKeeperTest {

    private val shell = MutableStateFlow<ShellState>(ShellState.Connecting)
    private val ready = ShellState.Ready(ShellBackend.LOCAL_ADB)
    private val status = object : HomeStatus {
        override var isAssigned = true
        override var isBound = false
    }
    private var isLooping = false
    private var assigned = 0

    private fun TestScope.start() {
        val keeper = HomeKeeper(shell, status, { isLooping }) {
            assigned++
            status.isBound = true
        }
        backgroundScope.launch { keeper.run() }
        runCurrent()
    }

    @Test
    fun `binding removed by the system comes back with the channel`() = runTest {
        start()
        assertEquals(0, assigned)
        shell.value = ready
        runCurrent()
        assertEquals(1, assigned)
    }

    @Test
    fun `home chosen by the owner is respected`() = runTest {
        status.isAssigned = false
        shell.value = ready
        start()
        assertEquals(0, assigned)
    }

    @Test
    fun `working binding is not touched`() = runTest {
        status.isBound = true
        shell.value = ready
        start()
        assertEquals(0, assigned)
    }

    @Test
    fun `launcher that keeps crashing waits until it is stable`() = runTest {
        isLooping = true
        shell.value = ready
        start()
        advanceTimeBy(10 * HomeKeeper.LOOP_CHECK_MS)
        assertEquals(0, assigned)
        isLooping = false
        advanceTimeBy(HomeKeeper.LOOP_CHECK_MS + 1)
        assertEquals(1, assigned)
    }

    @Test
    fun `role without the button is told apart from another home`() {
        assertEquals(HomeState.YIELDED, status.state)
        status.isBound = true
        assertEquals(HomeState.BETTER, status.state)
        status.isAssigned = false
        assertEquals(HomeState.OTHER, status.state)
    }
}
