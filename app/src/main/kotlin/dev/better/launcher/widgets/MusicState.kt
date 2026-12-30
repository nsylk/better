package dev.better.launcher.widgets

import android.graphics.Bitmap
import dev.better.core.shell.ComponentRef

/** Музыкальное приложение, которое умеет показывать виджет. */
data class MusicSource(val app: ComponentRef, val name: String, val isSelected: Boolean = false)

/** Ход трека. Плеер сообщает только перемены, место между ними считается по часам. */
interface TrackProgress {
    val durationMs: Long

    /** @param now время с включения, `SystemClock.elapsedRealtime()` */
    fun positionAt(now: Long): Long
}

/** Что показывает виджет «Музыка». */
sealed interface MusicState {

    data object Loading : MusicState

    /** Нет доступа к плееру. */
    data object NoAccess : MusicState

    /** Не установлено ни одно приложение из списка источников. */
    data object NoApps : MusicState

    /**
     * Ничего не играет: владелец выбирает, что включить.
     *
     * @param starting приложение, которое запускается сейчас
     * @param failed приложение не заиграло за отведённое время. Само оно не открывается, чтобы не закрыть карту на ходу
     * @param opensFullscreen без канала к системе плеер не запустить незаметно, он откроется на весь экран
     */
    data class Choose(
        val sources: List<MusicSource>,
        val starting: ComponentRef? = null,
        val failed: ComponentRef? = null,
        val opensFullscreen: Boolean = false,
    ) : MusicState {
        /** Касание строки открывает приложение на весь экран, а не включает музыку незаметно. */
        fun opensFullscreen(source: MusicSource): Boolean = opensFullscreen || source.app == failed
    }

    /** @param progress `null` у эфира: длительности нет, и блок хода скрыт */
    data class Track(
        val sources: List<MusicSource>,
        val title: String?,
        val artist: String?,
        val artwork: Bitmap?,
        val isPlaying: Boolean,
        val isBuffering: Boolean,
        val canPrevious: Boolean,
        val canNext: Boolean,
        val progress: TrackProgress?,
        val canSeek: Boolean,
    ) : MusicState {
        /** Одно приложение выбирать не из чего. */
        val hasChoice: Boolean get() = sources.size > 1
    }
}

/** Место в треке, `1:24` или `1:02:05`. */
fun trackTime(ms: Long): String {
    val total = (ms / 1_000).coerceAtLeast(0)
    val seconds = (total % 60).toString().padStart(2, '0')
    val hours = total / 3_600
    val minutes = total / 60 % 60
    return if (hours > 0) "$hours:${minutes.toString().padStart(2, '0')}:$seconds" else "$minutes:$seconds"
}
