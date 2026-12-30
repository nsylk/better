package dev.better.core.shell.helper

import android.util.Log
import dev.better.core.shell.ShellCommand
import dev.better.core.shell.ShellCommandExecutor
import dev.better.core.shell.ShellState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runInterruptible
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketTimeoutException
import java.security.MessageDigest
import java.security.SecureRandom

/**
 * Связь лаунчера с помощниками под UID shell.
 *
 * Лаунчер открывает случайный порт на loopback на время запуска, пускает только того,
 * кто предъявил одноразовый ключ, и сразу закрывает порт. Помощник сам ничего не слушает
 * и проверяет лаунчер вторым ключом: порт мог достаться другому приложению.
 */
object HelperSockets {
    private const val TAG = "BetterHelper"
    private const val LOOPBACK = "127.0.0.1"
    private const val KEY_BYTES = 16

    /**
     * Запас на холодный старт ГУ. Помощник подключается сам, поэтому обычный запуск этого не ждёт.
     * Малый предел опасен: медленный старт не успевал бы никогда, повтор начинает его заново.
     */
    private const val START_TIMEOUT_MS = 45_000L
    private const val GREETING_TIMEOUT_MS = 2_000

    /** Запускает [mainClass] и возвращает готовое соединение. `null`, если помощник не поднялся. */
    suspend fun start(shell: ShellCommandExecutor, mainClass: String): Socket? = coroutineScope {
        val helperKey = newKey()
        val launcherKey = newKey()
        ServerSocket(0, 1, InetAddress.getByName(LOOPBACK)).use { server ->
            val accepted = async(Dispatchers.IO) { accept(server, helperKey, launcherKey) }
            val command = ShellCommand.StartHelper(
                mainClass = mainClass,
                args = listOf(server.localPort.toString(), helperKey, launcherKey),
            )
            if (!shell.exec(command).isSuccess) {
                server.close()
                accepted.cancel()
                return@coroutineScope null
            }
            // Канал оборвался: помощник погиб вместе с ним, ждать весь срок незачем.
            val channelLoss = launch {
                shell.state.first { it !is ShellState.Ready }
                server.close()
            }
            accepted.await().also { channelLoss.cancel() }
        }
    }

    /** Сторона помощника. Аргументы — те, что передал [start]. */
    fun connect(args: Array<String>): Socket {
        require(args.size == 3) { "Ожидались порт и два ключа" }
        val socket = Socket()
        try {
            socket.tcpNoDelay = true
            socket.connect(InetSocketAddress(InetAddress.getByName(LOOPBACK), args[0].toInt()), GREETING_TIMEOUT_MS)
            socket.soTimeout = GREETING_TIMEOUT_MS
            DataOutputStream(socket.getOutputStream()).apply { writeUTF(args[1]) }.flush()
            if (!sameKey(DataInputStream(socket.getInputStream()).readUTF(), args[2])) {
                throw SecurityException("Лаунчер не подтвердил себя")
            }
            socket.soTimeout = 0
            return socket
        } catch (error: Throwable) {
            runCatching { socket.close() }
            throw error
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
        if (!sameKey(DataInputStream(socket.getInputStream()).readUTF(), helperKey)) return false
        DataOutputStream(socket.getOutputStream()).apply { writeUTF(launcherKey) }.flush()
        socket.soTimeout = 0
        return true
    }

    private fun sameKey(presented: String, expected: String): Boolean =
        MessageDigest.isEqual(presented.toByteArray(), expected.toByteArray())

    private fun newKey(): String =
        ByteArray(KEY_BYTES).also(SecureRandom()::nextBytes).joinToString("") { "%02x".format(it) }
}
