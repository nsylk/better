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
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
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
        override val wifi = MutableStateFlow(WifiLink(isOn = true, network = 1))
        override val hasWifi get() = wifi.value.network != null
        override val isEnabled get() = enabled
        override fun setEnabled(enabled: Boolean): Boolean {
            switches += enabled
            this.enabled = enabled && !revertsItself
            return true
        }

        /** Приметы текущей сети. */
        var marks = listOf("ap home", "net 192.168.1")
        override fun networkMarks() = if (hasWifi) marks else emptyList()

        override fun knownPort(): Int? = tlsPort().takeIf { enabled }
        override suspend fun discoverPort(timeoutMs: Long): Int? = null
        override suspend fun isListening(port: Int): Boolean =
            runCatching { Socket().use { it.connect(InetSocketAddress("127.0.0.1", port), 200) } }.isSuccess
    }

    private fun test(block: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(30_000, block) }

    /** @param home в домашней сети владелец уже поставил «Всегда разрешать» */
    private fun recovery(system: FakeSystem, port: Int = LocalAdbBackend.DEFAULT_PORT, home: Boolean = true) =
        AdbPortRecovery(system, networks.also { if (home) it.add(listOf("ap home")) }, RecoveryGuard(cutMark), port)

    private val cutMark by lazy { File(folder.root, "adb/recovering") }

    private var boot = 1
    private val networks by lazy { AllowedNetworks(File(folder.root, "adb/networks"), { boot }, outlivesByDefault = false) }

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
            recovery = recovery(system, port),
            port = port,
            retryDelaysMs = emptyList(),
            wifiSettleMs = 0,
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
        val recovery = recovery(FakeSystem { wireless.port }, freePort())
        assertEquals(AdbPortRecovery.Result.FAILED, recovery.restore(keys, scope, mayAsk = true))
        assertTrue(wireless.commands.isEmpty())
    }

    @Test
    fun `reverted switch means the owner has to confirm`() = test {
        val system = FakeSystem { null }.apply { revertsItself = true }
        assertEquals(AdbPortRecovery.Result.NEEDS_CONFIRMATION, recovery(system).restore(keys, scope, mayAsk = true))
    }

    @Test
    fun `nothing is switched without wifi or permission`() = test {
        listOf<FakeSystem.() -> Unit>(
            { wifi.value = WifiLink(isOn = true, network = null) },
            { missingPermission = "android.permission.WRITE_SECURE_SETTINGS" },
            { isSupported = false },
        ).forEach { breakIt ->
            val system = FakeSystem { 1 }.apply(breakIt)
            assertEquals(AdbPortRecovery.Result.IMPOSSIBLE, recovery(system).restore(keys, scope, mayAsk = true))
            assertTrue(system.switches.isEmpty())
        }
    }

    @Test
    fun `wireless debugging enabled by the owner stays enabled`() = test {
        val port = freePort()
        val wireless = FakeAdbd(tlsKeys = listOf(keys)).also(servers::add)
        wireless.onTcpip = { servers += FakeAdbd(secure = false, port = port) }
        val system = FakeSystem { wireless.port }.apply { enabled = true }
        assertEquals(AdbPortRecovery.Result.RESTORED, recovery(system, port).restore(keys, scope, mayAsk = true))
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
            promptWaitMs = 200,
            wifiSettleMs = 0,
            recovery = recovery(system),
        )
        val end = backend.state.first { it is ShellState.Unavailable }
        assertEquals(ShellState.Unavailable(ShellState.UnavailableReason.AUTHORIZATION_DENIED), end)
    }

    private fun backendWith(
        system: FakeSystem,
        port: Int,
        retries: List<Long> = listOf(50, 100, 200, 400),
        home: Boolean = true,
        startMs: Long = 60_000,
        settleMs: Long = 0,
    ) = LocalAdbBackend(
        scope = scope,
        renderer = ShellCommandRenderer("dev.better.launcher", "/data/app/base.apk"),
        loadKeys = { keys },
        recovery = recovery(system, port, home),
        port = port,
        retryDelaysMs = retries,
        promptWaitMs = 200,
        awaitStartOver = { delay(startMs) },
        wifiSettleMs = settleMs,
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

    private val closed = ShellState.Unavailable(ShellState.UnavailableReason.PORT_CLOSED)

    /** D43: прошивка закрыла порт, а Wi-Fi нашёл сеть позже, чем запустился лаунчер. */
    @Test
    fun `wifi that came after the start brings the port back`() = test {
        val port = freePort()
        val wireless = FakeAdbd(tlsKeys = listOf(keys)).also(servers::add)
        wireless.onTcpip = { servers += FakeAdbd(secure = false, port = port) }
        val system = FakeSystem { wireless.port }.apply { wifi.value = WifiLink(isOn = false, network = null) }
        // Длинная последняя пауза: если событие сети потеряется, тест не дождётся.
        val backend = backendWith(system, port, retries = listOf(10, 10, 60_000))
        backend.state.first { it == closed }
        delay(300)
        assertEquals(closed, backend.state.value)
        assertTrue(system.switches.isEmpty())

        system.wifi.value = WifiLink(isOn = true, network = 7)
        backend.state.first { it is ShellState.Ready }
        assertEquals(listOf("tcpip:$port"), wireless.commands.toList())
        assertEquals(listOf(true, false), system.switches)
    }

    @Test
    fun `port opened from outside is noticed without a button`() = test {
        val port = freePort()
        val system = FakeSystem { null }.apply { wifi.value = WifiLink(isOn = false, network = null) }
        val backend = backendWith(system, port, retries = listOf(10, 50))
        backend.state.first { it == closed }
        delay(400)
        servers += FakeAdbd(secure = false, port = port)
        backend.state.first { it is ShellState.Ready }
        assertTrue(system.switches.isEmpty())
    }

    @Test
    fun `unanswered prompt is not shown again but a late consent is used`() = test {
        val port = freePort()
        val wireless = FakeAdbd(tlsKeys = listOf(keys)).also(servers::add)
        wireless.onTcpip = { servers += FakeAdbd(secure = false, port = port) }
        val system = FakeSystem { wireless.port }.apply { revertsItself = true }
        val backend = backendWith(system, port, retries = listOf(20, 20))
        val denied = ShellState.Unavailable(ShellState.UnavailableReason.AUTHORIZATION_DENIED)
        backend.state.first { it == denied }
        delay(300)
        assertEquals("запрос один", listOf(true, false), system.switches)
        assertEquals(denied, backend.state.value)

        // Владелец ответил на запрос, который остался на экране: система включила отладку сама.
        system.revertsItself = false
        system.enabled = true
        backend.state.first { it is ShellState.Ready }
        assertFalse("отладку включил запрос лаунчера, он её и выключает", system.enabled)
    }

    /** Экран верит этому признаку, когда решает, показать «подключается» или «закрыто». */
    @Test
    fun `launcher says whether it has anything to try`() = test {
        val port = freePort()
        val system = FakeSystem { null }.apply { wifi.value = WifiLink(isOn = false, network = null) }
        val backend = backendWith(system, port, retries = listOf(100, 100, 100, 60_000))
        assertTrue("первое подключение", backend.isRecovering.value)
        backend.state.first { it == closed }
        assertTrue("adbd мог ещё не подняться", backend.isRecovering.value)
        backend.isRecovering.first { !it }

        system.wifi.value = WifiLink(isOn = true, network = null)
        backend.isRecovering.first { it }
        assertEquals("сети ещё нет, порт закрыт", closed, backend.state.value)
        system.wifi.value = WifiLink(isOn = false, network = null)
        backend.isRecovering.first { !it }

        servers += FakeAdbd(secure = false, port = port)
        assertTrue(backend.reconnect() is ShellState.Ready)
        assertFalse(backend.isRecovering.value)
        servers.last().close()
        backend.state.first { it == ShellState.Unavailable(ShellState.UnavailableReason.CONNECTION_LOST) }
        assertTrue("связь потеряна только что", backend.isRecovering.value)
    }

    @Test
    fun `without the permission there is nothing to try`() = test {
        val system = FakeSystem { null }.apply { missingPermission = "android.permission.WRITE_SECURE_SETTINGS" }
        val backend = backendWith(system, freePort(), retries = listOf(10, 10, 10, 10))
        backend.isRecovering.first { !it }
        assertEquals(closed, backend.state.value)
    }

    @Test
    fun `reconnect waits for the recovery and returns its own result`() = test {
        val port = freePort()
        val wireless = FakeAdbd(tlsKeys = listOf(keys)).also(servers::add)
        wireless.onTcpip = { servers += FakeAdbd(secure = false, port = port) }
        val system = FakeSystem { wireless.port }.apply { missingPermission = "android.permission.WRITE_SECURE_SETTINGS" }
        val backend = backendWith(system, port, retries = listOf(10, 60_000))
        assertEquals(closed, backend.reconnect())
        // Разрешение выдали с компьютера: одного нажатия теперь достаточно.
        system.missingPermission = null
        assertEquals(ShellState.Ready(ShellBackend.LOCAL_ADB), backend.reconnect())
    }

    /** Запрос системы закрыл бы карту, а машина может ехать. */
    @Test
    fun `in an unknown network only the owner brings the prompt up`() = test {
        val port = freePort()
        val wireless = FakeAdbd(tlsKeys = listOf(keys)).also(servers::add)
        wireless.onTcpip = { servers += FakeAdbd(secure = false, port = port) }
        val system = FakeSystem { wireless.port }
        val backend = backendWith(system, port, retries = listOf(10, 10, 10, 20), home = false)
        val unknown = ShellState.Unavailable(ShellState.UnavailableReason.NETWORK_NOT_ALLOWED)
        backend.state.first { it == unknown }
        backend.isRecovering.first { !it }
        system.wifi.value = WifiLink(isOn = true, network = 9)
        delay(300)
        assertEquals(unknown, backend.state.value)
        assertTrue("ничего не переключалось", system.switches.isEmpty())

        assertTrue(backend.reconnect() is ShellState.Ready)
        assertEquals(listOf(true, false), system.switches)
        assertTrue("включилась без вопроса, сеть запомнена", networks.contains(system.marks))
    }

    @Test
    fun `press without wifi does not ask later on the road`() = test {
        val system = FakeSystem { null }.apply {
            wifi.value = WifiLink(isOn = false, network = null)
            revertsItself = true
        }
        val backend = backendWith(system, freePort(), retries = listOf(10, 10, 10, 20), home = false)
        assertEquals(closed, backend.reconnect())
        system.wifi.value = WifiLink(isOn = true, network = 9)
        backend.state.first { it == ShellState.Unavailable(ShellState.UnavailableReason.NETWORK_NOT_ALLOWED) }
        assertTrue(system.switches.isEmpty())
    }

    @Test
    fun `network allowed for good is remembered while the channel works`() = test {
        val port = freePort()
        var isAllowed = false
        servers += FakeAdbd(secure = false, port = port) { line ->
            FakeAdbd.Reply(if ("dumpsys adb" in line && !isAllowed) 1 else 0, "")
        }
        val system = FakeSystem { null }
        val backend = backendWith(system, port, home = false, startMs = 50)
        backend.state.first { it is ShellState.Ready }
        delay(200)
        assertFalse("разрешено один раз", networks.contains(system.marks))
        isAllowed = true
        backend.reconnect()
        while (!networks.contains(system.marks)) delay(10)
    }

    /** При запуске в это время собирается экран, и всё лишнее отнимает у него время. */
    @Test
    fun `networks wait until the start is over while the port is open`() = test {
        val port = freePort()
        val server = FakeAdbd(secure = false, port = port) { FakeAdbd.Reply(0, "") }
        servers += server
        val system = FakeSystem { null }
        val backend = backendWith(system, port, home = false)
        backend.state.first { it is ShellState.Ready }
        delay(200)
        assertTrue(server.commands.none { "dumpsys adb" in it })
        assertFalse(networks.contains(system.marks))
    }

    @Test
    fun `network that asks again is forgotten`() = test {
        val system = FakeSystem { null }.apply { revertsItself = true }
        val recovery = recovery(system)
        assertEquals(AdbPortRecovery.Result.NEEDS_CONFIRMATION, recovery.restore(keys, scope, mayAsk = false))
        assertEquals(AdbPortRecovery.Result.NOT_ALLOWED_HERE, recovery.restore(keys, scope, mayAsk = false))
    }

    /** adbd после обрыва ещё перезапускается: подключаться к нему без паузы рано. */
    @Test
    fun `long known network is not a reason to hurry after a drop`() = noHurryAfterDrop(startMs = 20)

    /** Ответ о Wi-Fi приходит уже во время паузы: это не новая сеть. */
    @Test
    fun `first answer about the network is not a reason to hurry either`() = noHurryAfterDrop(startMs = 250)

    private fun noHurryAfterDrop(startMs: Long) = test {
        val port = freePort()
        val adbd = FakeAdbd(secure = false, port = port).also(servers::add)
        val backend = backendWith(FakeSystem { null }, port, retries = listOf(600, 600, 600), startMs = startMs)
        backend.state.first { it is ShellState.Ready }
        delay(100)
        adbd.dropConnections()
        backend.state.first { it !is ShellState.Ready }
        delay(300)
        assertEquals(ShellState.Unavailable(ShellState.UnavailableReason.CONNECTION_LOST), backend.state.value)
        backend.state.first { it is ShellState.Ready }
    }

    /** D48: галочку «Always allow» система при перезагрузке забывает, а лаунчер раньше ей верил. */
    @Test
    fun `after a reboot the prompt never comes up by itself`() = test {
        val port = freePort()
        val wireless = FakeAdbd(tlsKeys = listOf(keys)).also(servers::add)
        wireless.onTcpip = { servers += FakeAdbd(secure = false, port = port) }
        networks.add(listOf("ap home"))
        boot = 2
        val system = FakeSystem { wireless.port }
        val backend = backendWith(system, port, retries = listOf(10, 10, 10, 20), home = false)
        backend.state.first { it == ShellState.Unavailable(ShellState.UnavailableReason.NETWORK_NOT_ALLOWED) }
        delay(200)
        assertTrue(system.switches.isEmpty())

        // Владелец нажал, а система не спросила: на этой машине разрешение перезагрузку переживает.
        assertTrue(backend.reconnect() is ShellState.Ready)
        boot = 3
        assertTrue(networks.contains(system.marks))
    }

    @Test
    fun `report about a network allowed before a reboot is not believed`() = test {
        val port = freePort()
        servers += FakeAdbd(secure = false, port = port)
        networks.add(listOf("ap home", "net 192.168.1"))
        boot = 2
        val backend = backendWith(FakeSystem { null }, port, home = false)
        backend.state.first { it is ShellState.Ready }
        delay(200)
        assertFalse(networks.contains(listOf("ap home")))
    }

    /** Обрыв Wi-Fi, пока включена отладка, роняет систему Android 12. */
    @Test
    fun `debugging is switched on only over a settled wifi`() = test {
        val port = freePort()
        val wireless = FakeAdbd(tlsKeys = listOf(keys)).also(servers::add)
        wireless.onTcpip = { servers += FakeAdbd(secure = false, port = port) }
        val system = FakeSystem { wireless.port }.apply { wifi.value = WifiLink(isOn = true, network = null) }
        val backend = backendWith(system, port, retries = listOf(10, 10, 10, 60_000), settleMs = 400)
        backend.state.first { it == closed }
        // Сеть мигает: каждая живёт меньше нужного.
        for (network in 2L..5L) {
            system.wifi.value = WifiLink(isOn = true, network = network)
            delay(150)
        }
        assertTrue("слишком рано", system.switches.isEmpty())
        backend.state.first { it is ShellState.Ready }
        assertEquals(listOf(true, false), system.switches)
    }

    @Test
    fun `debugging is off before the port opens`() = test {
        val port = freePort()
        val wireless = FakeAdbd(tlsKeys = listOf(keys)).also(servers::add)
        val system = FakeSystem { wireless.port }
        // Порт так и не открылся: отладка всё равно выключена сразу после просьбы.
        val restoring = scope.async { recovery(system, port).restore(keys, scope, mayAsk = true) }
        while (wireless.commands.isEmpty()) delay(10)
        delay(300)
        assertFalse(restoring.isCompleted)
        assertEquals(listOf(true, false), system.switches)
        assertEquals(AdbPortRecovery.Result.FAILED, restoring.await())
        assertEquals("второй раз не переключается", listOf(true, false), system.switches)
    }

    @Test
    fun `recovery cut by a crash is not repeated without the owner`() = test {
        val port = freePort()
        val wireless = FakeAdbd(tlsKeys = listOf(keys)).also(servers::add)
        wireless.onTcpip = { servers += FakeAdbd(secure = false, port = port) }
        RecoveryGuard(cutMark).begin()
        val system = FakeSystem { wireless.port }
        val backend = backendWith(system, port, retries = listOf(10, 10, 10, 20))
        backend.state.first { it == ShellState.Unavailable(ShellState.UnavailableReason.NETWORK_NOT_ALLOWED) }
        assertTrue("сеть знакомая, но прошлый раз кончился падением", system.switches.isEmpty())

        assertTrue(backend.reconnect() is ShellState.Ready)
        assertFalse("удачный возврат сбросил счёт", RecoveryGuard(cutMark).wasCut)
    }
}
