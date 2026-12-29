// Порядок восстановления порта и поиск порта беспроводной отладки перенесены из BYDMate
// (https://github.com/AndyShaman/BYDMate, коммит 06ecc00, файлы AdbRestoreManager.kt, AdbRestoreSystem.kt).
// Copyright AndyShaman. Лицензия GPL-3.0-or-later, см. LICENSE в корне.
package dev.better.core.shell.adb

import android.content.Context
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import java.io.IOException

/**
 * Возвращает порт 5555 после перезагрузки ГУ. На прошивках «2606» он закрывается каждый раз,
 * а без него нет ни слотов, ни данных машины.
 *
 * Путь штатный для Android: включить беспроводную отладку, подключиться к её порту тем же ключом,
 * который владелец уже подтвердил, и попросить adbd открыть 5555. Потом беспроводная отладка
 * возвращается в прежнее состояние.
 */
class AdbPortRecovery internal constructor(
    private val system: WirelessDebugging,
    private val classicPort: Int = LocalAdbBackend.DEFAULT_PORT,
) {
    internal enum class Result {
        RESTORED,

        /** Android 10 и старше, нет разрешения или Wi-Fi. Без них путь закрыт. */
        IMPOSSIBLE,

        /** На экране ГУ системный запрос беспроводной отладки, его должен подтвердить владелец. */
        NEEDS_CONFIRMATION,
        FAILED,
    }

    /** Разрешение, которое лаунчер выдаёт себе сам, пока канал ещё жив. */
    internal val missingPermission: String? get() = system.missingPermission

    internal suspend fun restore(keys: AdbKeys, scope: CoroutineScope): Result {
        if (!system.isSupported || system.missingPermission != null || !system.hasWifi) {
            Log.i(TAG, "Порт не вернуть: Android ${system.isSupported}, права ${system.missingPermission}, Wi-Fi ${system.hasWifi}")
            return Result.IMPOSSIBLE
        }
        val wasEnabled = system.isEnabled
        if (!wasEnabled && !system.setEnabled(true)) return Result.FAILED
        try {
            val port = awaitPort() ?: run {
                // Система сама снимает переключатель, пока владелец не разрешил отладку в этой сети.
                return if (system.isEnabled) Result.FAILED else Result.NEEDS_CONFIRMATION
            }
            requestClassicPort(port, keys, scope)
            return if (awaitClassicPort()) Result.RESTORED else Result.FAILED
        } catch (error: IOException) {
            Log.w(TAG, "Порт не восстановлен", error)
            return Result.FAILED
        } finally {
            if (!wasEnabled) system.setEnabled(false)
        }
    }

    private suspend fun awaitPort(): Int? {
        repeat(PORT_CHECKS) {
            delay(CHECK_EVERY_MS)
            if (!system.isEnabled) return null
            system.knownPort()?.let { return it }
        }
        return system.discoverPort(DISCOVERY_MS)
    }

    private suspend fun requestClassicPort(port: Int, keys: AdbKeys, scope: CoroutineScope) {
        val connection = AdbConnection.open(port, keys, scope, allowTls = true) {}
        try {
            Log.i(TAG, "adbd: ${connection.service("tcpip:$classicPort")}")
        } catch (_: IOException) {
            // adbd перезапускается и может оборвать ответ. Решает то, откроется ли порт.
        } finally {
            connection.close()
        }
    }

    private suspend fun awaitClassicPort(): Boolean {
        repeat(PORT_CHECKS) {
            delay(CHECK_EVERY_MS)
            if (system.isListening(classicPort)) return true
        }
        return false
    }

    companion object {
        private const val TAG = "BetterAdb"
        private const val CHECK_EVERY_MS = 500L
        private const val PORT_CHECKS = 12
        private const val DISCOVERY_MS = 20_000L

        fun create(context: Context) = AdbPortRecovery(AndroidWirelessDebugging(context.applicationContext))
    }
}

/** Системная сторона восстановления: настройки, сеть, поиск порта. */
internal interface WirelessDebugging {
    /** Беспроводная отладка появилась в Android 11. */
    val isSupported: Boolean
    val missingPermission: String?

    /** Без Wi-Fi Android не включает беспроводную отладку. */
    val hasWifi: Boolean
    val isEnabled: Boolean
    fun setEnabled(enabled: Boolean): Boolean

    /** Порт, который adbd сам пишет в системное свойство. Есть не на всех прошивках. */
    fun knownPort(): Int?

    /** Поиск порта по объявлению в локальной сети. Чужие устройства отбрасываются. */
    suspend fun discoverPort(timeoutMs: Long): Int?

    suspend fun isListening(port: Int): Boolean
}
