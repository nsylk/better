package dev.better.core.pip.helper

import dev.better.core.pip.helper.HelperWire.Status
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicBoolean

/** Команда запуска: возвращает текст ошибки или `null`, если система её приняла. */
internal fun interface ActivityStarter {
    fun start(displayId: Int, component: String): String?
}

/**
 * Держит приложения на дисплеях слотов. Вся работа идёт в одном потоке [executor].
 *
 * Правило поиска одно: задача принадлежит приложению, если его пакет внизу или вверху задачи.
 */
internal class TaskKeeper(
    private val tasks: SystemTasks,
    private val starter: ActivityStarter,
    private val executor: ScheduledExecutorService,
    private val onTaskGone: (displayId: Int, packageName: String) -> Unit,
    private val onHostCovered: (Boolean) -> Unit,
    private val log: (String) -> Unit = {},
) {
    private class Watch(val packageName: String)

    private class Launch(
        val displayId: Int,
        val packageName: String,
        val reply: (Status) -> Unit,
    ) {
        var elapsedMs = 0L
        var seenForMs = 0L
        var refused = false
    }

    private val watches = mutableMapOf<Int, Watch>()
    private val checkQueued = AtomicBoolean()
    private var host: String? = null
    private var isHostCovered: Boolean? = null

    fun start() = tasks.observe {
        // События приходят пачками: проверка одна, после короткой паузы.
        if (checkQueued.compareAndSet(false, true)) {
            executor.schedule(guarded { checkQueued.set(false); check() }, SETTLE_MS, TimeUnit.MILLISECONDS)
        }
    }

    /** Лаунчер, которому служит помощник. Первый ответ приходит сразу. */
    fun watchHost(packageName: String) = submit(reply = {}) {
        host = packageName
        isHostCovered = null
        checkHost(tasks.list())
    }

    fun launch(displayId: Int, packageName: String, className: String, reply: (Status) -> Unit) = submit(reply) {
        watches.remove(displayId)
        removeLeftovers(packageName)
        val existing = find(packageName)
        // Сначала перенос работающей задачи: приложение остаётся на том же экране.
        val moved = existing.none { it.displayId == displayId } &&
            existing.firstOrNull()?.let { move(it, displayId) } == true
        // Если задача уже на дисплее слота, запуск без копии только поднимет её наверх.
        if (!moved) {
            starter.start(displayId, "$packageName/$className")?.let { error ->
                log("Запуск отклонён: $error")
                return@submit reply(Status.REJECTED)
            }
        }
        poll(Launch(displayId, packageName, reply))
    }

    /**
     * Ждёт, пока приложение закрепится на дисплее. Часть приложений открывает второй экран
     * на основном дисплее вопреки `--display`, такие задачи переносятся.
     */
    private fun poll(launch: Launch) {
        val found = find(launch.packageName)
        found.filter { it.displayId != launch.displayId }.forEach { task ->
            if (!move(task, launch.displayId)) launch.refused = true
        }
        launch.seenForMs = if (found.any { it.displayId == launch.displayId }) launch.seenForMs + POLL_MS else 0
        launch.elapsedMs += POLL_MS

        when {
            launch.seenForMs >= STABLE_MS -> {
                watches[launch.displayId] = Watch(launch.packageName)
                launch.reply(Status.OK)
            }
            launch.elapsedMs >= LAUNCH_LIMIT_MS ->
                launch.reply(if (launch.refused && found.isNotEmpty()) Status.STAYED_ON_MAIN else Status.NOT_FOUND)
            else -> executor.schedule(
                guarded(onError = { launch.reply(Status.ERROR) }) { poll(launch) },
                POLL_MS,
                TimeUnit.MILLISECONDS,
            )
        }
    }

    /** Заодно возобновляет наблюдение: после перезапуска помощник не помнит, что где открыто. */
    fun hasTask(displayId: Int, packageName: String, reply: (Status) -> Unit) = submit(reply) {
        if (find(packageName).any { it.displayId == displayId }) {
            watches[displayId] = Watch(packageName)
            reply(Status.OK)
        } else {
            watches.remove(displayId)
            reply(Status.NOT_FOUND)
        }
    }

    fun close(displayId: Int, packageName: String, reply: (Status) -> Unit) = submit(reply) {
        watches.remove(displayId)
        val found = find(packageName).filter { it.displayId == displayId }
        found.forEach(tasks::remove)
        reply(if (found.isEmpty()) Status.NOT_FOUND else Status.OK)
    }

    fun moveToMain(displayId: Int, packageName: String, reply: (Status) -> Unit) = submit(reply) {
        watches.remove(displayId)
        val found = find(packageName).filter { it.displayId == displayId }
        reply(
            when {
                found.isEmpty() -> Status.NOT_FOUND
                found.all { move(it, MAIN_DISPLAY) } -> Status.OK
                else -> Status.ERROR
            },
        )
    }

    /** Сначала лаунчер, потом слоты: решение о потерянном приложении зависит от того, виден ли лаунчер. */
    private fun check() {
        if (host == null && watches.isEmpty()) return
        val all = tasks.list()
        checkHost(all)
        checkWatches(all.filter { it.hasScreens })
    }

    /**
     * Android 11 при переносе приложения на основной экран не всегда останавливает лаунчер:
     * `onStop` не приходит, хотя его уже не видно. Список задач в этом случае не врёт.
     */
    private fun checkHost(all: List<RootTask>) {
        val host = host ?: return
        val covered = all.none { it.displayId == MAIN_DISPLAY && it.isVisible && host in it.packages }
        if (covered == isHostCovered) return
        isHostCovered = covered
        onHostCovered(covered)
    }

    private fun checkWatches(all: List<RootTask>) {
        val gone = watches.filter { (displayId, watch) ->
            all.none { it.displayId == displayId && watch.packageName in it.packages }
        }
        gone.forEach { (displayId, watch) ->
            watches.remove(displayId)
            onTaskGone(displayId, watch.packageName)
        }
    }

    /** Пустые задачи держат дисплеи погибшего лаунчера: без уборки они копились бы после каждого сна. */
    private fun removeLeftovers(packageName: String) =
        tasks.list().filter { !it.hasScreens && it.displayId != MAIN_DISPLAY && packageName in it.packages }.forEach {
            try {
                tasks.remove(it)
            } catch (error: Exception) {
                log("Пустая задача ${it.id} не убрана: ${error.cause ?: error}")
            }
        }

    private fun find(packageName: String): List<RootTask> =
        tasks.list().filter { it.hasScreens && packageName in it.packages }

    private fun move(task: RootTask, displayId: Int): Boolean = try {
        tasks.moveToDisplay(task, displayId)
        true
    } catch (error: Exception) {
        log("Задача ${task.id} не перенесена на дисплей $displayId: ${error.cause ?: error}")
        false
    }

    private fun submit(reply: (Status) -> Unit, block: () -> Unit) =
        executor.execute(guarded(onError = { reply(Status.ERROR) }, block = block))

    /** Исключение в потоке исполнителя иначе пропало бы молча, а лаунчер ждал бы ответа. */
    private fun guarded(onError: () -> Unit = {}, block: () -> Unit) = Runnable {
        try {
            block()
        } catch (error: Exception) {
            log("Ошибка помощника: ${error.cause ?: error}")
            onError()
        }
    }

    companion object {
        const val MAIN_DISPLAY = 0
        const val POLL_MS = 100L
        const val STABLE_MS = 600L
        const val LAUNCH_LIMIT_MS = 10_000L
        const val SETTLE_MS = 700L
    }
}
