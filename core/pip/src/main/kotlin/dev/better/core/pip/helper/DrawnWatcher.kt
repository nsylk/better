package dev.better.core.pip.helper

import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/** Нарисовано ли окно верхнего экрана на дисплее. `null` — система не сказала. */
internal fun interface DrawnScreens {
    fun isDrawn(displayId: Int): Boolean?
}

/**
 * Следит, когда приложение слота нарисует первый кадр. Система об этом не сообщает, её приходится спрашивать.
 *
 * Вопрос дорогой, а сразу после включения машины система и так занята: он задаётся всё реже и только до первого «да».
 * Вся работа идёт в потоке [executor], запуску приложений она не мешает.
 */
internal class DrawnWatcher(
    private val screens: DrawnScreens,
    private val executor: ScheduledExecutorService,
    private val onDrawn: (displayId: Int, isDrawn: Boolean) -> Unit,
) {
    private class Watch {
        var elapsedMs = 0L
        var last: Boolean? = null
        var sawBlank = false
        var silences = 0
    }

    private val watches = mutableMapOf<Int, Watch>()

    /** После запуска и после смены размера: система могла создать экран приложения заново. */
    fun watch(displayId: Int) = executor.execute {
        val watch = Watch()
        watches[displayId] = watch
        ask(displayId, watch)
    }

    private fun ask(displayId: Int, watch: Watch) {
        if (watches[displayId] !== watch) return
        val isDrawn = screens.isDrawn(displayId)
        when (isDrawn) {
            null -> watch.silences++
            else -> {
                watch.silences = 0
                if (!isDrawn) watch.sawBlank = true
                if (isDrawn != watch.last) onDrawn(displayId, isDrawn)
                watch.last = isDrawn
            }
        }
        // «Да» в первые секунды может относиться к прежнему размеру: экран приложения ещё не создан заново.
        val isSettled = isDrawn == true && (watch.sawBlank || watch.elapsedMs >= SETTLE_MS)
        if (isSettled || watch.silences >= SILENCES) {
            watches -= displayId
            return
        }
        val pause = pauseAfter(watch.elapsedMs)
        watch.elapsedMs += pause
        executor.schedule({ ask(displayId, watch) }, pause, TimeUnit.MILLISECONDS)
    }

    companion object {
        const val SETTLE_MS = 6_000L

        /** Столько раз подряд система не ответила: прошивка не знает этого признака или приложения уже нет. */
        const val SILENCES = 3

        fun pauseAfter(elapsedMs: Long): Long = when {
            elapsedMs < 10_000 -> 1_000
            elapsedMs < 60_000 -> 2_500
            else -> 10_000
        }
    }
}
