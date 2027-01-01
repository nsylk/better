package dev.better.core.pip

import dev.better.core.pip.helper.HelperLink
import dev.better.core.pip.helper.HelperWire
import dev.better.core.pip.helper.HelperWire.Message
import dev.better.core.pip.helper.HelperWire.Request
import dev.better.core.pip.helper.HelperWire.Status
import dev.better.core.pip.helper.SlotHelper
import dev.better.core.pip.input.TouchFrame
import dev.better.core.pip.input.TouchPointer
import dev.better.core.shell.ShellBackend
import dev.better.core.shell.ShellCommand
import dev.better.core.shell.ShellCommandExecutor
import dev.better.core.shell.ShellResult
import dev.better.core.shell.ShellState
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.net.Socket
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit
import kotlin.concurrent.thread

/** Настоящие сокеты. Вместо помощника — поток, который говорит на том же языке. */
class HelperLinkTest {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    @After
    fun tearDown() = scope.cancel()

    private class HelperShell(private val onStart: (List<String>) -> Unit) : ShellCommandExecutor {
        val starts = mutableListOf<ShellCommand.StartHelper>()
        override val state = MutableStateFlow<ShellState>(ShellState.Ready(ShellBackend.LOCAL_ADB))
        override suspend fun reconnect() = state.value
        override suspend fun exec(command: ShellCommand): ShellResult {
            command as ShellCommand.StartHelper
            starts += command
            thread(isDaemon = true) { onStart(command.args) }
            return ShellResult.Success()
        }
    }

    private class FakeHelper {
        val received = LinkedBlockingQueue<Request>()
        val hosts = LinkedBlockingQueue<String>()
        @Volatile
        lateinit var socket: Socket
        lateinit var out: DataOutputStream

        fun serve(args: List<String>) {
            socket = Socket("127.0.0.1", args[0].toInt())
            val input = DataInputStream(socket.getInputStream())
            out = DataOutputStream(socket.getOutputStream())
            out.writeUTF(args[1])
            check(input.readUTF() == args[2]) { "Лаунчер не подтвердил себя" }
            runCatching {
                while (true) {
                    val request = HelperWire.readRequest(input)
                    // Приходит отдельно от остальных запросов, порядок между ними не задан.
                    if (request is Request.WatchHost) hosts += request.packageName else received += request
                    if (request is Request.HasTask) HelperWire.write(out, Message.Reply(request.id, Status.OK))
                }
            }
        }
    }

    private fun test(block: suspend CoroutineScope.() -> Unit) = runBlocking { withTimeout(10_000, block) }

    private suspend fun HelperLink.ping() = request { Request.HasTask(it, 5, "com.maps") }

    @Test
    fun `helper is started once and answers`() = test {
        val helper = FakeHelper()
        val shell = HelperShell(helper::serve)
        val link = HelperLink(scope, shell, HOST)
        val replies = List(5) { async { link.ping() } }.map { it.await() }
        assertEquals(List(5) { Status.OK }, replies)
        assertEquals(1, shell.starts.size)
        assertEquals(SlotHelper::class.java.name, shell.starts.single().mainClass)
    }

    @Test
    fun `stranger on the port is ignored`() = test {
        val helper = FakeHelper()
        val shell = HelperShell { args ->
            Socket("127.0.0.1", args[0].toInt()).use { stranger ->
                DataOutputStream(stranger.getOutputStream()).writeUTF("0".repeat(32))
                // Чужой не получает ключ лаунчера: соединение закрывается без ответа.
                assertEquals(-1, stranger.getInputStream().read())
            }
            helper.serve(args)
        }
        assertEquals(Status.OK, HelperLink(scope, shell, HOST).ping())
    }

    @Test
    fun `touches keep order and events arrive`() = test {
        val helper = FakeHelper()
        val link = HelperLink(scope, HelperShell(helper::serve), HOST)
        link.ping()
        helper.received.clear()

        val frames = listOf(0, 1).map { TouchFrame(5, it, 0, listOf(TouchPointer(0, 10.5f, 20f))) }
        frames.forEach(link::touch)
        assertEquals(frames.map { Request.Touch(it) }, List(2) { helper.received.poll(2, TimeUnit.SECONDS) })

        val gone = async(start = CoroutineStart.UNDISPATCHED) { link.taskGone.first() }
        HelperWire.write(helper.out, Message.TaskGone(5, "com.maps"))
        assertEquals(Message.TaskGone(5, "com.maps"), gone.await())

        link.watchDrawn(5)
        assertEquals(Request.WatchDrawn(5), helper.received.poll(2, TimeUnit.SECONDS))
        val drawn = async(start = CoroutineStart.UNDISPATCHED) { link.drawn.first() }
        HelperWire.write(helper.out, Message.Drawn(5, isDrawn = true))
        assertEquals(Message.Drawn(5, isDrawn = true), drawn.await())
        val unknown = async(start = CoroutineStart.UNDISPATCHED) { link.drawn.first() }
        HelperWire.write(helper.out, Message.Drawn(5, isDrawn = null))
        assertEquals(Message.Drawn(5, isDrawn = null), unknown.await())
    }

