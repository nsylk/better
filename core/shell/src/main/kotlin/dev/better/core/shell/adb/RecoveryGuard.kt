package dev.better.core.shell.adb

import android.util.Log
import java.io.File
import java.io.IOException

/**
 * Считает возвраты порта, которые оборвались вместе с лаунчером или всей системой.
 *
 * Пока включена беспроводная отладка, обрыв Wi-Fi может уронить Android 12 целиком: его `AdbDebuggingManager`
 * не ждёт сети без адреса. Поднявшись, лаунчер не должен начать то же самое снова: дальше решает владелец.
 * Счёт переживает перезагрузку, сбрасывает его только удачный возврат.
 */
internal class RecoveryGuard(private val file: File) {

    private var cuts = 0

    /** Последние возвраты обрывались: сам лаунчер больше не пробует. */
    val wasCut: Boolean @Synchronized get() = cuts > 0

    init {
        try {
            if (file.exists()) {
                val parts = file.readText().trim().split(' ')
                cuts = parts[0].toIntOrNull() ?: 0
                if (parts.getOrNull(1) == RUNNING) {
                    cuts++
                    Log.w(TAG, "Возврат порта оборвался, подряд: $cuts")
                    write(isRunning = false)
                }
            }
        } catch (error: IOException) {
            Log.w(TAG, "Счёт оборванных возвратов не прочитан", error)
        }
    }

    @Synchronized
    fun begin() = write(isRunning = true)

    @Synchronized
    fun end(isRestored: Boolean) {
        if (isRestored) cuts = 0
        write(isRunning = false)
    }

    private fun write(isRunning: Boolean) {
        try {
            file.parentFile?.mkdirs()
            file.writeText(if (isRunning) "$cuts $RUNNING" else "$cuts")
        } catch (error: IOException) {
            Log.w(TAG, "Счёт оборванных возвратов не записан", error)
        }
    }

    private companion object {
        const val TAG = "BetterAdb"
        const val RUNNING = "running"
    }
}
