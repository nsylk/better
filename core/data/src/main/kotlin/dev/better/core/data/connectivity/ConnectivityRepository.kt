package dev.better.core.data.connectivity

import dev.better.core.shell.ShellCommand
import dev.better.core.shell.ShellCommandExecutor
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Wi-Fi и Bluetooth. Состояние приходит от системы, а не из результата команды.
 */
interface ConnectivityRepository {
    val wifi: StateFlow<RadioState>
    val bluetooth: StateFlow<RadioState>

    /**
     * Ждёт, пока система подтвердит новое состояние, до 5 с после команды, а если она уже переключает — до конца. `false` — не подтвердила:
     * элемент возвращается к фактическому виду и показывает сообщение.
     */
    suspend fun setWifi(enabled: Boolean): Boolean

    suspend fun setBluetooth(enabled: Boolean): Boolean
}

/** [TURNING] — система сама сообщает о переходе. [UNKNOWN] — состояние прочитать нельзя, тоггл отключён. */
enum class RadioState { ON, OFF, TURNING, UNKNOWN }

/** Общая часть настоящего и Mock-репозитория: команда через shell, подтверждение из потока состояния. */
abstract class ShellConnectivityRepository(private val shell: ShellCommandExecutor) : ConnectivityRepository {

    override suspend fun setWifi(enabled: Boolean): Boolean = apply(ShellCommand.SetWifi(enabled), wifi, enabled)

    override suspend fun setBluetooth(enabled: Boolean): Boolean =
        apply(ShellCommand.SetBluetooth(enabled), bluetooth, enabled)

    private suspend fun apply(command: ShellCommand, state: StateFlow<RadioState>, enabled: Boolean): Boolean =
        confirm(state, enabled) { shell.exec(command).isSuccess }

    /** [request] только просит систему. Получилось или нет, говорит [state]. */
    protected suspend fun confirm(
        state: StateFlow<RadioState>,
        enabled: Boolean,
        request: suspend () -> Boolean,
    ): Boolean {
        val expected = if (enabled) RadioState.ON else RadioState.OFF
        // Срок идёт после команды. `svc bluetooth` запускает отдельный процесс и сама занимает секунды: оборванная на полпути,
        // она ничего не переключила бы. Свой предел у команды есть.
        if (!request()) return false
        if (withTimeoutOrNull(CONFIRM_TIMEOUT_MS) { state.first { it == expected } } != null) return true
        // Система занята переключением и сама об этом говорит: сообщать о неудаче рано.
        if (state.value != RadioState.TURNING) return false
        return withTimeoutOrNull(TURNING_TIMEOUT_MS) { state.first { it != RadioState.TURNING } } == expected
    }

    companion object {
        const val CONFIRM_TIMEOUT_MS = 5_000L
        const val TURNING_TIMEOUT_MS = 20_000L
    }
}

/** Состояние сетей для Mock-канала. Меняется, когда канал «выполнил» команду. */
class MockRadios {
    internal val wifi = MutableStateFlow(RadioState.ON)
    internal val bluetooth = MutableStateFlow(RadioState.ON)

    /** Подключается к `MockShellBackend(onExecuted = radios::onCommand)`. */
    suspend fun onCommand(command: ShellCommand) {
        when (command) {
            is ShellCommand.SetWifi -> switch(wifi, command.enabled)
            is ShellCommand.SetBluetooth -> switch(bluetooth, command.enabled)
            else -> Unit
        }
    }

    private suspend fun switch(radio: MutableStateFlow<RadioState>, enabled: Boolean) {
        radio.value = RadioState.TURNING
        delay(SWITCH_MS)
        radio.value = if (enabled) RadioState.ON else RadioState.OFF
    }

    private companion object {
        const val SWITCH_MS = 700L
    }
}

class MockConnectivityRepository(shell: ShellCommandExecutor, radios: MockRadios) : ShellConnectivityRepository(shell) {
    override val wifi: StateFlow<RadioState> = radios.wifi.asStateFlow()
    override val bluetooth: StateFlow<RadioState> = radios.bluetooth.asStateFlow()
}
