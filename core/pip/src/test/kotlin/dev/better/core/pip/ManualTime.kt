package dev.better.core.pip

import java.lang.reflect.Proxy
import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/** Исполнитель с ручным временем: тесты не ждут настоящих секунд. */
internal class ManualTime {
    private class Entry(val at: Long, val order: Int, val task: Runnable)

    private val queue = mutableListOf<Entry>()
    var now = 0L
        private set
    private var order = 0

    val executor: ScheduledExecutorService = Proxy.newProxyInstance(
        javaClass.classLoader,
        arrayOf(ScheduledExecutorService::class.java),
    ) { _, method, args ->
        when (method.name) {
            "execute" -> add(0, args[0] as Runnable)
            "schedule" -> add((args[2] as TimeUnit).toMillis(args[1] as Long), args[0] as Runnable)
            else -> error("Не ожидалось: ${method.name}")
        }
        null
    } as ScheduledExecutorService

    private fun add(delay: Long, task: Runnable) {
        queue += Entry(now + delay, order++, task)
    }

    /** Работа заняла [ms], пока она шла, исполнитель стоял. */
    fun pass(ms: Long) {
        now += ms
    }

    fun advance(ms: Long) {
        val until = now + ms
        while (true) {
            val next = queue.filter { it.at <= until }.minWithOrNull(compareBy({ it.at }, { it.order })) ?: break
            queue -= next
            now = maxOf(now, next.at)
            next.task.run()
        }
        now = maxOf(now, until)
    }
}
