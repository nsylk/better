package dev.better.launcher.shell

/** Чего ждать, пока канал к окнам и данным машины закрыт. Раздел 5.8 UI-спеки. */
enum class ChannelWait {
    /** Ждать нечего: канал работает либо сам не вернётся. */
    NONE,

    /** Лаунчер подключается сам. */
    BY_ITSELF,

    /** Владелец нажал «Подключить», идёт его попытка. */
    BY_TAP,
}

/**
 * @param isRecovering лаунчер возвращает канал сам, и пробовать есть чем
 * @param isLossRecent с запуска или с потери канала прошло немного: дольше обещать, что он вернётся, нечестно
 */
internal fun channelWait(isTrying: Boolean, isRecovering: Boolean, isLossRecent: Boolean): ChannelWait = when {
    isTrying -> ChannelWait.BY_TAP
    isRecovering && isLossRecent -> ChannelWait.BY_ITSELF
    else -> ChannelWait.NONE
}
