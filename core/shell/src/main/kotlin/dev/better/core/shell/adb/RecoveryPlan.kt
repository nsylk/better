package dev.better.core.shell.adb

/**
 * Когда возвращать порт 5555. Сама попытка дорогая: включает беспроводную отладку и до 30 с ищет её порт.
 * Поэтому её нет смысла повторять так же часто, как простое подключение.
 *
 * - Ни разу не пробовали: сразу, как только есть Wi-Fi.
 * - Не вышло: в новой сети или через [REPEAT_MS], всё реже.
 * - Система задала вопрос владельцу: пробуем, только когда он разрешит, пусть и не сразу. Второй раз не спрашиваем.
 */
internal class RecoveryPlan(private val elapsedMs: () -> Long) {
    private var failures = 0
    private var triedAt = 0L
    private var triedIn: Long? = null

    private var askedIn: Long? = null

    /** В этой сети система уже задала владельцу вопрос, и ответ ещё не использован. */
    fun isAskedIn(network: Long?): Boolean = network != null && network == askedIn

    /** @param network текущая сеть Wi-Fi, `null`, если её нет. */
    fun isDue(network: Long?, isAllowed: Boolean): Boolean {
        if (network == null) return false
        if (isAskedIn(network)) return isAllowed
        if (failures == 0) return true
        val passedMs = elapsedMs() - triedAt
        val limitMs = if (network != triedIn) SETTLE_MS else REPEAT_MS[minOf(failures, REPEAT_MS.size) - 1]
        return passedMs >= limitMs
    }

    fun onFailed(network: Long?) {
        askedIn = null
        failures++
        triedAt = elapsedMs()
        triedIn = network
    }

    fun onAsked(network: Long?) {
        askedIn = network
    }

    fun reset() {
        failures = 0
        askedIn = null
    }

    companion object {
        /** Слабая сеть то есть, то нет. Переключать отладку вслед за ней незачем. */
        const val SETTLE_MS = 30_000L
        val REPEAT_MS = listOf(60_000L, 120_000L, 300_000L, 600_000L)
    }
}
