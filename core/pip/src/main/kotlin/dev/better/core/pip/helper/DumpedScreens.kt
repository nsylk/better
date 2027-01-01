package dev.better.core.pip.helper

import android.annotation.SuppressLint
import android.os.IBinder
import android.os.ParcelFileDescriptor
import java.io.IOException

/**
 * Признак `reportedDrawn` из отчёта системы об экранах, то же, что `dumpsys activity activities`. Другого способа
 * узнать о первом кадре чужого окна нет. Работает только под UID shell.
 */
@SuppressLint("PrivateApi")
internal class DumpedScreens(private val log: (String) -> Unit) : DrawnScreens {

    private val service: IBinder? by lazy {
        Class.forName("android.os.ServiceManager").getMethod("getService", String::class.java)
            .invoke(null, "activity") as? IBinder
    }

    override fun ask(displayId: Int): ScreenAnswer = try {
        service?.let { read(it, displayId) } ?: ScreenAnswer.SILENT
    } catch (error: IOException) {
        log("Отчёт об экранах не прочитан: $error")
        ScreenAnswer.SILENT
    } catch (error: Exception) {
        log("Отчёт об экранах недоступен: ${error.cause ?: error}")
        ScreenAnswer.SILENT
    }

    private fun read(service: IBinder, displayId: Int): ScreenAnswer {
        val (input, output) = ParcelFileDescriptor.createPipe()
        // Чтение обрывается на нужной строке: остальной отчёт система тогда не дописывает.
        return ParcelFileDescriptor.AutoCloseInputStream(input).bufferedReader().use { report ->
            output.use { service.dumpAsync(it.fileDescriptor, arrayOf("activities")) }
            topDrawn(report.lineSequence(), displayId)
        }
    }

    companion object {
        private val DISPLAY = Regex("""^Display #(\d+)\b""")
        private val SCREEN = Regex("""^\s*\* Hist\s+#\d+: ActivityRecord""")
        private val DRAWN = Regex("""\breportedDrawn=(true|false)\b""")

        /** Экраны перечислены сверху вниз, нужен первый. Стартовую заставку самой системы признак не считает. */
        fun topDrawn(lines: Sequence<String>, displayId: Int): ScreenAnswer {
            var isHere = false
            var isTop = false
            // Экран приложения уже найден, но признака в нём не оказалось.
            fun withoutSign() = if (isTop) ScreenAnswer.UNSUPPORTED else ScreenAnswer.SILENT
            for (line in lines) {
                val display = DISPLAY.find(line)
                when {
                    display != null -> {
                        if (isHere) return withoutSign()
                        isHere = display.groupValues[1].toInt() == displayId
                    }
                    !isHere -> Unit
                    SCREEN.containsMatchIn(line) -> if (isTop) return ScreenAnswer.UNSUPPORTED else isTop = true
                    isTop -> DRAWN.find(line)?.let {
                        return if (it.groupValues[1].toBoolean()) ScreenAnswer.DRAWN else ScreenAnswer.BLANK
                    }
                }
            }
            return withoutSign()
        }
    }
}
