package dev.better.core.shell.adb

import android.util.Log
import java.io.File
import java.io.IOException
import java.security.MessageDigest

/**
 * Сети Wi-Fi, в которых владелец навсегда разрешил беспроводную отладку. В них порт возвращается без запроса системы,
 * в остальных запрос появится, и вызывать его без спроса нельзя: машина может ехать.
 *
 * Хранятся только отпечатки: по файлу не узнать, где бывала машина.
 */
internal class AllowedNetworks(private val file: File) {

    private val prints: MutableSet<String> by lazy {
        try {
            if (file.exists()) file.readLines().filterTo(linkedSetOf()) { it.isNotBlank() } else linkedSetOf()
        } catch (error: IOException) {
            Log.w(TAG, "Разрешённые сети не прочитаны", error)
            linkedSetOf()
        }
    }

    /** @param network приметы сети, от точной к грубой. Решает самая точная из известных сейчас. */
    @Synchronized
    fun contains(network: List<String>): Boolean = network.firstOrNull()?.let { print(it) in prints } == true

    @Synchronized
    fun add(network: List<String>) = change { it.addAll(network.map(::print)) }

    @Synchronized
    fun remove(network: List<String>) = change { it.removeAll(network.map(::print).toSet()) }

    private fun change(block: (MutableSet<String>) -> Boolean) {
        if (!block(prints)) return
        while (prints.size > LIMIT) prints.remove(prints.first())
        try {
            file.parentFile?.mkdirs()
            file.writeText(prints.joinToString("\n"))
        } catch (error: IOException) {
            Log.w(TAG, "Разрешённые сети не записаны", error)
        }
    }

    private fun print(mark: String): String =
        MessageDigest.getInstance("SHA-256").digest(mark.toByteArray()).joinToString("") { "%02x".format(it) }

    private companion object {
        const val TAG = "BetterAdb"
        const val LIMIT = 64
    }
}
