package dev.better.core.data

import dev.better.core.data.media.ServicePermits
import dev.better.core.shell.ShellCommand
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.currentTime
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ServicePermitsTest {

    private val asked = mutableListOf<ShellCommand>()

    @Test
    fun `valid permission is not asked for twice`() = runTest {
        var now = 0L
        val permits = ServicePermits({ asked += it; true }, { now })
        permits.allow("a.b")
        now = 30_000
        permits.allow("a.b")
        permits.allow("c.d")
        assertEquals(listOf("a.b", "c.d").map(ShellCommand::AllowBackgroundService), asked)
        now = 50_000
        permits.allow("a.b")
        assertEquals(3, asked.size)
    }

    @Test
    fun `request on its way is waited for, not repeated`() = runTest {
        val permits = ServicePermits({ delay(2_000); asked += it; true }, { currentTime })
        val ahead = launch { permits.allow("a.b") }
        delay(500)
        permits.allow("a.b")
        assertEquals(2_000, currentTime)
        assertEquals(1, asked.size)
        ahead.join()
    }

    @Test
    fun `silent channel does not hold the music`() = runTest {
        val permits = ServicePermits({ delay(60_000); true }, { currentTime })
        permits.allow("a.b")
        assertEquals(ServicePermits.WAIT_MS, currentTime)
    }

    @Test
    fun `refused permission is asked for again`() = runTest {
        val permits = ServicePermits({ asked += it; asked.size > 1 }, { 0 })
        repeat(3) { permits.allow("a.b") }
        assertEquals(2, asked.size)
    }
}
