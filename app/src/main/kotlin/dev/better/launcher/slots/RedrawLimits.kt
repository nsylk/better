package dev.better.launcher.slots

/**
 * Сколько ждать первого кадра. Приложение, которое запрещает снимки или само чёрное, не должно оставаться
 * под завесой подолгу при каждой смене размера: после первой неудачи ожидание для него короткое.
 */
class RedrawLimits {
    private val unseen = mutableSetOf<String>()

    fun of(packageName: String): Long = if (packageName in unseen) SHORT_MS else FULL_MS

    fun onExpired(packageName: String) {
        unseen += packageName
    }

    /** Приложение снова видно на снимке. */
    fun onSeen(packageName: String) {
        unseen -= packageName
    }

    companion object {
        const val FULL_MS = 15_000L
        const val SHORT_MS = 2_000L
    }
}
