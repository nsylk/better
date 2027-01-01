package dev.better.core.shell.adb

import android.content.Context
import android.provider.Settings
import android.util.Log
import java.io.File
import java.io.IOException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/**
 * Сколько включений машины подряд канал вернулся только после «Подключить». На Android 11 и 12 так бывает каждый раз,
 * если прошивка закрывает порт, см. [AllowedNetworks]. Включение, в котором канала не было вовсе, не считается.
 *
 * @param boot номер включения машины, меняется при каждой перезагрузке
 */
class ManualBoots internal constructor(private val file: File, private val boot: () -> Int) {

    /** Включение, о котором уже известно, и счёт вместе с ним. */
    private var counted: Int? = null
    private val _count = MutableStateFlow(0)
    val count: StateFlow<Int> = _count.asStateFlow()

    init {
        try {
            if (file.exists()) {
                val (boot, count) = file.readText().trim().split(' ').map { it.toInt() }
                counted = boot
                _count.value = count
            }
        } catch (error: IOException) {
            Log.w(TAG, "Счёт включений не прочитан", error)
        } catch (error: RuntimeException) {
            Log.w(TAG, "Счёт включений повреждён", error)
        }
    }

    /** Канал заработал. Решает первый раз за включение: лаунчер мог перезапуститься, а порт уже открыт. */
    @Synchronized
    internal fun onConnected(byOwner: Boolean) {
        val now = boot()
        if (counted == now) return
        counted = now
        _count.value = if (byOwner) _count.value + 1 else 0
        try {
            file.parentFile?.mkdirs()
            file.writeText("$now ${_count.value}")
        } catch (error: IOException) {
            Log.w(TAG, "Счёт включений не записан", error)
        }
    }

    companion object {
        private const val TAG = "BetterAdb"

        fun create(context: Context) = ManualBoots(File(context.filesDir, "adb/boots")) { bootCount(context) }

        internal fun bootCount(context: Context): Int =
            Settings.Global.getInt(context.contentResolver, Settings.Global.BOOT_COUNT, 0)
    }
}
