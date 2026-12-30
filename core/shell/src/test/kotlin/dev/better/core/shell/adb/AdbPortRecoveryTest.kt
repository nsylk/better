package dev.better.core.shell.adb

import dev.better.core.shell.ShellBackend
import dev.better.core.shell.ShellCommandRenderer
import dev.better.core.shell.ShellState
import java.io.File
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** Перезагрузка ГУ на прошивке, которая закрывает порт: TLS настоящий, вместо adbd — [FakeAdbd]. */
class AdbPortRecoveryTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private val servers = mutableListOf<FakeAdbd>()

    @After
    fun tearDown() {
        scope.cancel()
        servers.forEach { it.close() }
    }

    private fun key(name: String) = AdbKeys.loadOrCreate(File(folder.root, name))

    private val keys by lazy { key("own") }

    private class FakeSystem(private val tlsPort: () -> Int?) : WirelessDebugging {
        val switches = mutableListOf<Boolean>()
        var enabled = false
        var revertsItself = false
        override var isSupported = true
        override var missingPermission: String? = null
        override var hasWifi = true
        override val isEnabled get() = enabled
        override fun setEnabled(enabled: Boolean): Boolean {
            switches += enabled
            this.enabled = enabled && !revertsItself
            return true
        }

        override fun knownPort(): Int? = tlsPort().takeIf { enabled }
        override suspend fun discoverPort(timeoutMs: Long): Int? = null
        override suspend fun isListening(port: Int): Boolean =
            runCatching { Socket().use { it.connect(InetSocketAddress("127.0.0.1", port), 200) } }.isSuccess
    }

    private fun test(block: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(30_000, block) }

    private fun freePort() = ServerSocket(0).use { it.localPort }

    @Test
    fun `closed port comes back after a reboot`() = test {
        val port = freePort()
        val wireless = FakeAdbd(tlsKeys = listOf(keys)).also(servers::add)
        // adbd открывает обычный порт только после просьбы.
        wireless.onTcpip = { servers += FakeAdbd(secure = false, port = port) }
        val system = FakeSystem { wireless.port }
        val backend = LocalAdbBackend(
            scope = scope,
            renderer = ShellCommandRenderer("dev.better.launcher", "/data/app/base.apk"),
            loadKeys = { keys },
            recovery = AdbPortRecovery(system, port),
            port = port,
            retryDelaysMs = emptyList(),
        )
        assertEquals(ShellState.Ready(ShellBackend.LOCAL_ADB), backend.state.first { it != ShellState.Connecting })
        assertEquals(listOf("tcpip:$port"), wireless.commands.toList())
        // Беспроводная отладка возвращена в прежнее состояние.
        assertEquals(listOf(true, false), system.switches)
        assertFalse(system.enabled)
    }

    @Test
    fun `unknown key is refused by the wireless port`() = test {
        val wireless = FakeAdbd(tlsKeys = listOf(key("other"))).also(servers::add)
        val recovery = AdbPortRecovery(FakeSystem { wireless.port }, freePort())
        assertEquals(AdbPortRecovery.Result.FAILED, recovery.restore(keys, scope))
        assertTrue(wireless.commands.isEmpty())
    }

    @Test
    fun `reverted switch means the owner has to confirm`() = test {
        val system = FakeSystem { null }.apply { revertsItself = true }
        assertEquals(AdbPortRecovery.Result.NEEDS_CONFIRMATION, AdbPortRecovery(system).restore(keys, scope))
    }

    @Test
    fun `nothing is switched without wifi or permission`() = test {
        listOf<FakeSystem.() -> Unit>(
            { hasWifi = false },
            { missingPermission = "android.permission.WRITE_SECURE_SETTINGS" },
            { isSupported = false },
        ).forEach { breakIt ->
            val system = FakeSystem { 1 }.apply(breakIt)
            assertEquals(AdbPortRecovery.Result.IMPOSSIBLE, AdbPortRecovery(system).restore(keys, scope))
            assertTrue(system.switches.isEmpty())
        }
    }

    @Test
    fun `wireless debugging enabled by the owner stays enabled`() = test {
        val port = freePort()
        val wireless = FakeAdbd(tlsKeys = listOf(keys)).also(servers::add)
        wireless.onTcpip = { servers += FakeAdbd(secure = false, port = port) }
        val system = FakeSystem { wireless.port }.apply { enabled = true }
        assertEquals(AdbPortRecovery.Result.RESTORED, AdbPortRecovery(system, port).restore(keys, scope))
        assertTrue(system.enabled)
        assertTrue(system.switches.isEmpty())
    }

    @Test
    fun `certificate carries the same key`() {
        val certificate = keys.certificate
        certificate.verify(certificate.publicKey)
        certificate.checkValidity()
        assertEquals("CN=better", certificate.subjectX500Principal.name)
    }

    @Test
    fun `refused prompt ends as a refusal`() = test {
        val system = FakeSystem { null }.apply { revertsItself = true }
        val backend = LocalAdbBackend(
            scope = scope,
            renderer = ShellCommandRenderer("dev.better.launcher", "/data/app/base.apk"),
            loadKeys = { keys },
            port = freePort(),
            retryDelaysMs = listOf(20, 20),
            recovery = AdbPortRecovery(system),
        )
        val end = backend.state.first { it is ShellState.Unavailable }
        assertEquals(ShellState.Unavailable(ShellState.UnavailableReason.AUTHORIZATION_DENIED), end)
    }

    private fun backendWith(system: FakeSystem, port: Int) = LocalAdbBackend(
        scope = scope,
        renderer = ShellCommandRenderer("dev.better.launcher", "/data/app/base.apk"),
        loadKeys = { keys },
        recovery = AdbPortRecovery(system, port),
        port = port,
        retryDelaysMs = listOf(50, 100, 200, 400),
    )

    @Test
    fun `short drop does not touch wireless debugging`() = test {
        val port = freePort()
        val first = FakeAdbd(secure = false, port = port)
        val system = FakeSystem { null }.apply { revertsItself = true }
        val backend = backendWith(system, port)
        backend.state.first { it is ShellState.Ready }

        first.close()
        backend.state.first { it !is ShellState.Ready }
        delay(100)
        servers += FakeAdbd(secure = false, port = port)
        backend.state.first { it is ShellState.Ready }
        assertTrue(system.switches.isEmpty())
    }

    @Test
    fun `port that stays closed is restored after the quick retries`() = test {
        val port = freePort()
        val first = FakeAdbd(secure = false, port = port)
        val wireless = FakeAdbd(tlsKeys = listOf(keys)).also(servers::add)
        wireless.onTcpip = { servers += FakeAdbd(secure = false, port = port) }
        val system = FakeSystem { wireless.port }
        val backend = backendWith(system, port)
        backend.state.first { it is ShellState.Ready }

        first.close()
        backend.state.first { it !is ShellState.Ready }
        backend.state.first { it is ShellState.Ready }
        assertEquals(listOf("tcpip:$port"), wireless.commands.toList())
    }
}
