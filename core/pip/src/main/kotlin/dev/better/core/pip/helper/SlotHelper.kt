package dev.better.core.pip.helper

import android.util.Log
import dev.better.core.pip.helper.HelperWire.Message
import dev.better.core.pip.helper.HelperWire.Request
import dev.better.core.shell.ShellCommandRenderer
import java.io.BufferedInputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlin.system.exitProcess

/**
 * Помощник слотов. Запускается из APK лаунчера через `app_process` под UID shell
 * и делает то, что обычному приложению запрещено: открывает чужие приложения
 * на дисплеях слотов, переносит их задачи и передаёт касания.
 *
 * Сам ничего не слушает: подключается к лаунчеру и завершается вместе с соединением.
 * Аргументы: порт лаунчера, ключ помощника, ключ лаунчера.
 */
object SlotHelper {
    private const val TAG = "BetterHelper"
    private const val CONNECT_TIMEOUT_MS = 2_000

    @JvmStatic
    fun main(args: Array<String>) {
        val code = try {
            require(args.size == 3) { "Ожидались порт и два ключа" }
            run(port = args[0].toInt(), ownKey = args[1], launcherKey = args[2])
            0
        } catch (_: IOException) {
            // Лаунчер закрыл соединение: обычное завершение.
            0
        } catch (error: Throwable) {
            Log.e(TAG, "Помощник остановлен", error)
            1
        }
        exitProcess(code)
    }

    private fun run(port: Int, ownKey: String, launcherKey: String) = Socket().use { socket ->
        socket.tcpNoDelay = true
        socket.connect(InetSocketAddress(InetAddress.getByName("127.0.0.1"), port), CONNECT_TIMEOUT_MS)
        socket.soTimeout = CONNECT_TIMEOUT_MS
        val input = DataInputStream(BufferedInputStream(socket.getInputStream()))
        val output = DataOutputStream(socket.getOutputStream().buffered())
        output.writeUTF(ownKey)
        output.flush()
        // Порт мог достаться другому приложению, если лаунчер завершился. Без верного ключа касаний не будет.
        if (!MessageDigest.isEqual(input.readUTF().toByteArray(), launcherKey.toByteArray())) {
            throw SecurityException("Лаунчер не подтвердил себя")
        }
        socket.soTimeout = 0

        val send = { message: Message -> synchronized(output) { HelperWire.write(output, message) } }
        val touch = SystemInput()
        val keeper = TaskKeeper(
            tasks = ReflectiveSystemTasks(),
            starter = ActivityStarter(::startActivity),
            executor = Executors.newSingleThreadScheduledExecutor(),
            onTaskGone = { displayId, packageName -> send(Message.TaskGone(displayId, packageName)) },
            log = { Log.w(TAG, it) },
        )
        keeper.start()
        Log.i(TAG, "Помощник подключён")

        while (true) {
            when (val request = HelperWire.readRequest(input)) {
                is Request.Launch -> keeper.launch(request.displayId, request.packageName, request.className) {
                    send(Message.Reply(request.id, it))
                }
                is Request.HasTask -> keeper.hasTask(request.displayId, request.packageName) {
                    send(Message.Reply(request.id, it))
                }
                is Request.Close -> keeper.close(request.displayId, request.packageName) {
                    send(Message.Reply(request.id, it))
                }
                is Request.MoveToMain -> keeper.moveToMain(request.displayId, request.packageName) {
                    send(Message.Reply(request.id, it))
                }
                // Ввод идёт прямо в потоке чтения: порядок касаний сохраняется, запуск приложений его не задерживает.
                is Request.Key -> injecting { touch.key(request.displayId, request.keyCode) }
                is Request.Touch -> injecting { touch.touch(request.frame) }
            }
        }
    }

    /** Отказ системы принять одно событие не останавливает ввод. */
    private inline fun injecting(block: () -> Unit) {
        try {
            block()
        } catch (error: ReflectiveOperationException) {
            Log.w(TAG, "Событие не принято", error.cause ?: error)
        }
    }

    private fun startActivity(displayId: Int, component: String): String? {
        val process = ProcessBuilder(
            "/system/bin/am", "start", "--display", displayId.toString(),
            "-f", ShellCommandRenderer.LAUNCH_FLAGS, "-n", component,
        ).redirectErrorStream(true).start()
        try {
            val output = process.inputStream.bufferedReader().readText()
            process.waitFor(1, TimeUnit.SECONDS)
            return output.lineSequence().firstOrNull { it.startsWith("Error") || "Exception:" in it }
        } finally {
            process.destroy()
        }
    }
}
