package dev.better.core.shell

import kotlinx.coroutines.flow.StateFlow

/**
 * Привилегированный канал. Интерфейс вызывает его только через репозитории и движок слотов.
 *
 * Успех команды означает, что она выполнена, а не то, что состояние изменилось.
 * Состояние Wi-Fi, Bluetooth, слотов и машины читается из их собственных источников.
 */
interface ShellCommandExecutor {
    val state: StateFlow<ShellState>

    /** Не бросает исключений, кроме отмены корутины. */
    suspend fun exec(command: ShellCommand): ShellResult

    /** Повторное подключение по кнопке в настройках, раздел «Доступ». */
    suspend fun reconnect()
}

sealed interface ShellState {
    data object Connecting : ShellState

    /** На экране ГУ показан запрос отладки, пользователь должен его подтвердить. */
    data object NeedsAuthorization : ShellState

    data class Ready(val backend: ShellBackend) : ShellState

    data class Unavailable(val reason: UnavailableReason) : ShellState

    enum class UnavailableReason {
        /** Порт ADB закрыт: отладка выключена или порт сброшен после перезагрузки. */
        PORT_CLOSED,

        /** Пользователь отклонил запрос отладки. */
        AUTHORIZATION_DENIED,

        /** Канал был открыт и оборвался. */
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
