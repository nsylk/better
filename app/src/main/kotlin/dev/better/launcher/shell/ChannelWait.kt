package dev.better.launcher.shell

import dev.better.core.shell.ShellState
import dev.better.core.shell.ShellState.UnavailableReason

/** Чего ждать, пока канал к окнам и данным машины закрыт. Раздел 5.8 UI-спеки. */
enum class ChannelWait {
    /** Ждать нечего: канал работает либо сам не вернётся. */
    NONE,

    /** Лаунчер подключается сам. */
    BY_ITSELF,

    /** Владелец нажал «Подключить», идёт его попытка. */
    BY_TAP,

    /** Запрос системы на экране, нужен ответ владельца. */
    FOR_ANSWER,

    /** В этой сети Wi-Fi подключение не разрешали. Система спросит своим окном, поэтому первым нажимает владелец. */
    FOR_TAP,
}

/**
 * @param isRecovering лаунчер возвращает канал сам, и пробовать есть чем
 * @param isLossRecent с запуска или с потери канала прошло немного: дольше обещать, что он вернётся, нечестно
 */
internal fun channelWait(isTrying: Boolean, shell: ShellState, isRecovering: Boolean, isLossRecent: Boolean): ChannelWait =
    when {
        shell == ShellState.NeedsAuthorization -> ChannelWait.FOR_ANSWER
        isTrying -> ChannelWait.BY_TAP
        shell == ShellState.Unavailable(UnavailableReason.NETWORK_NOT_ALLOWED) -> ChannelWait.FOR_TAP
        isRecovering && isLossRecent -> ChannelWait.BY_ITSELF
        else -> ChannelWait.NONE
    }
