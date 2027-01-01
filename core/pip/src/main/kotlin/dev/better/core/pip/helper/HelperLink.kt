package dev.better.core.pip.helper

import dev.better.core.pip.helper.HelperWire.Message
import dev.better.core.pip.helper.HelperWire.Request
import dev.better.core.pip.helper.HelperWire.Status
import dev.better.core.pip.input.TouchFrame
import dev.better.core.pip.input.TouchQueue
import dev.better.core.shell.ShellCommandExecutor
import dev.better.core.shell.helper.HelperSockets
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.emptyFlow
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
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicBoolean
import java.util.concurrent.atomic.AtomicInteger

/** Канал к [SlotHelper]. Интерфейс нужен, чтобы проверять движок без сокетов. */
internal interface SlotHelperClient {
    val taskGone: Flow<Message.TaskGone>

    /** Лаунчер закрыт другим приложением. */
    val hostCovered: Flow<Boolean>

    /** Нарисовалось ли приложение слота. Приходит после [watchDrawn], только при перемене. */
    val drawn: Flow<Message.Drawn> get() = emptyFlow()

    /** Помощник завершился или соединение оборвалось. */
    val disconnected: Flow<Unit>

    /** `null`, если помощника нет и запустить его не удалось. */
    suspend fun request(build: (id: Int) -> Request): Status?

    /** Клавиша без ответа. Если помощника нет, теряется. */
    fun key(displayId: Int, keyCode: Int)

    fun touch(frame: TouchFrame)

    /** Следить, нарисуется ли приложение на дисплее. Если помощника нет, теряется: слот обойдётся без ответа. */
    fun watchDrawn(displayId: Int) = Unit
}

/** Держит одно соединение с помощником слотов и поднимает его при первой надобности. */
internal class HelperLink(
    private val scope: CoroutineScope,
    private val shell: ShellCommandExecutor,
    private val hostPackage: String,
) : SlotHelperClient {

    private val _taskGone = MutableSharedFlow<Message.TaskGone>(extraBufferCapacity = 16)
    override val taskGone: Flow<Message.TaskGone> = _taskGone.asSharedFlow()

    private val _hostCovered = MutableSharedFlow<Boolean>(extraBufferCapacity = 16)
    override val hostCovered: Flow<Boolean> = _hostCovered.asSharedFlow()

    private val _drawn = MutableSharedFlow<Message.Drawn>(extraBufferCapacity = 16)
    override val drawn: Flow<Message.Drawn> = _drawn.asSharedFlow()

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

    override fun watchDrawn(displayId: Int) {
        val active = session ?: return
        scope.launch(Dispatchers.IO) { active.write(Request.WatchDrawn(displayId)) }
    }

    override fun touch(frame: TouchFrame) {
        session?.touches?.offer(frame)
    }

    private suspend fun connected(): Session? = live() ?: starting.withLock {
        live() ?: start().also { session = it }
    }

    private fun live(): Session? = session?.takeUnless { it.isClosed }

    private suspend fun start(): Session? =
        HelperSockets.start(shell, SlotHelper::class.java.name)?.let(::Session)

    private inner class Session(private val socket: Socket) : Closeable {
        private val output = DataOutputStream(socket.getOutputStream().buffered())
        private val waiting = ConcurrentHashMap<Int, CompletableDeferred<Status?>>()
        private val nextId = AtomicInteger(1)
        private val closing = AtomicBoolean()
        val touches = TouchQueue()
        val isClosed: Boolean get() = closing.get()

        init {
            scope.launch(Dispatchers.IO) {
                write(Request.WatchHost(hostPackage))
                readMessages()
            }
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
                // Зависший помощник закрывается: следующий запрос поднимет новый.
                return withTimeoutOrNull(REPLY_TIMEOUT_MS) { reply.await() } ?: null.also { close() }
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
                    is Message.HostCovered -> _hostCovered.tryEmit(message.isCovered)
                    is Message.Drawn -> _drawn.tryEmit(message)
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
        const val REPLY_TIMEOUT_MS = 20_000L
    }
}
