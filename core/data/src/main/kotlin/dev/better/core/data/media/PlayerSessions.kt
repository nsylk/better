package dev.better.core.data.media

import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** Открытая медиасессия одного приложения: снимок и кнопки. Интерфейс нужен, чтобы проверять логику без Android. */
internal interface PlayerSession {
    val packageName: String
    val isPlaying: Boolean

    /**
     * Когда плеер в последний раз заиграл, `SystemClock.elapsedRealtime()`, ноль — ещё ни разу. Снимок показывает
     * только итог, и занятый лаунчер мог бы не узнать, что плеер ответил, но звук у него уже забрали.
     */
    val startedAtMs: Long

    /** Есть что показать. Плеер, который только поднялся, трек ещё не знает. */
    val hasTrack: Boolean

    /** Готовое состояние для экрана. */
    fun describe(): MediaState.Active

    fun play()
    fun pause()
    fun next()
    fun previous()
    fun seekTo(positionMs: Long)
}

internal interface PlayerSessions {
    /** Последний активный плеер первым. `null` — нет доступа к уведомлениям. Новый список при любой перемене. */
    val sessions: StateFlow<List<PlayerSession>?>

    /** Система хоть раз ответила. До этого `null` в [sessions] ничего не говорит о доступе. */
    val isRead: StateFlow<Boolean> get() = ALWAYS_READ

    /**
     * «Играть» прямо приёмнику кнопок приложения, как с гарнитуры. Для плееров, которые
     * не показывают сессию, пока не заиграют. `false`, если приёмника нет.
     */
    fun pressPlay(packageName: String): Boolean
}

private val ALWAYS_READ: StateFlow<Boolean> = MutableStateFlow(true)

internal data class TrackInfo(
    val title: String?,
    val artist: String?,
    val artwork: Bitmap?,
    /** Плеер отдал обложку ссылкой, часто она крупнее самой картинки. */
    val artworkUri: String?,
    val durationMs: Long?,
)
