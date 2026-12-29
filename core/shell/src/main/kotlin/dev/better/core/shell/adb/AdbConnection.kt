package dev.better.core.shell.adb

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.Closeable
import java.io.EOFException
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

internal class AdbAuthorizationDenied : IOException("Запрос отладки отклонён или не подтверждён")

internal class ShellOutput(val exitCode: Int, val text: String)

/**
 * Соединение с adbd этой же машины. Подключается только к 127.0.0.1: другой адрес задать нельзя.
 *
 * Одно соединение ведёт несколько команд сразу, поэтому долгий помощник не мешает коротким командам.
 */
internal class AdbConnection private constructor(
    private val socket: Socket,
    scope: CoroutineScope,
) : Closeable {

    private val input = socket.getInputStream()
    private val output = socket.getOutputStream()
    private val streams = ConcurrentHashMap<Int, AdbStream>()
    private val nextId = AtomicInteger(1)

    private val _closed = CompletableDeferred<Unit>()

    /** Завершается при разрыве с любой стороны. */
    val closed: Deferred<Unit> = _closed

    init {
        scope.launch(Dispatchers.IO) {
            try {
                while (true) dispatch(AdbWire.read(input))
            } catch (_: IOException) {
                // Разрыв: причина не важна, соединение поднимает владелец.
            } finally {
                close()
            }
        }
    }

    /** Выполняет команду и ждёт её завершения. */
    suspend fun run(command: String): ShellOutput {
        val stream = open("shell,v2,raw:$command")
        try {
            val decoder = ShellV2Decoder()
            for (chunk in stream.incoming) decoder.feed(chunk)
            val code = decoder.exitCode ?: throw EOFException("Команда оборвалась без кода завершения")
            return ShellOutput(code, decoder.output.trim())
        } finally {
            stream.close()
        }
    }

    /**
     * Запускает долгий процесс и возвращается, как только adbd его принял.
     * Поток не закрывается: вывод читается и отбрасывается, пока процесс жив.
     */
    suspend fun start(command: String, scope: CoroutineScope) {
        val stream = open("shell,v2,raw:$command")
        scope.launch { for (chunk in stream.incoming) Unit }
    }

    /** Служба adbd без оболочки, например `tcpip:5555`. Возвращает её ответ. */
    suspend fun service(name: String): String {
        val stream = open(name)
        try {
            val answer = ByteArrayOutputStream()
            for (chunk in stream.incoming) answer.write(chunk)
            return answer.toByteArray().toString(Charsets.UTF_8).trim()
        } finally {
            stream.close()
        }
    }

    private suspend fun open(service: String): AdbStream {
        val stream = AdbStream(nextId.getAndIncrement())
        streams[stream.localId] = stream
        if (_closed.isCompleted) stream.finish()
        send(AdbPacket(AdbWire.OPEN, stream.localId, 0, "$service\u0000".toByteArray()))
        if (!stream.accepted.await()) {
            streams.remove(stream.localId)
            throw IOException("adbd не принял команду")
        }
        return stream
    }

    private suspend fun send(packet: AdbPacket) = withContext(Dispatchers.IO) { sendNow(packet) }

    @Synchronized
    private fun sendNow(packet: AdbPacket) = AdbWire.write(output, packet)

    private fun dispatch(packet: AdbPacket) {
        val stream = streams[packet.arg1] ?: return
        when (packet.command) {
            AdbWire.OKAY -> {
                stream.remoteId = packet.arg0
                stream.accepted.complete(true)
            }
            AdbWire.WRTE -> {
                stream.incoming.trySend(packet.payload)
                sendNow(AdbPacket(AdbWire.OKAY, stream.localId, packet.arg0))
            }
            AdbWire.CLSE -> {
                streams.remove(stream.localId)
                stream.finish()
            }
        }
    }

    override fun close() {
        if (!_closed.complete(Unit)) return
        runCatching { socket.close() }
        streams.values.forEach { it.finish() }
        streams.clear()
    }

    private inner class AdbStream(val localId: Int) {
        @Volatile
        var remoteId = 0
        val accepted = CompletableDeferred<Boolean>()
        val incoming = Channel<ByteArray>(Channel.UNLIMITED)

        fun finish() {
            accepted.complete(false)
            incoming.close()
        }

        /** Закрывает поток, если команда ещё не завершилась сама: отмена или тайм-аут. */
        suspend fun close() {
            if (streams.remove(localId) == null) return
            finish()
            runCatching {
                withContext(kotlinx.coroutines.NonCancellable) { send(AdbPacket(AdbWire.CLSE, localId, remoteId)) }
            }
        }
    }

    companion object {
        private const val CONNECT_TIMEOUT_MS = 2_000
        private const val HANDSHAKE_TIMEOUT_MS = 10_000

        /** Сколько ждать, пока владелец подтвердит запрос на экране ГУ. */
        private const val AUTHORIZATION_TIMEOUT_MS = 120_000

        /** [onAuthorizationRequired] вызывается, когда на экране ГУ появился запрос отладки. */
        suspend fun open(
            port: Int,
            keys: AdbKeys,
            scope: CoroutineScope,
            /** Порт беспроводной отладки отвечает только по TLS. */
            allowTls: Boolean = false,
            onAuthorizationRequired: () -> Unit,
        ): AdbConnection {
            val socket = Socket()
            try {
                val ready = runInterruptible(Dispatchers.IO) {
                    socket.tcpNoDelay = true
                    socket.connect(InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), CONNECT_TIMEOUT_MS)
                    socket.soTimeout = HANDSHAKE_TIMEOUT_MS
                    handshake(socket, keys, allowTls, onAuthorizationRequired).also { it.soTimeout = 0 }
                }
                return AdbConnection(ready, scope)
            } catch (error: Throwable) {
                runCatching { socket.close() }
                throw error
            }
        }

        /** Возвращает сокет, по которому идти дальше: исходный или обёрнутый в TLS. */
        private fun handshake(
            plain: Socket,
            keys: AdbKeys,
            allowTls: Boolean,
            onAuthorizationRequired: () -> Unit,
        ): Socket {
            var socket = plain
            var input = socket.getInputStream()
            val output = socket.getOutputStream()
            AdbWire.write(
                output,
                AdbPacket(AdbWire.CNXN, AdbWire.VERSION, AdbWire.MAX_PAYLOAD, "host::better\u0000".toByteArray()),
            )
            var challenges = 0
            while (true) {
                val packet = try {
                    AdbWire.read(input)
                } catch (error: IOException) {
                    // После отправки ключа молчание или разрыв означают отказ владельца.
                    if (challenges >= 2) throw AdbAuthorizationDenied().initCause(error) else throw error
                }
                when {
                    packet.command == AdbWire.CNXN -> return socket
                    packet.command == AdbWire.AUTH && packet.arg0 == AdbWire.AUTH_TOKEN -> when (++challenges) {
                        1 -> AdbWire.write(
                            output,
                            AdbPacket(AdbWire.AUTH, AdbWire.AUTH_SIGNATURE, 0, keys.sign(packet.payload)),
                        )
                        2 -> {
                            val line = keys.publicKeyLine() + "\u0000"
                            AdbWire.write(
                                output,
                                AdbPacket(AdbWire.AUTH, AdbWire.AUTH_PUBLIC_KEY, 0, line.toByteArray()),
                            )
                            socket.soTimeout = AUTHORIZATION_TIMEOUT_MS
                            onAuthorizationRequired()
                        }
                        else -> throw AdbAuthorizationDenied()
                    }
                    packet.command == AdbWire.STLS && allowTls && socket === plain -> {
                        AdbWire.write(output, AdbPacket(AdbWire.STLS, AdbWire.VERSION, 0))
                        // Дальше adbd узнаёт лаунчер по ключу в сертификате и сразу отвечает CNXN.
                        socket = AdbTls.upgrade(plain, keys)
                        input = socket.getInputStream()
                    }
                    else -> throw IOException("Неожиданный ответ adbd: $packet")
                }
            }
        }
    }
}
