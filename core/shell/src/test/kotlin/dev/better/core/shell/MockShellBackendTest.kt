package dev.better.core.shell

import dev.better.core.shell.mock.MockShellBackend
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class MockShellBackendTest {

    @Test
    fun `executed command is recorded and reported`() = runTest {
        val seen = mutableListOf<ShellCommand>()
        val shell = MockShellBackend(onExecuted = { seen += it })

        assertTrue(shell.exec(ShellCommand.SetWifi(false)).isSuccess)

        assertEquals(listOf<ShellCommand>(ShellCommand.SetWifi(false)), seen)
        assertEquals(seen, shell.history.value)
    }

    @Test
    fun `unavailable channel does not execute anything`() = runTest {
        val shell = MockShellBackend()
        val closed = ShellState.Unavailable(ShellState.UnavailableReason.PORT_CLOSED)
        shell.setState(closed)

        assertEquals(ShellResult.Unavailable(closed), shell.exec(ShellCommand.ToggleNativeSplit))
        assertTrue(shell.history.value.isEmpty())

        shell.reconnect()
        assertEquals(ShellState.Ready(ShellBackend.MOCK), shell.state.value)
    }
}
