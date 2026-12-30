package dev.better.core.data.access

import android.content.Context
import android.os.Process
import android.util.Log
import java.io.File
import java.io.IOException
import java.time.Instant

/**
 * После сбоя стороннего домашнего экрана Android снимает с него привязку к кнопке «Домой».
 * Одного сбоя достаточно, чтобы после сна машины открылся штатный экран.
 *
 * Поэтому одиночный сбой до системы не доходит: процесс завершается сам, и домашний экран
 * поднимается заново. Сбои подряд передаются системе: это выход из неисправного лаунчера.
 *
 * Текст последнего сбоя лежит в `Android/data/<пакет>/files/crash.txt`: оттуда его читает `adb`
 * и в сборке для машины. Внутренняя папка доступна только в отладочной.
 */
internal class CrashGuard(
    private val dir: File,
    private val system: Thread.UncaughtExceptionHandler?,
    /** Вызывается только при сбое: обращение к внешней памяти замедляло бы старт. */
    private val report: () -> File?,
    private val now: () -> Long = System::currentTimeMillis,
    private val restart: () -> Unit = { Process.killProcess(Process.myPid()) },
) : Thread.UncaughtExceptionHandler {

    override fun uncaughtException(thread: Thread, error: Throwable) {
        Log.e(TAG, "Сбой в потоке ${thread.name}", error)
        if (isSingle(thread, error)) restart() else system?.uncaughtException(thread, error)
    }

    private fun isSingle(thread: Thread, error: Throwable): Boolean = try {
        dir.mkdirs()
        val crashes = recentCrashes() + now()
        File(dir, TIMES).writeText(crashes.joinToString("\n"))
        writeReport("${Instant.ofEpochMilli(now())} ${thread.name}\n${error.stackTraceToString()}")
        crashes.size < LIMIT
    } catch (_: IOException) {
        // Счёт сбоев вести негде: безопаснее отдать его системе.
        false
    }

    /** Без текста обойтись можно: сбой уже посчитан, решение от записи не зависит. */
    private fun writeReport(text: String) {
        try {
            report()?.writeText(text)
        } catch (failure: IOException) {
            Log.w(TAG, "Текст сбоя не записан", failure)
        }
    }

    /** Сбои идут подряд, система уже показала выбор домашнего экрана. */
    fun isLooping(): Boolean = recentCrashes().size >= LIMIT

    /** Часы ГУ после включения могут прыгнуть, поэтому время из будущего не считается. */
    private fun recentCrashes(): List<Long> = try {
        File(dir, TIMES).readLines().mapNotNull(String::toLongOrNull).filter { now() - it in 0 until WINDOW_MS }
    } catch (_: IOException) {
        emptyList()
    }

    companion object {
        const val LIMIT = 3
        const val WINDOW_MS = 5 * 60_000L
        private const val TAG = "BetterCrash"
        private const val TIMES = "times"
        private const val REPORT = "crash.txt"

        fun install(context: Context): CrashGuard =
            CrashGuard(
                dir = File(context.filesDir, "crash"),
                system = Thread.getDefaultUncaughtExceptionHandler(),
                report = { context.getExternalFilesDir(null)?.let { File(it, REPORT) } },
            ).also(Thread::setDefaultUncaughtExceptionHandler)
    }
}
