package dev.better.core.pip.display

/**
 * Меняет размер виртуального дисплея в обход ошибки Android 11.
 *
 * Там композитор обрезает новую область вывода по старому размеру дисплея, если размер и область
 * пришли в одном такте. При росте слота приложение рисуется в прежних границах, картинка сжата.
 * Уменьшение проходит верно, поэтому рост идёт в два шага: сначала на пиксель больше нужного,
 * затем точно. Второй шаг ждёт, пока система сообщит о первом размере: на занятой системе
 * это сотни миллисекунд, а в одном такте шаги слились бы и ошибка повторилась.
 *
 * [isApplied] говорит, что система уже знает размер. [postpone] заменяет отложенное действие новым.
 */
internal class DisplayResizer(
    initial: PixelSize,
    private val cropsGrowth: Boolean,
    private val apply: (PixelSize, densityDpi: Int) -> Unit,
    private val isApplied: (PixelSize) -> Boolean,
    private val postpone: (delayMs: Long, action: () -> Unit) -> Unit,
    private val cancelPostponed: () -> Unit,
) {
    /** Размер, который система уже применила. Пока второй шаг не сделан, это прежний размер. */
    private var settled = initial

    fun resize(target: PixelSize, densityDpi: Int) {
        val grows = target.width > settled.width || target.height > settled.height
        if (!cropsGrowth || !grows) {
            cancelPostponed()
            settled = target
            return apply(target, densityDpi)
        }
        val larger = PixelSize(target.width + 1, target.height + 1)
        apply(larger, densityDpi)
        awaitApplied(larger, waitedMs = 0) {
            settled = target
            apply(target, densityDpi)
        }
    }

    private fun awaitApplied(size: PixelSize, waitedMs: Long, action: () -> Unit): Unit = postpone(POLL_MS) {
        val waited = waitedMs + POLL_MS
        // Размер известен системе, но композитор применит его в следующем такте: для него и пауза.
        if (isApplied(size) || waited >= WAIT_LIMIT_MS) postpone(SETTLE_MS, action) else awaitApplied(size, waited, action)
    }

    companion object {
        const val POLL_MS = 50L
        const val SETTLE_MS = 200L
        const val WAIT_LIMIT_MS = 3_000L
    }
}
