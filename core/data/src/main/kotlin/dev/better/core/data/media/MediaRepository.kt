package dev.better.core.data.media

import android.graphics.Bitmap
import dev.better.core.shell.ComponentRef
import kotlinx.coroutines.flow.StateFlow

/**
 * Музыка через системные медиасессии: мини-плеер при раскрытой карте и музыкальный виджет.
 *
 * Плееру не нужно окно в слоте. Если он не запущен, «играть» поднимает его без окна. Не ответил —
 * [MediaState.Failed], карту он сам не закрывает. Нет канала ADB — касание сразу открывает его на весь экран.
 *
 * Пока «Музыка» есть среди виджетов слота, учитываются только [MusicSources]. Без неё — любой плеер.
 */
interface MediaRepository {
    /** Плеер, которым управляют кнопки. Играющий важнее выбранного: из двух — начавший последним. */
    val state: StateFlow<MediaState>

    /** Установленные [MusicSources] по порядку. Пусто — музыкальных приложений нет или список ещё читается. */
    val players: StateFlow<List<MediaPlayer>>

    /** `false` — канала ADB нет, без окна плеер не поднять: касание источника откроет его на весь экран. */
    val canStartHidden: StateFlow<Boolean>

    /** Пауза или «играть». Пока плеер поднимается, отменяет запуск, а музыка, которая играла до него, продолжается. */
    fun playPause()

    fun next()

    fun previous()

    fun seekTo(positionMs: Long)

    /**
     * Касание источника. Играла музыка — она сразу встаёт на паузу, играет этот. Он не ответил — прежняя
     * продолжается сама с того же места. На экране трек на паузе —
     * источник только показывается. Ничего не открыто — источник запускается. Касание того, который
     * поднимается, отменяет запуск: на экране снова прежний трек, на паузе. Касание другого запускает другой.
     * Прежний плеер заиграл сам, например с руля, — запуск тоже отменяется. Выбор сохраняется.
     */
    fun select(packageName: String)
}

data class MediaPlayer(
    val packageName: String,
    val name: String,
    /** Для запуска на весь экран через `InstalledAppsRepository.launch`: плеер откроется там, где остановились. */
    val component: ComponentRef,
    val isPlaying: Boolean,
    /** Показан в виджете. */
    val isSelected: Boolean,
)

sealed interface MediaState {
    /** Список приложений ещё не прочитан, доли секунды после запуска. */
    data object Loading : MediaState

    /** Нет доступа к уведомлениям. Действие: раздел «Доступ» в настройках. */
    data object NoAccess : MediaState

    /** Ничего не открыто. [packageName] запустит кнопка «играть», `null` — ни один источник не установлен. */
    data class Idle(val packageName: String?) : MediaState

    /**
     * Плеер поднимается без окна, обычно несколько секунд.
     *
     * @param paused трек, который играл до касания другого источника. Обновляется, кнопки управляют им
     */
    data class Starting(val packageName: String, val paused: Active? = null) : MediaState

    /**
     * Плеер не заиграл за отведённое время, до 14 с. Держится, пока не заиграет другая музыка или не тронут источник.
     * Открыть его на весь экран: `InstalledAppsRepository.launch`.
     *
     * @param returned трек, который играл до касания и продолжился сам. Обновляется, кнопки управляют им
     */
    data class Failed(val packageName: String, val returned: Active? = null) : MediaState

    data class Active(
        val packageName: String,
        val title: String?,
        val artist: String?,
        /** До 720 px по стороне. Может прийти позже трека, если плеер отдаёт её ссылкой. */
        val artwork: Bitmap?,
        val isPlaying: Boolean,
        val canSkipNext: Boolean,
        val canSkipPrevious: Boolean,
        /** `null`, если плеер не сообщает места. Без [MediaProgress.durationMs] это эфир. */
        val progress: MediaProgress? = null,
        val canSeek: Boolean = false,
        /** Играет, но ждёт сеть: дуга вокруг кнопки паузы. */
        val isBuffering: Boolean = false,
    ) : MediaState
}

/** Ход трека. Плеер сообщает его только при переменах, поэтому между ними место считает экран. */
data class MediaProgress(
    val positionMs: Long,
    val durationMs: Long?,
    /** Ноль на паузе и во время ожидания сети. */
    val speed: Float,
    /** `SystemClock.elapsedRealtime()` в момент [positionMs]. */
    val atElapsedMs: Long,
) {
    fun positionAt(elapsedMs: Long): Long {
        val moved = positionMs + ((elapsedMs - atElapsedMs).coerceAtLeast(0) * speed).toLong()
        return moved.coerceIn(0, durationMs ?: Long.MAX_VALUE)
    }
}
