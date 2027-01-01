package dev.better.core.shell

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Привилегированный канал. Интерфейс вызывает его только через репозитории и движок слотов.
 *
 * Успех команды означает, что она выполнена, а не то, что состояние изменилось.
 * Состояние Wi-Fi, Bluetooth, слотов и машины читается из их собственных источников.
 */
interface ShellCommandExecutor {
    val state: StateFlow<ShellState>

    /**
     * Канала нет, но лаунчер возвращает его сам, в том числе в паузах между попытками. Первое подключение тоже сюда входит.
     * `false`: канал работает, решает владелец или пробовать нечем, например порт закрыт, а Wi-Fi выключен.
     */
    val isRecovering: StateFlow<Boolean> get() = MutableStateFlow(false)

    /**
     * Сколько включений машины подряд, вместе с нынешним, канал вернулся только после [reconnect]. `0` — в последний раз
     * вернулся сам. Меняется один раз за включение, когда канал заработал.
     */
    val manualBoots: StateFlow<Int> get() = MutableStateFlow(0)

    /** Не бросает исключений, кроме отмены корутины. */
    suspend fun exec(command: ShellCommand): ShellResult

    /**
     * Повторное подключение по кнопке. Возвращает, чем кончилась эта попытка: [state] к тому времени
     * может показывать уже следующую, фоновую.
     */
    suspend fun reconnect(): ShellState
}

sealed interface ShellState {
    data object Connecting : ShellState

    /** На экране ГУ показан запрос отладки, пользователь должен его подтвердить. */
    data object NeedsAuthorization : ShellState

    data class Ready(val backend: ShellBackend) : ShellState

    data class Unavailable(val reason: UnavailableReason) : ShellState

    enum class UnavailableReason {
        /** Порт ADB закрыт: отладка выключена или порт сброшен после перезагрузки. Лаунчер пробует подключиться сам. */
        PORT_CLOSED,

        /**
         * Порт закрыт, а в этой сети Wi-Fi владелец ещё не разрешал его возвращать, или разрешение могло не пережить
         * перезагрузку. Система спросит об этом поверх экрана,
         * поэтому сам лаунчер запрос не вызывает: его вызовет [ShellCommandExecutor.reconnect].
         */
        NETWORK_NOT_ALLOWED,

        /** Пользователь отклонил запрос отладки. Сам лаунчер его не повторяет, решает владелец. */
        AUTHORIZATION_DENIED,

        /** Канал был открыт и оборвался. Лаунчер пробует подключиться сам. */
        CONNECTION_LOST,

        /** Канал отключён в настройках. */
        DISABLED,
    }
}

enum class ShellBackend { MOCK, LOCAL_ADB, SHIZUKU }

sealed interface ShellResult {
    data class Success(val output: String = "") : ShellResult

    data class Failure(val exitCode: Int, val output: String) : ShellResult

    data object Timeout : ShellResult

    data class Unavailable(val state: ShellState) : ShellResult

    val isSuccess: Boolean get() = this is Success
}
