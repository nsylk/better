package dev.better.core.data.media

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException

/**
 * Играла ли музыка, когда машина уснула. Перед сном система может сама поставить плеер на паузу,
 * поэтому чужая пауза считается только через минуту: до неё процесс обычно не доживает.
 */
internal class PlayingMemory(private val scope: CoroutineScope, private val mark: File) {

    private var forgetting: Job? = null
    private var last: Boolean? = null

    val wasPlaying: Boolean get() = mark.exists()

    fun onState(isPlaying: Boolean) {
        if (isPlaying == last) return
        val hasStopped = last == true
        last = isPlaying
        forgetting?.cancel()
        if (isPlaying) set(true) else if (hasStopped) forgetting = scope.launch {
            delay(FORGET_AFTER_MS)
            set(false)
        }
    }

    /** Пауза кнопкой в лаунчере: продолжать не нужно. */
    fun onOwnerPaused() {
        forgetting?.cancel()
        set(false)
    }

    private fun set(isPlaying: Boolean) {
        try {
            mark.parentFile?.mkdirs()
            if (isPlaying) mark.createNewFile() else mark.delete()
        } catch (_: IOException) {
            // Без отметки музыка просто не продолжится сама.
        }
    }

    companion object {
        const val FORGET_AFTER_MS = 60_000L
    }
}
