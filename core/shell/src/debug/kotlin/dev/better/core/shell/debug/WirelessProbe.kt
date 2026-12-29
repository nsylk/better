package dev.better.core.shell.debug

import android.content.Context
import dev.better.core.shell.adb.AdbConnection
import dev.better.core.shell.adb.AdbKeys
import dev.better.core.shell.adb.AndroidWirelessDebugging
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import java.io.File

/**
 * Проверяет половину восстановления порта на живом adbd: включает беспроводную отладку, находит порт,
 * подключается по TLS и выполняет `id`. Порт 5555 при этом не трогает. В релиз не входит.
 */
object WirelessProbe {

    suspend fun run(context: Context): String {
        val system = AndroidWirelessDebugging(context)
        system.missingPermission?.let { return "нет разрешения $it" }
        if (!system.hasWifi) return "нет Wi-Fi"
        val wasEnabled = system.isEnabled
        system.setEnabled(true)
        val scope = CoroutineScope(Dispatchers.IO)
        try {
            var known: Int? = null
            for (attempt in 1..20) {
                delay(1_000)
                if (!system.isEnabled) return "система сняла переключатель: нужен ответ на запрос на экране"
                known = system.knownPort()
                if (known != null) break
            }
            val found = system.discoverPort(30_000)
            val port = known ?: found ?: return "порт не найден"
            val keys = AdbKeys.loadOrCreate(File(context.filesDir, "adb/key"))
            val connection = AdbConnection.open(port, keys, scope, allowTls = true) {}
            val answer = connection.run("id").text
            connection.close()
            return "свойство=$known, поиск в сети=$found, по TLS: $answer"
        } catch (error: Exception) {
            return "ошибка: $error"
        } finally {
            if (!wasEnabled) system.setEnabled(false)
            scope.cancel()
        }
    }
}
