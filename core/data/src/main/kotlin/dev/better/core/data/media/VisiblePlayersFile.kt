package dev.better.core.data.media

import android.util.Log
import java.io.File
import java.io.IOException

/** Список в файле: проверка погашенным дисплеем прерывает музыку, повторять её после каждого сна незачем. */
internal class VisiblePlayersFile(private val file: File) : VisiblePlayers {

    private val names: MutableSet<String> by lazy {
        try {
            file.readLines().filterTo(mutableSetOf()) { it.isNotBlank() }
        } catch (_: IOException) {
            mutableSetOf()
        }
    }

    override fun contains(packageName: String): Boolean = packageName in names

    override fun add(packageName: String) {
        if (!names.add(packageName)) return
        try {
            file.parentFile?.mkdirs()
            file.writeText(names.joinToString("\n"))
        } catch (error: IOException) {
            Log.w("BetterMedia", "Список плееров не записан", error)
        }
    }
}
