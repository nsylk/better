package dev.better.core.data.media

import android.graphics.Bitmap
import kotlinx.coroutines.flow.StateFlow

/** Открытая медиасессия одного приложения: снимок и кнопки. Интерфейс нужен, чтобы проверять логику без Android. */
internal interface PlayerSession {
    val packageName: String
    val isPlaying: Boolean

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

    /**
     * «Играть» прямо приёмнику кнопок приложения, как с гарнитуры. Для плееров, которые
     * не показывают сессию, пока не заиграют. `false`, если приёмника нет.
     */
    fun pressPlay(packageName: String): Boolean
}

/** Обложка сравнивается по ссылке: одинаковый трек не должен перерисовывать экран. */
internal class TrackInfo(
    val title: String?,
    val artist: String?,
    val artwork: Bitmap?,
    val durationMs: Long?,
)
