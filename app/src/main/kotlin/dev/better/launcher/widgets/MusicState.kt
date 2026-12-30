package dev.better.launcher.widgets

import android.graphics.Bitmap
import dev.better.core.data.media.MediaPlayer
import dev.better.core.data.media.MediaProgress
import dev.better.core.data.media.MediaState

/** Что показывает виджет «Музыка». */
sealed interface MusicState {

    data object Loading : MusicState

    /** Нет доступа к плееру. */
    data object NoAccess : MusicState

    /** Не установлено ни одно приложение из списка источников. */
    data object NoApps : MusicState

    /**
     * Ничего не играет: владелец выбирает, что включить. С [current] музыка уже есть, и выбор открыт поверх трека.
     *
     * @param starting пакет приложения, которое запускается сейчас
     * @param failed приложение не заиграло за отведённое время. Само оно не открывается, чтобы не закрыть карту на ходу
     * @param current приложение, к треку которого можно вернуться
     * @param opensFullscreen без канала к системе плеер не запустить незаметно, он откроется на весь экран
     */
    data class Choose(
        val sources: List<MediaPlayer>,
        val starting: String? = null,
        val failed: String? = null,
        val current: String? = null,
        val isCurrentPlaying: Boolean = false,
        val opensFullscreen: Boolean = false,
    ) : MusicState {
        /** Касание строки открывает приложение на весь экран, а не включает музыку незаметно. */
        fun opensFullscreen(source: MediaPlayer): Boolean = opensFullscreen || source.packageName == failed
    }

    /**
     * @param starting второе приложение запускается, трек первого пока на паузе
     * @param failed второе приложение не ответило, и первое продолжило само
     * @param progress `null` у эфира: длительности нет, и блок хода скрыт
     */
    data class Track(
        val sources: List<MediaPlayer>,
        val title: String?,
        val artist: String?,
        val artwork: Bitmap?,
        val isPlaying: Boolean,
        val isBuffering: Boolean,
        val canPrevious: Boolean,
        val canNext: Boolean,
        val progress: MediaProgress?,
        val canSeek: Boolean,
        val starting: String? = null,
        val failed: String? = null,
    ) : MusicState {
        /** Одно приложение выбирать не из чего. */
        val hasChoice: Boolean get() = sources.size > 1

        val selected: MediaPlayer? get() = sources.find { it.isSelected }

        /** Экран выбора поверх трека. Открывается, только когда второе приложение не ответило. */
        val choice: Choose?
            get() = failed?.let { Choose(sources, failed = it, current = selected?.packageName, isCurrentPlaying = isPlaying) }
    }
}

fun musicState(media: MediaState, players: List<MediaPlayer>, canStartHidden: Boolean): MusicState {
    fun choose(starting: String? = null, failed: String? = null) =
        MusicState.Choose(players, starting, failed, opensFullscreen = !canStartHidden)
    return when (media) {
        MediaState.Loading -> MusicState.Loading
        MediaState.NoAccess -> MusicState.NoAccess
        is MediaState.Idle -> if (media.packageName == null) MusicState.NoApps else choose()
        is MediaState.Starting -> choose(starting = media.packageName)
        is MediaState.Failed -> choose(failed = media.packageName)
        is MediaState.Active -> MusicState.Track(
            sources = players,
            title = media.title,
            artist = media.artist,
            artwork = media.artwork,
            isPlaying = media.isPlaying,
            isBuffering = media.isBuffering,
            canPrevious = media.canSkipPrevious,
            canNext = media.canSkipNext,
            progress = media.progress?.takeIf { (it.durationMs ?: 0) > 0 },
            canSeek = media.canSeek,
        )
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
