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

/**
 * Трек, которым управляют кнопки. Пока второе приложение запускается или уже не ответило, это трек первого.
 * Пауза при запуске видна сразу, хотя плеер подтверждает её долей секунды позже.
 */
val MediaState.track: MediaState.Active?
    get() = when (this) {
        is MediaState.Active -> this
        is MediaState.Starting -> paused?.copy(isPlaying = false, isBuffering = false)
        is MediaState.Failed -> returned
        MediaState.Loading, MediaState.NoAccess, is MediaState.Idle -> null
    }

fun musicState(media: MediaState, players: List<MediaPlayer>, canStartHidden: Boolean): MusicState {
    val starting = (media as? MediaState.Starting)?.packageName
    val failed = (media as? MediaState.Failed)?.packageName
    val track = media.track
    return when {
        media is MediaState.Loading -> MusicState.Loading
        media is MediaState.NoAccess -> MusicState.NoAccess
        media is MediaState.Idle && media.packageName == null -> MusicState.NoApps
        track == null -> MusicState.Choose(players, starting, failed, opensFullscreen = !canStartHidden)
        else -> MusicState.Track(
            // Кольцо стоит у приложения, чей трек на экране.
            sources = players.map { it.copy(isSelected = it.packageName == track.packageName) },
            title = track.title,
            artist = track.artist,
            artwork = track.artwork,
            isPlaying = track.isPlaying,
            isBuffering = track.isBuffering,
            canPrevious = track.canSkipPrevious,
            canNext = track.canSkipNext,
            progress = track.progress?.takeIf { (it.durationMs ?: 0) > 0 },
            canSeek = track.canSeek,
            starting = starting,
            failed = failed,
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
