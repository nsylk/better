package dev.better.core.shell.adb

import android.util.Log
import dev.better.core.shell.ShellBackend
import dev.better.core.shell.ShellCommand
import dev.better.core.shell.ShellCommandExecutor
import dev.better.core.shell.ShellCommandRenderer
import dev.better.core.shell.ShellResult
import dev.better.core.shell.ShellState
import dev.better.core.shell.ShellState.UnavailableReason
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.selects.select
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.io.IOException

/**
 * Привилегированный канал через отладчик этой же машины (`127.0.0.1:5555`).
 *
 * Пока канала нет, пробует подключиться сам, без остановки: с растущими паузами до минуты и сразу, как появится
 * Wi-Fi, который нужен для возврата порта. Отказ владельца в отладке повторами не обходится.
 */
class LocalAdbBackend(
    private val scope: CoroutineScope,
    private val renderer: ShellCommandRenderer,
    private val loadKeys: () -> AdbKeys,
    /** `null`, если возвращать порт после перезагрузки не нужно. */
    private val recovery: AdbPortRecovery? = null,
    private val port: Int = DEFAULT_PORT,
    /** Последняя пауза повторяется. Подключиться к закрытому порту этой же машины ничего не стоит. */
    private val retryDelaysMs: List<Long> = listOf(1_000, 2_000, 4_000, 8_000, 15_000, 30_000, 60_000),
    private val promptWaitMs: Long = 30_000,
    /** Возвращается, когда лаунчер запустился. До этого сети подождут: их работа задержала бы первый экран. */
    private val awaitStartOver: suspend () -> Unit = { delay(START_MS) },
    private val boots: ManualBoots? = null,
    private val wifiSettleMs: Long = 10_000,
    private val elapsedMs: () -> Long = { System.nanoTime() / 1_000_000 },
) : ShellCommandExecutor {

    override val manualBoots: StateFlow<Int> = boots?.count ?: MutableStateFlow(0)

    private val _state = MutableStateFlow<ShellState>(ShellState.Connecting)
    override val state: StateFlow<ShellState> = _state.asStateFlow()

    private enum class Phase { TRYING, WAITING, STOPPED }

    /** Чем занят канал. Меняется вместе с [state], из него получается [isRecovering]. */
    private var phase = Phase.TRYING
    private val _isRecovering = MutableStateFlow(true)
    override val isRecovering: StateFlow<Boolean> = _isRecovering.asStateFlow()

    /** `null`, пока система не ответила. */
    private val wifi = MutableStateFlow<WifiLink?>(null)

    /** С какого времени лаунчер видит нынешнюю сеть. */
    @Volatile
    private var networkSince = 0L

    private val startOver = CompletableDeferred<Unit>()

    /** Ответ о Wi-Fi нужен, если порт закрыт или владелец нажал «Подключить». Иначе он ждёт конца запуска. */
    private val wifiNeeded = CompletableDeferred<Unit>()

    @Volatile
    private var connection: AdbConnection? = null
    private val reconnecting = Mutex()
    private var supervisor: Job = superviseIn(scope, CompletableDeferred(), isAsked = false)

    override suspend fun reconnect(): ShellState = reconnecting.withLock {
        supervisor.cancelAndJoin()
        connection?.close()
        connection = null
        show(ShellState.Connecting, Phase.TRYING)
        val result = CompletableDeferred<ShellState>()
        supervisor = superviseIn(scope, result, isAsked = true)
        result.await()
    }

    @Synchronized
    private fun show(state: ShellState, phase: Phase) {
        this.phase = phase
        // Сначала признак: иначе экран успел бы показать «закрыто» вместо «подключается».
        if (phase != Phase.STOPPED) updateRecovering()
        _state.value = state
        updateRecovering()
    }

    @Synchronized
    private fun updateRecovering() {
        _isRecovering.value = when (phase) {
            Phase.TRYING -> true
            Phase.WAITING -> recovery != null && recovery.obstacle == null && wifi.value?.isOn != false
            Phase.STOPPED -> false
        }
    }

    /**
     * @param result получает итог первой попытки
     * @param isAsked попытку начал владелец: можно показать запрос системы
     */
    private fun superviseIn(scope: CoroutineScope, result: CompletableDeferred<ShellState>, isAsked: Boolean): Job =
        scope.launch(Dispatchers.IO) {
            if (recovery != null) {
                if (isAsked) wifiNeeded.complete(Unit)
                launch {
                    awaitStartOver()
                    startOver.complete(Unit)
                    wifiNeeded.complete(Unit)
                }
                launch {
                    wifiNeeded.await()
                    recovery.wifi.collect {
                        if (it.network != wifi.value?.network) networkSince = elapsedMs()
                        wifi.value = it
                        updateRecovering()
                    }
                }
            }
            keepConnected(isAsked) { state, phase ->
                show(state, phase)
                if (state != ShellState.Connecting) result.complete(state)
            }
        }.also { job -> job.invokeOnCompletion { result.complete(state.value) } }

    private suspend fun keepConnected(isAsked: Boolean, show: (ShellState, Phase) -> Unit) {
        val plan = RecoveryPlan(elapsedMs)
        var mayAsk = isAsked
        var attempt = 0
        var wasConnected = false
        var loggedObstacle: String? = null
        while (true) {
            var link = wifi.value
            var network = link?.network
            var isNetworkKnown = link != null
            var isNetworkUnknown = false
            try {
                val opened = AdbConnection.open(port, loadKeys(), scope) {
                    show(ShellState.NeedsAuthorization, Phase.STOPPED)
                }
                attempt = 0
                plan.reset()
                mayAsk = false
                // Обрыв позже в то же включение счёт не меняет.
                boots?.onConnected(byOwner = isAsked && !wasConnected)
                wasConnected = true
                connection = opened
                show(ShellState.Ready(ShellBackend.LOCAL_ADB), Phase.STOPPED)
                // Пока канал жив, готовимся к перезагрузке: потом выдать разрешение будет нечем.
                recovery?.missingPermission?.let { exec(ShellCommand.GrantPermission(it)) }
                try {
                    if (recovery != null && select { startOver.onAwait { true }; opened.closed.onAwait { false } }) {
                        recovery.remember { exec(ShellCommand.CheckNetworkAllowed).isSuccess }
                    }
                    opened.closed.await()
                } finally {
                    opened.close()
                    connection = null
                }
                // Сеть могла смениться, пока канал работал. Это не повод подключаться без паузы: adbd ещё перезапускается.
                link = wifi.value
                network = link?.network
                isNetworkKnown = link != null
                show(ShellState.Unavailable(UnavailableReason.CONNECTION_LOST), Phase.TRYING)
            } catch (error: AdbAuthorizationDenied) {
                Log.w(TAG, "Отладка не разрешена", error)
                return show(ShellState.Unavailable(UnavailableReason.AUTHORIZATION_DENIED), Phase.STOPPED)
            } catch (error: IOException) {
                // Дальше повторы идут раз в минуту, и журнал заполнился бы ими.
                if (attempt < retryDelaysMs.size) Log.w(TAG, "Нет подключения к порту $port: $error")
                // Канал только что работал: adbd чаще всего перезапускается и вернётся сам за секунды.
                // Возврат порта показал бы системный запрос поверх уже ожившего экрана.
                if (wasConnected && attempt < minOf(QUICK_RETRIES, retryDelaysMs.size)) {
                    delay(retryDelaysMs[attempt++])
                    continue
                }
                if (recovery != null) {
                    // Без ответа системы о Wi-Fi итог попытки был бы поспешным.
                    wifiNeeded.complete(Unit)
                    network = wifi.filterNotNull().first().network
                    isNetworkKnown = true
                    val obstacle = recovery.obstacle ?: "нет Wi-Fi".takeIf { network == null }
                    if (obstacle != null && obstacle != loggedObstacle) Log.i(TAG, "Порт пока не вернуть: $obstacle")
                    loggedObstacle = obstacle
                    isNetworkUnknown = obstacle == null && !mayAsk && recovery.needsOwner
                    if (obstacle == null && !isNetworkUnknown && plan.isDue(network, recovery.isAllowed)) {
                        show(ShellState.Connecting, Phase.TRYING)
                        // Пока Wi-Fi только подключается, он может и пропасть, а это опасно, см. RecoveryGuard.
                        if (!awaitSettled(network)) continue
                        when (recovery.restore(loadKeys(), scope, mayAsk, isOurs = plan.isAskedIn(network))) {
                            AdbPortRecovery.Result.RESTORED -> {
                                // Порт открыт, но подключиться может и не выйти: тогда это такая же неудача.
                                plan.onFailed(network)
                                continue
                            }
                            AdbPortRecovery.Result.NEEDS_CONFIRMATION -> {
                                // Запрос висит на экране ГУ. Система не сообщает об отказе: о нём говорит то, что согласия нет.
                                plan.onAsked(network)
                                show(ShellState.NeedsAuthorization, Phase.STOPPED)
                                val isAnswered = withTimeoutOrNull(promptWaitMs) {
                                    while (!recovery.isAllowed) delay(ANSWER_CHECK_MS)
                                } != null
                                if (isAnswered) continue
                            }
                            AdbPortRecovery.Result.NOT_ALLOWED_HERE -> isNetworkUnknown = true
                            // Сеть пропала только что: попытки не было.
                            AdbPortRecovery.Result.IMPOSSIBLE -> Unit
                            AdbPortRecovery.Result.FAILED -> plan.onFailed(network)
                        }
                    }
                }
                // Нажатие владельца действует один раз: в следующей сети он может уже ехать.
                mayAsk = false
                when {
                    plan.isAskedIn(network) ->
                        show(ShellState.Unavailable(UnavailableReason.AUTHORIZATION_DENIED), Phase.STOPPED)
                    // Сразу после включения машины adbd и сам может открыться чуть позже лаунчера.
                    attempt < QUICK_RETRIES ->
                        show(ShellState.Unavailable(UnavailableReason.PORT_CLOSED), Phase.TRYING)
                    isNetworkUnknown ->
                        show(ShellState.Unavailable(UnavailableReason.NETWORK_NOT_ALLOWED), Phase.STOPPED)
                    else ->
                        show(ShellState.Unavailable(UnavailableReason.PORT_CLOSED), Phase.WAITING)
                }
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                reportUnexpected(error, attempt)
                show(ShellState.Unavailable(UnavailableReason.CONNECTION_LOST), Phase.STOPPED)
                plan.onFailed(network)
                attempt = retryDelaysMs.size
            } catch (error: LinkageError) {
                // Прошивка без нужного метода или поля. Уже случалось на Android 12.
                reportUnexpected(error, attempt)
                show(ShellState.Unavailable(UnavailableReason.CONNECTION_LOST), Phase.STOPPED)
                plan.onFailed(network)
                attempt = retryDelaysMs.size
            }
            var pause = retryDelaysMs.getOrNull(attempt++) ?: retryDelaysMs.lastOrNull() ?: return
            // Владелец ещё может ответить на запрос, и отладка останется включённой до следующей попытки.
            if (plan.isAskedIn(network)) pause = minOf(pause, LATE_ANSWER_MS)
            // Появилась сеть — ждать дальше незачем. Первый ответ системы — не перемена: сеть могла быть и раньше.
            val isWoken = withTimeoutOrNull(pause) {
                val seen = if (isNetworkKnown) network else wifi.filterNotNull().first().network
                wifi.first { it?.network != null && it.network != seen }
            } != null
            if (isWoken) attempt = 0
        }
    }

    /** Ждёт, пока сеть простоит [wifiSettleMs] без перемен. `false` — она сменилась или пропала. */
    private suspend fun awaitSettled(network: Long?): Boolean {
        val left = wifiSettleMs - (elapsedMs() - networkSince)
        if (left > 0) withTimeoutOrNull(left) { wifi.first { it?.network != network } }
        return wifi.value?.network == network
    }

    /** Домашний экран не должен падать из-за канала: без него он работает, только без слотов. Повторы сразу редкие. */
    private fun reportUnexpected(error: Throwable, attempt: Int) {
        if (attempt < retryDelaysMs.size) Log.e(TAG, "Канал не поднялся", error)
    }

    /** Не на потоке экрана: пока он рисует, ответ команды ждал бы своей очереди, и время на неё вышло бы. */
    override suspend fun exec(command: ShellCommand): ShellResult = withContext(Dispatchers.IO) { execute(command) }

    private suspend fun execute(command: ShellCommand): ShellResult {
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
        private const val START_MS = 30_000L

        /** Паузы 1, 2 и 4 с после обрыва, прежде чем возвращать порт. */
        private const val QUICK_RETRIES = 3
        private const val ANSWER_CHECK_MS = 500L
        private const val LATE_ANSWER_MS = 3_000L
        private const val COMMAND_TIMEOUT_MS = 10_000L
    }
}
