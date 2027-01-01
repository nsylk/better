package dev.better.core.shell.adb

import android.util.Log
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * Сети Wi-Fi, в которых владелец навсегда разрешил беспроводную отладку. В них порт возвращается без запроса системы,
 * в остальных запрос появится, и вызывать его без спроса нельзя: машина может ехать.
 *
 * «Навсегда» на Android 11 и 12 значит «до перезагрузки»: при загрузке система неверно читает свой список сетей и
 * получает пустой (`AdbKeyStore.getTrustedNetworks`, исправлено в Android 13). Поэтому запись действует, пока машину
 * не перезагрузили. Дольше ей верят, только если система хоть раз не спросила после перезагрузки: прошивка могла
 * ошибку исправить.
 *
 * Хранятся только отпечатки: по файлу не узнать, где бывала машина.
 *
 * @param boot номер включения машины, меняется при каждой перезагрузке
 * @param outlivesByDefault верить ли записям после перезагрузки, пока машина не показала, как она поступает
 */
internal class AllowedNetworks(
    private val file: File,
    private val boot: () -> Int,
    private val outlivesByDefault: Boolean,
) {
    /** Отпечаток и номер включения, в котором разрешение подтвердилось. */
    private val prints = linkedMapOf<String, Int>()

    /** Переживает ли разрешение перезагрузку. `null`, пока неизвестно. */
    private var outlives: Boolean? = null

    private var isRead = false

    private fun read() {
        if (isRead) return
        isRead = true
        try {
            if (!file.exists()) return
            file.readLines().map { it.split(' ') }.forEach { parts ->
                when {
                    parts[0] == OUTLIVES -> outlives = parts.getOrNull(1)?.toBooleanStrictOrNull()
                    parts[0].isNotBlank() -> prints[parts[0]] = parts.getOrNull(1)?.toIntOrNull() ?: UNKNOWN_BOOT
                }
            }
        } catch (error: IOException) {
            Log.w(TAG, "Разрешённые сети не прочитаны", error)
        }
    }

    /** @param network приметы сети, от точной к грубой. Решает самая точная из известных сейчас. */
    @Synchronized
    fun contains(network: List<String>): Boolean {
        read()
        val allowedIn = prints[print(network.firstOrNull() ?: return false)] ?: return false
        return allowedIn == boot() || (outlives ?: outlivesByDefault)
    }

    /** Сеть разрешали, но, возможно, до перезагрузки. */
    @Synchronized
    fun knows(network: List<String>): Boolean {
        read()
        return network.firstOrNull()?.let { print(it) in prints } == true
    }

    /** Система включила отладку и не спросила. Если сеть разрешали до перезагрузки, разрешение её пережило. */
    @Synchronized
    fun onNotAsked(network: List<String>) {
        if (isFromEarlierBoot(network)) outlives = true
        add(network)
    }

    /** Система спросила. Если сеть разрешали до перезагрузки, разрешение её не пережило. */
    @Synchronized
    fun onAsked(network: List<String>) {
        if (isFromEarlierBoot(network)) outlives = false
        network.forEach { prints.remove(print(it)) }
        write()
    }

    @Synchronized
    fun add(network: List<String>) {
        read()
        network.forEach {
            // Повторно добавленная сеть — самая свежая.
            prints.remove(print(it))
            prints[print(it)] = boot()
        }
        while (prints.size > LIMIT) prints.remove(prints.keys.first())
        write()
    }

    private fun isFromEarlierBoot(network: List<String>): Boolean {
        read()
        return network.firstOrNull()?.let { prints[print(it)] }?.let { it != boot() } == true
    }

    private fun write() {
        try {
            file.parentFile?.mkdirs()
            val known = outlives?.let { listOf("$OUTLIVES $it") }.orEmpty()
            file.writeText((known + prints.map { (print, boot) -> "$print $boot" }).joinToString("\n"))
        } catch (error: IOException) {
            Log.w(TAG, "Разрешённые сети не записаны", error)
        }
    }

    private fun print(mark: String): String =
        MessageDigest.getInstance("SHA-256").digest(mark.toByteArray()).joinToString("") {
            // Без format: он дорог, а отпечаток считается, пока лаунчер запускается.
            (it.toInt() and 0xff).toString(16).padStart(2, '0')
        }

    private companion object {
        const val TAG = "BetterAdb"
        const val OUTLIVES = "outlives"
        const val UNKNOWN_BOOT = -1
        const val LIMIT = 64
    }
}
