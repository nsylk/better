package dev.better.core.pip.helper

import java.util.concurrent.ScheduledExecutorService
import java.util.concurrent.TimeUnit

/** Что система сказала об окне верхнего экрана на дисплее. */
internal enum class ScreenAnswer {
    DRAWN,
    BLANK,

    /** Не ответила или экрана приложения пока не видно. */
    SILENT,

    /** Экран приложения в отчёте есть, а признака нет: эта прошивка его не знает. */
    UNSUPPORTED,
}

internal fun interface DrawnScreens {
    fun ask(displayId: Int): ScreenAnswer
}

/**
 * Следит, когда приложение слота нарисует первый кадр. Система об этом не сообщает, её приходится спрашивать.
 *
 * Сразу после включения машины один ответ занимает до полуминуты. Поэтому чем дольше система отвечает, тем реже она
 * слышит вопрос. Спрашивается только до первого «да».
 * Вся работа идёт в потоке [executor], запуску приложений она не мешает.
 */
internal class DrawnWatcher(
    private val screens: DrawnScreens,
    private val executor: ScheduledExecutorService,
    private val log: (String) -> Unit = {},
    private val elapsedMs: () -> Long = { System.nanoTime() / 1_000_000 },
    /** `isDrawn` равно `null`, если узнать не удастся. */
    private val onDrawn: (displayId: Int, isDrawn: Boolean?) -> Unit,
) {
    private class Watch(val startedAt: Long) {
        var last: ScreenAnswer? = null
        var sawBlank = false
        var silentSince: Long? = null
    }

    private val watches = mutableMapOf<Int, Watch>()

    /** После запуска и после смены размера: система могла создать экран приложения заново. */
    fun watch(displayId: Int) = executor.execute {
        val watch = Watch(elapsedMs())
        watches[displayId] = watch
        ask(displayId, watch)
    }

    private fun ask(displayId: Int, watch: Watch) {
        if (watches[displayId] !== watch) return
        val askedAt = elapsedMs()
        val answer = screens.ask(displayId)
        val now = elapsedMs()
        val tookMs = now - askedAt
        if (answer != watch.last) log("Дисплей $displayId: $answer, ответ за $tookMs мс, с начала ${now - watch.startedAt} мс")
        if (answer == ScreenAnswer.BLANK) watch.sawBlank = true
        watch.silentSince = if (answer == ScreenAnswer.SILENT) watch.silentSince ?: askedAt else null
        val isHopeless = answer == ScreenAnswer.UNSUPPORTED || watch.silentSince.let { it != null && now - it >= SILENCE_MS }
        when {
            isHopeless -> onDrawn(displayId, null)
            answer == ScreenAnswer.SILENT || answer == watch.last -> Unit
            else -> onDrawn(displayId, answer == ScreenAnswer.DRAWN)
        }
        watch.last = answer
        // «Да» в первые секунды может относиться к прежнему размеру: экран приложения ещё не создан заново.
        val isSettled = answer == ScreenAnswer.DRAWN && (watch.sawBlank || now - watch.startedAt >= SETTLE_MS)
        if (isSettled || isHopeless) {
            watches -= displayId
            return
        }
        val pause = maxOf(pauseAfter(now - watch.startedAt), tookMs * RESPITE)
        executor.schedule({ ask(displayId, watch) }, pause, TimeUnit.MILLISECONDS)
    }

    companion object {
        const val SETTLE_MS = 6_000L

        /** Система столько времени не говорит ничего: приложения уже нет или отчёт закрыт. */
        const val SILENCE_MS = 30_000L

        /** Во сколько раз пауза длиннее ответа. */
        private const val RESPITE = 2

        fun pauseAfter(elapsedMs: Long): Long = when {
            elapsedMs < 10_000 -> 1_000
            elapsedMs < 60_000 -> 2_500
            else -> 10_000
        }
    }
}
