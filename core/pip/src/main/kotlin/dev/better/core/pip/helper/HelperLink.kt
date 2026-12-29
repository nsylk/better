package dev.better.core.pip.helper

import android.util.Log
import dev.better.core.pip.helper.HelperWire.Message
import dev.better.core.pip.helper.HelperWire.Request
import dev.better.core.pip.helper.HelperWire.Status
import dev.better.core.pip.input.TouchFrame
import dev.better.core.pip.input.TouchQueue
import dev.better.core.shell.ShellCommand
import dev.better.core.shell.ShellCommandExecutor
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.BufferedInputStream
import java.io.Closeable
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** Канал к [SlotHelper]. Интерфейс нужен, чтобы проверять движок без сокетов. */
internal interface SlotHelperClient {
    val taskGone: Flow<Message.TaskGone>

    /** Помощник завершился или соединение оборвалось. */
    val disconnected: Flow<Unit>

    /** `null`, если помощника нет и запустить его не удалось. */
    suspend fun request(build: (id: Int) -> Request): Status?

    /** Клавиша без ответа. Если помощника нет, теряется. */
    fun key(displayId: Int, keyCode: Int)

    fun touch(frame: TouchFrame)
}

/**
 * Запускает помощника и принимает его подключение.
 *
 * Лаунчер открывает случайный порт на loopback на время запуска, пускает только того,
 * кто предъявил одноразовый ключ, и сразу закрывает порт.
 */
internal class HelperLink(
    private val scope: CoroutineScope,
    private val shell: ShellCommandExecutor,
) : SlotHelperClient {

    private val _taskGone = MutableSharedFlow<Message.TaskGone>(extraBufferCapacity = 16)
    override val taskGone: Flow<Message.TaskGone> = _taskGone.asSharedFlow()

    private val _disconnected = MutableSharedFlow<Unit>(extraBufferCapacity = 4)
    override val disconnected: Flow<Unit> = _disconnected.asSharedFlow()

    private val starting = Mutex()

    @Volatile
    private var session: Session? = null

    override suspend fun request(build: (id: Int) -> Request): Status? {
        val active = connected() ?: return null
        return active.request(build)
    }

    override fun key(displayId: Int, keyCode: Int) {
        val active = session ?: return
        scope.launch(Dispatchers.IO) { active.write(Request.Key(displayId, keyCode)) }
    }

    override fun touch(frame: TouchFrame) {
        session?.touches?.offer(frame)
    }

    private suspend fun connected(): Session? = live() ?: starting.withLock {
        live() ?: start().also { session = it }
    }

    private fun live(): Session? = session?.takeUnless { it.isClosed }

    private suspend fun start(): Session? = coroutineScope {
        val helperKey = newKey()
        val launcherKey = newKey()
        ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { server ->
            val accepted = async(Dispatchers.IO) { accept(server, helperKey, launcherKey) }
            val command = ShellCommand.StartHelper(
                mainClass = SlotHelper::class.java.name,
                args = listOf(server.localPort.toString(), helperKey, launcherKey),
            )
            if (!shell.exec(command).isSuccess) {
                server.close()
                accepted.cancel()
                return@coroutineScope null
            }
            accepted.await()?.let(::Session)
        }
    }

    private suspend fun accept(server: ServerSocket, helperKey: String, launcherKey: String): Socket? {
        val deadline = System.nanoTime() + START_TIMEOUT_MS * 1_000_000
        while (true) {
            val left = (deadline - System.nanoTime()) / 1_000_000
            if (left <= 0) return null
            val socket = try {
                runInterruptible {
                    server.soTimeout = left.toInt().coerceAtLeast(1)
                    server.accept()
                }
            } catch (_: SocketTimeoutException) {
                Log.w(TAG, "Помощник не подключился за $START_TIMEOUT_MS мс")
                return null
            } catch (_: IOException) {
                return null
            }
            if (runCatching { greet(socket, helperKey, launcherKey) }.getOrDefault(false)) return socket
            // На порт пришёл кто-то другой. Ждём настоящего помощника дальше.
            runCatching { socket.close() }
        }
    }

    private fun greet(socket: Socket, helperKey: String, launcherKey: String): Boolean {
        socket.tcpNoDelay = true
        socket.soTimeout = GREETING_TIMEOUT_MS
        val presented = DataInputStream(socket.getInputStream()).readUTF()
        if (!MessageDigest.isEqual(presented.toByteArray(), helperKey.toByteArray())) return false
        DataOutputStream(socket.getOutputStream()).apply { writeUTF(launcherKey) }.flush()
        socket.soTimeout = 0
        return true
    }

    private fun newKey(): String {
        val bytes = ByteArray(HelperWire.KEY_LENGTH / 2).also(SecureRandom()::nextBytes)
        return bytes.joinToString("") { "%02x".format(it) }
    }

    private inner class Session(private val socket: Socket) : Closeable {
        private val output = DataOutputStream(socket.getOutputStream().buffered())
        private val waiting = ConcurrentHashMap<Int, CompletableDeferred<Status?>>()
        private val nextId = AtomicInteger(1)
        private val closing = AtomicBoolean()
        val touches = TouchQueue()
        val isClosed: Boolean get() = closing.get()

        init {
            scope.launch(Dispatchers.IO) { readMessages() }
            // Отдельный поток: касания не ждут ни корутин, ни диспетчера.
            Thread({ sendTouches() }, "better-touch").apply { isDaemon = true }.start()
        }

        suspend fun request(build: (Int) -> Request): Status? {
            val id = nextId.getAndIncrement()
            val reply = CompletableDeferred<Status?>()
            waiting[id] = reply
            try {
                if (isClosed) return null
                runInterruptible(Dispatchers.IO) { write(build(id)) }
                return withTimeoutOrNull(REPLY_TIMEOUT_MS) { reply.await() }
            } finally {
                waiting.remove(id)
            }
        }

        fun write(request: Request) {
            try {
                synchronized(output) { HelperWire.write(output, request) }
            } catch (_: IOException) {
                close()
            }
        }

        private fun sendTouches() {
            while (true) write(Request.Touch(touches.take() ?: return))
        }

        private fun readMessages() {
            try {
                val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
                while (true) when (val message = HelperWire.readMessage(input)) {
                    is Message.Reply -> waiting.remove(message.id)?.complete(message.status)
                    is Message.TaskGone -> _taskGone.tryEmit(message)
                }
            } catch (_: IOException) {
                // Помощник завершился: это нормальный конец, а не ошибка разбора.
            } finally {
                close()
            }
        }

        override fun close() {
            if (!closing.compareAndSet(false, true)) return
            if (session === this) session = null
            runCatching { socket.close() }
            touches.close()
            waiting.values.forEach { it.complete(null) }
            _disconnected.tryEmit(Unit)
        }
    }

    private companion object {
        const val TAG = "BetterSlots"

        /** Запас на холодный старт ГУ. Помощник подключается сам, поэтому обычный запуск этого не ждёт. */
        const val START_TIMEOUT_MS = 20_000L
        const val GREETING_TIMEOUT_MS = 1_000
        const val REPLY_TIMEOUT_MS = 20_000L
    }
}
