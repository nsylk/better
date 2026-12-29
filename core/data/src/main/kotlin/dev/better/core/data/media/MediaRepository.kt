package dev.better.core.data.media

import android.graphics.Bitmap
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** Плеер, который играет сейчас, в любом приложении. Для мини-плеера при раскрытой карте. */
interface MediaRepository {
    val state: StateFlow<MediaState>

    fun playPause()

    fun next()

    fun previous()
}

sealed interface MediaState {
    /** Нет доступа к уведомлениям. Действие: раздел «Доступ» в настройках. */
    data object NoAccess : MediaState

    /** Доступ есть, но ни один плеер не запущен. */
    data object Idle : MediaState

    data class Active(
        val packageName: String,
        val title: String?,
        val artist: String?,
        val artwork: Bitmap?,
        val isPlaying: Boolean,
        val canSkipNext: Boolean,
        val canSkipPrevious: Boolean,
    ) : MediaState
}

class MockMediaRepository : MediaRepository {
    private val tracks = listOf("Трек 1" to "Исполнитель А", "Трек 2" to "Исполнитель Б", "Трек 3" to "Исполнитель В")
    private var index = 0
    private val _state = MutableStateFlow<MediaState>(active(isPlaying = true))
    override val state: StateFlow<MediaState> = _state.asStateFlow()

    override fun playPause() {
        val current = _state.value as? MediaState.Active ?: return
        _state.value = current.copy(isPlaying = !current.isPlaying)
    }

    override fun next() = move(1)

    override fun previous() = move(-1)

    fun setState(state: MediaState) {
        _state.value = state
    }

    private fun move(step: Int) {
        index = Math.floorMod(index + step, tracks.size)
        _state.value = active(isPlaying = true)
    }

    private fun active(isPlaying: Boolean) = MediaState.Active(
        packageName = "com.google.android.apps.youtube.music",
        title = tracks[index].first,
        artist = tracks[index].second,
        artwork = null,
        isPlaying = isPlaying,
        canSkipNext = true,
        canSkipPrevious = true,
    )
}
