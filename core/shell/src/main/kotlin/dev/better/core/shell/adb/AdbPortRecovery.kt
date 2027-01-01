// Порядок восстановления порта и поиск порта беспроводной отладки перенесены из BYDMate
// (https://github.com/AndyShaman/BYDMate, коммит 06ecc00, файлы AdbRestoreManager.kt, AdbRestoreSystem.kt).
// Copyright AndyShaman. Лицензия GPL-3.0-or-later, см. LICENSE в корне.
package dev.better.core.shell.adb

import android.content.Context
import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import java.io.File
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
    private val allowed: AllowedNetworks,
    private val guard: RecoveryGuard,
    private val classicPort: Int = LocalAdbBackend.DEFAULT_PORT,
) {
    internal enum class Result {
        RESTORED,

        /** Android 10 и старше, нет разрешения или Wi-Fi. Без них путь закрыт. */
        IMPOSSIBLE,

        /** На экране ГУ системный запрос беспроводной отладки, его должен подтвердить владелец. */
        NEEDS_CONFIRMATION,

        /** Без владельца нельзя: система задаст вопрос или прошлый возврат оборвался. Ничего не переключалось. */
        NOT_ALLOWED_HERE,
        FAILED,
    }

    /** Разрешение, которое лаунчер выдаёт себе сам, пока канал ещё жив. */
    internal val missingPermission: String? get() = system.missingPermission

    /** Почему порт не вернуть и с Wi-Fi, для журнала. `null` — такой причины нет. */
    internal val obstacle: String?
        get() = when {
            !system.isSupported -> "нужен Android 11"
            system.missingPermission != null -> "нет разрешения ${system.missingPermission}"
            else -> null
        }

    /** Через Wi-Fi возвращается порт. Первое значение приходит сразу. */
    internal val wifi: Flow<WifiLink> get() = system.wifi

    /** Начать возврат может только владелец: система спросит его, или прошлый возврат оборвался, см. [RecoveryGuard]. */
    internal val needsOwner: Boolean
        get() = !system.isEnabled && (guard.wasCut || !allowed.contains(system.networkMarks()))

    /**
     * Запоминает сеть, если [isAllowed] подтвердит, что владелец разрешил её навсегда.
     *
     * Известную не проверяет, даже если её разрешили до перезагрузки: отчёт системы показывает файл, а не то, что она
     * из него прочитала, и первое время после загрузки расходится с её памятью.
     */
    internal suspend fun remember(isAllowed: suspend () -> Boolean) {
        val network = system.networkMarks()
        if (network.isNotEmpty() && !allowed.knows(network) && isAllowed()) allowed.add(network)
    }

    /** Владелец разрешил беспроводную отладку, пусть и позже, чем лаунчер спросил. */
    internal val isAllowed: Boolean get() = system.isEnabled

    /**
     * @param isOurs беспроводная отладка уже включена, но по запросу самого лаунчера: владелец ответил на него позже.
     * Включённую владельцем выключать нельзя.
     * @param mayAsk можно показать запрос системы: владелец сам нажал «Подключить»
     */
    internal suspend fun restore(
        keys: AdbKeys,
        scope: CoroutineScope,
        mayAsk: Boolean,
        isOurs: Boolean = false,
    ): Result {
        if (obstacle != null || !system.hasWifi) return Result.IMPOSSIBLE
        val wasEnabled = system.isEnabled
        val network = system.networkMarks()
        if (!wasEnabled && !mayAsk && needsOwner) return Result.NOT_ALLOWED_HERE
        var isOpenedByUs = isOurs
        var isRestored = false
        guard.begin()
        try {
            if (!wasEnabled) {
                if (!system.setEnabled(true)) return Result.FAILED
                isOpenedByUs = true
            }
            val port = awaitPort() ?: run {
                // Система сама снимает переключатель, пока владелец не разрешил отладку в этой сети.
                if (system.isEnabled) return Result.FAILED
                allowed.onAsked(network)
                return Result.NEEDS_CONFIRMATION
            }
            requestClassicPort(port, keys, scope)
            // Просьба передана, дальше отладка не нужна: чем она короче, тем меньше шанс попасть на обрыв Wi-Fi.
            if (isOpenedByUs) system.setEnabled(false)
            isOpenedByUs = false
            if (!awaitClassicPort()) return Result.FAILED
            // Включилась без вопроса: владелец разрешил эту сеть навсегда.
            if (!wasEnabled) allowed.onNotAsked(network)
            isRestored = true
            return Result.RESTORED
        } catch (error: IOException) {
            Log.w(TAG, "Порт не восстановлен", error)
            return Result.FAILED
        } finally {
            if (isOpenedByUs) system.setEnabled(false)
            guard.end(isRestored)
        }
    }

    private suspend fun awaitPort(): Int? {
        repeat(WIRELESS_CHECKS) {
            delay(WIRELESS_CHECK_MS)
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
        private const val WIRELESS_CHECK_MS = 200L
        private const val WIRELESS_CHECKS = 30
        private const val DISCOVERY_MS = 20_000L

        fun create(context: Context) = AdbPortRecovery(
            AndroidWirelessDebugging(context.applicationContext),
            AllowedNetworks(
                file = File(context.filesDir, "adb/networks"),
                boot = { ManualBoots.bootCount(context) },
                outlivesByDefault = Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU,
            ),
            RecoveryGuard(File(context.filesDir, "adb/recovering")),
        )
    }
}

/** @property network номер сети, у каждого подключения свой, `null` — Wi-Fi не подключён. */
internal data class WifiLink(val isOn: Boolean, val network: Long?)

/** Системная сторона восстановления: настройки, сеть, поиск порта. */
internal interface WirelessDebugging {
    /** Беспроводная отладка появилась в Android 11. */
    val isSupported: Boolean
    val missingPermission: String?

    /** Без Wi-Fi Android не включает беспроводную отладку. */
    val hasWifi: Boolean

    val wifi: Flow<WifiLink>

    /** По чему узнать текущую сеть, от точной приметы к грубой. Пусто, если сети нет. */
    fun networkMarks(): List<String>
    val isEnabled: Boolean
    fun setEnabled(enabled: Boolean): Boolean

    /** Порт, который adbd сам пишет в системное свойство. Есть не на всех прошивках. */
    fun knownPort(): Int?

    /** Поиск порта по объявлению в локальной сети. Чужие устройства отбрасываются. */
    suspend fun discoverPort(timeoutMs: Long): Int?

    suspend fun isListening(port: Int): Boolean
}
