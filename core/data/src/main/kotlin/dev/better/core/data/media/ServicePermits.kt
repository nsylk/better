package dev.better.core.data.media

import dev.better.core.shell.ShellCommand
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeoutOrNull

/**
 * Разовые разрешения поднять фоновую службу. Просить их лучше заранее: канал отвечает не мгновенно,
 * а «играть» без разрешения система отклонит. Действующее повторно не запрашивается.
 */
internal class ServicePermits(
    private val exec: suspend (ShellCommand) -> Boolean,
    private val elapsedMs: () -> Long,
) {
    private val mutex = Mutex()
    private val granted = mutableMapOf<String, Long>()

    /** Ждёт ответа недолго: без разрешения музыка, возможно, тоже заиграет. */
    suspend fun allow(packageName: String) {
        withTimeoutOrNull(WAIT_MS) {
            mutex.withLock {
                val since = granted[packageName]
                if (since != null && elapsedMs() - since < FRESH_MS) return@withLock
                if (exec(ShellCommand.AllowBackgroundService(packageName))) granted[packageName] = elapsedMs()
            }
        }
    }

    companion object {
        const val WAIT_MS = 3_000L

        /** С запасом до конца разрешения: плеер берёт его не сразу. */
        const val FRESH_MS = ShellCommand.AllowBackgroundService.SECONDS * 1_000L - 20_000L
    }
}