    @Test
    fun `lost helper is reported and restarted on demand`() = test {
        val helpers = LinkedBlockingQueue<FakeHelper>()
        val shell = HelperShell { args -> FakeHelper().also(helpers::add).serve(args) }
        val link = HelperLink(scope, shell, HOST)
        link.ping()

        val lost = async(start = CoroutineStart.UNDISPATCHED) { link.disconnected.first() }
        helpers.poll()!!.socket.close()
        lost.await()

        assertEquals(Status.OK, link.ping())
        assertEquals(2, shell.starts.size)
        // Ключи одноразовые.
        assertTrue(shell.starts[0].args.drop(1).none { it in shell.starts[1].args })
    }

    @Test
    fun `refused shell command means no helper`() = test {
        val shell = object : ShellCommandExecutor {
            override val state = MutableStateFlow<ShellState>(ShellState.Connecting)
            override suspend fun reconnect() = state.value
            override suspend fun exec(command: ShellCommand) = ShellResult.Unavailable(state.value)
        }
        assertNull(HelperLink(scope, shell, HOST).ping())
    }

    @Test
    fun `every message survives the wire`() {
        val touch = TouchFrame(7, 5, 1, listOf(TouchPointer(0, 1.5f, 2f), TouchPointer(3, 900.25f, 0f)))
        val requests = listOf(
            Request.WatchHost(HOST),
            Request.Launch(1, 5, "com.maps", "com.maps.Main\$Alias"),
            Request.HasTask(2, 5, "com.maps"),
            Request.Close(3, 6, "com.maps"),
            Request.MoveToMain(Int.MAX_VALUE, 5, "com.maps"),
            Request.Key(5, 4),
            Request.Touch(touch),
        )
        val bytes = ByteArrayOutputStream()
        requests.forEach { HelperWire.write(DataOutputStream(bytes), it) }
        val input = DataInputStream(ByteArrayInputStream(bytes.toByteArray()))
        assertEquals(requests, List(requests.size) { HelperWire.readRequest(input) })

        val messages = Status.entries.map { Message.Reply(9, it) } + Message.TaskGone(5, "com.maps") +
            Message.HostCovered(true) + Message.HostCovered(false)
        bytes.reset()
        messages.forEach { HelperWire.write(DataOutputStream(bytes), it) }
        val back = DataInputStream(ByteArrayInputStream(bytes.toByteArray()))
        assertEquals(messages, List(messages.size) { HelperWire.readMessage(back) })
    }

    @Test
    fun `every helper learns whose launcher it serves`() = test {
        val helpers = LinkedBlockingQueue<FakeHelper>()
        val link = HelperLink(scope, HelperShell { args -> FakeHelper().also(helpers::add).serve(args) }, HOST)
        link.ping()
        val first = helpers.poll()!!
        assertEquals(HOST, first.hosts.poll(2, TimeUnit.SECONDS))

        val covered = async(start = CoroutineStart.UNDISPATCHED) { link.hostCovered.first() }
        HelperWire.write(first.out, Message.HostCovered(true))
        assertTrue(covered.await())

        val lost = async(start = CoroutineStart.UNDISPATCHED) { link.disconnected.first() }
        first.socket.close()
        lost.await()
        link.ping()
        assertEquals(HOST, helpers.poll()!!.hosts.poll(2, TimeUnit.SECONDS))
    }

    private companion object {
        const val HOST = "dev.better.launcher"
    }

    @Test
    fun `channel lost during the start is not waited out`() = test {
        // Помощник запущен, но до подключения не дошёл: канал оборвался.
        val shell = HelperShell { }
        val link = HelperLink(scope, shell, HOST)
        val reply = async { link.ping() }
        while (shell.starts.isEmpty()) delay(10)
        shell.state.value = ShellState.Connecting
        assertNull(withTimeout(3_000) { reply.await() })
    }
}
