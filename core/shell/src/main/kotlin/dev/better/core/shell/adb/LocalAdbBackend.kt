package dev.better.core.shell.adb

import android.util.Log
import dev.better.core.shell.ShellBackend
import dev.better.core.shell.ShellCommand
import dev.better.core.shell.ShellCommandExecutor
import dev.better.core.shell.ShellCommandRenderer
import dev.better.core.shell.ShellResult
import dev.better.core.shell.ShellState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/**
 * Привилегированный канал через отладчик этой же машины (`127.0.0.1:5555`).
 *
 * После разрыва подключается заново с растущими паузами и останавливается, когда попытки кончились:
 * дальше канал поднимает [reconnect]. Отказ владельца в отладке повторами не обходится.
 */
class LocalAdbBackend(
    private val scope: CoroutineScope,
    private val renderer: ShellCommandRenderer,
    private val loadKeys: () -> AdbKeys,
    /** `null`, если возвращать порт после перезагрузки не нужно. */
    private val recovery: AdbPortRecovery? = null,
    private val port: Int = DEFAULT_PORT,
    private val retryDelaysMs: List<Long> = listOf(1_000, 2_000, 4_000, 8_000, 15_000),
) : ShellCommandExecutor {

    private val _state = MutableStateFlow<ShellState>(ShellState.Connecting)
    override val state: StateFlow<ShellState> = _state.asStateFlow()

    @Volatile
    private var connection: AdbConnection? = null
    private val reconnecting = Mutex()
    private var supervisor: Job = superviseIn(scope)

    override suspend fun reconnect() = reconnecting.withLock {
        supervisor.cancelAndJoin()
        connection?.close()
        connection = null
        _state.value = ShellState.Connecting
        supervisor = superviseIn(scope)
        // Кнопка в настройках ждёт результата, а не только начала попытки.
        state.first { it != ShellState.Connecting }
        Unit
    }

    private fun superviseIn(scope: CoroutineScope): Job = scope.launch(Dispatchers.IO) {
        var attempt = 0
        var isRecoveryTried = false
        var wasConnected = false
        while (true) {
            try {
                val opened = AdbConnection.open(port, loadKeys(), scope) {
                    _state.value = ShellState.NeedsAuthorization
                }
                attempt = 0
                wasConnected = true
                connection = opened
                _state.value = ShellState.Ready(ShellBackend.LOCAL_ADB)
                isRecoveryTried = false
                // Пока канал жив, готовимся к перезагрузке: потом выдать разрешение будет нечем.
                recovery?.missingPermission?.let { exec(ShellCommand.GrantPermission(it)) }
                try {
                    opened.closed.await()
                } finally {
                    opened.close()
                    connection = null
                }
                _state.value = ShellState.Unavailable(ShellState.UnavailableReason.CONNECTION_LOST)
            } catch (error: AdbAuthorizationDenied) {
                Log.w(TAG, "Отладка не разрешена", error)
                _state.value = ShellState.Unavailable(ShellState.UnavailableReason.AUTHORIZATION_DENIED)
                return@launch
            } catch (error: IOException) {
                Log.w(TAG, "Нет подключения к порту $port: $error")
                // Канал только что работал: adbd чаще всего перезапускается и вернётся сам за секунды.
                // Возврат порта показал бы системный запрос поверх уже ожившего экрана.
                if (wasConnected && attempt < minOf(QUICK_RETRIES, retryDelaysMs.size)) {
                    delay(retryDelaysMs[attempt++])
                    continue
                }
                if (recovery != null && !isRecoveryTried) {
                    isRecoveryTried = true
                    when (recovery.restore(loadKeys(), scope)) {
                        AdbPortRecovery.Result.RESTORED -> continue
                        AdbPortRecovery.Result.NEEDS_CONFIRMATION -> {
                            // Запрос висит на экране ГУ. После ответа владельца пробуем ещё раз.
                            _state.value = ShellState.NeedsAuthorization
                            isRecoveryTried = false
                            val pause = retryDelaysMs.getOrNull(attempt++)
                            if (pause == null) {
                                // Система не сообщает об отказе: о нём говорит то, что согласия так и не было.
                                _state.value = ShellState.Unavailable(ShellState.UnavailableReason.AUTHORIZATION_DENIED)
                                return@launch
                            }
                            delay(pause)
                            continue
                        }
                        AdbPortRecovery.Result.IMPOSSIBLE, AdbPortRecovery.Result.FAILED -> Unit
                    }
                }
                _state.value = ShellState.Unavailable(ShellState.UnavailableReason.PORT_CLOSED)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                return@launch giveUp(error)
            } catch (error: LinkageError) {
                // Прошивка без нужного метода или поля. Уже случалось на Android 12.
                return@launch giveUp(error)
            }
            delay(retryDelaysMs.getOrNull(attempt++) ?: return@launch)
        }
    }

    /** Домашний экран не должен падать из-за канала: без него он работает, только без слотов. */
    private fun giveUp(error: Throwable) {
        Log.e(TAG, "Канал не поднялся", error)
        _state.value = ShellState.Unavailable(ShellState.UnavailableReason.CONNECTION_LOST)
    }

    override suspend fun exec(command: ShellCommand): ShellResult {
        withTimeoutOrNull(CONNECT_WAIT_MS) { state.first { it != ShellState.Connecting } }
        val active = connection ?: return ShellResult.Unavailable(state.value)
        return try {
            if (command is ShellCommand.StartHelper) {
                active.start(renderer.render(command).single(), scope)
                ShellResult.Success()
            } else {
                runVariants(active, command)
            }
        } catch (error: CancellationException) {
            throw error
        } catch (error: IOException) {
            Log.w(TAG, "Команда оборвалась: $command", error)
            ShellResult.Unavailable(state.value)
        }
    }

    private suspend fun runVariants(active: AdbConnection, command: ShellCommand): ShellResult {
        var last: ShellResult = ShellResult.Timeout
        for (line in renderer.render(command)) {
            val output = withTimeoutOrNull(COMMAND_TIMEOUT_MS) { active.run(line) }
            last = when {
                output == null -> ShellResult.Timeout
                output.exitCode != 0 || output.reportsError() -> ShellResult.Failure(output.exitCode, output.text)
                else -> return ShellResult.Success(output.text)
            }
        }
        return last
    }

    /** `am` и `cmd` сообщают об ошибке текстом и при этом завершаются с нулевым кодом. */
    private fun ShellOutput.reportsError(): Boolean =
        text.lineSequence().any { it.startsWith("Error:") || it.startsWith("Error type") || "Exception:" in it }

    companion object {
        const val DEFAULT_PORT = 5555
        private const val TAG = "BetterAdb"
        private const val CONNECT_WAIT_MS = 5_000L

        /** Паузы 1, 2 и 4 с после обрыва, прежде чем возвращать порт. */
        private const val QUICK_RETRIES = 3
        private const val COMMAND_TIMEOUT_MS = 10_000L
    }
}
