package dev.better.core.shell.mock

import dev.better.core.shell.ShellBackend
import dev.better.core.shell.ShellCommand
import dev.better.core.shell.ShellCommandExecutor
import dev.better.core.shell.ShellResult
import dev.better.core.shell.ShellState
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

/**
 * Канал для эмулятора и превью: ждёт, запоминает команду и сообщает о ней через [onExecuted].
 * Состояние сетей меняет не он, а Mock-репозиторий сетей, подписанный на [onExecuted].
 */
class MockShellBackend(
    private val latencyMs: Long = 250,
    private val onExecuted: suspend (ShellCommand) -> Unit = {},
) : ShellCommandExecutor {

    private val _state = MutableStateFlow<ShellState>(ShellState.Ready(ShellBackend.MOCK))
    override val state: StateFlow<ShellState> = _state.asStateFlow()

    private val _history = MutableStateFlow<List<ShellCommand>>(emptyList())
    val history: StateFlow<List<ShellCommand>> = _history.asStateFlow()

    /** Подмена состояния канала: экран «Доступ» и слоты без ADB. */
    fun setState(state: ShellState) {
        _state.value = state
    }

    override suspend fun exec(command: ShellCommand): ShellResult {
        delay(latencyMs)
        val current = _state.value
        if (current !is ShellState.Ready) return ShellResult.Unavailable(current)
        _history.update { (it + command).takeLast(HISTORY_LIMIT) }
        onExecuted(command)
        return ShellResult.Success()
    }

    override suspend fun reconnect(): ShellState {
        _state.value = ShellState.Connecting
        delay(latencyMs)
        return ShellState.Ready(ShellBackend.MOCK).also { _state.value = it }
    }

    private companion object {
        const val HISTORY_LIMIT = 200
    }
}
