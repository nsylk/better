package dev.better.core.shell.adb

import dev.better.core.shell.ShellBackend
import dev.better.core.shell.ShellCommand
import dev.better.core.shell.ShellCommandRenderer
import dev.better.core.shell.ShellResult
import dev.better.core.shell.ShellState
import dev.better.core.shell.ShellState.UnavailableReason
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.net.ServerSocket

/** Настоящие сокеты и потоки, но вместо adbd — [FakeAdbd]. */
class LocalAdbBackendTest {

    @get:Rule
    val folder = TemporaryFolder()

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var adbd: FakeAdbd? = null

    @After
    fun tearDown() {
        scope.cancel()
        adbd?.close()
    }

    private val keys by lazy { AdbKeys.loadOrCreate(File(folder.root, "adb/key")) }

    private fun backend(server: FakeAdbd, retries: List<Long> = listOf(20, 20, 20)): LocalAdbBackend {
        adbd = server
        return backend(server.port, retries)
    }

    private fun backend(port: Int, retries: List<Long>) = LocalAdbBackend(
        scope = scope,
        renderer = ShellCommandRenderer("dev.better.launcher", "/data/app/base.apk"),
        loadKeys = { keys },
        port = port,
        retryDelaysMs = retries,
    )

    private fun test(block: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(10_000, block) }

    private suspend fun LocalAdbBackend.awaitReady() = state.first { it is ShellState.Ready }

    private val ready = ShellState.Ready(ShellBackend.LOCAL_ADB)

    @Test
    fun `new key is confirmed once and then trusted`() = test {
        val server = FakeAdbd()
        val first = backend(server)
        assertEquals(ready, first.awaitReady())
        assertEquals(listOf(keys.publicKeyLine()), server.trustedKeys.toList())

        // Второе подключение проходит по подписи, без нового запроса на экране.
        first.reconnect()
        assertEquals(ready, first.state.value)
        assertEquals(1, server.trustedKeys.size)
    }

    @Test
    fun `denied key stops without retries`() = test {
        val server = FakeAdbd(acceptNewKeys = false)
        val backend = backend(server)
        val denied = ShellState.Unavailable(UnavailableReason.AUTHORIZATION_DENIED)
        assertEquals(denied, backend.state.first { it is ShellState.Unavailable })
        delay(200)
        assertEquals(denied, backend.state.value)
        assertEquals(ShellResult.Unavailable(denied), backend.exec(ShellCommand.ToggleNativeSplit))
    }

    @Test
    fun `output is assembled from small packets`() = test {
        val long = "строка вывода ".repeat(400)
        val backend = backend(FakeAdbd(secure = false) { FakeAdbd.Reply(0, long) })
        backend.awaitReady()
        assertEquals(ShellResult.Success(long.trim()), backend.exec(ShellCommand.ToggleNativeSplit))
    }

    @Test
    fun `fallback command runs when the main one fails`() = test {
        val server = FakeAdbd(secure = false) { line ->
            if (line.startsWith("svc")) FakeAdbd.Reply(127, "svc: not found") else FakeAdbd.Reply(0, "")
        }
        val backend = backend(server)
        backend.awaitReady()
        assertTrue(backend.exec(ShellCommand.SetWifi(true)).isSuccess)
        assertEquals(listOf("svc wifi enable", "cmd wifi set-wifi-enabled enabled"), server.commands.toList())
    }

    @Test
    fun `error text with zero exit code is a failure`() = test {
        val text = "Error: Activity not started, unable to resolve Intent"
        val backend = backend(FakeAdbd(secure = false) { FakeAdbd.Reply(0, text) })
        backend.awaitReady()
        assertEquals(ShellResult.Failure(0, text), backend.exec(ShellCommand.ToggleNativeSplit))
    }

    @Test
    fun `helper keeps running next to other commands`() = test {
        val server = FakeAdbd(secure = false) { line ->
            if ("app_process" in line) FakeAdbd.Reply(null, "", hang = true) else FakeAdbd.Reply(0, "ok")
        }
        val backend = backend(server)
        backend.awaitReady()
        assertTrue(backend.exec(ShellCommand.StartHelper("dev.better.core.pip.helper.SlotHelper")).isSuccess)
        val results = List(8) { async { backend.exec(ShellCommand.SendKey(2, 4)) } }.map { it.await() }
        assertTrue(results.all { it == ShellResult.Success("ok") })
        assertTrue(server.closedStreams.isEmpty())
    }

    @Test
    fun `dropped connection is restored`() = test {
        val server = FakeAdbd()
        val backend = backend(server)
        backend.awaitReady()
        server.dropConnections()
        backend.state.first { it is ShellState.Unavailable }
        assertEquals(ready, backend.awaitReady())
        assertTrue(backend.exec(ShellCommand.ToggleNativeSplit).isSuccess)
    }

    @Test
    fun `closed port is reported and picked up by reconnect`() = test {
        val port = ServerSocket(0).use { it.localPort }
        val backend = backend(port, retries = emptyList())
        assertEquals(
            ShellState.Unavailable(UnavailableReason.PORT_CLOSED),
            backend.state.first { it is ShellState.Unavailable },
        )
        backend.reconnect()
        assertEquals(ShellState.Unavailable(UnavailableReason.PORT_CLOSED), backend.state.value)
    }

    /** Так выглядел сбой на Android 11: ошибка ключа роняла весь лаунчер. */
    @Test
    fun `unexpected failure is reported and does not crash the launcher`() = test {
        val crashes = mutableListOf<Throwable>()
        val handler = kotlinx.coroutines.CoroutineExceptionHandler { _, error -> crashes += error }
        val backend = LocalAdbBackend(
            scope = CoroutineScope(scope.coroutineContext + handler),
            renderer = ShellCommandRenderer("dev.better.launcher", "/data/app/base.apk"),
            loadKeys = { throw ClassCastException("ключ другого типа") },
            retryDelaysMs = listOf(10),
        )
        assertEquals(
            ShellState.Unavailable(UnavailableReason.CONNECTION_LOST),
            backend.state.first { it is ShellState.Unavailable },
        )
        delay(100)
        assertTrue(crashes.isEmpty())
    }
}
